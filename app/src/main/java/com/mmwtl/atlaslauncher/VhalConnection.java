package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;

/** Serial access from the VHAL worker only. Keep discovered addresses out of exported settings. */
final class VhalConnection {
    static final String KEY_MODE = "telemetry_connection_mode";
    static final int AUTO = 0, ATLAS = 1, PREFACE = 2, TELNET = 3, CUSTOM = 4;
    // Try the cached Telnet address before ADB and full discovery.
    static final int CACHED_TELNET = -1;
    private static final String LAST_MODE = "last_mode", LAST_TELNET = "last_telnet";

    private static final String LAST_TELNET_HOST = "last_telnet_host";

    private final LocalAdbClient adb;
    private final LocalTelnet telnet = new LocalTelnet();
    private final SharedPreferences prefs;
    private final SharedPreferences cache;
    private String address;

    VhalConnection(Context context, SharedPreferences prefs) {
        this.prefs = prefs;
        cache = context.getSharedPreferences("vhal_connection", Context.MODE_PRIVATE);
        adb = new LocalAdbClient(context);
    }

    static int mode(SharedPreferences prefs) {
        if (prefs.contains(KEY_MODE)) return prefs.getInt(KEY_MODE, AUTO);
        if (!prefs.contains(TelemetryHub.KEY_ADB_HOST) && !prefs.contains(TelemetryHub.KEY_ADB_PORT)) return AUTO;
        String host = prefs.getString(TelemetryHub.KEY_ADB_HOST, LocalAdbClient.DEFAULT_HOST);
        int port = prefs.getInt(TelemetryHub.KEY_ADB_PORT, LocalAdbClient.DEFAULT_PORT);
        if (!LocalAdbClient.DEFAULT_HOST.equals(host)) return CUSTOM;
        if (port == LocalAdbClient.DEFAULT_PORT) return ATLAS;
        if (port == LocalAdbClient.PREFACE_PORT) return PREFACE;
        return CUSTOM;
    }

    static boolean isLocal(SharedPreferences prefs) {
        if (mode(prefs) != CUSTOM) return true;
        String host = prefs.getString(TelemetryHub.KEY_ADB_HOST, LocalAdbClient.DEFAULT_HOST);
        return LocalAdbClient.DEFAULT_HOST.equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host);
    }

    static int[] order(int mode, int last) {
        if (mode != AUTO) return new int[]{mode};
        if (last == PREFACE) return new int[]{PREFACE, ATLAS, TELNET};
        if (last == TELNET) return new int[]{CACHED_TELNET, ATLAS, PREFACE, TELNET};
        return new int[]{ATLAS, PREFACE, TELNET};
    }

    String address() {
        return address;
    }

    void close() {
        adb.close();
        telnet.close();
    }

    String exec(String command, int timeoutMs) throws IOException {
        return exec(command, timeoutMs, false);
    }

    String execLocal(String command, int timeoutMs) throws IOException {
        return exec(command, timeoutMs, true);
    }

    private String exec(String command, int timeoutMs, boolean localOnly) throws IOException {
        int mode = mode(prefs);
        int last = cache.getInt(LAST_MODE, AUTO);
        int savedPort = cache.getInt(LAST_TELNET, 0);
        String savedHost = cache.getString(LAST_TELNET_HOST, LocalAdbClient.DEFAULT_HOST);
        StringBuilder errors = new StringBuilder();
        for (int attempt : order(mode, last)) {
            boolean cachedOnly = attempt == CACHED_TELNET;
            int candidate = cachedOnly ? TELNET : attempt;
            try {
                String output;
                if (candidate == TELNET) {
                    adb.close();
                    telnet.connect(savedHost, savedPort, cachedOnly);
                    String host = telnet.host();
                    address = "Telnet " + (host.contains(":") ? "[" + host + "]" : host) + ":" + telnet.port();
                    output = telnet.exec(command, timeoutMs);
                    if (telnet.port() != savedPort || !host.equals(savedHost)) {
                        cache.edit().putInt(LAST_TELNET, telnet.port()).putString(LAST_TELNET_HOST, host).apply();
                    }
                } else {
                    telnet.close();
                    String host = LocalAdbClient.DEFAULT_HOST;
                    int port = candidate == PREFACE ? LocalAdbClient.PREFACE_PORT : LocalAdbClient.DEFAULT_PORT;
                    if (candidate == CUSTOM) {
                        host = prefs.getString(TelemetryHub.KEY_ADB_HOST, host);
                        port = prefs.getInt(TelemetryHub.KEY_ADB_PORT, port);
                    }
                    if (localOnly && !LocalAdbClient.DEFAULT_HOST.equals(host) && !"::1".equals(host)
                            && !"localhost".equalsIgnoreCase(host)) throw new IOException("Требуется локальный ADB");
                    address = "ADB " + host + ":" + port;
                    output = adb.exec(host, port, command, timeoutMs);
                }
                if (candidate != CUSTOM && last != candidate) cache.edit().putInt(LAST_MODE, candidate).apply();
                return output;
            } catch (IOException error) {
                close();
                if (cachedOnly) {
                    savedPort = 0;
                    continue;
                }
                if (errors.length() > 0) errors.append('\n');
                errors.append(candidate == TELNET ? "Telnet" : address).append(": ").append(error.getMessage());
            }
        }
        throw new IOException(errors.toString());
    }
}
