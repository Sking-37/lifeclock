package com.sking37.lifeclock;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class ReminderTimeCalculator {
    private ReminderTimeCalculator() {
    }

    public static long nextTrigger(Reminder reminder, long after, String ackDate) {
        if (reminder == null || !reminder.enabled) {
            return 0;
        }

        boolean high = "high".equals(reminder.intensity);
        List<String> slots = new ArrayList<>();
        if (high) {
            if (reminder.times != null) {
                slots.addAll(reminder.times);
            }
            if (slots.isEmpty() && reminder.time != null) {
                slots.add(reminder.time);
            }
            Collections.sort(slots);
        }

        long cursor = startOfDay(after);
        for (int i = 0; i < 3; i++) {
            long day = nextRuleDay(reminder, cursor);
            if (day <= 0) {
                return 0;
            }

            if (high) {
                boolean acked = ackDate != null && ackDate.equals(dateString(day));
                if (!acked) {
                    for (String slot : slots) {
                        long candidate = atTime(day, slot);
                        if (candidate > after) {
                            return candidate;
                        }
                    }
                }
            } else {
                long candidate = atTime(day, reminder.time);
                if (candidate > after) {
                    return candidate;
                }
            }

            cursor = addDays(day, 1);
        }
        return 0;
    }

    private static long nextRuleDay(Reminder reminder, long cursor) {
        String mode = reminder.mode == null ? "once" : reminder.mode;

        if ("once".equals(mode)) {
            long date = dateAtMidnight(reminder.date);
            return date >= cursor ? date : 0;
        }

        if ("weekly".equals(mode)) {
            for (int i = 0; i < 8; i++) {
                long day = addDays(cursor, i);
                Calendar c = calendar(day);
                int dayOfWeek = c.get(Calendar.DAY_OF_WEEK) - 1;
                if (dayOfWeek == reminder.weekday) {
                    return day;
                }
            }
            return 0;
        }

        if ("monthly".equals(mode)) {
            Calendar base = calendar(cursor);
            int year = base.get(Calendar.YEAR);
            int month = base.get(Calendar.MONTH);
            for (int i = 0; i < 3; i++) {
                int index = month + i;
                int y = year + index / 12;
                int m = index % 12;
                int day = Math.min(Math.max(1, reminder.monthDay), maxDay(y, m));
                Calendar candidate = Calendar.getInstance();
                candidate.clear();
                candidate.set(y, m, day, 0, 0, 0);
                long ts = candidate.getTimeInMillis();
                if (ts >= cursor) {
                    return ts;
                }
            }
            return 0;
        }

        long date = dateAtMidnight(reminder.date);
        if (date <= 0) {
            return 0;
        }

        Calendar source = calendar(date);
        int month = source.get(Calendar.MONTH);
        int day = source.get(Calendar.DAY_OF_MONTH);
        Calendar base = calendar(cursor);
        int year = base.get(Calendar.YEAR);

        for (int i = 0; i < 3; i++) {
            int y = year + i;
            int clamped = Math.min(day, maxDay(y, month));
            Calendar candidate = Calendar.getInstance();
            candidate.clear();
            candidate.set(y, month, clamped, 0, 0, 0);
            long ts = candidate.getTimeInMillis();
            if (ts >= cursor) {
                return ts;
            }
        }
        return 0;
    }

    private static long dateAtMidnight(String date) {
        if (date == null) {
            return 0;
        }
        String[] parts = date.split("-");
        if (parts.length != 3) {
            return 0;
        }
        try {
            int year = Integer.parseInt(parts[0]);
            int month = Integer.parseInt(parts[1]) - 1;
            int day = Integer.parseInt(parts[2]);
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(year, month, Math.min(day, maxDay(year, month)), 0, 0, 0);
            return c.getTimeInMillis();
        } catch (Exception e) {
            return 0;
        }
    }

    private static long startOfDay(long ts) {
        Calendar c = calendar(ts);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long atTime(long day, String time) {
        int minutes = parseMinutes(time);
        Calendar c = calendar(day);
        c.set(Calendar.HOUR_OF_DAY, minutes / 60);
        c.set(Calendar.MINUTE, minutes % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static int parseMinutes(String time) {
        if (time == null) {
            return 9 * 60;
        }
        String[] parts = time.split(":");
        if (parts.length != 2) {
            return 9 * 60;
        }
        try {
            int hour = Math.min(23, Math.max(0, Integer.parseInt(parts[0])));
            int minute = Math.min(59, Math.max(0, Integer.parseInt(parts[1])));
            return hour * 60 + minute;
        } catch (Exception e) {
            return 9 * 60;
        }
    }

    private static Calendar calendar(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return c;
    }

    private static long addDays(long ts, int days) {
        Calendar c = calendar(ts);
        c.add(Calendar.DAY_OF_MONTH, days);
        return c.getTimeInMillis();
    }

    private static int maxDay(int year, int month) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    public static String dateString(long ts) {
        Calendar c = calendar(ts);
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }
}
