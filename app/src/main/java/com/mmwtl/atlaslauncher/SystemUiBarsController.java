package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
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

/**
 * Manages toggling the custom OneOS SystemUI bars plugin via local ADB root + {@code mount --bind}
 * over {@code /system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk} and restarting
 * {@code com.android.systemui}. Never runs automatically on boot or launcher startup.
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

        Snapshot(State state, String message) {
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
    private volatile Snapshot snapshot = new Snapshot(State.UNKNOWN, "");
    private volatile boolean busy;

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

    /** Toggles custom SystemUI bars ON or OFF on a background thread and reports result via Toast and widget state. */
    void toggle() {
        if (busy) return;
        busy = true;
        publish(State.BUSY, "Переключение…");
        worker.execute(() -> {
            try {
                Endpoint endpoint = findReachableEndpoint();
                adb.ensureRoot(endpoint.host, endpoint.port, 8_000);
                String mounts = adb.exec(endpoint.host, endpoint.port, buildStatusCommand(), 3_000);
                boolean currentlyMounted = isMountedFromProcMounts(mounts);
                if (currentlyMounted) {
                    disableOn(endpoint);
                } else {
                    enableOn(endpoint);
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
        String script = buildEnableScript(extracted.getAbsolutePath());
        String output = adb.exec(endpoint.host, endpoint.port, script, 10_000);
        Log.i(TAG, "Enable output: " + output.trim());
        if (!output.contains(MARKER_MOUNT_OK)) {
            throw new IOException("mount --bind не подтверждён: " + firstLine(output));
        }
        publish(State.ON, "Активны");
        showToast("Бары Atlas включены, SystemUI перезапускается");
    }

    private void disableOn(Endpoint endpoint) throws IOException {
        String script = buildDisableScript();
        String output = adb.exec(endpoint.host, endpoint.port, script, 10_000);
        Log.i(TAG, "Disable output: " + output.trim());
        if (!output.contains(MARKER_UMOUNT_OK)) {
            throw new IOException("Не удалось размонтировать плагин: " + firstLine(output));
        }
        publish(State.OFF, "Штатные");
        showToast("Штатные бары OneOS восстановлены, SystemUI перезапускается");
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

    static String buildEnableScript(String sourceApkPath) {
        String quotedSource = shellQuote(sourceApkPath);
        String restartCmd = buildRestartSystemUiSnippet();
        return "set -e; "
                + "SRC=" + quotedSource + "; "
                + "DST=" + shellQuote(STAGED_APK_PATH) + "; "
                + "OAT=" + shellQuote(EMPTY_OAT_DIR) + "; "
                + "TAPK=" + shellQuote(TARGET_APK_PATH) + "; "
                + "TOAT=" + shellQuote(TARGET_OAT_DIR) + "; "
                + "cp \"$SRC\" \"$DST\"; "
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

    static String buildDisableScript() {
        String restartCmd = buildRestartSystemUiSnippet();
        return "TAPK=" + shellQuote(TARGET_APK_PATH) + "; "
                + "TOAT=" + shellQuote(TARGET_OAT_DIR) + "; "
                + "run_ns() { if command -v nsenter >/dev/null 2>&1; then nsenter -t 1 -m -- \"$@\"; else \"$@\"; fi; }; "
                + "run_ns umount -l \"$TAPK\" 2>/dev/null || true; "
                + "run_ns umount -l \"$TOAT\" 2>/dev/null || true; "
                + "if run_ns grep -F \"$TAPK\" /proc/mounts >/dev/null 2>&1; then "
                + "echo " + MARKER_UMOUNT_FAIL + "; exit 1; "
                + "else echo " + MARKER_UMOUNT_OK + "; "
                + restartCmd + "; fi";
    }

    private static String buildRestartSystemUiSnippet() {
        // Avoid `pkill -f com.android.systemui` because our own shell command line contains that string.
        return "PIDS=$(pidof com.android.systemui 2>/dev/null || true); "
                + "if [ -n \"$PIDS\" ]; then kill $PIDS; "
                + "else killall com.android.systemui 2>/dev/null || true; fi";
    }

    static String shellQuote(String value) {
        return "'" + value.replace("'", "'\"'\"'") + "'";
    }

    private void publish(State state, String message) {
        Snapshot next = new Snapshot(state, message);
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
