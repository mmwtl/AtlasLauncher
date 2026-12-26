package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.LauncherTrace;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages toggling the custom OneOS SystemUI bars plugin via local ADB/Telnet root +
 * {@code mount --bind} over the stock {@code com.ecarx.systemui.plugin} APK and restarting
 * {@code com.android.systemui}. Supports an opt-in startup auto-enable with a 2-strike circuit
 * breaker and automatic rollback to stock OneOS bars if {@code com.android.systemui} fails to
 * stay stable.
 */
final class SystemUiBarsController {
    private static final String TAG = "AtlasSystemUiBars";

    static final String PLUGIN_PACKAGE = "com.ecarx.systemui.plugin";
    static final String PLUGIN_ASSET_NAME = "atlas_systemui_plugin.apk";
    static final String TARGET_APK_PATH = "/system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk";
    static final String TARGET_OAT_DIR = "/system/priv-app/oneOS_SystemUIPlugin/oat";
    static final String STAGED_APK_PATH = "/data/local/tmp/atlas_systemui_plugin.apk";
    static final String EMPTY_OAT_DIR = "/data/local/tmp/atlas_empty_oat";
    private static final String SCRIPT_STAGED_NAME = "bars_cmd.sh";
    private static final String ANDROID_PATH_PREFIX = "PATH=\"/system/bin:/system/xbin:/vendor/bin:$PATH\"";
    static final String MARKER_MOUNT_OK = "ATLAS_MOUNT_OK";
    static final String MARKER_MOUNT_FAIL = "ATLAS_MOUNT_FAIL";
    static final String MARKER_UMOUNT_OK = "ATLAS_UMOUNT_OK";
    static final String MARKER_UMOUNT_FAIL = "ATLAS_UMOUNT_FAIL";
    static final String MARKER_RESTART_UNCONFIRMED = "ATLAS_RESTART_UNCONFIRMED";
    static final String MARKER_DALVIK_PINNED = "ATLAS_DALVIK_PINNED";
    static final String MARKER_DEX2OAT_OK = "ATLAS_DEX2OAT_OK";
    static final String MARKER_PIN_OK = "ATLAS_PIN_OK";
    static final String MARKER_UNPIN_OK = "ATLAS_UNPIN_OK";
    static final String MARKER_UNPIN_FAIL = "ATLAS_UNPIN_FAIL";
    private static final String DALVIK_RAW_ODEX_NAME = "atlas_dalvik_raw.odex";
    private static final String DALVIK_RAW_VDEX_NAME = "atlas_dalvik_raw.vdex";
    private static final String DALVIK_PATCHED_ODEX_NAME = "atlas_dalvik_patched.odex";
    private static final String DALVIK_PATCHED_VDEX_NAME = "atlas_dalvik_patched.vdex";
    private static final String TMP_DALVIK_STAGE_APK = "/data/local/tmp/" + DalvikCachePluginPatcher.STAGED_DEX2OAT_APK_NAME;
    private static final String TMP_DALVIK_OUT_ODEX = "/data/local/tmp/atlas_dalvik_out.odex";
    private static final String TMP_DALVIK_OUT_VDEX = "/data/local/tmp/atlas_dalvik_out.vdex";

    static final String IDMAP_TARGET_PATH =
            "/data/resource-cache/system@product@overlay@framework-res__auto_generated_rro_product.apk@idmap";
    static final String IDMAP_BACKUP_PATH = "/data/local/tmp/orig_rro_product.idmap";
    static final String IDMAP_STAGED_NAME = "atlas_nav_inset.idmap";
    static final int NAV_INSET_HEIGHT_DP = 120;
    static final String MARKER_IDMAP_MISSING = "ATLAS_IDMAP_MISSING";
    static final String MARKER_IDMAP_OK = "ATLAS_IDMAP_OK";
    static final String MARKER_IDMAP_RESTORED = "ATLAS_IDMAP_RESTORED";
    static final int MAX_AUTO_STRIKES = 2;
    private static final long AUTO_START_ADB_RETRY_DELAY_MS = 4_000L;
    private static final long HEALTH_CHECK_FIRST_WAIT_MS = 3_000L;
    private static final long HEALTH_CHECK_STABILITY_WAIT_MS = 4_000L;

    enum State {
        UNKNOWN,
        OFF,
        BUSY,
        ON,
        ERROR
    }

    static final class Snapshot {
        final State state;
        final String message;
        final boolean customActive;
        final boolean pinned;

        Snapshot(State state, String message) {
            this(state, message, false, false);
        }

        Snapshot(State state, String message, boolean previouslyActive) {
            this(state, message, previouslyActive, false);
        }

        Snapshot(State state, String message, boolean previouslyActive, boolean previouslyPinned) {
            // Busy and failed status reads provide no new information about active bars or pinning.
            customActive = state == State.ON || (state != State.OFF && previouslyActive);
            pinned = state != State.OFF && previouslyPinned;
            this.state = state;
            this.message = message == null ? "" : message;
        }
    }

    interface Listener {
        void onStateChanged(Snapshot snapshot);
    }

    enum Transport {
        ADB,
        TELNET
    }

    enum RootMethod {
        DIRECT,
        SU_ROOT,
        SU_ZERO,
        SU_DASH_C
    }

    private static final RootMethod[] SU_METHODS = {
            RootMethod.SU_ROOT, RootMethod.SU_ZERO, RootMethod.SU_DASH_C
    };

    private static final class ShellTarget {
        final Transport transport;
        final String host;
        final int port;
        final RootMethod rootMethod;

        ShellTarget(Transport transport, String host, int port, RootMethod rootMethod) {
            this.transport = transport;
            this.host = host;
            this.port = port;
            this.rootMethod = rootMethod;
        }

        @Override
        public String toString() {
            return transport + " " + host + ":" + port;
        }
    }

    interface RawExec {
        String exec(String command) throws IOException;
    }

    private static volatile SystemUiBarsController instance;

    private final Context appContext;
    private final LocalAdbClient adb;
    private final LocalTelnet telnet = new LocalTelnet();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AtlasSystemUiBars");
        t.setDaemon(true);
        return t;
    });
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final StartupGate startup = new StartupGate();
    private volatile Snapshot snapshot = new Snapshot(State.UNKNOWN, "");
    private volatile boolean busy;
    private boolean redirectStatusRequested;

    private SystemUiBarsController(Context context) {
        this.appContext = context.getApplicationContext();
        this.adb = new LocalAdbClient(this.appContext);
        String targetApk = resolveTargetApkPath();
        if (DalvikCachePluginPatcher.isPinnedLocally(targetApk)) {
            this.snapshot = new Snapshot(State.ON, "Активны (прибиты)", true, true);
        } else if (isMountedLocally(targetApk)) {
            this.snapshot = new Snapshot(State.ON, "Активны", true, false);
        }
    }

    static SystemUiBarsController get(Context context) {
        if (instance == null) {
            synchronized (SystemUiBarsController.class) {
                if (instance == null) {
                    instance = new SystemUiBarsController(context);
                }
            }
        }
        return instance;
    }

    Snapshot snapshot() {
        return snapshot;
    }

    void addListener(Listener listener) {
        if (listener == null) return;
        listeners.addIfAbsent(listener);
        listener.onStateChanged(snapshot);
    }

    void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    // HOME and the service can start in either order after a process restart, without a bars widget.
    void checkRedirectOnStartup(SharedPreferences prefs) {
        if (redirectStatusRequested || snapshot.state != State.UNKNOWN
                || prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)) return;
        if (!prefs.getBoolean(StockHomeRedirectService.ENABLED, false)
                && !prefs.getBoolean(StockHomeRedirectService.ALL_APPS_ENABLED, false)) return;
        redirectStatusRequested = true;
        refreshStatus();
    }

    /** Passive read-only check against {@code /data/dalvik-cache/} and {@code /proc/mounts}; does not escalate to root or modify anything. */
    void refreshStatus() {
        if (busy) return;
        worker.execute(() -> {
            if (busy) return;
            String targetApk = resolveTargetApkPath();
            if (DalvikCachePluginPatcher.isPinnedLocally(targetApk)) {
                publish(State.ON, "Активны (прибиты)", true);
                return;
            }
            try {
                ShellTarget target = connect(false);
                String statusOut = exec(target, ANDROID_PATH_PREFIX + "; " + buildStatusCommand(targetApk), 3_000);
                boolean mounted = isMountedFromProcMounts(statusOut, targetApk);
                boolean pinned = isPinnedFromStatus(statusOut);
                if (pinned) {
                    publish(State.ON, "Активны (прибиты)", true);
                } else if (mounted) {
                    publish(State.ON, "Активны", false);
                } else {
                    publish(State.OFF, "Штатные", false);
                }
            } catch (IOException error) {
                Log.w(TAG, "Status check failed: " + error.getMessage());
                publish(State.ERROR, shortError(error));
            }
        });
    }

    static boolean shouldAutoEnable(boolean autoEnabled, int strikes) {
        return autoEnabled && strikes < MAX_AUTO_STRIKES;
    }

    static boolean isSystemUiPidStable(String pidFirst, String pidSecond) {
        String a = normalizePidOutput(pidFirst);
        String b = normalizePidOutput(pidSecond);
        return !a.isEmpty() && a.equals(b);
    }

    private static String normalizePidOutput(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return "";
        String[] tokens = trimmed.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            for (int i = 0; i < token.length(); i++) {
                if (!Character.isDigit(token.charAt(i))) return "";
            }
            if (sb.length() > 0) sb.append(' ');
            sb.append(token);
        }
        return sb.toString();
    }

    static void resetAutoEnableHealth(SharedPreferences prefs) {
        if (prefs == null) return;
        prefs.edit()
                .putInt(SystemUiBarsConfig.AUTO_STRIKES, 0)
                .remove(SystemUiBarsConfig.AUTO_DISABLED_REASON)
                .apply();
    }

    // Both callbacks run on the main thread. sys.boot_completed is set before Android delivers
    // the ordered broadcast, so it cannot tell us when SystemUI has finished its receivers.
    static final class StartupGate {
        enum Action { NONE, SYNC_POLICY, WAIT_FOR_BOOT, ENABLE }

        private boolean homeStarted;
        private boolean bootReceived;
        private boolean waiting;

        Action onHomeStarted(boolean autoEnable, boolean receivedThisBoot) {
            if (homeStarted) return Action.NONE;
            homeStarted = true;
            if (!autoEnable) return Action.SYNC_POLICY;
            if (bootReceived || receivedThisBoot) return Action.ENABLE;
            waiting = true;
            return Action.WAIT_FOR_BOOT;
        }

        boolean onBootCompleted() {
            bootReceived = true;
            if (!waiting) return false;
            waiting = false;
            return true;
        }
    }

    void onBootCompleted() {
        if (startup.onBootCompleted()) scheduleAutoEnable();
    }

    void maybeAutoEnableOnStartup() {
        SharedPreferences prefs = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        boolean autoEnable = prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false);
        StartupGate.Action action = startup.onHomeStarted(autoEnable,
                autoEnable && BarsBootReceiver.receivedThisBoot(appContext));
        if (action == StartupGate.Action.NONE) return;
        if (action == StartupGate.Action.SYNC_POLICY) {
            // Pinned bars start with SystemUI independently of the launcher auto-enable switch.
            if (snapshot.pinned || fixedBottomDp(appContext) > 0) {
                worker.execute(() -> {
                    if (!snapshot.pinned && fixedBottomDp(appContext) == 0) return;
                    try {
                        syncNavigationPolicy(connect(false), true);
                    } catch (IOException error) {
                        Log.w(TAG, "Navigation policy check unavailable", error);
                    }
                });
            }
            return;
        }
        int strikes = prefs.getInt(SystemUiBarsConfig.AUTO_STRIKES, 0);
        if (!shouldAutoEnable(true, strikes)) {
            tripAutoEnableBreaker(prefs, "2 неудачные попытки подряд");
            return;
        }
        if (action == StartupGate.Action.ENABLE) {
            scheduleAutoEnable();
        } else {
            LauncherTrace.event("bars waiting for BOOT_COMPLETED");
        }
    }

    private void scheduleAutoEnable() {
        // Do not hold the ordered broadcast while connecting, mounting or checking SystemUI.
        LauncherTrace.event("bars auto-enable scheduled after BOOT_COMPLETED");
        worker.execute(this::runAutoEnableAttempt);
    }

    @SuppressLint("ApplySharedPref")
    private void runAutoEnableAttempt() {
        SharedPreferences prefs = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)) return;
        int strikes = prefs.getInt(SystemUiBarsConfig.AUTO_STRIKES, 0);
        if (!shouldAutoEnable(true, strikes)) {
            tripAutoEnableBreaker(prefs, "2 неудачные попытки подряд");
            return;
        }
        if (busy) return;
        busy = true;
        try {
            // Wait briefly and retry once if adbd/telnetd is still coming up right after boot.
            ShellTarget target = null;
            IOException lastConnectErr = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    target = connect(false);
                    break;
                } catch (IOException err) {
                    lastConnectErr = err;
                    if (attempt == 0) sleepQuietly(AUTO_START_ADB_RETRY_DELAY_MS);
                }
            }
            if (target == null) {
                int nextStrikes = strikes + 1;
                prefs.edit().putInt(SystemUiBarsConfig.AUTO_STRIKES, nextStrikes).commit();
                String reason = shortError(lastConnectErr);
                Log.w(TAG, "Auto-enable shell unavailable (strike " + nextStrikes + "/" + MAX_AUTO_STRIKES + "): " + reason);
                if (nextStrikes >= MAX_AUTO_STRIKES) {
                    tripAutoEnableBreaker(prefs, "ADB / Telnet недоступен (" + MAX_AUTO_STRIKES + " попытки)");
                }
                publish(State.ERROR, reason);
                return;
            }

            // Already active (mounted or pinned): stay healthy.
            String targetApk = resolveTargetApkPath();
            String statusOut = exec(target, ANDROID_PATH_PREFIX + "; " + buildStatusCommand(targetApk), 3_000);
            boolean mounted = isMountedFromProcMounts(statusOut, targetApk);
            boolean pinned = isPinnedFromStatus(statusOut);
            if (mounted || pinned) {
                syncNavigationPolicy(target, true);
                prefs.edit()
                        .putInt(SystemUiBarsConfig.AUTO_STRIKES, 0)
                        .remove(SystemUiBarsConfig.AUTO_DISABLED_REASON)
                        .commit();
                publish(State.ON, pinned ? "Активны (прибиты)" : "Активны", pinned);
                return;
            }

            // Persist strike synchronously BEFORE touching mount --bind so even a hard reboot counts.
            int nextStrikes = strikes + 1;
            prefs.edit().putInt(SystemUiBarsConfig.AUTO_STRIKES, nextStrikes).commit();

            publish(State.BUSY, "Автозапуск баров…");
            ShellTarget rootTarget = connect(true);
            LauncherTrace.event("bars auto-enable applying mount");
            enableOn(rootTarget);

            if (systemUiStarted(rootTarget)) {
                prefs.edit()
                        .putInt(SystemUiBarsConfig.AUTO_STRIKES, 0)
                        .remove(SystemUiBarsConfig.AUTO_DISABLED_REASON)
                        .commit();
            } else {
                boolean tripBreaker = nextStrikes >= MAX_AUTO_STRIKES;
                rollbackUnstableBars(rootTarget,
                        tripBreaker ? prefs : null,
                        "SystemUI не запустился стабильно (" + MAX_AUTO_STRIKES + " попытки)");
            }
        } catch (IOException error) {
            Log.w(TAG, "Auto-enable failed", error);
            int currentStrikes = prefs.getInt(SystemUiBarsConfig.AUTO_STRIKES, strikes + 1);
            if (currentStrikes >= MAX_AUTO_STRIKES
                    && prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)) {
                tripAutoEnableBreaker(prefs, shortError(error));
            }
            publish(State.ERROR, shortError(error));
        } finally {
            busy = false;
        }
    }

    void refreshAfterUpdate(Runnable finished) {
        worker.execute(() -> {
            try {
                ShellTarget target = connect(false);
                String targetApk = resolveTargetApkPath();
                String statusOut = exec(target,
                        ANDROID_PATH_PREFIX + "; (cat /proc/1/mountinfo 2>/dev/null || cat /proc/self/mountinfo 2>/dev/null); "
                                + buildPinnedCheckSnippet(targetApk),
                        3_000);
                boolean pinned = isPinnedFromStatus(statusOut);
                boolean mounted = hasAtlasBars(statusOut, targetApk);
                if ((!pinned && !mounted) || busy) return;
                busy = true;
                try {
                    publish(State.BUSY, pinned ? "Обновление прибитых баров…" : "Обновление баров…");
                    ShellTarget rootTarget = connect(true);
                    if (pinned) {
                        pinOn(rootTarget);
                        if (!systemUiStarted(rootTarget)) {
                            rollbackUnstablePinnedBars(rootTarget);
                        } else {
                            publish(State.ON, "Активны (прибиты)", true);
                        }
                    } else {
                        enableOn(rootTarget);
                        if (!systemUiStarted(rootTarget)) rollbackUnstableBars(rootTarget, null, null);
                    }
                } finally {
                    busy = false;
                }
            } catch (IOException error) {
                Log.w(TAG, "Bars update failed", error);
                publish(State.ERROR, shortError(error));
            } finally {
                finished.run();
            }
        });
    }

    static boolean hasAtlasBars(String mountInfo) {
        return hasAtlasBars(mountInfo, TARGET_APK_PATH);
    }

    static boolean hasAtlasBars(String mountInfo, String targetApkPath) {
        if (mountInfo == null || targetApkPath == null || targetApkPath.isEmpty()) return false;
        // mountinfo fields 4 and 5 are the filesystem root and the mount point.
        for (String line : mountInfo.split("\n")) {
            String[] fields = line.split(" ", 6);
            if (fields.length == 6 && targetApkPath.equals(fields[4])
                    && fields[3].startsWith("/local/tmp/atlas_") && fields[3].endsWith(".apk")) {
                return true;
            }
        }
        return false;
    }

    private boolean systemUiStarted(ShellTarget target) {
        sleepQuietly(HEALTH_CHECK_FIRST_WAIT_MS);
        String first = readSystemUiPid(target);
        sleepQuietly(HEALTH_CHECK_STABILITY_WAIT_MS);
        String second = readSystemUiPid(target);
        Log.i(TAG, "SystemUI health check: " + first.trim() + " -> " + second.trim());
        return isSystemUiPidStable(first, second);
    }

    private void rollbackUnstableBars(ShellTarget target, SharedPreferences tripPrefs, String tripReason)
            throws IOException {
        Log.e(TAG, "SystemUI unstable, restoring stock bars");
        try {
            if (target.transport == Transport.TELNET) {
                ensureTelnetRootSession(telnet, target.host, target.port, target.rootMethod);
            }
            boolean restartConfirmed = unmountPlugin(target, true);
            if (fixedBottomDp(appContext) == 0) syncNavigationPolicy(target, false);
            boolean autoEnableDisabled = tripPrefs != null;
            if (autoEnableDisabled) {
                disableAutoEnable(tripPrefs, tripReason);
            }
            publish(State.OFF, "Штатные");
            showToast(formatRollbackToast(restartConfirmed, autoEnableDisabled));
        } catch (IOException error) {
            String message = "Откат баров не подтверждён: " + shortError(error);
            if (tripPrefs != null) {
                disableAutoEnable(tripPrefs, message);
                showToast(message + ". Автозапуск отключён");
            } else {
                showToast(message);
            }
            throw new IOException(message, error);
        }
    }

    static String formatRollbackToast(boolean restartConfirmed, boolean autoEnableDisabled) {
        String base = restartConfirmed
                ? "Сбой запуска баров Atlas — выполнен откат на штатные"
                : "Сбой запуска баров Atlas — подмена снята, перезапуск SystemUI не подтверждён";
        return autoEnableDisabled ? base + ". Автозапуск отключён" : base;
    }

    private String readSystemUiPid(ShellTarget target) {
        try {
            String command = systemUiPidCommand(systemUiUid());
            try {
                return execRootScript(target, command, 3_000);
            } catch (IOException error) {
                // Only repeat the read. A lost reply to a mount or restart is ambiguous.
                if (target.transport != Transport.TELNET || telnet.hasSession()) throw error;
                reconnectTelnetRoot(telnet, target.host, target.port, target.rootMethod);
                return execRootScript(target, command, 3_000);
            }
        } catch (IOException error) {
            Log.w(TAG, "Cannot check SystemUI PID", error);
            return "";
        }
    }

    static void ensureTelnetRootSession(LocalTelnet telnet, String host, int port, RootMethod method)
            throws IOException {
        telnet.closeIfStale();
        if (!telnet.hasSession()) {
            reconnectTelnetRoot(telnet, host, port, method);
        }
    }

    static void reconnectTelnetRoot(LocalTelnet telnet, String host, int port, RootMethod method) throws IOException {
        telnet.connect(host, port, true);
        LocalTelnet.Result probe = telnet.execRaw(probeCommand(method), 3_000);
        if (probe.exitCode != 0 || !LocalAdbClient.isRootIdOutput(probe.output)) {
            telnet.close();
            throw new IOException("Telnet работает без root-прав");
        }
    }

    @SuppressLint("ApplySharedPref")
    private static void disableAutoEnable(SharedPreferences prefs, String reason) {
        prefs.edit()
                .putBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)
                .putString(SystemUiBarsConfig.AUTO_DISABLED_REASON, reason)
                .commit();
    }

    private void tripAutoEnableBreaker(SharedPreferences prefs, String reason) {
        disableAutoEnable(prefs, reason);
        showToast("Автозапуск баров отключён (" + reason + ")");
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Toggles custom SystemUI bars ON or OFF on a background thread and reports result via Toast and widget state. */
    void toggle(Activity activity) {
        toggle(activity, ToggleAction.TOGGLE);
    }

    private enum ToggleAction { TOGGLE, KEEP_INSET, RESTORE_INSETS }

    private void showDisableDialog(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed() || !activity.hasWindowFocus()) return;
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Отключить бары Atlas?")
                .setMessage("Если оставить фиксацию, внизу может остаться пустое место. Автозапуск не изменится."
                        + "\n\nСнятие фиксации вернёт оба штатных отступа OneOS, отключит автозапуск баров "
                        + "и перезапустит Android на 15–20 секунд. Делайте это на стоянке.")
                .setNeutralButton("Только отключить бары", (d, which) -> toggle(activity, ToggleAction.KEEP_INSET))
                .setPositiveButton("Отключить и снять фиксацию", (d, which) -> toggle(activity, ToggleAction.RESTORE_INSETS))
                .setNegativeButton("Отмена", null)
                .show();
        int screen = activity.getResources().getDisplayMetrics().widthPixels;
        dialog.getWindow().setLayout(Math.min(screen - Ui.dp(activity, 48), Ui.dp(activity, 720)),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void toggle(Activity activity, ToggleAction action) {
        if (busy) return;
        busy = true;
        publish(State.BUSY, "Переключение…");
        worker.execute(() -> {
            try {
                ShellTarget target = connect(true);
                String targetApk = resolveTargetApkPath();
                String statusOut = exec(target, ANDROID_PATH_PREFIX + "; " + buildStatusCommand(targetApk), 3_000);
                boolean currentlyMounted = isMountedFromProcMounts(statusOut, targetApk);
                boolean currentlyPinned = isPinnedFromStatus(statusOut);
                boolean currentlyActive = currentlyMounted || currentlyPinned;
                if (currentlyActive && action == ToggleAction.TOGGLE && fixedBottomDp(appContext) > 0) {
                    publish(State.ON, currentlyPinned ? "Активны (прибиты)" : "Активны", currentlyPinned);
                    main.post(() -> showDisableDialog(activity));
                } else if (currentlyActive) {
                    disableOn(target, currentlyPinned, action == ToggleAction.RESTORE_INSETS);
                } else if (action != ToggleAction.TOGGLE) {
                    // Another operation may have removed the mount/pin while the dialog was open.
                    publish(State.OFF, "Штатные", false);
                } else {
                    enableOn(target);
                    resetAutoEnableHealth(appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE));
                }
            } catch (IOException error) {
                Log.w(TAG, "Toggle failed", error);
                String reason = shortError(error);
                publish(State.ERROR, reason);
                showToast("Ошибка баров: " + reason);
            } finally {
                busy = false;
            }
        });
    }

    /**
     * Experimental boot-time persistence: compiles the bundled plugin APK on-device with
     * {@code dex2oat64}, patches the generated {@code .vdex}/{@code .odex} CRC32 checksums to match
     * the untouched stock OEM APK, installs them into RW {@code /data/dalvik-cache/arm64/}, and
     * verifies {@code com.android.systemui} stability with automatic rollback on failure.
     */
    @SuppressLint("ApplySharedPref")
    void pinBars(Runnable onCompleteUi, Runnable onErrorUi) {
        if (busy) return;
        busy = true;
        Snapshot previous = snapshot;
        publish(State.BUSY, "Прибитие баров…");
        worker.execute(() -> {
            try {
                ShellTarget target = connect(true);
                pinOn(target);
                if (systemUiStarted(target)) {
                    SharedPreferences prefs = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
                    prefs.edit()
                            .putBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)
                            .putInt(SystemUiBarsConfig.AUTO_STRIKES, 0)
                            .remove(SystemUiBarsConfig.AUTO_DISABLED_REASON)
                            .commit();
                    publish(State.ON, "Активны (прибиты)", true);
                    showToast("Бары прибиты со старта (dalvik-cache)");
                    if (onCompleteUi != null) main.post(onCompleteUi);
                } else {
                    rollbackUnstablePinnedBars(target);
                    if (onErrorUi != null) main.post(onErrorUi);
                }
            } catch (IOException error) {
                Log.w(TAG, "Pin bars failed", error);
                String reason = shortError(error);
                publish(previous.state == State.BUSY ? State.ERROR : previous.state,
                        previous.state == State.BUSY ? reason : previous.message,
                        previous.pinned);
                showToast("Ошибка прибития баров: " + reason);
                if (onErrorUi != null) main.post(onErrorUi);
            } finally {
                busy = false;
            }
        });
    }

    private void pinOn(ShellTarget target) throws IOException {
        requireActiveStockPlugin();
        String targetApk = resolveTargetApkPath();
        // Ensure we read the real stock APK on /system, not a previously bind-mounted Atlas APK.
        unmountPlugin(target, false);

        int[] stockCrcs = DalvikCachePluginPatcher.readDexCrcs(new File(targetApk));
        File extractedPlugin = extractPluginApk();
        File stagedApk = new File(appContext.getNoBackupFilesDir(), DalvikCachePluginPatcher.STAGED_DEX2OAT_APK_NAME);
        File rawOdex = new File(appContext.getNoBackupFilesDir(), DALVIK_RAW_ODEX_NAME);
        File rawVdex = new File(appContext.getNoBackupFilesDir(), DALVIK_RAW_VDEX_NAME);
        File patchedOdexFile = null;
        File patchedVdexFile = null;
        try {
            int[] stagedCrcs = DalvikCachePluginPatcher.buildStagedMultiDexApk(
                    extractedPlugin, stockCrcs.length, stagedApk);
            String dex2oatScript = buildDex2OatScript(
                    stagedApk.getAbsolutePath(),
                    targetApk,
                    rawOdex.getAbsolutePath(),
                    rawVdex.getAbsolutePath(),
                    System.getenv("BOOTCLASSPATH"),
                    android.os.Process.myUid());
            String dex2oatOut = execRootScript(target, dex2oatScript, 30_000);
            Log.i(TAG, "dex2oat output: " + dex2oatOut.trim());
            if (!dex2oatOut.contains(MARKER_DEX2OAT_OK)) {
                throw new IOException("dex2oat не завершился: " + firstLine(dex2oatOut));
            }

            byte[] rawVdexBytes = readFileBytes(rawVdex);
            byte[] rawOdexBytes = readFileBytes(rawOdex);
            byte[] patchedVdex = DalvikCachePluginPatcher.patchVdex(rawVdexBytes, stagedCrcs, stockCrcs);
            byte[] patchedOdex = DalvikCachePluginPatcher.patchOdex(rawOdexBytes, stagedCrcs, stockCrcs);

            patchedOdexFile = writeStagedFile(DALVIK_PATCHED_ODEX_NAME, patchedOdex);
            patchedVdexFile = writeStagedFile(DALVIK_PATCHED_VDEX_NAME, patchedVdex);

            String installScript = buildInstallDalvikCacheScript(
                    patchedOdexFile.getAbsolutePath(),
                    patchedVdexFile.getAbsolutePath(),
                    targetApk,
                    systemUiUid());
            String installOut = execRootScript(target, installScript, 10_000);
            Log.i(TAG, "Install dalvik-cache output: " + installOut.trim());
            if (!installOut.contains(MARKER_PIN_OK)) {
                throw new IOException("Не удалось записать dalvik-cache: " + firstLine(installOut));
            }
            syncNavigationPolicy(target, true);
            publish(State.BUSY, "Проверка SystemUI…");
        } finally {
            deleteQuietly(stagedApk);
            deleteQuietly(rawOdex);
            deleteQuietly(rawVdex);
            deleteQuietly(patchedOdexFile);
            deleteQuietly(patchedVdexFile);
        }
    }

    private boolean unpinCache(ShellTarget target, boolean restartSystemUi) throws IOException {
        String targetApk = resolveTargetApkPath();
        String script = buildUnpinScript(targetApk, restartSystemUi, systemUiUid());
        String output = execRootScript(target, script, 10_000);
        Log.i(TAG, "Unpin output: " + output.trim());
        if (!output.contains(MARKER_UNPIN_OK)) {
            throw new IOException("Не удалось очистить dalvik-cache: " + firstLine(output));
        }
        return !restartSystemUi || !output.contains(MARKER_RESTART_UNCONFIRMED);
    }

    private void rollbackUnstablePinnedBars(ShellTarget target) throws IOException {
        Log.e(TAG, "SystemUI unstable after dalvik-cache pin, restoring stock bars");
        try {
            if (target.transport == Transport.TELNET) {
                ensureTelnetRootSession(telnet, target.host, target.port, target.rootMethod);
            }
            boolean restartConfirmed = unpinCache(target, true);
            if (fixedBottomDp(appContext) == 0) syncNavigationPolicy(target, false);
            publish(State.OFF, "Штатные", false);
            showToast(restartConfirmed
                    ? "Сбой запуска прибитых баров — выполнен откат на штатные"
                    : "Сбой запуска прибитых баров — кэш очищен, перезапуск SystemUI не подтверждён");
        } catch (IOException error) {
            String message = "Откат прибитых баров не подтверждён: " + shortError(error);
            showToast(message);
            throw new IOException(message, error);
        }
    }

    static String withoutForcedNavigation(String policy) {
        java.util.ArrayList<String> rules = new java.util.ArrayList<>();
        for (String rule : policy.split(":", -1)) {
            String trimmed = rule.trim();
            if ("immersive.navigation=*".equals(trimmed) || "immersive.full=*".equals(trimmed)) continue;
            rules.add(rule);
        }
        return String.join(":", rules);
    }

    // Only undo our own change. A different policy belongs to the user or another app.
    @SuppressLint("ApplySharedPref")
    private void syncNavigationPolicy(ShellTarget target, boolean active) {
        SharedPreferences prefs = appContext.getSharedPreferences("bars_idmap", Context.MODE_PRIVATE);
        String saved = prefs.getString("original_policy", null);
        if (!active && saved == null) return;
        try {
            String current = android.provider.Settings.Global.getString(appContext.getContentResolver(), "policy_control");
            if (current == null) current = "";
            if (saved != null && !current.equals(withoutForcedNavigation(saved))) {
                prefs.edit().remove("original_policy").apply();
                saved = null;
            }
            String desired = active ? withoutForcedNavigation(current) : saved;
            if (desired == null || desired.equals(current)) return;
            if (active && !prefs.edit().putString("original_policy", current).commit()) {
                throw new IOException("Не удалось сохранить policy_control");
            }
            String change = desired.isEmpty() ? "settings delete global policy_control"
                    : "settings put global policy_control " + shellQuote(desired);
            String expected = desired.isEmpty() ? "null" : desired;
            String result = exec(target, ANDROID_PATH_PREFIX
                    + "; if [ \"$(settings get global policy_control)\" = "
                    + shellQuote(current.isEmpty() ? "null" : current) + " ]; then "
                    + change + "; [ \"$(settings get global policy_control)\" = "
                    + shellQuote(expected) + " ] && echo ATLAS_POLICY_OK; fi", 5_000);
            if (!result.contains("ATLAS_POLICY_OK")) throw new IOException("policy_control не подтверждён");
            if (!active) prefs.edit().remove("original_policy").commit();
        } catch (IOException | SecurityException error) {
            Log.w(TAG, "Navigation policy update failed", error);
            showToast("Не удалось изменить системное скрытие навигации");
        }
    }

    private void enableOn(ShellTarget target) throws IOException {
        requireActiveStockPlugin();
        File extracted = extractPluginApk();
        String targetApk = resolveTargetApkPath();
        String script = buildEnableScript(extracted.getAbsolutePath(), targetApk, oatDirForApk(targetApk), systemUiUid());
        String output = execRootScript(target, script, 10_000);
        LauncherTrace.event("bars mount confirmed=" + output.contains(MARKER_MOUNT_OK));
        Log.i(TAG, "Enable output: " + output.trim());
        if (!output.contains(MARKER_MOUNT_OK)) {
            throw new IOException("mount --bind не подтверждён: " + firstLine(output));
        }
        syncNavigationPolicy(target, true);
        publish(State.ON, "Активны");
        showToast("Бары Atlas включены, SystemUI перезапускается");
    }

    private boolean unmountPlugin(ShellTarget target, boolean restartSystemUi) throws IOException {
        String targetApk = resolveTargetApkPath();
        String script = buildDisableScript(targetApk, oatDirForApk(targetApk), restartSystemUi, systemUiUid());
        String output = execRootScript(target, script, 10_000);
        Log.i(TAG, "Disable output: " + output.trim());
        if (!output.contains(MARKER_UMOUNT_OK)) {
            throw new IOException("Не удалось размонтировать плагин: " + firstLine(output));
        }
        return !restartSystemUi || !output.contains(MARKER_RESTART_UNCONFIRMED);
    }

    static IOException runEmergencyRestart(LocalTelnet telnet, Transport transport, String host, int port,
                                           RootMethod rootMethod, RawExec restartAction, IOException primaryError) {
        try {
            if (transport == Transport.TELNET) {
                ensureTelnetRootSession(telnet, host, port, rootMethod);
            }
            restartAction.exec("restart");
            return null;
        } catch (IOException restartError) {
            primaryError.addSuppressed(restartError);
            return restartError;
        }
    }

    private void disableOn(ShellTarget target, boolean currentlyPinned, boolean restoreInsets) throws IOException {
        if (currentlyPinned) {
            unpinCache(target, false);
        }
        boolean restartConfirmed = unmountPlugin(target, !restoreInsets);
        if (!restoreInsets && fixedBottomDp(appContext) == 0) syncNavigationPolicy(target, false);
        if (restoreInsets) {
            try {
                restoreBarInsets(target);
                syncNavigationPolicy(target, false);
                if (!appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean(SystemUiBarsConfig.AUTO_ENABLE, false).commit()) {
                    throw new IOException("Не удалось отключить автозапуск баров");
                }
            } catch (IOException error) {
                // The plugin is already unmounted/unpinned. Load stock SystemUI even if restoration failed.
                publish(State.OFF, "Штатные", false);
                IOException restartError = runEmergencyRestart(telnet, target.transport, target.host, target.port,
                        target.rootMethod,
                        unused -> execRootScript(target, buildRestartSystemUiSnippet(systemUiUid()), 3_000),
                        error);
                if (restartError != null) {
                    Log.w(TAG, "Emergency SystemUI restart failed after restoreBarInsets error", restartError);
                }
                throw error;
            }
            showToast("Бары отключены, отступы восстановлены. Перезапуск Android…");
            if (!restartZygote(target)) {
                showToast("Бары отключены, отступы восстановлены, перезапуск Android не подтверждён");
            }
        } else {
            showToast(restartConfirmed
                    ? "Штатные бары OneOS восстановлены, SystemUI перезапускается"
                    : "Подмена снята, перезапуск SystemUI не подтверждён");
        }
        publish(State.OFF, "Штатные", false);
    }

    /** Returns the current system {@code navigation_bar_height} in physical pixels (0 when stock on OneOS). */
    @SuppressLint({"DiscouragedApi", "InternalInsetResource"})
    static int getSystemNavBarHeightPx(Context context) {
        try {
            Resources sys = context.getApplicationContext().getResources();
            int id = sys.getIdentifier("navigation_bar_height", "dimen", "android");
            return id > 0 ? sys.getDimensionPixelSize(id) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // A device's system override must not travel with a launcher settings backup.
    static int fixedBottomDp(Context context) {
        int height = context.getSharedPreferences("bars_idmap", Context.MODE_PRIVATE).getInt("bottom_dp", 0);
        float density = context.getApplicationContext().getResources().getDisplayMetrics().density;
        return height > 0 && Math.round(height * density) == getSystemNavBarHeightPx(context) ? height : 0;
    }

    /** Returns the current system {@code status_bar_height} in physical pixels (96 when stock on OneOS). */
    @SuppressLint({"DiscouragedApi", "InternalInsetResource"})
    static int getSystemStatusBarHeightPx(Context context) {
        try {
            Resources sys = context.getApplicationContext().getResources();
            int id = sys.getIdentifier("status_bar_height", "dimen", "android");
            return id > 0 ? sys.getDimensionPixelSize(id) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private byte[] readIdmap(ShellTarget target) throws IOException {
        String b64Output = execRootScript(target, buildReadIdmapBase64Script(), 8_000);
        if (b64Output.contains(MARKER_IDMAP_MISSING)) {
            throw new IOException("Файл @idmap не найден в /data/resource-cache/");
        }
        String cleaned = b64Output.replaceAll("\\s+", "");
        if (cleaned.isEmpty()) {
            throw new IOException("Не удалось прочитать @idmap");
        }
        try {
            return Base64.decode(cleaned, Base64.DEFAULT);
        } catch (IllegalArgumentException badBase64) {
            throw new IOException("Некорректные данные @idmap: " + firstLine(b64Output), badBase64);
        }
    }

    @SuppressLint({"DiscouragedApi", "InternalInsetResource"})
    private int externalInset(ShellTarget target) throws IOException {
        int id = Resources.getSystem().getIdentifier("navigation_bar_height", "dimen", "android");
        int dp = IdmapNavInsetPatcher.readNavBarHeightDp(readIdmap(target), id);
        float density = appContext.getResources().getDisplayMetrics().density;
        if (dp <= 0 || Math.round(dp * density) != getSystemNavBarHeightPx(appContext)) {
            throw new IOException("В idmap нет совпадающего нижнего отступа. Ничего не изменено.");
        }
        return dp;
    }

    void configureTraceTags() {
        boolean enabled = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE)
                .getBoolean(LauncherTrace.LOG, false);
        SharedPreferences saved = appContext.getSharedPreferences("boot_trace_levels", Context.MODE_PRIVATE);
        worker.execute(() -> {
            if (!enabled && saved.getAll().isEmpty()) return;
            try {
                ShellTarget target = connect(false);
                boolean complete = true;
                for (String tag : new String[]{"LifeControlService", "BroadcastQueue", "CAR.POWER"}) {
                    String key = "persist.log.tag." + tag;
                    if (!enabled && !saved.contains(key)) continue;
                    String response = exec(target, ANDROID_PATH_PREFIX + "; echo LEVEL=$(getprop " + key + ")", 3000);
                    java.util.regex.Matcher match = java.util.regex.Pattern.compile("(?m)^LEVEL=([a-zA-Z]*)\\r?$")
                            .matcher(response);
                    if (!match.find()) {
                        complete = false;
                        continue;
                    }
                    String current = match.group(1);
                    if (enabled && !saved.contains(key)) {
                        if (current.matches("(?i)V|VERBOSE|D|DEBUG|I|INFO")) continue;
                        if (!saved.edit().putString(key, current).commit()) throw new IOException("Не сохранён уровень " + tag);
                    }
                    String desired = enabled ? "I" : saved.getString(key, "");
                    if (!enabled && !current.equals("I")) {
                        saved.edit().remove(key).apply();
                        continue;
                    }
                    if (!current.equals(desired)) {
                        String value = shellQuote(desired);
                        String output = exec(target, ANDROID_PATH_PREFIX + "; setprop " + key + " " + value
                                + " && [ \"$(getprop " + key + ")\" = " + value + " ] && echo LEVEL_OK", 3000);
                        if (!output.contains("LEVEL_OK")) {
                            complete = false;
                            LauncherTrace.event("Cannot set " + key);
                            continue;
                        }
                    }
                    if (!enabled) saved.edit().remove(key).apply();
                }
                if (!complete) showToast(enabled ? "Часть системных тегов недоступна, AtlasBoot включён"
                        : "Не все уровни журнала восстановлены. Проверьте подключение и перезапустите Atlas");
            } catch (IOException e) {
                showToast((enabled ? "Только AtlasBoot. " : "Не удалось восстановить уровни журнала. ") + shortError(e));
            }
        });
    }

    void saveLauncherTrace() {
        worker.execute(() -> {
            String name = "AtlasBoot-" + System.currentTimeMillis() + ".txt";
            try {
                ShellTarget target = connect(false);
                BootDiagnostics.snapshot(appContext, "export");
                String result = exec(target, ANDROID_PATH_PREFIX + "; " + BootDiagnostics.exportCommand(name), 30_000);
                showToast(result.contains("TRACE_SAVED") ? "Сохранено в Download/" + name
                        : "Не удалось сохранить полный лог запуска");
            } catch (IOException error) {
                showToast(shortError(error));
            }
        });
    }

    void checkExternalInset(java.util.function.IntConsumer onFound) {
        worker.execute(() -> {
            try {
                int dp = externalInset(connect(true));
                main.post(() -> onFound.accept(dp));
            } catch (IOException error) {
                showToast(shortError(error));
            }
        });
    }

    /**
     * Patches the cached product RRO {@code @idmap} on RW {@code /data/resource-cache/} so Android
     * reserves {@code bottomHeightDp} at the bottom (and optionally {@code topHeightDp} at the top),
     * then restarts Android ({@code zygote}). Never touches read-only partitions.
     */
    @SuppressLint({"DiscouragedApi", "InternalInsetResource"})
    void enableBarInsets(int bottomHeightDp, int topHeightDp, Runnable onErrorUi) {
        if (busy) return;
        busy = true;
        int safeBottom = SystemUiBarsConfig.clampBottomHeightDp(bottomHeightDp);
        int safeTop = topHeightDp == 0 ? 0 : SystemUiBarsConfig.clampTopHeightDp(topHeightDp);
        Snapshot previous = snapshot;
        publish(State.BUSY, "Применение отступов…");
        worker.execute(() -> {
            try {
                ShellTarget target = connect(true);
                byte[] original = readIdmap(target);
                Resources sys = Resources.getSystem();
                int navHeightId = sys.getIdentifier("navigation_bar_height", "dimen", "android");
                int navHeightLandId = sys.getIdentifier("navigation_bar_height_landscape", "dimen", "android");
                int statusHeightId = sys.getIdentifier("status_bar_height", "dimen", "android");
                int statusHeightLandId = sys.getIdentifier("status_bar_height_landscape", "dimen", "android");
                int statusHeightPortId = sys.getIdentifier("status_bar_height_portrait", "dimen", "android");
                if (navHeightId == 0) navHeightId = IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_ID;
                if (navHeightLandId == 0) navHeightLandId = IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_LANDSCAPE_ID;
                if (statusHeightId == 0) statusHeightId = IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_ID;
                if (statusHeightLandId == 0) statusHeightLandId = IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_LANDSCAPE_ID;
                if (statusHeightPortId == 0) statusHeightPortId = IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_PORTRAIT_ID;

                boolean navAlreadyPatched = IdmapNavInsetPatcher.readNavBarHeightDp(original, navHeightId) > 0;
                boolean statusAlreadyPatched = IdmapNavInsetPatcher.readNavBarHeightDp(original, statusHeightId) > 0;
                boolean alreadyPatched = navAlreadyPatched || statusAlreadyPatched;

                byte[] patched = IdmapNavInsetPatcher.patchNavBarHeightDp(
                        original, navHeightId, navHeightLandId, safeBottom);
                if (safeTop > 0 && (safeTop != SystemUiBarsConfig.DEFAULT_TOP_HEIGHT_DP || statusAlreadyPatched)) {
                    patched = IdmapNavInsetPatcher.patchDimensDp(
                            patched,
                            new int[]{statusHeightId, statusHeightLandId, statusHeightPortId},
                            safeTop);
                }

                File staged = writeStagedFile(IDMAP_STAGED_NAME, patched);
                String installOutput = execRootScript(target,
                        buildInstallIdmapScript(staged.getAbsolutePath(), !alreadyPatched), 10_000);
                Log.i(TAG, "Enable bar insets output: " + installOutput.trim());
                if (!installOutput.contains(MARKER_IDMAP_OK)) {
                    throw new IOException("Не удалось записать @idmap: " + firstLine(installOutput));
                }
                // Persist before restarting zygote, which also kills this process.
                if (!appContext.getSharedPreferences("bars_idmap", Context.MODE_PRIVATE).edit()
                        .putInt("bottom_dp", safeBottom).commit()) {
                    throw new IOException("Отступ записан, но режим не сохранён. Повторите применение.");
                }
                syncNavigationPolicy(target, true);
                String label = safeTop > 0
                        ? "Системные отступы (верх " + safeTop + " px, низ " + safeBottom + " px) записаны, перезапуск Android…"
                        : "Системный отступ " + safeBottom + " px записан, перезапуск Android…";
                showToast(label);
                if (!restartZygote(target)) {
                    publish(previous.state == State.BUSY ? State.UNKNOWN : previous.state,
                            previous.state == State.BUSY ? "Перезапуск не подтверждён" : previous.message);
                    showToast(safeTop > 0
                            ? "Отступы записаны, перезапуск Android не подтверждён"
                            : "Отступ записан, перезапуск Android не подтверждён");
                }
            } catch (IOException error) {
                Log.w(TAG, "Enable bar insets failed", error);
                String reason = shortError(error);
                publish(previous.state == State.BUSY ? State.ERROR : previous.state,
                        previous.state == State.BUSY ? reason : previous.message);
                showToast("Ошибка отступа: " + reason);
                if (onErrorUi != null) main.post(onErrorUi);
            } finally {
                busy = false;
            }
        });
    }

    /**
     * Restores the original product RRO {@code @idmap} from backup (or removes the cached file so
     * {@code idmap2d} regenerates it from read-only {@code /system/product/overlay/}) and restarts Android.
     */
    void disableNavBarInset(int checkedDp, Runnable onErrorUi) {
        if (busy) return;
        busy = true;
        Snapshot previous = snapshot;
        publish(State.BUSY, "Откат отступа…");
        worker.execute(() -> {
            try {
                ShellTarget target = connect(true);
                if (checkedDp > 0 && externalInset(target) != checkedDp) {
                    throw new IOException("Отступ изменился. Повторите проверку.");
                }
                String apk = resolveTargetApkPath();
                String status = exec(target, ANDROID_PATH_PREFIX + "; " + buildStatusCommand(apk), 3_000);
                restoreBarInsets(target);
                if (!isMountedFromProcMounts(status, apk) && !isPinnedFromStatus(status)) {
                    syncNavigationPolicy(target, false);
                }
                showToast("Системный отступ убран, перезапуск Android…");
                if (!restartZygote(target)) {
                    publish(previous.state == State.BUSY ? State.UNKNOWN : previous.state,
                            previous.state == State.BUSY ? "Перезапуск не подтверждён" : previous.message);
                    showToast("Отступы восстановлены, перезапуск Android не подтверждён");
                }
            } catch (IOException error) {
                Log.w(TAG, "Disable nav inset failed", error);
                String reason = shortError(error);
                publish(previous.state == State.BUSY ? State.ERROR : previous.state,
                        previous.state == State.BUSY ? reason : previous.message);
                showToast("Ошибка отката отступа: " + reason);
                if (onErrorUi != null) main.post(onErrorUi);
            } finally {
                busy = false;
            }
        });
    }

    private void restoreBarInsets(ShellTarget target) throws IOException {
        String output = execRootScript(target, buildRestoreIdmapScript(), 10_000);
        Log.i(TAG, "Disable nav inset output: " + output.trim());
        if (!output.contains(MARKER_IDMAP_RESTORED)) {
            throw new IOException("Не удалось восстановить @idmap: " + firstLine(output));
        }
        if (!appContext.getSharedPreferences("bars_idmap", Context.MODE_PRIVATE).edit()
                .remove("bottom_dp").commit()) {
            throw new IOException("Отступ восстановлен, но режим не сброшен. Повторите отмену.");
        }
    }

    static boolean executeZygoteRestart(RawExec command) throws IOException {
        try {
            command.exec("setprop ctl.restart zygote");
            return true;
        } catch (java.net.ConnectException connectError) {
            throw connectError;
        } catch (java.io.EOFException | java.net.SocketException | java.net.SocketTimeoutException unconfirmed) {
            // The shell did not confirm the command; do not retry or treat saved insets as failed.
            return false;
        }
    }

    private boolean restartZygote(ShellTarget target) throws IOException {
        String command = stageRootScriptCommand(target, "setprop ctl.restart zygote");
        try {
            return executeZygoteRestart(unused -> exec(target, command, 3_000));
        } finally {
            adb.close();
            telnet.close();
        }
    }

    private static byte[] readFileBytes(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Не найден файл " + (file == null ? "" : file.getName()));
        }
        try (InputStream in = new java.io.FileInputStream(file);
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream((int) Math.min(file.length(), 4 * 1024 * 1024))) {
            byte[] buf = new byte[16 * 1024];
            int read;
            while ((read = in.read(buf)) >= 0) {
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private File writeStagedFile(String name, byte[] data) throws IOException {
        File outFile = new File(appContext.getNoBackupFilesDir(), name);
        File tmpFile = new File(appContext.getNoBackupFilesDir(), name + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmpFile)) {
            out.write(data);
        }
        if (outFile.exists() && !outFile.delete()) {
            Log.w(TAG, "Could not delete previous staged file: " + name);
        }
        if (!tmpFile.renameTo(outFile)) {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
            throw new IOException("Не удалось подготовить файл " + name);
        }
        return outFile;
    }

    private File extractPluginApk() throws IOException {
        File outFile = new File(appContext.getNoBackupFilesDir(), PLUGIN_ASSET_NAME);
        File tmpFile = new File(appContext.getNoBackupFilesDir(), PLUGIN_ASSET_NAME + ".tmp");
        try (InputStream in = appContext.getAssets().open(PLUGIN_ASSET_NAME);
             FileOutputStream out = new FileOutputStream(tmpFile)) {
            byte[] buf = new byte[16 * 1024];
            int read;
            while ((read = in.read(buf)) >= 0) {
                out.write(buf, 0, read);
            }
        }
        if (outFile.exists() && !outFile.delete()) {
            Log.w(TAG, "Could not delete previous staged asset file");
        }
        if (!tmpFile.renameTo(outFile)) {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
            throw new IOException("Не удалось распаковать APK плагина");
        }
        return outFile;
    }

    private void requireActiveStockPlugin() throws IOException {
        PackageManager pm = appContext.getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(PLUGIN_PACKAGE, 0);
            if (info != null && !info.enabled) {
                throw new IOException("Штатный плагин SystemUI отключён другим приложением");
            }
        } catch (PackageManager.NameNotFoundException notInstalledForUser) {
            try {
                if (pm.getApplicationInfo(PLUGIN_PACKAGE, PackageManager.MATCH_UNINSTALLED_PACKAGES) != null) {
                    throw new IOException("Штатный плагин SystemUI выгружен другим приложением (например, SysDock)");
                }
            } catch (PackageManager.NameNotFoundException ignored) {
                // Non-OneOS device where the package is absent; keep existing path fallback.
            }
        } catch (RuntimeException ignored) {
        }
    }

    static int resolveDesktopBottomInset(int rawBottom, boolean climateHidden, boolean trackAtlasDock,
                                         int atlasDockPx, int previousDockInset, boolean expectingCustomBars,
                                         int widgetBottomMargin) {
        if (climateHidden) return 0;
        if (trackAtlasDock) {
            boolean matchesAtlasDock = atlasDockPx > 0 && rawBottom == atlasDockPx;
            if (rawBottom == 0 && (previousDockInset == atlasDockPx || expectingCustomBars)) {
                return atlasDockPx;
            }
            if (expectingCustomBars || matchesAtlasDock) {
                return rawBottom;
            }
        }
        // External docks (e.g. forwarded insets) overlap the desktop's own bottom margin; keep only the remainder.
        return Math.max(0, rawBottom - Math.max(0, widgetBottomMargin));
    }

    static boolean isMountedLocally(String targetApkPath) {
        return isMountedLocally(new File("/proc/self/mounts"), targetApkPath);
    }

    static boolean isMountedLocally(File mountsFile, String targetApkPath) {
        if (mountsFile == null || targetApkPath == null || targetApkPath.isEmpty()) return false;
        try {
            if (!mountsFile.isFile()) return false;
            return isMountedFromProcMounts(new String(readFileBytes(mountsFile), StandardCharsets.UTF_8), targetApkPath);
        } catch (IOException | SecurityException ignored) {
            return false;
        }
    }

    private String resolveTargetApkPath() {
        try {
            ApplicationInfo info = appContext.getPackageManager().getApplicationInfo(PLUGIN_PACKAGE, 0);
            if (info != null && info.sourceDir != null && info.sourceDir.endsWith(".apk")) {
                return info.sourceDir;
            }
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
        }
        return TARGET_APK_PATH;
    }

    static String oatDirForApk(String targetApkPath) {
        if (targetApkPath == null || targetApkPath.isEmpty()) return TARGET_OAT_DIR;
        int slash = targetApkPath.lastIndexOf('/');
        if (slash <= 0) return TARGET_OAT_DIR;
        return targetApkPath.substring(0, slash) + "/oat";
    }

    private ShellTarget connect(boolean requireRoot) throws IOException {
        SharedPreferences prefs = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        SharedPreferences vhalCache = appContext.getSharedPreferences("vhal_connection", Context.MODE_PRIVATE);
        int mode = VhalConnection.mode(prefs);
        int last = vhalCache.getInt("last_mode", VhalConnection.AUTO);
        int savedPort = vhalCache.getInt("last_telnet", 0);
        String savedHost = vhalCache.getString("last_telnet_host", LocalAdbClient.DEFAULT_HOST);
        IOException rootError = null;
        IOException lastError = null;

        for (int attempt : VhalConnection.order(mode, last)) {
            boolean cachedOnly = attempt == VhalConnection.CACHED_TELNET;
            int candidate = cachedOnly ? VhalConnection.TELNET : attempt;
            if (candidate == VhalConnection.TELNET) {
                adb.close();
                telnet.closeIfStale();
                try {
                    telnet.connect(savedHost, savedPort, cachedOnly);
                } catch (IOException error) {
                    telnet.close();
                    if (cachedOnly) {
                        savedPort = 0;
                    } else {
                        lastError = error;
                    }
                    continue;
                }
                String host = telnet.host();
                int port = telnet.port();
                RootMethod rootMethod = RootMethod.DIRECT;
                if (requireRoot) {
                    try {
                        rootMethod = resolveTelnetRoot(host, port);
                    } catch (IOException error) {
                        telnet.close();
                        if (cachedOnly) savedPort = 0;
                        rootError = error;
                        continue;
                    }
                }
                if (last != candidate || port != savedPort || !host.equals(savedHost)) {
                    vhalCache.edit()
                            .putInt("last_mode", candidate)
                            .putInt("last_telnet", port)
                            .putString("last_telnet_host", host)
                            .apply();
                }
                return new ShellTarget(Transport.TELNET, host, port, rootMethod);
            } else {
                telnet.close();
                String host = LocalAdbClient.DEFAULT_HOST;
                int port = candidate == VhalConnection.PREFACE
                        ? LocalAdbClient.PREFACE_PORT : LocalAdbClient.DEFAULT_PORT;
                if (candidate == VhalConnection.CUSTOM) {
                    host = prefs.getString(TelemetryHub.KEY_ADB_HOST, host);
                    port = prefs.getInt(TelemetryHub.KEY_ADB_PORT, port);
                }
                try {
                    adb.exec(host, port, "true", 2_500);
                } catch (IOException error) {
                    adb.close();
                    lastError = error;
                    continue;
                }
                RootMethod rootMethod = RootMethod.DIRECT;
                if (requireRoot) {
                    try {
                        rootMethod = resolveAdbRoot(host, port);
                    } catch (IOException error) {
                        adb.close();
                        rootError = error;
                        continue;
                    }
                }
                if (candidate != VhalConnection.CUSTOM && last != candidate) {
                    vhalCache.edit().putInt("last_mode", candidate).apply();
                }
                return new ShellTarget(Transport.ADB, host, port, rootMethod);
            }
        }
        if (rootError != null) throw rootError;
        throw lastError != null ? lastError : new IOException("ADB / Telnet недоступен");
    }

    private RootMethod resolveTelnetRoot(String host, int port) throws IOException {
        String id = telnet.exec("id", 3_000);
        if (LocalAdbClient.isRootIdOutput(id)) return RootMethod.DIRECT;
        for (RootMethod method : SU_METHODS) {
            try {
                LocalTelnet.Result probe = telnet.execRaw(probeCommand(method), 3_000);
                if (probe.exitCode == 0 && LocalAdbClient.isRootIdOutput(probe.output)) {
                    return method;
                }
            } catch (IOException ignored) {
                try {
                    telnet.connect(host, port, true);
                } catch (IOException reconnectFailed) {
                    break;
                }
            }
        }
        throw new IOException("Telnet работает без root-прав");
    }

    private RootMethod resolveAdbRoot(String host, int port) throws IOException {
        String id = adb.exec(host, port, "id", 2_500);
        if (LocalAdbClient.isRootIdOutput(id)) return RootMethod.DIRECT;
        try {
            adb.ensureRoot(host, port, 8_000);
            return RootMethod.DIRECT;
        } catch (IOException rootError) {
            RootMethod su = trySuMethods(cmd -> adb.exec(host, port, cmd, 3_000));
            if (su != null) return su;
            throw rootError;
        }
    }

    private static RootMethod trySuMethods(RawExec exec) {
        for (RootMethod method : SU_METHODS) {
            try {
                if (LocalAdbClient.isRootIdOutput(exec.exec(probeCommand(method)))) {
                    return method;
                }
            } catch (IOException ignored) {
                // Missing or failing su variant; try the next one.
            }
        }
        return null;
    }

    private static String probeCommand(RootMethod method) {
        switch (method) {
            case SU_ROOT: return "su root /system/bin/sh -c id";
            case SU_ZERO: return "su 0 /system/bin/sh -c id";
            case SU_DASH_C: return "su -c id";
            case DIRECT:
            default: return "id";
        }
    }

    static String buildRootFileCommand(String scriptPath, RootMethod rootMethod) {
        String quoted = shellQuote(scriptPath);
        switch (rootMethod) {
            case SU_ROOT: return "su root /system/bin/sh " + quoted;
            case SU_ZERO: return "su 0 /system/bin/sh " + quoted;
            case SU_DASH_C: return "su -c " + shellQuote("/system/bin/sh " + quoted);
            case DIRECT:
            default: return "/system/bin/sh " + quoted;
        }
    }

    static String execTelnet(LocalTelnet telnet, String command, int timeoutMs) throws IOException {
        LocalTelnet.Result result = telnet.execRaw(command, timeoutMs);
        if (result.exitCode != 0) {
            String detail = firstLine(result.output);
            throw new IOException(detail.isEmpty()
                    ? "Ошибка команды Telnet (код " + result.exitCode + ")"
                    : "Ошибка команды Telnet (код " + result.exitCode + "): " + detail);
        }
        return result.output;
    }

    private String exec(ShellTarget target, String command, int timeoutMs) throws IOException {
        if (target.transport == Transport.TELNET) {
            try {
                return execTelnet(telnet, command, timeoutMs);
            } catch (IOException error) {
                Log.w(TAG, "Telnet command failed: " + shortError(error));
                throw error;
            }
        }
        return adb.exec(target.host, target.port, command, timeoutMs);
    }

    private String stageRootScriptCommand(ShellTarget target, String script) throws IOException {
        String fullScript = ANDROID_PATH_PREFIX + "\n" + script + "\n";
        File staged = writeStagedFile(SCRIPT_STAGED_NAME, fullScript.getBytes(StandardCharsets.UTF_8));
        return buildRootFileCommand(staged.getAbsolutePath(), target.rootMethod);
    }

    private String execRootScript(ShellTarget target, String script, int timeoutMs) throws IOException {
        return exec(target, stageRootScriptCommand(target, script), timeoutMs);
    }

    static String buildStatusCommand() {
        return buildStatusCommand(TARGET_APK_PATH);
    }

    static String buildStatusCommand(String targetApkPath) {
        return "(cat /proc/1/mounts 2>/dev/null || cat /proc/mounts 2>/dev/null || mount); "
                + buildPinnedCheckSnippet(targetApkPath);
    }

    static String buildPinnedCheckSnippet(String targetApkPath) {
        String dex = shellQuote(DalvikCachePluginPatcher.dalvikCacheDexPath(targetApkPath));
        String vdex = shellQuote(DalvikCachePluginPatcher.dalvikCacheVdexPath(targetApkPath));
        String marker = shellQuote(DalvikCachePluginPatcher.STAGED_DEX2OAT_APK_NAME);
        return "DEX=" + dex + "; VDEX=" + vdex + "; "
                + "if [ -f \"$DEX\" ] && [ -f \"$VDEX\" ] && head -c 16384 \"$DEX\" 2>/dev/null "
                + "| tr -cd 'a-zA-Z0-9_./-\\n' | grep -F " + marker + " >/dev/null 2>&1; "
                + "then echo " + MARKER_DALVIK_PINNED + "; fi";
    }

    static boolean isPinnedFromStatus(String statusOutput) {
        if (statusOutput == null || statusOutput.isEmpty()) return false;
        for (String line : statusOutput.split("\\r?\\n")) {
            if (MARKER_DALVIK_PINNED.equals(line.trim())) return true;
        }
        return false;
    }

    static String buildDex2OatScript(String stagedApkPath, String targetApkPath,
                                     String rawOdexOutPath, String rawVdexOutPath,
                                     String bootClassPath, int appUid) {
        String targetDir = targetApkPath.substring(0, Math.max(1, targetApkPath.lastIndexOf('/')));
        String bcpInit = bootClassPath != null && !bootClassPath.isEmpty()
                ? "BCP=" + shellQuote(bootClassPath) + "; "
                : "BCP=$(awk '$1 == \"export\" && $2 == \"BOOTCLASSPATH\" { print $3; exit }' /init.environ.rc 2>/dev/null); ";
        return "set -e; "
                + "SRC=" + shellQuote(stagedApkPath) + "; "
                + "STAGE=" + shellQuote(TMP_DALVIK_STAGE_APK) + "; "
                + "OUT_ODEX=" + shellQuote(TMP_DALVIK_OUT_ODEX) + "; "
                + "OUT_VDEX=" + shellQuote(TMP_DALVIK_OUT_VDEX) + "; "
                + "RAW_ODEX=" + shellQuote(rawOdexOutPath) + "; "
                + "RAW_VDEX=" + shellQuote(rawVdexOutPath) + "; "
                + "TAPK=" + shellQuote(targetApkPath) + "; "
                + "TDIR=" + shellQuote(targetDir) + "; "
                + "cleanup() { rm -f \"$STAGE\" \"$OUT_ODEX\" \"$OUT_VDEX\" 2>/dev/null || true; }; "
                + "trap cleanup EXIT; "
                + "DEX2OAT=\"\"; "
                + "for cand in /apex/com.android.art/bin/dex2oat64 /apex/com.android.art/bin/dex2oat32 "
                + "/system/bin/dex2oat64 /system/bin/dex2oat32 /system/bin/dex2oat; do "
                + "if [ -x \"$cand\" ]; then DEX2OAT=\"$cand\"; break; fi; done; "
                + "[ -n \"$DEX2OAT\" ] || { echo 'dex2oat not found'; exit 1; }; "
                + bcpInit
                + "[ -n \"$BCP\" ] || { echo 'BOOTCLASSPATH unavailable'; exit 1; }; "
                + "cp \"$SRC\" \"$STAGE\"; chmod 644 \"$STAGE\"; "
                + "rm -f \"$OUT_ODEX\" \"$OUT_VDEX\"; "
                + "UPDATABLE_ARG=\"\"; "
                + "if [ -f /system/etc/updatable-bcp-packages.txt ]; then "
                + "UPDATABLE_ARG=\"--updatable-bcp-packages-file=/system/etc/updatable-bcp-packages.txt\"; fi; "
                + "\"$DEX2OAT\" "
                + "--dex-file=\"$STAGE\" "
                + "--dex-location=\"$TAPK\" "
                + "--oat-file=\"$OUT_ODEX\" "
                + "--output-vdex=\"$OUT_VDEX\" "
                + "--copy-dex-files=always "
                + "--instruction-set=arm64 "
                + "--instruction-set-variant=generic "
                + "--instruction-set-features=default "
                + "--runtime-arg \"-Xbootclasspath:$BCP\" "
                + "--runtime-arg -Xms64m --runtime-arg -Xmx512m "
                + "$UPDATABLE_ARG "
                + "--resolve-startup-const-strings=true "
                + "--max-image-block-size=524288 "
                + "--compiler-filter=speed "
                + "-j4 "
                + "--classpath-dir=\"$TDIR\" "
                + "--class-loader-context='PCL[]{}' "
                + "--generate-mini-debug-info "
                + "--runtime-arg -Xtarget-sdk-version:30 "
                + "--compilation-reason=shared; "
                + "cp \"$OUT_ODEX\" \"$RAW_ODEX\"; cp \"$OUT_VDEX\" \"$RAW_VDEX\"; "
                + "chown " + appUid + ":" + appUid + " \"$RAW_ODEX\" \"$RAW_VDEX\" 2>/dev/null || true; "
                + "chmod 600 \"$RAW_ODEX\" \"$RAW_VDEX\"; "
                + "echo " + MARKER_DEX2OAT_OK;
    }

    static String buildInstallDalvikCacheScript(String patchedOdexPath, String patchedVdexPath,
                                                String targetApkPath, int sysUiUid) {
        String dexDst = shellQuote(DalvikCachePluginPatcher.dalvikCacheDexPath(targetApkPath));
        String vdexDst = shellQuote(DalvikCachePluginPatcher.dalvikCacheVdexPath(targetApkPath));
        String restartCmd = buildRestartSystemUiSnippet(sysUiUid);
        return "set -e; "
                + "SRC_ODEX=" + shellQuote(patchedOdexPath) + "; "
                + "SRC_VDEX=" + shellQuote(patchedVdexPath) + "; "
                + "DEX_DST=" + dexDst + "; "
                + "VDEX_DST=" + vdexDst + "; "
                + "DEX_TMP=\"${DEX_DST}.atlas_tmp\"; "
                + "VDEX_TMP=\"${VDEX_DST}.atlas_tmp\"; "
                + "cp \"$SRC_ODEX\" \"$DEX_TMP\"; cp \"$SRC_VDEX\" \"$VDEX_TMP\"; "
                + "chmod 644 \"$DEX_TMP\" \"$VDEX_TMP\"; "
                + "chown 1000:" + sysUiUid + " \"$DEX_TMP\" \"$VDEX_TMP\" 2>/dev/null || "
                + "chown 0:0 \"$DEX_TMP\" \"$VDEX_TMP\" 2>/dev/null || true; "
                + "restorecon \"$DEX_TMP\" \"$VDEX_TMP\" 2>/dev/null || "
                + "chcon u:object_r:dalvikcache_data_file:s0 \"$DEX_TMP\" \"$VDEX_TMP\" 2>/dev/null || true; "
                + "mv -f \"$DEX_TMP\" \"$DEX_DST\"; "
                + "mv -f \"$VDEX_TMP\" \"$VDEX_DST\"; "
                + "sync; "
                + "echo " + MARKER_PIN_OK + "; "
                + restartCmd;
    }

    static String buildUnpinScript(String targetApkPath, boolean restartSystemUi, int sysUiUid) {
        String dexDst = shellQuote(DalvikCachePluginPatcher.dalvikCacheDexPath(targetApkPath));
        String vdexDst = shellQuote(DalvikCachePluginPatcher.dalvikCacheVdexPath(targetApkPath));
        String restartSnippet = restartSystemUi
                ? "; " + buildCheckedRestartSystemUiSnippet(sysUiUid)
                : "";
        return "DEX_DST=" + dexDst + "; "
                + "VDEX_DST=" + vdexDst + "; "
                + "rm -f \"$DEX_DST\" \"$VDEX_DST\" \"${DEX_DST}.atlas_tmp\" \"${VDEX_DST}.atlas_tmp\" 2>/dev/null || true; "
                + "if [ -e \"$DEX_DST\" ] || [ -e \"$VDEX_DST\" ]; then echo " + MARKER_UNPIN_FAIL + "; exit 1; fi; "
                + "settings delete global atlas_raised_dock_height_px >/dev/null 2>&1 || true; "
                + "sync; echo " + MARKER_UNPIN_OK + restartSnippet;
    }

    /**
     * Parses output of {@code /proc/mounts} or {@code mount} and returns true if
     * {@link #TARGET_APK_PATH} is currently bind-mounted.
     */
    static boolean isMountedFromProcMounts(String mountsOutput) {
        return isMountedFromProcMounts(mountsOutput, TARGET_APK_PATH);
    }

    /**
     * Parses output of {@code /proc/mounts} or {@code mount} and returns true if
     * {@code targetApkPath} is currently bind-mounted.
     */
    static boolean isMountedFromProcMounts(String mountsOutput, String targetApkPath) {
        if (mountsOutput == null || mountsOutput.isEmpty()
                || targetApkPath == null || targetApkPath.isEmpty()) return false;
        String[] lines = mountsOutput.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || !line.contains(targetApkPath)) continue;
            // /proc/mounts format: <device> <mountpoint> <fstype> <options> ...
            String[] parts = line.split("\\s+");
            if (parts.length >= 2 && targetApkPath.equals(parts[1])) {
                return true;
            }
            // `mount` command format: <device> on <mountpoint> type <fstype> (...)
            if (parts.length >= 3 && "on".equals(parts[1]) && targetApkPath.equals(parts[2])) {
                return true;
            }
        }
        return false;
    }

    static String buildEnableScript(String sourceApkPath, int uid) {
        return buildEnableScript(sourceApkPath, TARGET_APK_PATH, TARGET_OAT_DIR, uid);
    }

    static String buildEnableScript(String sourceApkPath, String targetApkPath, String targetOatDir, int uid) {
        String quotedSource = shellQuote(sourceApkPath);
        String restartCmd = buildRestartSystemUiSnippet(uid);
        return "set -e; "
                + "SRC=" + quotedSource + "; "
                + "DST=" + shellQuote(STAGED_APK_PATH) + "; "
                + "OAT=" + shellQuote(EMPTY_OAT_DIR) + "; "
                + "TAPK=" + shellQuote(targetApkPath) + "; "
                + "TOAT=" + shellQuote(targetOatDir) + "; "
                // Never truncate the APK still mapped by the running SystemUI process.
                + "cp \"$SRC\" \"$DST.new\"; mv -f \"$DST.new\" \"$DST\"; "
                + "chmod 644 \"$DST\"; "
                + "chown 0:0 \"$DST\" 2>/dev/null || chown root:root \"$DST\" 2>/dev/null || true; "
                + "mkdir -p \"$OAT\"; "
                + "rm -rf \"$OAT\"/* 2>/dev/null || true; "
                + "chmod 755 \"$OAT\"; "
                + "chown 0:0 \"$OAT\" 2>/dev/null || chown root:root \"$OAT\" 2>/dev/null || true; "
                + "run_ns() { if command -v nsenter >/dev/null 2>&1; then nsenter -t 1 -m -- \"$@\"; else \"$@\"; fi; }; "
                + "run_ns umount -l \"$TAPK\" 2>/dev/null || true; "
                + "run_ns umount -l \"$TOAT\" 2>/dev/null || true; "
                + "run_ns mount --bind \"$DST\" \"$TAPK\"; "
                + "if [ -d \"$TOAT\" ]; then run_ns mount --bind \"$OAT\" \"$TOAT\"; fi; "
                + "if run_ns grep -F \"$TAPK\" /proc/mounts >/dev/null 2>&1; then "
                + "echo " + MARKER_MOUNT_OK + "; "
                + restartCmd + "; "
                + "else echo " + MARKER_MOUNT_FAIL + "; exit 1; fi";
    }

    static String buildDisableScript(boolean restartSystemUi, int uid) {
        return buildDisableScript(TARGET_APK_PATH, TARGET_OAT_DIR, restartSystemUi, uid);
    }

    static String buildDisableScript(String targetApkPath, String targetOatDir, boolean restartSystemUi, int uid) {
        String restartSnippet = restartSystemUi
                ? "; " + buildCheckedRestartSystemUiSnippet(uid)
                : "";
        return "TAPK=" + shellQuote(targetApkPath) + "; "
                + "TOAT=" + shellQuote(targetOatDir) + "; "
                + "run_ns() { if command -v nsenter >/dev/null 2>&1; then nsenter -t 1 -m -- \"$@\"; else \"$@\"; fi; }; "
                + "run_ns umount -l \"$TAPK\" 2>/dev/null || true; "
                + "run_ns umount -l \"$TOAT\" 2>/dev/null || true; "
                + "if ! run_ns awk -v apk=\"$TAPK\" -v oat=\"$TOAT\" "
                + "'$2 == apk || $2 == oat { exit 1 } END { if (!NR) exit 1 }' /proc/mounts; then "
                + "echo " + MARKER_UMOUNT_FAIL + "; exit 1; "
                + "fi; settings delete global atlas_raised_dock_height_px >/dev/null 2>&1 || true; "
                + "echo " + MARKER_UMOUNT_OK + restartSnippet;
    }

    private static String buildCheckedRestartSystemUiSnippet(int uid) {
        return "PS_OUT=$(ps -A -o UID,PID,NAME 2>/dev/null) || PS_OUT=\"\"; "
                + "if [ -z \"$PS_OUT\" ]; then echo " + MARKER_RESTART_UNCONFIRMED + "; "
                + "else PIDS=$(printf '%s\\n' \"$PS_OUT\" | awk '$1 == " + uid
                + " && $3 == \"com.android.systemui\" { printf \"%s%s\", sep, $2; sep = \" \" }'); "
                + "if [ $? -ne 0 ]; then echo " + MARKER_RESTART_UNCONFIRMED + "; "
                + "elif [ -n \"$PIDS\" ] && ! kill $PIDS 2>/dev/null; then "
                + "PS_AFTER=$(ps -A -o UID,PID,NAME 2>/dev/null) || PS_AFTER=\"\"; "
                + "if [ -z \"$PS_AFTER\" ]; then echo " + MARKER_RESTART_UNCONFIRMED + "; "
                + "else ALIVE=$(printf '%s\\n' \"$PS_AFTER\" | awk -v pids=\" $PIDS \" '$1 == " + uid
                + " && $3 == \"com.android.systemui\" && index(pids, \" \" $2 \" \") > 0 { print $2 }'); "
                + "if [ $? -ne 0 ] || [ -n \"$ALIVE\" ]; then echo " + MARKER_RESTART_UNCONFIRMED + "; fi; "
                + "fi; fi; fi";
    }

    static String buildReadIdmapBase64Script() {
        return "T=" + shellQuote(IDMAP_TARGET_PATH) + "; "
                + "if [ ! -f \"$T\" ]; then echo " + MARKER_IDMAP_MISSING + "; exit 0; fi; "
                + "base64 \"$T\"";
    }

    static String buildInstallIdmapScript(String stagedIdmapPath, boolean createBackupIfMissing) {
        String backupSnippet = createBackupIfMissing
                ? "[ -f \"$B\" ] || cp \"$T\" \"$B\"; "
                : "";
        return "set -e; "
                + "SRC=" + shellQuote(stagedIdmapPath) + "; "
                + "T=" + shellQuote(IDMAP_TARGET_PATH) + "; "
                + "B=" + shellQuote(IDMAP_BACKUP_PATH) + "; "
                + "TMP=\"${T}.atlas_tmp\"; "
                + "[ -f \"$T\" ]; "
                + backupSnippet
                + "cp \"$SRC\" \"$TMP\"; "
                + "chmod 644 \"$TMP\"; "
                + "chown 0:0 \"$TMP\" 2>/dev/null || chown root:root \"$TMP\" 2>/dev/null || true; "
                + "restorecon \"$TMP\" 2>/dev/null || chcon u:object_r:resourcecache_data_file:s0 \"$TMP\" 2>/dev/null || true; "
                + "mv -f \"$TMP\" \"$T\"; "
                + "sync; "
                + "echo " + MARKER_IDMAP_OK;
    }

    static String buildRestoreIdmapScript() {
        return "set -e; "
                + "T=" + shellQuote(IDMAP_TARGET_PATH) + "; "
                + "B=" + shellQuote(IDMAP_BACKUP_PATH) + "; "
                + "TMP=\"${T}.atlas_tmp\"; "
                + "if [ -f \"$B\" ]; then "
                + "cp \"$B\" \"$TMP\"; "
                + "chmod 644 \"$TMP\"; "
                + "chown 0:0 \"$TMP\" 2>/dev/null || chown root:root \"$TMP\" 2>/dev/null || true; "
                + "restorecon \"$TMP\" 2>/dev/null || chcon u:object_r:resourcecache_data_file:s0 \"$TMP\" 2>/dev/null || true; "
                + "mv -f \"$TMP\" \"$T\"; "
                + "else rm -f \"$T\"; fi; "
                + "sync; "
                + "echo " + MARKER_IDMAP_RESTORED;
    }

    private int systemUiUid() throws IOException {
        try {
            return appContext.getPackageManager().getPackageUid("com.android.systemui", 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("Не найден пакет SystemUI", e);
        }
    }

    static String systemUiPidCommand(int uid) {
        // Geely Recents also runs as com.android.systemui, but under a different UID.
        return "ps -A -o UID,PID,NAME | awk '$1 == " + uid + " && $3 == \"com.android.systemui\" {print $2}'";
    }

    private static String buildRestartSystemUiSnippet(int uid) {
        return "PIDS=$(" + systemUiPidCommand(uid) + "); "
                + "if [ -n \"$PIDS\" ]; then kill $PIDS; fi";
    }

    static String shellQuote(String value) {
        return "'" + value.replace("'", "'\"'\"'") + "'";
    }

    private void publish(State state, String message) {
        publish(state, message, snapshot.pinned);
    }

    private void publish(State state, String message, boolean pinned) {
        Snapshot next = new Snapshot(state, message, snapshot.customActive, pinned);
        snapshot = next;
        main.post(() -> {
            for (Listener listener : listeners) {
                listener.onStateChanged(next);
            }
        });
    }

    private void showToast(String text) {
        main.post(() -> Toast.makeText(appContext, text, Toast.LENGTH_LONG).show());
    }

    static String shortError(Throwable error) {
        if (error instanceof java.net.ConnectException) {
            return "ADB недоступен (проверьте локальный ADB)";
        }
        if (error instanceof java.net.SocketTimeoutException) {
            String msg = error.getMessage();
            if (msg != null && msg.contains("Telnet")) return firstLine(msg);
            return "Таймаут подключения к ADB";
        }
        String msg = error == null ? null : error.getMessage();
        if (msg == null || msg.trim().isEmpty()) return "Ошибка связи";
        if (msg.contains("ECONNREFUSED") || msg.contains("Connection refused")) {
            return "ADB недоступен (проверьте локальный ADB)";
        }
        return firstLine(msg);
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        String trimmed = text.trim();
        int nl = trimmed.indexOf('\n');
        if (nl >= 0) trimmed = trimmed.substring(0, nl).trim();
        return trimmed.length() > 96 ? trimmed.substring(0, 96) + "…" : trimmed;
    }
}
