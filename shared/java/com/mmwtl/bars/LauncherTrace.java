package com.mmwtl.bars;

import android.os.Binder;
import android.os.SystemClock;
import android.util.Log;

/** Temporary cold-start diagnostics shared by HOME and SystemUI. */
public final class LauncherTrace {
    public static final String EMULATE = "sysui_bar_emulate_launcher";
    public static final String LOG = "sysui_bar_launcher_trace";
    public static volatile boolean enabled;

    private LauncherTrace() {}

    // G636 filters INFO by default. Keep diagnostics opt-in even at ERROR priority.
    public static void event(String message) {
        if (enabled) Log.e("AtlasBoot", SystemClock.elapsedRealtime() + "ms " + message);
    }

    public static void transaction(int service, int code) {
        if (enabled) event("service=" + service + " tx=" + code + " uid=" + Binder.getCallingUid()
                + " pid=" + Binder.getCallingPid());
    }
}
