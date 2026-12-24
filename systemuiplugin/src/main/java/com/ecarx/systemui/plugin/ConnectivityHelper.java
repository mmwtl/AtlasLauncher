package com.ecarx.systemui.plugin;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Shared Wi-Fi, Internet/whitelist probe, Hotspot, Bluetooth, and GPS state & actions for the
 * custom top status bar and its floating connectivity popups. Mirrors AtlasLauncher's proven
 * OneOS widget implementations and guards every call so {@code com.android.systemui} never crashes.
 */
final class ConnectivityHelper {
    static final String WIFI_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED";
    static final int WIFI_AP_STATE_DISABLING = 10;
    static final int WIFI_AP_STATE_DISABLED = 11;
    static final int WIFI_AP_STATE_ENABLING = 12;
    static final int WIFI_AP_STATE_ENABLED = 13;

    static final long GPS_FIX_STALE_MS = 5_000L;

    // Car head unit Bluetooth sink/HFP client profiles + standard fallback profiles
    private static final int PROFILE_A2DP_SINK = 11;
    private static final int PROFILE_HEADSET_CLIENT = 16;
    private static final int[] BT_CONNECT_PROFILES = {
            PROFILE_A2DP_SINK,
            PROFILE_HEADSET_CLIENT,
            BluetoothProfile.A2DP,
            BluetoothProfile.HEADSET
    };

    private static final String GOOGLE_204 = "https://www.google.com/generate_204";
    private static final String GITHUB_URL = "https://github.com/";
    private static final String YANDEX_URL = "https://ya.ru/";

    private static final ExecutorService PROBE_EXECUTOR = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "AtlasNetProbe");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    enum InternetState {
        UNKNOWN,
        FULL,
        LIMITED,
        OFFLINE;

        String label() {
            switch (this) {
                case FULL:
                    return "Интернет есть";
                case LIMITED:
                    return "Белые списки";
                case OFFLINE:
                    return "Без интернета";
                default:
                    return "Проверка…";
            }
        }
    }

    enum HotspotState {
        OFF,
        TURNING_ON,
        ON,
        TURNING_OFF;

        boolean isOn() {
            return this == ON;
        }

        boolean isBusy() {
            return this == TURNING_ON || this == TURNING_OFF;
        }

        String label() {
            switch (this) {
                case ON:
                    return "Включена";
                case TURNING_ON:
                    return "Включается…";
                case TURNING_OFF:
                    return "Выключается…";
                default:
                    return "Выкл";
            }
        }
    }

    static final class WifiNetworkItem {
        final String ssid;
        final int rssi;
        final int level; // 0..3
        final boolean connected;
        final boolean saved;
        final boolean secured;
        final int networkId;

        WifiNetworkItem(String ssid, int rssi, int level, boolean connected,
                        boolean saved, boolean secured, int networkId) {
            this.ssid = ssid;
            this.rssi = rssi;
            this.level = level;
            this.connected = connected;
            this.saved = saved;
            this.secured = secured;
            this.networkId = networkId;
        }
    }

    static final class BtDeviceItem {
        final BluetoothDevice device;
        final String name;
        final String address;
        final boolean connected;

        BtDeviceItem(BluetoothDevice device, String name, String address, boolean connected) {
            this.device = device;
            this.name = name;
            this.address = address;
            this.connected = connected;
        }
    }

    static final class GpsSnapshot {
        final boolean enabled;
        final boolean hasFix;
        final int usedSatellites;
        final int totalSatellites;
        final boolean hasSatelliteInfo;
        final float accuracyMeters;
        final boolean hasAccuracy;

        GpsSnapshot(boolean enabled, boolean hasFix, int usedSatellites, int totalSatellites,
                    boolean hasSatelliteInfo, float accuracyMeters, boolean hasAccuracy) {
            this.enabled = enabled;
            this.hasFix = hasFix;
            this.usedSatellites = usedSatellites;
            this.totalSatellites = totalSatellites;
            this.hasSatelliteInfo = hasSatelliteInfo;
            this.accuracyMeters = accuracyMeters;
            this.hasAccuracy = hasAccuracy;
        }

        String statusLabel() {
            if (!enabled) return "Выкл";
            return hasFix ? "Сигнал пойман" : "Поиск спутников…";
        }
    }

    // Shared GPS tracking state updated by StatusBarView
    private static volatile long lastGpsFixAt = 0L;
    private static volatile float lastGpsAccuracy = -1f;
    private static volatile int usedSatellites = 0;
    private static volatile int totalSatellites = 0;
    private static volatile boolean hasSatelliteInfo = false;
    private static volatile InternetState lastInternetState = InternetState.UNKNOWN;

    private ConnectivityHelper() {
    }

    // ---- Internet / whitelist probe (mirrors AtlasLauncher WifiAccess) ----

    static InternetState getLastInternetState() {
        return lastInternetState;
    }

    static void setLastInternetState(InternetState state) {
        lastInternetState = state != null ? state : InternetState.UNKNOWN;
    }

    static void probeInternetAsync(Network network, Consumer<InternetState> callback) {
        PROBE_EXECUTOR.execute(() -> {
            InternetState result = InternetState.OFFLINE;
            try {
                Future<Boolean> localFuture = PROBE_EXECUTOR.submit(() -> reachable(httpCode(network, YANDEX_URL)));
                boolean full = httpCode(network, GOOGLE_204) == 204 || reachable(httpCode(network, GITHUB_URL));
                boolean local = false;
                try {
                    local = Boolean.TRUE.equals(localFuture.get());
                } catch (Throwable ignored) {
                }
                result = full ? InternetState.FULL : local ? InternetState.LIMITED : InternetState.OFFLINE;
            } catch (Throwable ignored) {
            }
            InternetState finalResult = result;
            MAIN.post(() -> {
                if (callback != null) callback.accept(finalResult);
            });
        });
    }

    private static boolean reachable(int code) {
        return code >= 200 && code < 400;
    }

    private static int httpCode(Network network, String url) {
        HttpURLConnection conn = null;
        try {
            URL target = new URL(url);
            conn = (HttpURLConnection) (network != null ? network.openConnection(target) : target.openConnection());
            conn.setRequestMethod(GOOGLE_204.equals(url) ? "GET" : "HEAD");
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(3_000);
            conn.setReadTimeout(3_000);
            return conn.getResponseCode();
        } catch (IOException | RuntimeException ignored) {
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // ---- Wi-Fi ----

    @SuppressLint("MissingPermission")
    static boolean isWifiEnabled(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return wifi != null && wifi.isWifiEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static boolean setWifiEnabled(Context context, boolean enable) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return wifi != null && wifi.setWifiEnabled(enable);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "setWifiEnabled failed", t);
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static boolean isWifiConnected(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null || !wifi.isWifiEnabled()) return false;
            WifiInfo info = wifi.getConnectionInfo();
            if (info != null && info.getSupplicantState() == SupplicantState.COMPLETED) {
                return true;
            }
            ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network active = cm.getActiveNetwork();
                NetworkCapabilities caps = active == null ? null : cm.getNetworkCapabilities(active);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static String getConnectedSsid(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null || !wifi.isWifiEnabled()) return "";
            WifiInfo info = wifi.getConnectionInfo();
            if (!isWifiInfoConnected(info)) return "";
            String ssid = stripQuotes(info.getSSID());
            if (!ssid.isEmpty()) return ssid;
            return findConfiguredSsid(wifi, info.getNetworkId());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean isWifiInfoConnected(WifiInfo info) {
        if (info == null) return false;
        return info.getSupplicantState() == SupplicantState.COMPLETED
                || (info.getNetworkId() >= 0 && info.getIpAddress() != 0);
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private static String findConfiguredSsid(WifiManager wifi, int networkId) {
        if (wifi == null || networkId < 0) return "";
        try {
            List<WifiConfiguration> configured = wifi.getConfiguredNetworks();
            if (configured != null) {
                for (WifiConfiguration cfg : configured) {
                    if (cfg != null && cfg.networkId == networkId) {
                        return stripQuotes(cfg.SSID);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static int getWifiSignalLevel(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null || !wifi.isWifiEnabled()) return 0;
            WifiInfo info = wifi.getConnectionInfo();
            if (info != null && (info.getSupplicantState() == SupplicantState.COMPLETED || info.getRssi() > -127)) {
                return Math.max(1, WifiManager.calculateSignalLevel(info.getRssi(), 4));
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static void startWifiScan(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi != null && wifi.isWifiEnabled()) {
                wifi.startScan();
            }
        } catch (Throwable ignored) {
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static List<WifiNetworkItem> listWifiNetworks(Context context) {
        List<WifiNetworkItem> out = new ArrayList<>();
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null || !wifi.isWifiEnabled()) return out;

            WifiInfo current = wifi.getConnectionInfo();
            boolean hasCurrent = isWifiInfoConnected(current);
            String connectedSsid = hasCurrent ? stripQuotes(current.getSSID()) : "";
            int connectedNetId = hasCurrent ? current.getNetworkId() : -1;

            Map<String, Integer> savedBySsid = new HashMap<>();
            try {
                List<WifiConfiguration> configured = wifi.getConfiguredNetworks();
                if (configured != null) {
                    for (WifiConfiguration cfg : configured) {
                        if (cfg == null) continue;
                        String s = stripQuotes(cfg.SSID);
                        if (!s.isEmpty() && !savedBySsid.containsKey(s)) {
                            savedBySsid.put(s, cfg.networkId);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            if (connectedSsid.isEmpty() && connectedNetId >= 0) {
                for (Map.Entry<String, Integer> entry : savedBySsid.entrySet()) {
                    if (entry.getValue() != null && entry.getValue() == connectedNetId) {
                        connectedSsid = entry.getKey();
                        break;
                    }
                }
            }

            Map<String, ScanResult> strongestBySsid = new LinkedHashMap<>();
            try {
                List<ScanResult> results = wifi.getScanResults();
                if (results != null) {
                    for (ScanResult sr : results) {
                        if (sr == null || TextUtils.isEmpty(sr.SSID)) continue;
                        String s = sr.SSID.trim();
                        if (s.isEmpty()) continue;
                        ScanResult prev = strongestBySsid.get(s);
                        if (prev == null || sr.level > prev.level) {
                            strongestBySsid.put(s, sr);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            // Ensure currently connected network is always present even if scan results are empty/restricted.
            if (!connectedSsid.isEmpty() && !strongestBySsid.containsKey(connectedSsid)) {
                int rssi = current != null ? current.getRssi() : -60;
                int lvl = Math.max(1, WifiManager.calculateSignalLevel(rssi, 4));
                out.add(new WifiNetworkItem(connectedSsid, rssi, lvl, true, true, true, connectedNetId));
            }

            for (Map.Entry<String, ScanResult> entry : strongestBySsid.entrySet()) {
                String ssid = entry.getKey();
                ScanResult sr = entry.getValue();
                Integer savedId = savedBySsid.get(ssid);
                boolean isConnected = (!connectedSsid.isEmpty() && connectedSsid.equals(ssid))
                        || (connectedNetId >= 0 && savedId != null && savedId == connectedNetId);
                int netId = savedId != null ? savedId : (isConnected ? connectedNetId : -1);
                boolean secured = isSecuredCapabilities(sr.capabilities);
                int lvl = Math.max(1, WifiManager.calculateSignalLevel(sr.level, 4));
                out.add(new WifiNetworkItem(ssid, sr.level, lvl, isConnected, netId >= 0, secured, netId));
            }

            // If scan results are restricted (e.g. off-car preview), still show saved networks.
            if (strongestBySsid.isEmpty()) {
                for (Map.Entry<String, Integer> entry : savedBySsid.entrySet()) {
                    String ssid = entry.getKey();
                    if (ssid.equals(connectedSsid)) continue;
                    out.add(new WifiNetworkItem(ssid, -100, 1, false, true, true, entry.getValue()));
                }
            }

            Collections.sort(out, (a, b) -> {
                if (a.connected != b.connected) return a.connected ? -1 : 1;
                if (a.saved != b.saved) return a.saved ? -1 : 1;
                return Integer.compare(b.rssi, a.rssi);
            });
            if (out.size() > 16) {
                return new ArrayList<>(out.subList(0, 16));
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "listWifiNetworks failed", t);
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    static boolean disconnectWifiNetwork(Context context, int networkId) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return false;
            boolean ok = false;
            if (networkId >= 0) {
                ok = wifi.disableNetwork(networkId);
            }
            if (wifi.disconnect()) {
                ok = true;
            }
            return ok;
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "disconnectWifiNetwork failed", t);
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static boolean connectSavedNetwork(Context context, int networkId) {
        if (networkId < 0) return false;
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return false;
            try {
                Class<?> listenerClass = Class.forName("android.net.wifi.WifiManager$ActionListener");
                Method connect = WifiManager.class.getMethod("connect", int.class, listenerClass);
                connect.invoke(wifi, networkId, null);
                return true;
            } catch (Throwable ignored) {
            }
            boolean enabled = wifi.enableNetwork(networkId, true);
            wifi.reconnect();
            return enabled;
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "connectSavedNetwork failed", t);
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static boolean connectOpenNetwork(Context context, String ssid) {
        if (TextUtils.isEmpty(ssid)) return false;
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return false;
            WifiConfiguration cfg = new WifiConfiguration();
            cfg.SSID = "\"" + ssid + "\"";
            cfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            int netId = wifi.addNetwork(cfg);
            if (netId >= 0) {
                return connectSavedNetwork(context, netId);
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "connectOpenNetwork failed", t);
        }
        return false;
    }

    private static boolean isSecuredCapabilities(String caps) {
        if (caps == null) return false;
        String u = caps.toUpperCase(Locale.ROOT);
        return u.contains("WPA") || u.contains("WEP") || u.contains("EAP") || u.contains("SAE");
    }

    private static String stripQuotes(String ssid) {
        if (ssid == null || "<unknown ssid>".equals(ssid)) return "";
        if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
            return ssid.substring(1, ssid.length() - 1).trim();
        }
        return ssid.trim();
    }

    // ---- Hotspot (mirrors AtlasLauncher BuiltInWidgets) ----

    static HotspotState readHotspotState(Context context) {
        try {
            Intent ap = context.registerReceiver(null, new IntentFilter(WIFI_AP_STATE_CHANGED));
            int state = ap == null ? 0 : ap.getIntExtra("wifi_state", 0);
            if (state == 0) {
                WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wifi != null) {
                    Object res = WifiManager.class.getMethod("getWifiApState").invoke(wifi);
                    if (res instanceof Integer) state = (Integer) res;
                }
            }
            if (state == WIFI_AP_STATE_ENABLED) return HotspotState.ON;
            if (state == WIFI_AP_STATE_ENABLING) return HotspotState.TURNING_ON;
            if (state == WIFI_AP_STATE_DISABLING) return HotspotState.TURNING_OFF;
        } catch (Throwable ignored) {
        }
        return HotspotState.OFF;
    }

    static String readHotspotSsid(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return "";
            try {
                Object softAp = WifiManager.class.getMethod("getSoftApConfiguration").invoke(wifi);
                if (softAp != null) {
                    Object ssid = softAp.getClass().getMethod("getSsid").invoke(softAp);
                    if (ssid instanceof String) return (String) ssid;
                }
            } catch (Throwable ignored) {
            }
            try {
                Object cfg = WifiManager.class.getMethod("getWifiApConfiguration").invoke(wifi);
                if (cfg != null) {
                    Object ssid = cfg.getClass().getField("SSID").get(cfg);
                    if (ssid instanceof String) return stripQuotes((String) ssid);
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    // OneOS exposes WifiConfiguration.preSharedKey. Read a fresh config before writing
    // so a password change leaves the SSID, band and security mode untouched.
    private static WifiConfiguration hotspotConfig(WifiManager wifi) throws ReflectiveOperationException {
        return (WifiConfiguration) WifiManager.class.getMethod("getWifiApConfiguration").invoke(wifi);
    }

    static String hotspotPassword(Context context) {
        try {
            WifiConfiguration config = hotspotConfig(context.getSystemService(WifiManager.class));
            if (config == null) return null;
            if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.NONE)) return "";
            return config.preSharedKey;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    static boolean changeHotspotPassword(Context context, String password, Runnable onRestartFailure) {
        HotspotState state = readHotspotState(context);
        if (state.isBusy()) return false;
        try {
            WifiManager wifi = context.getSystemService(WifiManager.class);
            WifiConfiguration config = hotspotConfig(wifi);
            if (config == null) return false;
            if (config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.NONE)) {
                config.allowedKeyManagement.clear();
                config.allowedKeyManagement.set(4); // OneOS WPA2_PSK
            }
            config.preSharedKey = password;
            if (!Boolean.TRUE.equals(WifiManager.class.getMethod("setWifiApConfiguration", WifiConfiguration.class)
                    .invoke(wifi, config)) || !password.equals(hotspotPassword(context))) return false;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
        if (state.isOn()) restartHotspot(context, onRestartFailure);
        return true;
    }

    private static void restartHotspot(Context context, Runnable onFailure) {
        setHotspotEnabled(context, false, onFailure);
        MAIN.postDelayed(() -> setHotspotEnabled(context, true, onFailure), 800L);
    }

    /** Returns true if SoftAP is configured for 5 GHz, false for 2.4 GHz. */
    static boolean isHotspotBand5Ghz(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return false;
            try {
                Object softAp = WifiManager.class.getMethod("getSoftApConfiguration").invoke(wifi);
                if (softAp != null) {
                    Object band = softAp.getClass().getMethod("getBand").invoke(softAp);
                    if (band instanceof Integer) {
                        int b = (Integer) band;
                        // SoftApConfiguration.BAND_5GHZ = 2 (1 << 1), BAND_2GHZ = 1 (1 << 0)
                        return (b & 2) != 0 && (b & 1) == 0;
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                Object cfg = WifiManager.class.getMethod("getWifiApConfiguration").invoke(wifi);
                if (cfg != null) {
                    int apBand = cfg.getClass().getField("apBand").getInt(cfg);
                    return apBand == 1;
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Sets SoftAP band (2.4 GHz or 5 GHz). Restarts tethering if hotspot is currently on. */
    static boolean setHotspotBand5Ghz(Context context, boolean use5Ghz, boolean restartIfOn, Runnable onRestartFailure) {
        boolean updated = false;
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return false;
            try {
                Object softAp = WifiManager.class.getMethod("getSoftApConfiguration").invoke(wifi);
                if (softAp != null) {
                    Class<?> cfgClass = Class.forName("android.net.wifi.SoftApConfiguration");
                    Class<?> builderClass = Class.forName("android.net.wifi.SoftApConfiguration$Builder");
                    Object builder = builderClass.getConstructor(cfgClass).newInstance(softAp);
                    // SoftApConfiguration.BAND_2GHZ = 1, BAND_5GHZ = 2
                    builderClass.getMethod("setBand", int.class).invoke(builder, use5Ghz ? 2 : 1);
                    Object nextCfg = builderClass.getMethod("build").invoke(builder);
                    Object res = WifiManager.class.getMethod("setSoftApConfiguration", cfgClass).invoke(wifi, nextCfg);
                    updated = !(res instanceof Boolean) || (Boolean) res;
                }
            } catch (Throwable t) {
                Log.e(SystemActions.TAG, "setSoftApConfiguration band failed", t);
            }
            if (!updated) {
                try {
                    Object cfg = WifiManager.class.getMethod("getWifiApConfiguration").invoke(wifi);
                    if (cfg != null) {
                        cfg.getClass().getField("apBand").setInt(cfg, use5Ghz ? 1 : 0);
                        Object res = WifiManager.class.getMethod("setWifiApConfiguration", WifiConfiguration.class)
                                .invoke(wifi, cfg);
                        updated = !(res instanceof Boolean) || (Boolean) res;
                    }
                } catch (Throwable t) {
                    Log.e(SystemActions.TAG, "setWifiApConfiguration apBand failed", t);
                }
            }
            if (updated && restartIfOn) restartHotspot(context, onRestartFailure);
        } catch (Throwable t) {
            Log.e(SystemActions.TAG, "setHotspotBand5Ghz failed", t);
        }
        return updated;
    }

    @SuppressLint("WrongConstant")
    static void setHotspotEnabled(Context context, boolean enable, Runnable onFailure) {
        try {
            Object tethering = context.getSystemService("tethering");
            if (tethering == null) {
                if (onFailure != null) onFailure.run();
                return;
            }
            Class<?> manager = Class.forName("android.net.TetheringManager");
            if (!enable) {
                manager.getMethod("stopTethering", int.class).invoke(tethering, 0 /* TETHERING_WIFI */);
                return;
            }
            Class<?> callback = Class.forName("android.net.TetheringManager$StartTetheringCallback");
            Object listener = Proxy.newProxyInstance(callback.getClassLoader(), new Class<?>[]{callback},
                    (proxy, method, args) -> {
                        if ("onTetheringFailed".equals(method.getName()) && onFailure != null) {
                            MAIN.post(onFailure);
                        }
                        return null;
                    });
            manager.getMethod("startTethering", int.class, Executor.class, callback)
                    .invoke(tethering, 0 /* TETHERING_WIFI */, (Executor) MAIN::post, listener);
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "setHotspotEnabled failed", t);
            if (onFailure != null) onFailure.run();
        }
    }

    // ---- Bluetooth ----

    @SuppressLint("MissingPermission")
    static boolean isBluetoothEnabled() {
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            return bt != null && bt.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    static boolean setBluetoothEnabled(boolean enable) {
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null) return false;
            return enable ? bt.enable() : bt.disable();
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "setBluetoothEnabled failed", t);
            return false;
        }
    }

    static boolean isDeviceConnected(BluetoothDevice device) {
        if (device == null) return false;
        try {
            Method m = BluetoothDevice.class.getMethod("isConnected");
            return Boolean.TRUE.equals(m.invoke(device));
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    static String getConnectedBluetoothName() {
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null || !bt.isEnabled()) return "";
            Set<BluetoothDevice> bonded = bt.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    if (isDeviceConnected(d)) {
                        String n = d.getName();
                        return TextUtils.isEmpty(n) ? d.getAddress() : n;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    @SuppressLint("MissingPermission")
    static boolean isPhoneConnected() {
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null || !bt.isEnabled()) return false;
            for (int profile : BT_CONNECT_PROFILES) {
                if (profile != PROFILE_HEADSET_CLIENT && profile != PROFILE_A2DP_SINK) continue;
                try {
                    if (bt.getProfileConnectionState(profile) == BluetoothAdapter.STATE_CONNECTED) return true;
                } catch (RuntimeException ignored) {
                    // Not all Android builds expose the car profiles.
                }
            }
            for (BluetoothDevice device : bt.getBondedDevices()) {
                android.bluetooth.BluetoothClass type = device.getBluetoothClass();
                if (type != null && type.getMajorDeviceClass() == android.bluetooth.BluetoothClass.Device.Major.PHONE
                        && isDeviceConnected(device)) return true;
            }
        } catch (RuntimeException ignored) {
            // Bluetooth may be shutting down.
        }
        return false;
    }

    @SuppressLint("MissingPermission")
    static boolean isAnyBluetoothConnected() {
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null || !bt.isEnabled()) return false;
            if (!getConnectedBluetoothName().isEmpty()) return true;
            for (int profile : BT_CONNECT_PROFILES) {
                try {
                    if (bt.getProfileConnectionState(profile) == BluetoothAdapter.STATE_CONNECTED) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @SuppressLint("MissingPermission")
    static List<BtDeviceItem> listBondedBluetoothDevices() {
        List<BtDeviceItem> out = new ArrayList<>();
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null || !bt.isEnabled()) return out;
            Set<BluetoothDevice> bonded = bt.getBondedDevices();
            if (bonded == null) return out;
            for (BluetoothDevice d : bonded) {
                if (d == null) continue;
                String name = d.getName();
                if (TextUtils.isEmpty(name)) name = d.getAddress();
                out.add(new BtDeviceItem(d, name, d.getAddress(), isDeviceConnected(d)));
            }
            Collections.sort(out, (a, b) -> {
                if (a.connected != b.connected) return a.connected ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            });
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "listBondedBluetoothDevices failed", t);
        }
        return out;
    }

    @SuppressLint("MissingPermission")
    static void toggleBluetoothDevice(Context context, BluetoothDevice device, boolean connect) {
        if (context == null || device == null) return;
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt == null || !bt.isEnabled()) return;
            String methodName = connect ? "connect" : "disconnect";
            for (int profile : BT_CONNECT_PROFILES) {
                try {
                    bt.getProfileProxy(context.getApplicationContext(), new BluetoothProfile.ServiceListener() {
                        @Override
                        public void onServiceConnected(int p, BluetoothProfile proxy) {
                            try {
                                Method m = proxy.getClass().getMethod(methodName, BluetoothDevice.class);
                                m.invoke(proxy, device);
                            } catch (Throwable ignored) {
                            } finally {
                                try {
                                    bt.closeProfileProxy(p, proxy);
                                } catch (Throwable ignored) {
                                }
                            }
                        }

                        @Override
                        public void onServiceDisconnected(int p) {
                        }
                    }, profile);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "toggleBluetoothDevice failed", t);
        }
    }

    // ---- GPS (mirrors AtlasLauncher BuiltInWidgets) ----

    @SuppressWarnings("deprecation")
    static boolean recordLocation(Location location) {
        if (location == null) return false;
        if (!location.isFromMockProvider() && !LocationManager.GPS_PROVIDER.equals(location.getProvider())) {
            return false;
        }
        boolean wasFresh = isGpsFixFresh();
        lastGpsFixAt = SystemClock.elapsedRealtime();
        lastGpsAccuracy = location.hasAccuracy() ? location.getAccuracy() : -1f;
        return !wasFresh;
    }

    static void recordGnssStatus(GnssStatus status) {
        if (status == null) return;
        int total = status.getSatelliteCount();
        int used = 0;
        for (int i = 0; i < total; i++) {
            if (status.usedInFix(i)) used++;
        }
        totalSatellites = total;
        usedSatellites = used;
        hasSatelliteInfo = true;
    }

    static void clearGpsFix() {
        lastGpsFixAt = 0L;
        lastGpsAccuracy = -1f;
        usedSatellites = 0;
        totalSatellites = 0;
        hasSatelliteInfo = false;
    }

    static boolean isGpsFixFresh() {
        return gpsFixRemainingMs() > 0;
    }

    static long gpsFixRemainingMs() {
        if (lastGpsFixAt == 0L) return 0L;
        long remaining = GPS_FIX_STALE_MS - (SystemClock.elapsedRealtime() - lastGpsFixAt);
        return Math.max(0L, remaining);
    }

    static boolean isGpsEnabled(Context context) {
        try {
            LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return false;
            boolean enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? lm.isLocationEnabled()
                    : lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
            return enabled && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    static boolean hasGpsFix(Context context) {
        if (isGpsFixFresh()) return true;
        try {
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
            LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return false;
            Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null) {
                long fixAtMs = last.getElapsedRealtimeNanos() / 1_000_000L;
                long ageMs = SystemClock.elapsedRealtime() - fixAtMs;
                if (ageMs >= 0 && ageMs < GPS_FIX_STALE_MS) {
                    lastGpsFixAt = fixAtMs;
                    lastGpsAccuracy = last.hasAccuracy() ? last.getAccuracy() : -1f;
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static GpsSnapshot readGpsSnapshot(Context context) {
        boolean enabled = isGpsEnabled(context);
        if (!enabled) {
            clearGpsFix();
            return new GpsSnapshot(false, false, 0, 0, false, -1f, false);
        }
        boolean fix = hasGpsFix(context);
        float acc = lastGpsAccuracy;
        return new GpsSnapshot(true, fix, usedSatellites, totalSatellites, hasSatelliteInfo, acc, acc > 0f);
    }

    @SuppressWarnings("deprecation")
    static boolean toggleGps(Context context, boolean enable) {
        try {
            if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                    == PackageManager.PERMISSION_GRANTED) {
                int mode = enable ? Settings.Secure.LOCATION_MODE_HIGH_ACCURACY : Settings.Secure.LOCATION_MODE_OFF;
                if (Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.LOCATION_MODE, mode)) {
                    if (!enable) clearGpsFix();
                    return true;
                }
            }
        } catch (Throwable t) {
            Log.w(SystemActions.TAG, "toggleGps via Settings.Secure failed", t);
        }
        SystemActions.openSettings(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        return false;
    }
}
