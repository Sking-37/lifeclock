package com.sking37.lifeclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ReminderScheduler {
    public static final String ACTION_ALARM = "com.sking37.lifeclock.REMINDER_ALARM";
    public static final String EXTRA_ID = "reminder_id";
    public static final String EXTRA_TRIGGER = "trigger_at";

    private ReminderScheduler() {
    }

    public static void sync(Context context, String json) {
        if (json == null || json.trim().isEmpty()) {
            return;
        }
        try {
            new JSONObject(json);
        } catch (Exception e) {
            return;
        }

        List<Reminder> previous = ReminderStore.getReminders(context);
        for (Reminder reminder : previous) {
            cancel(context, reminder.id);
        }

        ReminderStore.savePayload(context, json);

        List<Reminder> reminders = ReminderStore.getReminders(context);
        Set<String> ids = new HashSet<>();
        for (Reminder reminder : reminders) {
            ids.add(reminder.id);
        }
        ReminderStore.cleanAcks(context, ids);

        if (ReminderStore.isEnabled(context)) {
            for (Reminder reminder : reminders) {
                scheduleNext(context, reminder);
            }
        }
    }

    public static void rescheduleAll(Context context) {
        List<Reminder> reminders = ReminderStore.getReminders(context);
        for (Reminder reminder : reminders) {
            cancel(context, reminder.id);
        }
        if (!ReminderStore.isEnabled(context)) {
            return;
        }
        for (Reminder reminder : reminders) {
            scheduleNext(context, reminder);
        }
    }

    public static void scheduleNext(Context context, Reminder reminder) {
        cancel(context, reminder.id);
        if (reminder == null || !reminder.enabled || !ReminderStore.isEnabled(context)) {
            return;
        }

        long now = System.currentTimeMillis();
        long trigger = ReminderTimeCalculator.nextTrigger(reminder, now, ReminderStore.getAck(context, reminder.id));
        if (trigger <= 0) {
            return;
        }

        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }

        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_ALARM);
        intent.putExtra(EXTRA_ID, reminder.id);
        intent.putExtra(EXTRA_TRIGGER, trigger);

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode(reminder.id),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        try {
            if (Build.VERSION.SDK_INT >= 31 && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent);
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent);
            }
        } catch (SecurityException e) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent);
            } catch (Exception ignored) {
                /* no alarm permission */
            }
        }
    }

    public static void cancel(Context context, String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_ALARM);
        intent.putExtra(EXTRA_ID, id);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode(id),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarmManager.cancel(pendingIntent);
        pendingIntent.cancel();
    }

    public static void acknowledge(Context context, String id, String occurrenceDate) {
        if (id == null || occurrenceDate == null) {
            return;
        }
        ReminderStore.setAck(context, id, occurrenceDate);
        cancel(context, id);
        Reminder reminder = ReminderStore.find(context, id);
        if (reminder != null) {
            scheduleNext(context, reminder);
        }
    }

    public static int requestCode(String id) {
        return id == null ? 0 : id.hashCode();
    }
}
