package com.mmwtl.atlaslauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;

/**
 * Optional foreground service that keeps {@link TelemetryHub} polling VHAL RPM at a low cadence
 * while other apps (such as navigation) cover HOME, so {@link EngineHoursTracker} counts full trips.
 * Runs only when both local ADB and background engine-hours tracking are enabled in settings.
 */
public final class EngineHoursService extends Service {
    private static final String CHANNEL_ID = "engine_hours";
    private static final int NOTIFICATION_ID = 4207;

    static void sync(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE);
        boolean shouldRun = prefs.getBoolean(TelemetryHub.KEY_ADB_ENABLED, false)
                && prefs.getBoolean(EngineHoursTracker.KEY_BG_ENABLED, false);
        Intent intent = new Intent(context, EngineHoursService.class);
        if (shouldRun) {
            context.startForegroundService(intent);
        } else {
            context.stopService(intent);
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Моточасы",
                    NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(channel);
        }
        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("AtlasLauncher · Моточасы")
                .setContentText("Учёт времени работы двигателя через локальный ADB")
                .setSmallIcon(R.drawable.ic_temperature)
                .setOngoing(true)
                .build();
        startForeground(NOTIFICATION_ID, notification);
        TelemetryHub.get(this).setBackgroundEngineHours(true);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override public void onDestroy() {
        TelemetryHub hub = TelemetryHub.get(this);
        hub.setBackgroundEngineHours(false);
        hub.engineHours().save(getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE));
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
