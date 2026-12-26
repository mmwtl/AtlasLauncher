package com.mmwtl.atlaslauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import com.mmwtl.bars.LauncherTrace;

public final class BarsBootReceiver extends BroadcastReceiver {
    private static final String STATE = "bars_startup";
    private static final String RECEIVED_BOOT = "received_boot";

    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        int boot = bootCount(context);
        // HOME may start in a new process after this receiver has returned.
        context.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putInt(RECEIVED_BOOT, boot).apply();
        LauncherTrace.enabled = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE)
                .getBoolean(LauncherTrace.LOG, false);
        LauncherTrace.event("BOOT_COMPLETED received boot=" + boot);
        SystemUiBarsController.get(context).onBootCompleted();
    }

    static boolean receivedThisBoot(Context context) {
        int boot = bootCount(context);
        return boot >= 0 && context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
                .getInt(RECEIVED_BOOT, -1) == boot;
    }

    private static int bootCount(Context context) {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }
}
