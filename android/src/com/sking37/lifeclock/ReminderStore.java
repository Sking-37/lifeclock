package com.sking37.lifeclock;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class ReminderStore {
    private static final String PREFS = "lifeclock_reminders";
    private static final String KEY_PAYLOAD = "payload";
    private static final String KEY_ACKS = "acks";
    private static final String EMPTY = "{\"enabled\":true,\"reminders\":[]}";

    private ReminderStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getPayload(Context context) {
        String raw = prefs(context).getString(KEY_PAYLOAD, EMPTY);
        if (raw == null || raw.trim().isEmpty()) {
            return EMPTY;
        }
        return raw;
    }

    public static void savePayload(Context context, String payload) {
        prefs(context).edit().putString(KEY_PAYLOAD, payload).apply();
    }

    public static boolean isEnabled(Context context) {
        try {
            JSONObject object = new JSONObject(getPayload(context));
            return object.optBoolean("enabled", true);
        } catch (Exception e) {
            return true;
        }
    }

    public static List<Reminder> getReminders(Context context) {
        List<Reminder> list = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(getPayload(context));
            JSONArray array = root.optJSONArray("reminders");
            if (array == null) {
                return list;
            }
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                Reminder reminder = new Reminder();
                reminder.id = item.optString("id", "");
                reminder.title = item.optString("title", "");
                reminder.detail = item.optString("detail", "");
                reminder.showDetail = item.optBoolean("showDetail", false);
                reminder.mode = item.optString("mode", "once");
                reminder.date = item.optString("date", "");
                reminder.weekday = item.optInt("weekday", 0);
                reminder.monthDay = item.optInt("monthDay", 1);
                reminder.time = item.optString("time", "09:00");
                JSONArray times = item.optJSONArray("times");
                if (times != null) {
                    for (int j = 0; j < times.length(); j++) {
                        String time = times.optString(j, "");
                        if (!time.isEmpty()) {
                            reminder.times.add(time);
                        }
                    }
                }
                reminder.intensity = item.optString("intensity", "low");
                reminder.enabled = item.optBoolean("enabled", true);
                reminder.createdAt = item.optLong("createdAt", 0);
                if (!reminder.id.isEmpty()) {
                    list.add(reminder);
                }
            }
        } catch (Exception e) {
            /* malformed payload should not crash the app */
        }
        return list;
    }

    public static Reminder find(Context context, String id) {
        if (id == null) {
            return null;
        }
        for (Reminder reminder : getReminders(context)) {
            if (id.equals(reminder.id)) {
                return reminder;
            }
        }
        return null;
    }

    public static String getAck(Context context, String id) {
        try {
            JSONObject object = new JSONObject(prefs(context).getString(KEY_ACKS, "{}"));
            return object.optString(id, "");
        } catch (Exception e) {
            return "";
        }
    }

    public static void setAck(Context context, String id, String date) {
        try {
            JSONObject object = new JSONObject(prefs(context).getString(KEY_ACKS, "{}"));
            object.put(id, date);
            prefs(context).edit().putString(KEY_ACKS, object.toString()).apply();
        } catch (Exception e) {
            /* ignore */
        }
    }

    public static void cleanAcks(Context context, Set<String> ids) {
        try {
            JSONObject object = new JSONObject(prefs(context).getString(KEY_ACKS, "{}"));
            JSONObject next = new JSONObject();
            for (String id : ids) {
                if (object.has(id)) {
                    next.put(id, object.optString(id));
                }
            }
            prefs(context).edit().putString(KEY_ACKS, next.toString()).apply();
        } catch (Exception e) {
            /* ignore */
        }
    }
}
