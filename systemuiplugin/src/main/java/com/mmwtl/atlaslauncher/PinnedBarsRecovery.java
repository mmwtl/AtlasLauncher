package com.mmwtl.atlaslauncher;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PatternMatcher;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;

import java.io.IOException;

/** Lives in the OneOS SystemUI process, independently of the launcher being removed. */
public final class PinnedBarsRecovery extends BroadcastReceiver {
    private static final String TAG = "AtlasBarsRecovery";
    private static final String LAUNCHER = "com.geely.atlaslauncher";
    private static final String PLUGIN = "com.ecarx.systemui.plugin";
    private static final String HOST = "com.android.systemui";
    private static boolean registered;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final PackageManager packages;
    private final Runnable check = () -> new Thread(this::recover, TAG).start();

    private PinnedBarsRecovery(Context context) {
        packages = context.getPackageManager();
    }

    public static synchronized void watch(Context context) {
        if (registered) return;
        try {
            if (Build.VERSION.SDK_INT < 28 || !HOST.equals(Application.getProcessName())
                    || !HOST.equals(context.getPackageName())
                    || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))) return;
            PinnedBarsRecovery receiver = new PinnedBarsRecovery(context);
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
            filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
            filter.addAction(Intent.ACTION_PACKAGE_ADDED);
            filter.addDataScheme("package");
            filter.addDataSchemeSpecificPart(LAUNCHER, PatternMatcher.PATTERN_LITERAL);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            registered = true;
            // SystemUI can start before both package broadcasts and the local shell are available.
            receiver.main.postDelayed(receiver.check, 60_000);
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot watch launcher package", error);
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
        main.removeCallbacks(check);
        if (!Intent.ACTION_PACKAGE_ADDED.equals(intent.getAction())) {
            main.postDelayed(check, 5_000);
        }
    }

    private boolean launcherEnabled() {
        try {
            return packages.getApplicationInfo(LAUNCHER, PackageManager.MATCH_DISABLED_COMPONENTS
                    | PackageManager.MATCH_DIRECT_BOOT_AWARE | PackageManager.MATCH_DIRECT_BOOT_UNAWARE).enabled;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }

    private synchronized void recover() {
        try {
            if (launcherEnabled()) return;
            String apk = packages.getApplicationInfo(PLUGIN, 0).sourceDir;
            execute(cleanupCommand(apk, Process.myPid()));
        } catch (Exception error) {
            Log.w(TAG, "Cannot restore stock bars, will check again on next SystemUI start", error);
        }
    }

    // Only the two Atlas-marked cache files for the installed OEM plugin are eligible.
    // Recheck the enabled packages from the shell to rule out package visibility filtering.
    static String cleanupCommand(String apk, int pid) {
        if (pid <= 1 || !apk.matches("/[a-zA-Z0-9_./+=~-]+\\.apk") || apk.contains("..")) {
            throw new IllegalArgumentException("Invalid plugin path");
        }
        return "sh -c 'PATH=/system/bin:/system/xbin:/vendor/bin:$PATH; D=" + PinnedBarFiles.dalvikCacheDexPath(apk)
                + "; V=" + PinnedBarFiles.dalvikCacheVdexPath(apk)
                + "; [ -f \"$D\" ] && [ -f \"$V\" ] || exit 0"
                + "; head -c 16384 \"$D\" | tr -cd \"a-zA-Z0-9_./-\" | grep -qF " + PinnedBarFiles.STAGED_DEX2OAT_APK_NAME + " || exit 0"
                + "; P=$(pm list packages -e --user 0) || exit 1"
                + "; echo \"$P\" | grep -Fxq package:" + HOST + " || exit 1"
                + "; echo \"$P\" | grep -Fxq package:" + LAUNCHER + "; [ $? = 1 ] || exit 0"
                + "; rm -f \"$D\" \"$V\" || exit 1"
                + "; [ ! -e \"$D\" ] && [ ! -e \"$V\" ] || exit 1"
                + "; settings delete global atlas_raised_dock_height_px >/dev/null 2>&1"
                + "; sync; [ \"$(tr -d \"\\000\" </proc/" + pid + "/cmdline)\" = " + HOST + " ] && kill " + pid + "'";
    }

    private void execute(String command) throws IOException {
        String host = LocalAdbClient.DEFAULT_HOST;
        LocalAdbClient adb = new LocalAdbClient();
        for (int port : new int[]{LocalAdbClient.DEFAULT_PORT, LocalAdbClient.PREFACE_PORT}) {
            try {
                adb.ensureRoot(host, port, 8_000);
            } catch (IOException unavailable) {
                adb.close();
                continue;
            }
            try {
                if (!launcherEnabled()) adb.exec(host, port, command, 10_000);
                return;
            } finally {
                adb.close();
            }
        }
        LocalTelnet telnet = new LocalTelnet();
        for (int port : new int[]{23, 2323}) {
            try {
                telnet.connect(host, port, true);
                if (!LocalAdbClient.isRootIdOutput(telnet.exec("id", 2_500))) {
                    telnet.close();
                    continue;
                }
            } catch (IOException unavailable) {
                telnet.close();
                continue;
            }
            try {
                if (!launcherEnabled()) telnet.exec(command, 10_000);
                return;
            } finally {
                telnet.close();
            }
        }
        throw new IOException("No local root ADB or Telnet session");
    }
}
