package com.mmwtl.atlaslauncher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages toggling the custom OneOS SystemUI bars plugin via local ADB root + {@code mount --bind}
 * over {@code /system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk} and restarting
 * {@code com.android.systemui}. Supports an opt-in startup auto-enable with a 2-strike circuit
 * breaker and automatic rollback to stock OneOS bars if {@code com.android.systemui} fails to
 * stay stable.
 */
final class SystemUiBarsController {
    private static final String TAG = "AtlasSystemUiBars";

    static final String PLUGIN_ASSET_NAME = "atlas_systemui_plugin.apk";
    static final String TARGET_APK_PATH = "/system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk";
    static final String TARGET_OAT_DIR = "/system/priv-app/oneOS_SystemUIPlugin/oat";
    static final String STAGED_APK_PATH = "/data/local/tmp/atlas_systemui_plugin.apk";
    static final String EMPTY_OAT_DIR = "/data/local/tmp/atlas_empty_oat";
    static final String MARKER_MOUNT_OK = "ATLAS_MOUNT_OK";
    static final String MARKER_MOUNT_FAIL = "ATLAS_MOUNT_FAIL";
    static final String MARKER_UMOUNT_OK = "ATLAS_UMOUNT_OK";
    static final String MARKER_UMOUNT_FAIL = "ATLAS_UMOUNT_FAIL";

    static final String IDMAP_TARGET_PATH =
            "/data/resource-cache/system@product@overlay@framework-res__auto_generated_rro_product.apk@idmap";
    static final String IDMAP_BACKUP_PATH = "/data/local/tmp/orig_rro_product.idmap";
    static final String IDMAP_STAGED_NAME = "atlas_nav_inset.idmap";
    static final int NAV_INSET_HEIGHT_DP = 120;
    static final String MARKER_IDMAP_MISSING = "ATLAS_IDMAP_MISSING";
    static final String MARKER_IDMAP_OK = "ATLAS_IDMAP_OK";
    static final String MARKER_IDMAP_RESTORED = "ATLAS_IDMAP_RESTORED";
    static final int MAX_AUTO_STRIKES = 2;
    private static final long AUTO_START_INITIAL_DELAY_MS = 3_000L;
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

        Snapshot(State state, String message) {
            this(state, message, false);
        }

        Snapshot(State state, String message, boolean previouslyActive) {
            // Busy and failed status reads provide no new information about the mount.
            customActive = state == State.ON || (state != State.OFF && previouslyActive);
            this.state = state;
            this.message = message == null ? "" : message;
        }
    }

    interface Listener {
        void onStateChanged(Snapshot snapshot);
    }

    static final class Endpoint {
        final String host;
        final int port;

        Endpoint(String host, int port) {
            this.host = host;
            this.port = port;
        }

        @Override
        public String toString() {
            return host + ":" + port;
        }
    }

    private static volatile SystemUiBarsController instance;

    private final Context appContext;
    private final LocalAdbClient adb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AtlasSystemUiBars");
        t.setDaemon(true);
        return t;
    });
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean autoStartScheduled = new AtomicBoolean(false);
    private volatile Snapshot snapshot = new Snapshot(State.UNKNOWN, "");
    private volatile boolean busy;
    private boolean redirectStatusRequested;

    private SystemUiBarsController(Context context) {
        this.appContext = context.getApplicationContext();
        this.adb = new LocalAdbClient(this.appContext);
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

    /** Passive read-only check against {@code /proc/mounts}; does not escalate to root or modify anything. */
    void refreshStatus() {
        if (busy) return;
        worker.execute(() -> {
            if (busy) return;
            try {
                Endpoint endpoint = findReachableEndpoint();
                String mounts = adb.exec(endpoint.host, endpoint.port, buildStatusCommand(), 3_000);
                boolean mounted = isMountedFromProcMounts(mounts);
                publish(mounted ? State.ON : State.OFF, mounted ? "Активны" : "Штатные");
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

    /**
     * Runs once per launcher process if the user opted in to {@link SystemUiBarsConfig#AUTO_ENABLE}.
     * Uses a 2-strike persistent circuit breaker and post-mount {@code com.android.systemui} PID
     * stability check with automatic rollback to stock OneOS bars on failure.
     */
    void maybeAutoEnableOnStartup() {
        if (!autoStartScheduled.compareAndSet(false, true)) return;
        SharedPreferences prefs = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)) {
            return;
        }
        int strikes = prefs.getInt(SystemUiBarsConfig.AUTO_STRIKES, 0);
        if (!shouldAutoEnable(true, strikes)) {
            tripAutoEnableBreaker(prefs, "2 неудачные попытки подряд");
            return;
        }
        main.postDelayed(() -> worker.execute(this::runAutoEnableAttempt), AUTO_START_INITIAL_DELAY_MS);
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
            // Wait briefly and retry once if adbd is still coming up right after boot.
            Endpoint endpoint = null;
            IOException lastConnectErr = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    endpoint = findReachableEndpoint();
                    break;
                } catch (IOException err) {
                    lastConnectErr = err;
                    if (attempt == 0) sleepQuietly(AUTO_START_ADB_RETRY_DELAY_MS);
                }
            }
            if (endpoint == null) {
                int nextStrikes = strikes + 1;
                prefs.edit().putInt(SystemUiBarsConfig.AUTO_STRIKES, nextStrikes).commit();
                String reason = shortError(lastConnectErr);
                Log.w(TAG, "Auto-enable ADB unavailable (strike " + nextStrikes + "/" + MAX_AUTO_STRIKES + "): " + reason);
                if (nextStrikes >= MAX_AUTO_STRIKES) {
                    tripAutoEnableBreaker(prefs, "ADB недоступен (" + MAX_AUTO_STRIKES + " попытки)");
                }
                publish(State.ERROR, reason);
                return;
            }

            // Already mounted (e.g., launcher restarted while custom bars are running): stay healthy.
            String mounts = adb.exec(endpoint.host, endpoint.port, buildStatusCommand(), 3_000);
            if (isMountedFromProcMounts(mounts)) {
                prefs.edit()
                        .putInt(SystemUiBarsConfig.AUTO_STRIKES, 0)
                        .remove(SystemUiBarsConfig.AUTO_DISABLED_REASON)
                        .commit();
                publish(State.ON, "Активны");
                return;
            }

            // Persist strike synchronously BEFORE touching mount --bind so even a hard reboot counts.
            int nextStrikes = strikes + 1;
            prefs.edit().putInt(SystemUiBarsConfig.AUTO_STRIKES, nextStrikes).commit();

            publish(State.BUSY, "Автозапуск баров…");
            adb.ensureRoot(endpoint.host, endpoint.port, 8_000);
            enableOn(endpoint);

            if (systemUiStarted(endpoint)) {
                prefs.edit()
                        .putInt(SystemUiBarsConfig.AUTO_STRIKES, 0)
                        .remove(SystemUiBarsConfig.AUTO_DISABLED_REASON)
                        .commit();
            } else {
                rollbackUnstableBars(endpoint);
                if (nextStrikes >= MAX_AUTO_STRIKES) {
                    tripAutoEnableBreaker(prefs, "SystemUI не запустился стабильно (" + MAX_AUTO_STRIKES + " попытки)");
                } else {
                    showToast("Сбой запуска кастомных баров — выполнен откат на штатные");
                }
            }
        } catch (IOException error) {
            Log.w(TAG, "Auto-enable failed", error);
            int currentStrikes = prefs.getInt(SystemUiBarsConfig.AUTO_STRIKES, strikes + 1);
            if (currentStrikes >= MAX_AUTO_STRIKES) {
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
                Endpoint endpoint = findReachableEndpoint();
                String mounts = adb.exec(endpoint.host, endpoint.port, "cat /proc/1/mountinfo", 3_000);
                if (!hasAtlasBars(mounts) || busy) return;
                busy = true;
                try {
                    publish(State.BUSY, "Обновление баров…");
                    adb.ensureRoot(endpoint.host, endpoint.port, 8_000);
                    enableOn(endpoint);
                    if (!systemUiStarted(endpoint)) rollbackUnstableBars(endpoint);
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
        // mountinfo fields 4 and 5 are the filesystem root and the mount point.
        for (String line : mountInfo.split("\n")) {
            String[] fields = line.split(" ", 6);
            if (fields.length == 6 && TARGET_APK_PATH.equals(fields[4])
                    && fields[3].startsWith("/local/tmp/atlas_") && fields[3].endsWith(".apk")) {
                return true;
            }
        }
        return false;
    }

    private boolean systemUiStarted(Endpoint endpoint) {
        sleepQuietly(HEALTH_CHECK_FIRST_WAIT_MS);
        String first = readSystemUiPid(endpoint);
        sleepQuietly(HEALTH_CHECK_STABILITY_WAIT_MS);
        String second = readSystemUiPid(endpoint);
        Log.i(TAG, "SystemUI health check: " + first.trim() + " -> " + second.trim());
        return isSystemUiPidStable(first, second);
    }

    private void rollbackUnstableBars(Endpoint endpoint) {
        Log.e(TAG, "SystemUI unstable, restoring stock bars");
        try {
            disableOn(endpoint, false);
        } catch (IOException error) {
            Log.e(TAG, "Bars rollback failed", error);
        }
    }

    private String readSystemUiPid(Endpoint endpoint) {
        try {
            return adb.exec(endpoint.host, endpoint.port, systemUiPidCommand(systemUiUid()), 3_000);
        } catch (IOException ignored) {
            return "";
        }
    }

    @SuppressLint("ApplySharedPref")
    private void tripAutoEnableBreaker(SharedPreferences prefs, String reason) {
        prefs.edit()
                .putBoolean(SystemUiBarsConfig.AUTO_ENABLE, false)
                .putString(SystemUiBarsConfig.AUTO_DISABLED_REASON, reason)
                .commit();
        showToast("Автозапуск баров отключён (" + reason + "), работают штатные бары OneOS");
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
                Endpoint endpoint = findReachableEndpoint();
                adb.ensureRoot(endpoint.host, endpoint.port, 8_000);
                String mounts = adb.exec(endpoint.host, endpoint.port, buildStatusCommand(), 3_000);
                boolean currentlyMounted = isMountedFromProcMounts(mounts);
                if (currentlyMounted && action == ToggleAction.TOGGLE && fixedBottomDp(appContext) > 0) {
                    publish(State.ON, "Активны");
                    main.post(() -> showDisableDialog(activity));
                } else if (currentlyMounted) {
                    disableOn(endpoint, action == ToggleAction.RESTORE_INSETS);
                } else if (action != ToggleAction.TOGGLE) {
                    // Another operation may have removed the mount while the dialog was open.
                    publish(State.OFF, "Штатные");
                } else {
                    enableOn(endpoint);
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

    private void enableOn(Endpoint endpoint) throws IOException {
        File extracted = extractPluginApk();
        String script = buildEnableScript(extracted.getAbsolutePath(), systemUiUid());
        String output = adb.exec(endpoint.host, endpoint.port, script, 10_000);
        Log.i(TAG, "Enable output: " + output.trim());
        if (!output.contains(MARKER_MOUNT_OK)) {
            throw new IOException("mount --bind не подтверждён: " + firstLine(output));
        }
        publish(State.ON, "Активны");
        showToast("Бары Atlas включены, SystemUI перезапускается");
    }

    private void disableOn(Endpoint endpoint, boolean restoreInsets) throws IOException {
        String script = buildDisableScript(!restoreInsets, systemUiUid());
        String output = adb.exec(endpoint.host, endpoint.port, script, 10_000);
        Log.i(TAG, "Disable output: " + output.trim());
        if (!output.contains(MARKER_UMOUNT_OK)) {
            throw new IOException("Не удалось размонтировать плагин: " + firstLine(output));
        }
        if (restoreInsets) {
            try {
                restoreBarInsets(endpoint);
                if (!appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean(SystemUiBarsConfig.AUTO_ENABLE, false).commit()) {
                    throw new IOException("Не удалось отключить автозапуск баров");
                }
            } catch (IOException error) {
                // The plugin is already unmounted. Load stock SystemUI even if restoration failed.
                publish(State.OFF, "Штатные");
                adb.exec(endpoint.host, endpoint.port, buildRestartSystemUiSnippet(systemUiUid()), 3_000);
                throw error;
            }
            showToast("Бары отключены, отступы восстановлены. Перезапуск Android…");
            restartZygote(endpoint);
        } else {
            showToast("Штатные бары OneOS восстановлены, SystemUI перезапускается");
        }
        publish(State.OFF, "Штатные");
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
                Endpoint endpoint = findReachableEndpoint();
                adb.ensureRoot(endpoint.host, endpoint.port, 8_000);
                String b64Output = adb.exec(endpoint.host, endpoint.port, buildReadIdmapBase64Script(), 8_000);
                if (b64Output.contains(MARKER_IDMAP_MISSING)) {
                    throw new IOException("Файл @idmap не найден в /data/resource-cache/");
                }
                String cleaned = b64Output.replaceAll("\\s+", "");
                if (cleaned.isEmpty()) {
                    throw new IOException("Не удалось прочитать @idmap");
                }
                byte[] original;
                try {
                    original = Base64.decode(cleaned, Base64.DEFAULT);
                } catch (IllegalArgumentException badBase64) {
                    throw new IOException("Некорректные данные @idmap: " + firstLine(b64Output), badBase64);
                }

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
                String installOutput = adb.exec(endpoint.host, endpoint.port,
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
                String label = safeTop > 0
                        ? "Системные отступы (верх " + safeTop + " px, низ " + safeBottom + " px) записаны, перезапуск Android…"
                        : "Системный отступ " + safeBottom + " px записан, перезапуск Android…";
                showToast(label);
                restartZygote(endpoint);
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
    void disableNavBarInset(Runnable onErrorUi) {
        if (busy) return;
        busy = true;
        Snapshot previous = snapshot;
        publish(State.BUSY, "Откат отступа…");
        worker.execute(() -> {
            try {
                Endpoint endpoint = findReachableEndpoint();
                adb.ensureRoot(endpoint.host, endpoint.port, 8_000);
                restoreBarInsets(endpoint);
                showToast("Системный отступ убран, перезапуск Android…");
                restartZygote(endpoint);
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

    private void restoreBarInsets(Endpoint endpoint) throws IOException {
        String output = adb.exec(endpoint.host, endpoint.port, buildRestoreIdmapScript(), 10_000);
        Log.i(TAG, "Disable nav inset output: " + output.trim());
        if (!output.contains(MARKER_IDMAP_RESTORED)) {
            throw new IOException("Не удалось восстановить @idmap: " + firstLine(output));
        }
        if (!appContext.getSharedPreferences("bars_idmap", Context.MODE_PRIVATE).edit()
                .remove("bottom_dp").commit()) {
            throw new IOException("Отступ восстановлен, но режим не сброшен. Повторите отмену.");
        }
    }

    private void restartZygote(Endpoint endpoint) {
        try {
            adb.exec(endpoint.host, endpoint.port, "setprop ctl.restart zygote", 3_000);
        } catch (IOException ignored) {
            // Expected: zygote restart tears down adbd immediately.
        } finally {
            adb.close();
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

    private Endpoint findReachableEndpoint() throws IOException {
        SharedPreferences prefs = appContext.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        SharedPreferences vhalCache = appContext.getSharedPreferences("vhal_connection", Context.MODE_PRIVATE);
        List<Endpoint> candidates = resolveAdbEndpoints(prefs, vhalCache);
        IOException lastError = null;
        for (Endpoint endpoint : candidates) {
            try {
                adb.exec(endpoint.host, endpoint.port, "true", 2_500);
                return endpoint;
            } catch (IOException error) {
                lastError = error;
                adb.close();
            }
        }
        throw lastError != null ? lastError : new IOException("ADB недоступен");
    }

    /** Resolves ADB endpoints using the same connection preferences as {@link VhalConnection}. */
    static List<Endpoint> resolveAdbEndpoints(SharedPreferences prefs, SharedPreferences vhalCache) {
        List<Endpoint> list = new ArrayList<>();
        int mode = VhalConnection.mode(prefs);
        if (mode == VhalConnection.CUSTOM) {
            String host = prefs.getString(TelemetryHub.KEY_ADB_HOST, LocalAdbClient.DEFAULT_HOST);
            int port = prefs.getInt(TelemetryHub.KEY_ADB_PORT, LocalAdbClient.DEFAULT_PORT);
            list.add(new Endpoint(host, port));
            return list;
        }
        if (mode == VhalConnection.ATLAS) {
            list.add(new Endpoint(LocalAdbClient.DEFAULT_HOST, LocalAdbClient.DEFAULT_PORT));
            return list;
        }
        if (mode == VhalConnection.PREFACE) {
            list.add(new Endpoint(LocalAdbClient.DEFAULT_HOST, LocalAdbClient.PREFACE_PORT));
            return list;
        }
        // AUTO or TELNET: prefer last working ADB port if cached, then fallback to the other standard port.
        int last = vhalCache != null ? vhalCache.getInt("last_mode", VhalConnection.AUTO) : VhalConnection.AUTO;
        if (last == VhalConnection.PREFACE) {
            list.add(new Endpoint(LocalAdbClient.DEFAULT_HOST, LocalAdbClient.PREFACE_PORT));
            list.add(new Endpoint(LocalAdbClient.DEFAULT_HOST, LocalAdbClient.DEFAULT_PORT));
        } else {
            list.add(new Endpoint(LocalAdbClient.DEFAULT_HOST, LocalAdbClient.DEFAULT_PORT));
            list.add(new Endpoint(LocalAdbClient.DEFAULT_HOST, LocalAdbClient.PREFACE_PORT));
        }
        return list;
    }

    static String buildStatusCommand() {
        return "cat /proc/1/mounts 2>/dev/null || cat /proc/mounts 2>/dev/null || mount";
    }

    /**
     * Parses output of {@code /proc/mounts} or {@code mount} and returns true if
     * {@link #TARGET_APK_PATH} is currently bind-mounted.
     */
    static boolean isMountedFromProcMounts(String mountsOutput) {
        if (mountsOutput == null || mountsOutput.isEmpty()) return false;
        String[] lines = mountsOutput.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || !line.contains(TARGET_APK_PATH)) continue;
            // /proc/mounts format: <device> <mountpoint> <fstype> <options> ...
            String[] parts = line.split("\\s+");
            if (parts.length >= 2 && TARGET_APK_PATH.equals(parts[1])) {
                return true;
            }
            // `mount` command format: <device> on <mountpoint> type <fstype> (...)
            if (parts.length >= 3 && "on".equals(parts[1]) && TARGET_APK_PATH.equals(parts[2])) {
                return true;
            }
        }
        return false;
    }

    static String buildEnableScript(String sourceApkPath, int uid) {
        String quotedSource = shellQuote(sourceApkPath);
        String restartCmd = buildRestartSystemUiSnippet(uid);
        return "set -e; "
                + "SRC=" + quotedSource + "; "
                + "DST=" + shellQuote(STAGED_APK_PATH) + "; "
                + "OAT=" + shellQuote(EMPTY_OAT_DIR) + "; "
                + "TAPK=" + shellQuote(TARGET_APK_PATH) + "; "
                + "TOAT=" + shellQuote(TARGET_OAT_DIR) + "; "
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
        String restartCmd = restartSystemUi ? buildRestartSystemUiSnippet(uid) : ":";
        return "TAPK=" + shellQuote(TARGET_APK_PATH) + "; "
                + "TOAT=" + shellQuote(TARGET_OAT_DIR) + "; "
                + "run_ns() { if command -v nsenter >/dev/null 2>&1; then nsenter -t 1 -m -- \"$@\"; else \"$@\"; fi; }; "
                + "run_ns umount -l \"$TAPK\" 2>/dev/null || true; "
                + "run_ns umount -l \"$TOAT\" 2>/dev/null || true; "
                + "if run_ns grep -F \"$TAPK\" /proc/mounts >/dev/null 2>&1; then "
                + "echo " + MARKER_UMOUNT_FAIL + "; exit 1; "
                + "else settings delete global atlas_raised_dock_height_px >/dev/null 2>&1; echo " + MARKER_UMOUNT_OK + "; "
                + restartCmd + "; fi";
    }

    static String buildReadIdmapBase64Script() {
        return "T=" + shellQuote(IDMAP_TARGET_PATH) + "; "
                + "if [ ! -f \"$T\" ]; then echo " + MARKER_IDMAP_MISSING + "; exit 0; fi; "
                + "base64 \"$T\" | tr -d '\\r\\n'";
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
        Snapshot next = new Snapshot(state, message, snapshot.customActive);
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
            return "Таймаут подключения к ADB";
        }
        String msg = error == null ? null : error.getMessage();
        if (msg == null || msg.trim().isEmpty()) return "Ошибка ADB";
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
