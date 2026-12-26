package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.provider.Settings;

import com.mmwtl.bars.LauncherTrace;

final class BootDiagnostics {
    private BootDiagnostics() {}

    static void snapshot(Context context, String reason) {
        if (!LauncherTrace.enabled) return;
        try {
            LauncherTrace.event(reason + " model=" + Build.MODEL + " build=" + Build.DISPLAY
                    + " bootCompleted=" + HomeActivity.bootCompletedProperty()
                    + " user_setup_complete=" + LauncherPermissions.recentsSetting(context)
                    + " device_provisioned=" + Settings.Global.getInt(context.getContentResolver(),
                            Settings.Global.DEVICE_PROVISIONED, -1));
            StringBuilder apps = new StringBuilder();
            for (ApplicationInfo app : context.getPackageManager().getInstalledApplications(0)) {
                if ((app.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                if (apps.length() > 900) {
                    LauncherTrace.event(reason + " apps:" + apps);
                    apps.setLength(0);
                }
                apps.append(' ').append(app.packageName).append(" uid=").append(app.uid)
                        .append(" stopped=").append((app.flags & ApplicationInfo.FLAG_STOPPED) != 0)
                        .append(" enabled=").append(app.enabled);
            }
            LauncherTrace.event(reason + " apps:" + apps);
        } catch (RuntimeException e) {
            LauncherTrace.event(reason + " snapshot failed " + e.getClass().getSimpleName());
        }
    }

    // Only selected tags and fields. In particular, avoid extras, command lines and full dumps.
    static String exportCommand(String name) {
        // Pipe output so Binder shell commands never receive a file descriptor on shared storage.
        return "out=/sdcard/Download/" + name + "; { "
                + "echo '=== Device ==='; getprop ro.product.model; getprop ro.build.fingerprint; cat /proc/uptime; "
                + "echo boot_completed=$(getprop sys.boot_completed) user_setup_complete=$(settings get secure user_setup_complete) device_provisioned=$(settings get global device_provisioned); "
                + "for t in LifeControlService CAR.POWER BroadcastQueue; do echo $t=$(getprop persist.log.tag.$t); done; "
                + "echo '=== AtlasBoot ==='; logcat -d -b main -v threadtime AtlasBoot:I '*:S'; "
                + "echo '=== Power and boot ==='; logcat -d -b main -b system -v threadtime LifeControlService:I CAR.POWER:I BroadcastQueue:I ActivityManager:I WindowManager:I '*:S' "
                + "| grep -Ei 'LifeControlService|CAR[.]POWER|BOOT_COMPLETED|boot timeout|force stop|force stopping|background execution|atlasdim|aleksan[.]button' | tail -n 600; "
                + "echo '=== Process events ==='; logcat -d -b events -v threadtime am_proc_start:I am_proc_died:I am_kill:I am_crash:I am_anr:I boot_progress_enable_screen:I '*:S' | tail -n 600; "
                + "echo '=== Previous boot (if available) ==='; logcat -L -d -b main -b system -v threadtime LifeControlService:I CAR.POWER:I ActivityManager:I '*:S' "
                + "| grep -Ei 'LifeControlService|CAR[.]POWER|force stop|force stopping' | tail -n 100; "
                + "echo '=== Accessibility ==='; settings get secure enabled_accessibility_services; "
                + "dumpsys accessibility | grep -Ei 'bound services|binding services|crashed services'; "
                + "echo '=== Processes ==='; ps -A -o UID,PID,NAME; "
                + "echo '=== Services ==='; dumpsys activity services | grep -F '* ServiceRecord{'; "
                + "echo '=== Boot broadcasts (retained history) ==='; dumpsys activity broadcasts history | grep -Ei 'BOOT_COMPLETED|QUICKBOOT_POWERON|BootReceiver' | tail -n 200; "
                + "echo '=== Package state ==='; dumpsys package packages | grep -E '^  Package [[]|^    User [0-9]+: .*stopped='; "
                + "echo '=== Package UID map ==='; pm list packages -U; "
                + "} 2>&1 | cat > \"$out\" && grep -q '^package:' \"$out\" && echo TRACE_SAVED || echo TRACE_INCOMPLETE";
    }
}
