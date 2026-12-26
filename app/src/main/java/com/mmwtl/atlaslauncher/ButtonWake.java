package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import com.mmwtl.bars.LauncherTrace;

final class ButtonWake {
    static final String WAKE_BUTTON = "wake_button_after_sleep";

    private ButtonWake() {}

    static void screenOff(Context context) {
        if (context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE).getBoolean(WAKE_BUTTON, false)) {
            context.getSharedPreferences("button_sleep", Context.MODE_PRIVATE).edit()
                    .putInt("boot", bootCount(context)).putLong("suspended", suspendedMs()).apply();
        }
    }

    private static int bootCount(Context context) {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    private static long suspendedMs() {
        return SystemClock.elapsedRealtime() - SystemClock.uptimeMillis();
    }

    static boolean shouldWakeButton(int previousBoot, int boot, long before, long now) {
        return previousBoot == boot && before >= 0 && now - before >= 1000;
    }

    static void recover(Context context) {
        SharedPreferences sleep = context.getSharedPreferences("button_sleep", Context.MODE_PRIVATE);
        if (!sleep.contains("boot")) return;
        int previousBoot = sleep.getInt("boot", -1);
        long before = sleep.getLong("suspended", -1);
        sleep.edit().clear().apply();
        long now = suspendedMs();
        LauncherTrace.event("Button suspend deltaMs=" + (now - before));
        if (context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE).getBoolean(WAKE_BUTTON, false)
                && shouldWakeButton(previousBoot, bootCount(context), before, now)) {
            request(context);
        }
    }

    static boolean request(Context context) {
        Intent request = new Intent("android.intent.action.QUICKBOOT_POWERON")
                .setClassName("com.aleksan.button", "com.aleksan.button.BootReceiver")
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        try {
            if (context.getPackageManager().queryBroadcastReceivers(request, 0).isEmpty()) {
                LauncherTrace.event("Button receiver unavailable");
                return false;
            }
            context.sendBroadcast(request);
            LauncherTrace.event("Button quick boot requested");
            return true;
        } catch (SecurityException e) {
            LauncherTrace.event("Button quick boot denied");
            return false;
        }
    }
}
