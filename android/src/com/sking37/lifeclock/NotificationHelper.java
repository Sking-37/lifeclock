package com.sking37.lifeclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;

public final class NotificationHelper {
    public static final String CHANNEL_LOW = "reminder_low";
    public static final String CHANNEL_MEDIUM = "reminder_medium";
    public static final String CHANNEL_HIGH = "reminder_high";

    private NotificationHelper() {
    }

    public static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }

        NotificationChannel low = new NotificationChannel(
                CHANNEL_LOW, "重要时刻 · 顶部提醒", NotificationManager.IMPORTANCE_HIGH);
        low.setDescription("到期时在屏幕顶部显示提醒");
        low.setShowBadge(true);

        NotificationChannel medium = new NotificationChannel(
                CHANNEL_MEDIUM, "重要时刻 · 界面弹窗", NotificationManager.IMPORTANCE_HIGH);
        medium.setDescription("到期时弹出提醒界面");
        medium.setShowBadge(true);

        NotificationChannel high = new NotificationChannel(
                CHANNEL_HIGH, "重要时刻 · 多次提醒", NotificationManager.IMPORTANCE_HIGH);
        high.setDescription("到期时按设定时段重复提醒");
        high.enableVibration(true);
        high.setVibrationPattern(new long[]{0, 260, 160, 260});
        high.setShowBadge(true);

        manager.createNotificationChannel(low);
        manager.createNotificationChannel(medium);
        manager.createNotificationChannel(high);
    }

    public static boolean canNotify(Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null && !manager.areNotificationsEnabled()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static void show(Context context, Reminder reminder, String occurrenceDate, boolean test) {
        if (reminder == null || !canNotify(context)) {
            return;
        }
        ensureChannels(context);

        String displayText;
        if (reminder.showDetail && reminder.detail != null && !reminder.detail.trim().isEmpty()) {
            displayText = reminder.detail;
        } else {
            displayText = "重要时刻提醒 · " + (reminder.time == null ? "" : reminder.time);
        }

        Intent activityIntent = new Intent(context, ReminderActivity.class);
        activityIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activityIntent.putExtra("reminder_id", reminder.id);
        activityIntent.putExtra("occurrence_date", occurrenceDate);
        activityIntent.putExtra("intensity", reminder.intensity);
        activityIntent.putExtra("title", reminder.title);
        activityIntent.putExtra("detail", reminder.detail);
        activityIntent.putExtra("time", reminder.time);
        activityIntent.putExtra("show_detail", reminder.showDetail);

        int notificationId = notificationId(reminder.id);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                notificationId,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent ackIntent = new Intent(context, ReminderActionReceiver.class);
        ackIntent.setAction(ReminderActionReceiver.ACTION_ACK);
        ackIntent.putExtra("reminder_id", reminder.id);
        ackIntent.putExtra("occurrence_date", occurrenceDate);
        ackIntent.putExtra("notification_id", notificationId);
        PendingIntent ackPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 10000,
                ackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(context, channelFor(reminder.intensity));
        } else {
            builder = new Notification.Builder(context);
            builder.setDefaults(Notification.DEFAULT_ALL);
        }

        builder.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(reminder.title)
                .setContentText(displayText)
                .setStyle(new Notification.BigTextStyle().bigText(displayText))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setLocalOnly(true)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
                        "知道了",
                        ackPendingIntent).build());

        if (!"low".equals(reminder.intensity)) {
            builder.setFullScreenIntent(contentIntent, true);
        }

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(notificationId, builder.build());
        }
    }

    public static void showTest(Context context, String intensity) {
        Reminder test = new Reminder();
        test.id = "test-reminder";
        test.title = "测试提醒";
        test.detail = "如果你看到这条提醒，说明系统通知已经可以工作。";
        test.showDetail = true;
        test.intensity = intensity == null ? "medium" : intensity;
        test.time = "09:00";
        test.enabled = true;
        show(context, test, ReminderTimeCalculator.dateString(System.currentTimeMillis()), true);
    }

    private static String channelFor(String intensity) {
        if ("high".equals(intensity)) {
            return CHANNEL_HIGH;
        }
        if ("medium".equals(intensity)) {
            return CHANNEL_MEDIUM;
        }
        return CHANNEL_LOW;
    }

    public static int notificationId(String id) {
        int value = id == null ? 0 : id.hashCode();
        return value == 0 ? 1 : Math.abs(value);
    }
}
