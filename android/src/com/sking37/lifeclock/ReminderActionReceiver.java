package com.sking37.lifeclock;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderActionReceiver extends BroadcastReceiver {
    public static final String ACTION_ACK = "com.sking37.lifeclock.REMINDER_ACK";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_ACK.equals(intent.getAction())) {
            return;
        }
        String id = intent.getStringExtra("reminder_id");
        String occurrenceDate = intent.getStringExtra("occurrence_date");
        int notificationId = intent.getIntExtra("notification_id", 0);

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null && notificationId != 0) {
            manager.cancel(notificationId);
        }

        Reminder reminder = ReminderStore.find(context, id);
        if (reminder != null && "high".equals(reminder.intensity) && occurrenceDate != null) {
            ReminderScheduler.acknowledge(context, id, occurrenceDate);
        }
    }
}
