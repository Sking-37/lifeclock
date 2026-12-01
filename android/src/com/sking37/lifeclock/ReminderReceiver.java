package com.sking37.lifeclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ReminderScheduler.ACTION_ALARM.equals(intent.getAction())) {
            return;
        }
        String id = intent.getStringExtra(ReminderScheduler.EXTRA_ID);
        long trigger = intent.getLongExtra(ReminderScheduler.EXTRA_TRIGGER, 0);
        if (id == null || trigger <= 0) {
            return;
        }
        if (!ReminderStore.isEnabled(context)) {
            return;
        }

        Reminder reminder = ReminderStore.find(context, id);
        if (reminder == null || !reminder.enabled) {
            return;
        }

        String occurrenceDate = ReminderTimeCalculator.dateString(trigger);
        if ("high".equals(reminder.intensity)
                && occurrenceDate.equals(ReminderStore.getAck(context, id))) {
            ReminderScheduler.scheduleNext(context, reminder);
            return;
        }

        NotificationHelper.ensureChannels(context);
        NotificationHelper.show(context, reminder, occurrenceDate, false);
        ReminderScheduler.scheduleNext(context, reminder);
    }
}
