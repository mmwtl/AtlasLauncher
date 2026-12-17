package com.ecarx.systemui.plugin;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/**
 * Immutable visibility configuration for the custom top status bar and bottom navigation bar,
 * fetched from AtlasLauncher's {@code ThemeProvider} ({@code content://com.geely.atlaslauncher.theme/bars})
 * or received via {@link #ACTION_CONFIG_CHANGED} broadcast.
 */
final class BarConfig {
    static final String AUTHORITY = "com.geely.atlaslauncher.theme";
    static final Uri BARS_URI = Uri.parse("content://" + AUTHORITY + "/bars");
    static final String METHOD_GET_BARS_CONFIG = "getBarsConfig";
    static final String ACTION_CONFIG_CHANGED = "com.geely.atlaslauncher.action.SYSTEM_UI_BARS_CONFIG_CHANGED";

    static final String TOP_CLOCK = "sysui_bar_top_clock";
    static final String TOP_DATE = "sysui_bar_top_date";
    static final String TOP_APP_CHIP = "sysui_bar_top_app_chip";
    static final String TOP_VOLUME = "sysui_bar_top_volume";
    static final String TOP_WIFI = "sysui_bar_top_wifi";
    static final String TOP_BLUETOOTH = "sysui_bar_top_bluetooth";
    static final String TOP_NETWORK = "sysui_bar_top_network";
    static final String TOP_SETTINGS = "sysui_bar_top_settings";

    static final String BOTTOM_BACK = "sysui_bar_bottom_back";
    static final String BOTTOM_HOME = "sysui_bar_bottom_home";
    static final String BOTTOM_RECENTS = "sysui_bar_bottom_recents";
    static final String BOTTOM_ALL_APPS = "sysui_bar_bottom_all_apps";
    static final String BOTTOM_TEMP_LEFT = "sysui_bar_bottom_temp_left";
    static final String BOTTOM_CLIMATE = "sysui_bar_bottom_climate";
    static final String BOTTOM_TEMP_RIGHT = "sysui_bar_bottom_temp_right";
    static final String BOTTOM_VOLUME = "sysui_bar_bottom_volume";

    static final BarConfig DEFAULT = new BarConfig(
            true, true, true, true, true, true, true, true,
            true, true, true, true, true, true, true, true
    );

    final boolean topClock;
    final boolean topDate;
    final boolean topAppChip;
    final boolean topVolume;
    final boolean topWifi;
    final boolean topBluetooth;
    final boolean topNetwork;
    final boolean topSettings;

    final boolean bottomBack;
    final boolean bottomHome;
    final boolean bottomRecents;
    final boolean bottomAllApps;
    final boolean bottomTempLeft;
    final boolean bottomClimate;
    final boolean bottomTempRight;
    final boolean bottomVolume;

    BarConfig(boolean topClock, boolean topDate, boolean topAppChip, boolean topVolume,
              boolean topWifi, boolean topBluetooth, boolean topNetwork, boolean topSettings,
              boolean bottomBack, boolean bottomHome, boolean bottomRecents, boolean bottomAllApps,
              boolean bottomTempLeft, boolean bottomClimate, boolean bottomTempRight, boolean bottomVolume) {
        this.topClock = topClock;
        this.topDate = topDate;
        this.topAppChip = topAppChip;
        this.topVolume = topVolume;
        this.topWifi = topWifi;
        this.topBluetooth = topBluetooth;
        this.topNetwork = topNetwork;
        this.topSettings = topSettings;
        this.bottomBack = bottomBack;
        this.bottomHome = bottomHome;
        this.bottomRecents = bottomRecents;
        this.bottomAllApps = bottomAllApps;
        this.bottomTempLeft = bottomTempLeft;
        this.bottomClimate = bottomClimate;
        this.bottomTempRight = bottomTempRight;
        this.bottomVolume = bottomVolume;
    }

    static BarConfig fromBundle(Bundle b) {
        if (b == null) return DEFAULT;
        return new BarConfig(
                b.getBoolean(TOP_CLOCK, true),
                b.getBoolean(TOP_DATE, true),
                b.getBoolean(TOP_APP_CHIP, true),
                b.getBoolean(TOP_VOLUME, true),
                b.getBoolean(TOP_WIFI, true),
                b.getBoolean(TOP_BLUETOOTH, true),
                b.getBoolean(TOP_NETWORK, true),
                b.getBoolean(TOP_SETTINGS, true),
                b.getBoolean(BOTTOM_BACK, true),
                b.getBoolean(BOTTOM_HOME, true),
                b.getBoolean(BOTTOM_RECENTS, true),
                b.getBoolean(BOTTOM_ALL_APPS, true),
                b.getBoolean(BOTTOM_TEMP_LEFT, true),
                b.getBoolean(BOTTOM_CLIMATE, true),
                b.getBoolean(BOTTOM_TEMP_RIGHT, true),
                b.getBoolean(BOTTOM_VOLUME, true)
        );
    }

    static BarConfig load(Context context) {
        if (context == null) return DEFAULT;
        try {
            Bundle bundle = context.getContentResolver().call(BARS_URI, METHOD_GET_BARS_CONFIG, null, null);
            if (bundle != null) {
                return fromBundle(bundle);
            }
        } catch (Throwable t) {
            Log.d(SystemActions.TAG, "BarConfig call() unavailable, trying query(): " + t.getMessage());
        }
        try (Cursor c = context.getContentResolver().query(BARS_URI, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                return new BarConfig(
                        col(c, TOP_CLOCK),
                        col(c, TOP_DATE),
                        col(c, TOP_APP_CHIP),
                        col(c, TOP_VOLUME),
                        col(c, TOP_WIFI),
                        col(c, TOP_BLUETOOTH),
                        col(c, TOP_NETWORK),
                        col(c, TOP_SETTINGS),
                        col(c, BOTTOM_BACK),
                        col(c, BOTTOM_HOME),
                        col(c, BOTTOM_RECENTS),
                        col(c, BOTTOM_ALL_APPS),
                        col(c, BOTTOM_TEMP_LEFT),
                        col(c, BOTTOM_CLIMATE),
                        col(c, BOTTOM_TEMP_RIGHT),
                        col(c, BOTTOM_VOLUME)
                );
            }
        } catch (Throwable t) {
            Log.d(SystemActions.TAG, "BarConfig query() unavailable, using defaults: " + t.getMessage());
        }
        return DEFAULT;
    }

    private static boolean col(Cursor c, String name) {
        int idx = c.getColumnIndex(name);
        return idx < 0 || c.getInt(idx) != 0;
    }
}
