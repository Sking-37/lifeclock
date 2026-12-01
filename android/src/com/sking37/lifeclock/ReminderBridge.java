package com.sking37.lifeclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

import org.json.JSONObject;

public class ReminderBridge {
    private final Activity activity;

    public ReminderBridge(Activity activity) {
        this.activity = activity;
    }

    @JavascriptInterface
    public void syncReminders(String json) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                ReminderScheduler.sync(activity, json);
            }
        });
    }

    @JavascriptInterface
    public String getReminders() {
        return ReminderStore.getPayload(activity);
    }

    @JavascriptInterface
    public String getPermissionStatus() {
        boolean notifications = true;
        if (Build.VERSION.SDK_INT >= 33) {
            notifications = activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        NotificationManager notificationManager =
                (NotificationManager) activity.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager != null) {
            notifications = notifications && notificationManager.areNotificationsEnabled();
        }

        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager alarmManager = (AlarmManager) activity.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager != null) {
                exact = alarmManager.canScheduleExactAlarms();
            }
        }

        boolean fullscreen = true;
        if (Build.VERSION.SDK_INT >= 34 && notificationManager != null) {
            fullscreen = notificationManager.canUseFullScreenIntent();
        }

        try {
            JSONObject object = new JSONObject();
            object.put("notifications", notifications);
            object.put("exact", exact);
            object.put("fullscreen", fullscreen);
            return object.toString();
        } catch (Exception e) {
            return "{\"notifications\":false,\"exact\":false,\"fullscreen\":false}";
        }
    }

    @JavascriptInterface
    public void requestNotificationPermission() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (Build.VERSION.SDK_INT >= 33) {
                    activity.requestPermissions(
                            new String[]{Manifest.permission.POST_NOTIFICATIONS},
                            2001);
                } else {
                    openNotificationSettings();
                }
            }
        });
    }

    @JavascriptInterface
    public void requestExactAlarmPermission() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        Intent intent = new Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + activity.getPackageName()));
                        activity.startActivity(intent);
                        return;
                    } catch (Exception ignored) {
                        /* fall through */
                    }
                }
                openAppDetails();
            }
        });
    }

    @JavascriptInterface
    public void requestFullScreenPermission() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (Build.VERSION.SDK_INT >= 34) {
                    try {
                        Intent intent = new Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + activity.getPackageName()));
                        activity.startActivity(intent);
                        return;
                    } catch (Exception ignored) {
                        /* fall through */
                    }
                }
                openNotificationSettings();
            }
        });
    }

    @JavascriptInterface
    public void openBatterySettings() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ignored) {
                    /* ignore */
                }
            }
        });
    }

    @JavascriptInterface
    public void testNotification(final String intensity) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                NotificationHelper.showTest(activity, intensity);
            }
        });
    }

    private void openNotificationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName());
            activity.startActivity(intent);
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void openAppDetails() {
        try {
            Intent intent = new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (Exception ignored) {
            /* ignore */
        }
    }
}
