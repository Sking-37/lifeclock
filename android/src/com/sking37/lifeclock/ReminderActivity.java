package com.sking37.lifeclock;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

public class ReminderActivity extends Activity {
    private String reminderId = "";
    private String occurrenceDate = "";
    private String intensity = "low";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupWindow();
        setContentView(R.layout.activity_reminder);
        render(getIntent());

        Button ack = findViewById(R.id.reminder_ack);
        ack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (manager != null && !reminderId.isEmpty()) {
                    manager.cancel(NotificationHelper.notificationId(reminderId));
                }
                Reminder stored = ReminderStore.find(ReminderActivity.this, reminderId);
                if (stored != null && "high".equals(intensity) && !occurrenceDate.isEmpty()) {
                    ReminderScheduler.acknowledge(ReminderActivity.this, reminderId, occurrenceDate);
                }
                finish();
            }
        });
    }

    private void setupWindow() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        render(intent);
    }

    private void render(Intent intent) {
        if (intent == null) {
            return;
        }
        reminderId = safe(intent.getStringExtra("reminder_id"));
        occurrenceDate = safe(intent.getStringExtra("occurrence_date"));
        intensity = safe(intent.getStringExtra("intensity"));
        if (intensity.isEmpty()) {
            intensity = "low";
        }
        String title = safe(intent.getStringExtra("title"));
        String detail = safe(intent.getStringExtra("detail"));
        String time = safe(intent.getStringExtra("time"));
        boolean showDetail = intent.getBooleanExtra("show_detail", false);

        TextView titleView = findViewById(R.id.reminder_title);
        TextView timeView = findViewById(R.id.reminder_time);
        TextView detailView = findViewById(R.id.reminder_detail);
        TextView intensityView = findViewById(R.id.reminder_intensity);
        TextView hintView = findViewById(R.id.reminder_hint);

        titleView.setText(title.isEmpty() ? "重要时刻提醒" : title);
        timeView.setText(time.isEmpty() ? "现在" : time);

        if (showDetail && !detail.isEmpty()) {
            detailView.setText(detail);
            detailView.setVisibility(View.VISIBLE);
        } else {
            detailView.setVisibility(View.GONE);
        }

        if ("high".equals(intensity)) {
            intensityView.setText("高强度 · 分时段多次提醒");
            hintView.setText("未点击“知道了”时，会继续在后续时段提醒");
        } else if ("medium".equals(intensity)) {
            intensityView.setText("中强度 · 界面弹窗");
            hintView.setText("点击“知道了”关闭本次提醒");
        } else {
            intensityView.setText("重要时刻提醒");
            hintView.setText("点击“知道了”关闭提醒");
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        finish();
    }
}
