package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * SharedPreferences keys, defaults, and IPC serialization for the custom OneOS SystemUI top and
 * bottom bar elements. Served to {@code com.android.systemui} via {@link ThemeProvider} and live
 * change broadcasts.
 */
final class SystemUiBarsConfig {
    static final String BARS_PATH = "bars";
    static final String BARS_URI_STRING = "content://" + ThemeProvider.AUTHORITY + "/" + BARS_PATH;
    static final String METHOD_GET_BARS_CONFIG = "getBarsConfig";
    static final String ACTION_CONFIG_CHANGED = "com.geely.atlaslauncher.action.SYSTEM_UI_BARS_CONFIG_CHANGED";

    // Top status bar element visibility keys
    static final String TOP_CLOCK = "sysui_bar_top_clock";
    static final String TOP_DATE = "sysui_bar_top_date";
    static final String TOP_APP_CHIP = "sysui_bar_top_app_chip";
    static final String TOP_VOLUME = "sysui_bar_top_volume";
    static final String TOP_WIFI = "sysui_bar_top_wifi";
    static final String TOP_BLUETOOTH = "sysui_bar_top_bluetooth";
    static final String TOP_NETWORK = "sysui_bar_top_network";
    static final String TOP_SETTINGS = "sysui_bar_top_settings";

    // Bottom navigation bar element visibility keys
    static final String BOTTOM_BACK = "sysui_bar_bottom_back";
    static final String BOTTOM_HOME = "sysui_bar_bottom_home";
    static final String BOTTOM_RECENTS = "sysui_bar_bottom_recents";
    static final String BOTTOM_ALL_APPS = "sysui_bar_bottom_all_apps";
    static final String BOTTOM_TEMP_LEFT = "sysui_bar_bottom_temp_left";
    static final String BOTTOM_CLIMATE = "sysui_bar_bottom_climate";
    static final String BOTTOM_TEMP_RIGHT = "sysui_bar_bottom_temp_right";
    static final String BOTTOM_VOLUME = "sysui_bar_bottom_volume";

    static final String[] ALL_KEYS = {
            TOP_CLOCK,
            TOP_DATE,
            TOP_APP_CHIP,
            TOP_VOLUME,
            TOP_WIFI,
            TOP_BLUETOOTH,
            TOP_NETWORK,
            TOP_SETTINGS,
            BOTTOM_BACK,
            BOTTOM_HOME,
            BOTTOM_RECENTS,
            BOTTOM_ALL_APPS,
            BOTTOM_TEMP_LEFT,
            BOTTOM_CLIMATE,
            BOTTOM_TEMP_RIGHT,
            BOTTOM_VOLUME
    };

    private SystemUiBarsConfig() {
    }

    static boolean isEnabled(SharedPreferences prefs, String key) {
        return prefs == null || prefs.getBoolean(key, true);
    }

    static Bundle toBundle(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        Bundle bundle = new Bundle(ALL_KEYS.length);
        for (String key : ALL_KEYS) {
            bundle.putBoolean(key, isEnabled(prefs, key));
        }
        return bundle;
    }

    static MatrixCursor toCursor(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        MatrixCursor cursor = new MatrixCursor(ALL_KEYS, 1);
        Object[] row = new Object[ALL_KEYS.length];
        for (int i = 0; i < ALL_KEYS.length; i++) {
            row[i] = isEnabled(prefs, ALL_KEYS[i]) ? 1 : 0;
        }
        cursor.addRow(row);
        return cursor;
    }

    static void notifyChanged(Context context) {
        Context app = context.getApplicationContext();
        Uri uri = Uri.parse(BARS_URI_STRING);
        app.getContentResolver().notifyChange(uri, null);
        Bundle extras = toBundle(app);
        for (String targetPkg : new String[]{"com.android.systemui", "com.ecarx.systemui.plugin"}) {
            Intent intent = new Intent(ACTION_CONFIG_CHANGED)
                    .setPackage(targetPkg)
                    .putExtras(extras);
            app.sendBroadcast(intent);
        }
    }
}
