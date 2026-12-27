package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.LauncherTrace;
import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.BarOptions.Backdrop;
import com.mmwtl.bars.BarOrder;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * SharedPreferences keys, defaults, and IPC serialization for the custom OneOS SystemUI top and
 * bottom bar elements. Served to {@code com.android.systemui} (and debug preview overlay) via
 * {@link ThemeProvider} and live change broadcasts.
 */
final class SystemUiBarsConfig {
    static final String BARS_PATH = "bars";
    static final String BARS_URI_STRING = "content://" + ThemeProvider.AUTHORITY + "/" + BARS_PATH;
    static final String METHOD_GET_BARS_CONFIG = "getBarsConfig";
    static final String ACTION_CONFIG_CHANGED = "com.geely.atlaslauncher.action.SYSTEM_UI_BARS_CONFIG_CHANGED";
    static final String ACTION_HOME_VISIBILITY_CHANGED = "com.geely.atlaslauncher.action.SYSTEM_UI_HOME_VISIBILITY_CHANGED";
    static final String EXTRA_ON_HOME = "on_home";

    private static volatile boolean homeVisible;

    // Top status bar element visibility keys
    static final String TOP_CLOCK = "sysui_bar_top_clock";
    static final String TOP_DATE = "sysui_bar_top_date";
    static final String TOP_HIDE_APP_ON_HOME = "sysui_bar_top_hide_app_on_home";
    static final String TOP_HIDE_MEDIA_ON_HOME = "sysui_bar_top_hide_media_on_home";
    static final String TOP_KEEP_SPACE = "sysui_bar_top_keep_space";
    static final String TOP_HIDE_CLOCK_ON_HOME = "sysui_bar_top_hide_clock_on_home";
    static final String TOP_APP_CHIP = "sysui_bar_top_app_chip";
    static final String MEDIA_COVER = "sysui_bar_media_cover";
    static final String MEDIA_TWO_LINES = "sysui_bar_media_two_lines";
    static final String MEDIA_CENTER = "sysui_bar_media_center";
    static final String MEDIA_MARQUEE = "sysui_bar_media_marquee";
    static final String MEDIA_TEXT_PCT = "sysui_bar_media_text_pct";
    static final String TOP_MEDIA = "sysui_bar_top_media";
    static final String TOP_CARPLAY = "sysui_bar_top_carplay";
    static final String CARPLAY_USB_AUTO = "sysui_bar_carplay_usb_auto";
    static final String TOP_ANDROID_AUTO = "sysui_bar_top_android_auto";
    static final String TOP_VOLUME = "sysui_bar_top_volume";
    static final String TOP_WPC = "sysui_bar_top_wpc";
    static final String TOP_USB = "sysui_bar_top_usb";
    static final String TOP_GPS = "sysui_bar_top_gps";
    static final String TOP_HOTSPOT = "sysui_bar_top_hotspot";
    static final String TOP_WIFI = "sysui_bar_top_wifi";
    static final String TOP_BLUETOOTH = "sysui_bar_top_bluetooth";
    static final String TOP_NETWORK = "sysui_bar_top_network";
    static final String TOP_SETTINGS = "sysui_bar_top_settings";

    // Bottom navigation bar element visibility keys
    static final String BOTTOM_BACK = "sysui_bar_bottom_back";
    static final String BOTTOM_HOME = "sysui_bar_bottom_home";
    static final String BOTTOM_RECENTS = "sysui_bar_bottom_recents";
    static final String BOTTOM_ALL_APPS = "sysui_bar_bottom_all_apps";
    static final String BOTTOM_CAR_SETTINGS = "sysui_bar_bottom_car_settings";
    static final String BOTTOM_TEMP_LEFT = "sysui_bar_bottom_temp_left";
    static final String BOTTOM_CLIMATE = "sysui_bar_bottom_climate";
    static final String BOTTOM_TEMP_RIGHT = "sysui_bar_bottom_temp_right";
    static final String BOTTOM_VOLUME = "sysui_bar_bottom_volume";
    static final String BOTTOM_VOLUME_COMPACT = "sysui_bar_bottom_volume_compact";
    static final String BOTTOM_SHORTCUT_NAV = "sysui_bar_bottom_shortcut_nav";
    static final String BOTTOM_SHORTCUT_MUSIC = "sysui_bar_bottom_shortcut_music";
    static final String BOTTOM_SHORTCUT_CUSTOM = "sysui_bar_bottom_shortcut_custom";
    static final String BOTTOM_SHORTCUT_CUSTOM2 = "sysui_bar_bottom_shortcut_custom2";
    static final String BOTTOM_SHORTCUT_CUSTOM3 = "sysui_bar_bottom_shortcut_custom3";
    static final String BOTTOM_SHORTCUTS_MONOCHROME = "sysui_bar_bottom_shortcuts_monochrome";

    // Custom target keys (empty = default/unset; otherwise app:<component> or shortcut:<json>)
    static final String BOTTOM_ALL_APPS_TARGET = "sysui_bar_bottom_all_apps_target";
    static final String BOTTOM_CLIMATE_TARGET = "sysui_bar_bottom_climate_target";
    static final String BOTTOM_SHORTCUT_NAV_TARGET = "sysui_bar_bottom_shortcut_nav_target";
    static final String BOTTOM_SHORTCUT_MUSIC_TARGET = "sysui_bar_bottom_shortcut_music_target";
    static final String BOTTOM_SHORTCUT_CUSTOM_TARGET = "sysui_bar_bottom_shortcut_custom_target";
    static final String BOTTOM_SHORTCUT_CUSTOM2_TARGET = "sysui_bar_bottom_shortcut_custom2_target";
    static final String BOTTOM_SHORTCUT_CUSTOM3_TARGET = "sysui_bar_bottom_shortcut_custom3_target";

    // Monochrome icon IDs for bottom shortcut slots
    static final String BOTTOM_SHORTCUT_NAV_ICON = "sysui_bar_bottom_shortcut_nav_icon";
    static final String BOTTOM_SHORTCUT_MUSIC_ICON = "sysui_bar_bottom_shortcut_music_icon";
    static final String BOTTOM_SHORTCUT_CUSTOM_ICON = "sysui_bar_bottom_shortcut_custom_icon";
    static final String BOTTOM_SHORTCUT_CUSTOM2_ICON = "sysui_bar_bottom_shortcut_custom2_icon";
    static final String BOTTOM_SHORTCUT_CUSTOM3_ICON = "sysui_bar_bottom_shortcut_custom3_icon";

    // Element order keys (comma-separated element IDs)
    static final String TOP_ORDER = "sysui_bar_top_order";
    static final String BOTTOM_ORDER = "sysui_bar_bottom_order";

    static final String[] DEFAULT_TOP_ORDER = {
            "clock", "date", "app_chip", "media",
            "carplay", "android_auto",
            "volume", "wpc", "usb", "gps", "hotspot", "wifi", "bluetooth", "network", "settings",
            BarOptions.TEMPERATURE, BarOptions.HEATING, BarOptions.FUEL
    };

    static final String[] DEFAULT_BOTTOM_ORDER = {
            "back", "home", "recents", "all_apps", "car_settings",
            "shortcut_nav", "shortcut_music", "shortcut_custom", "shortcut_custom2", "shortcut_custom3",
            "temp_left", "climate", "temp_right", "volume"
    };

    // Opt-in autostart state (stored in HomeActivity.PREFS; not sent to SystemUI plugin)
    static final String FORCE_LAUNCHER3 = "sysui_bar_force_launcher3";
    static final String AUTO_ENABLE = "sysui_bar_auto_enable";
    static final String AUTO_STRIKES = "sysui_bar_auto_strikes";
    static final String AUTO_DISABLED_REASON = "sysui_bar_auto_disabled_reason";

    // Bar height keys (in dp; on OneOS 160 dpi, 1 dp == 1 px)
    static final String TOP_HEIGHT_DP = "sysui_bar_top_height_dp";
    static final String BOTTOM_HEIGHT_DP = "sysui_bar_bottom_height_dp";
    static final int DEFAULT_TOP_HEIGHT_DP = 96;
    static final int DEFAULT_BOTTOM_HEIGHT_DP = 120;
    static final int[] TOP_HEIGHT_PRESETS = {64, 72, 84, 96};
    static final int[] BOTTOM_HEIGHT_PRESETS = {80, 96, 108, 120};

    // Content scale inside top/bottom bars (percentage, independent of bar height)
    static final String TOP_SCALE_PCT = "sysui_bar_top_scale_pct";
    static final String BOTTOM_FIXED = "sysui_bar_bottom_fixed";
    static final String AUTO_INSET = "sysui_bar_auto_inset";
    static final String TOP_TRANSPARENCY = "sysui_bar_top_transparency";
    static final String BOTTOM_TRANSPARENCY = "sysui_bar_bottom_transparency";
    static final String TOP_THEME = "sysui_bar_top_theme";
    static final String BOTTOM_THEME = "sysui_bar_bottom_theme";
    static final int THEME_ATLAS = 1;
    static final String BOTTOM_HANDLE_STYLE = "sysui_bar_bottom_handle_style";
    static final int HANDLE_LINE = 0;
    static final int HANDLE_THIN = 1;
    static final int HANDLE_DOT = 2;
    static final int HANDLE_HIDDEN = 3;
    static final String BOTTOM_HIDE_MODE = "sysui_bar_bottom_hide_mode";
    static final String BOTTOM_HIDE_APPS = "sysui_bar_bottom_hide_apps";
    /** Collapse dock only in packages listed in {@link #BOTTOM_HIDE_APPS} (empty = off). */
    static final int HIDE_SELECTED = 0;
    /** Collapse dock in all apps (including newly installed ones) except {@link #BOTTOM_HIDE_APPS}. */
    static final int HIDE_ALL_APPS = 1;
    static final String COL_DAY_SURFACE = "color_day_surface";
    static final String COL_DAY_TEXT = "color_day_text";
    static final String COL_DAY_ACCENT = "color_day_accent";
    static final String COL_DAY_MUTED = "color_day_muted";
    static final String COL_NIGHT_SURFACE = "color_night_surface";
    static final String COL_NIGHT_TEXT = "color_night_text";
    static final String COL_NIGHT_ACCENT = "color_night_accent";
    static final String COL_NIGHT_MUTED = "color_night_muted";
    static final String EDGE_TO_EDGE = "sysui_bar_edge_to_edge";
    static final String BOTTOM_SCALE_PCT = "sysui_bar_bottom_scale_pct";
    static final int DEFAULT_SCALE_PCT = 100;
    static final int MIN_SCALE_PCT = 75;
    static final int MAX_SCALE_PCT = 150;
    static final int SCALE_STEP_PCT = 5;

    static final String[] BOOL_KEYS = {
            LauncherTrace.EMULATE, LauncherTrace.LOG,
            Backdrop.TIME.enabled, Backdrop.DATE.enabled, Backdrop.TEMP.enabled, Backdrop.CONNECTIONS.enabled, Backdrop.PROJECTION.enabled,
            BarOptions.FUEL_BACKGROUND, BarOptions.FUEL_ICON,
            BarOptions.FUEL_ONLY, BarOptions.TEMP_STACK, BarOptions.TEMP_ICONS, BarOptions.TIME_STACK, BarOptions.vehicle(BarOptions.FUEL),
            BarOptions.GPS_COUNT, BarOptions.WPC_PIN, BarOptions.SPACES, BarOptions.HEAT_STACK, BarOptions.HEAT_BACKGROUND, BarOptions.ONLINE_APP_ICON,
            BarOptions.vehicle(BarOptions.TEMPERATURE), BarOptions.vehicle(BarOptions.HEATING),
            BarOptions.vehicle("ambient"), BarOptions.vehicle("indoor"), BarOptions.vehicle("front_air"),
            BarOptions.vehicle("windshield"), BarOptions.vehicle("rear_heat"), BarOptions.vehicle("wheel_heat"),
            BarOptions.vehicle("driver_heat"), BarOptions.vehicle("passenger_heat"),
            BarOptions.vehicle("rear_left_heat"), BarOptions.vehicle("rear_right_heat"),
            TOP_CLOCK,
            TOP_DATE,
            TOP_HIDE_CLOCK_ON_HOME,
            TOP_HIDE_APP_ON_HOME,
            TOP_HIDE_MEDIA_ON_HOME,
            TOP_KEEP_SPACE,
            TOP_APP_CHIP,
            TOP_MEDIA, MEDIA_COVER, MEDIA_TWO_LINES, MEDIA_CENTER, MEDIA_MARQUEE,
            TOP_CARPLAY, CARPLAY_USB_AUTO, BarOptions.AA_NO_UI, BarOptions.AA_BT_AUTO,
            TOP_ANDROID_AUTO,
            TOP_VOLUME,
            TOP_WPC,
            TOP_USB,
            TOP_GPS,
            TOP_HOTSPOT,
            TOP_WIFI,
            TOP_BLUETOOTH,
            TOP_NETWORK,
            TOP_SETTINGS,
            BOTTOM_BACK,
            BOTTOM_HOME,
            BOTTOM_RECENTS,
            BOTTOM_ALL_APPS,
            BOTTOM_CAR_SETTINGS,
            BOTTOM_TEMP_LEFT,
            BOTTOM_CLIMATE,
            BOTTOM_TEMP_RIGHT,
            BOTTOM_VOLUME,
            BOTTOM_VOLUME_COMPACT,
            BOTTOM_SHORTCUT_NAV,
            BOTTOM_SHORTCUT_MUSIC,
            BOTTOM_SHORTCUT_CUSTOM,
            BOTTOM_SHORTCUT_CUSTOM2,
            BOTTOM_SHORTCUT_CUSTOM3,
            BOTTOM_SHORTCUTS_MONOCHROME,
            AUTO_INSET
    };

    static final String[] STRING_KEYS = {
            BarOptions.AA_BT_PHONE, BarOptions.HEAT_ORDER, BarOptions.HEAT_ROWS,
            BarOptions.icon("back"), BarOptions.icon("home"), BarOptions.icon("recents"),
            BarOptions.icon("all_apps"), BarOptions.icon("car_settings"), BarOptions.icon("climate"),
            BOTTOM_ALL_APPS_TARGET,
            BOTTOM_CLIMATE_TARGET,
            BOTTOM_SHORTCUT_NAV_TARGET,
            BOTTOM_SHORTCUT_MUSIC_TARGET,
            BOTTOM_SHORTCUT_CUSTOM_TARGET,
            BOTTOM_SHORTCUT_CUSTOM2_TARGET,
            BOTTOM_SHORTCUT_CUSTOM3_TARGET,
            BOTTOM_SHORTCUT_NAV_ICON,
            BOTTOM_SHORTCUT_MUSIC_ICON,
            BOTTOM_SHORTCUT_CUSTOM_ICON,
            BOTTOM_SHORTCUT_CUSTOM2_ICON,
            BOTTOM_SHORTCUT_CUSTOM3_ICON,
            BarOrder.TOP_WIDTHS, BarOrder.BOTTOM_WIDTHS,
            TOP_ORDER,
            BOTTOM_ORDER,
            BOTTOM_HIDE_APPS
    };

    static final String[] INT_KEYS = {
            BarOptions.CLOCK_TEXT, BarOptions.DATE_TEXT, BarOptions.TEMP_TEXT, BarOptions.FUEL_TEXT,
            BarOptions.FUEL_COLOR, BarOptions.HEAT_COLOR, BarOptions.HEAT_ICONS, BarOptions.HEAT_LAYOUT, BarOptions.TIME_ALIGN, BarOptions.ROUNDING, BarOptions.TEXT, BarOptions.COLORS, BarOptions.MEDIA_COLOR, BarOptions.MEDIA_ICON, BarOptions.MEDIA_TRANSPARENCY,
            Backdrop.TIME.transparency, Backdrop.DATE.transparency, Backdrop.TEMP.transparency, Backdrop.CONNECTIONS.transparency,
            Backdrop.PROJECTION.transparency, Backdrop.FUEL.transparency, Backdrop.HEATING.transparency,
            BarOptions.ZONES, BarOptions.BOTTOM_TEMP_STYLE, BarOptions.BOTTOM_TEMP_SPACING,
            BarOptions.HIDE_DELAY, BarOptions.GLASS,
            TOP_HEIGHT_DP,
            BOTTOM_HEIGHT_DP,
            MEDIA_TEXT_PCT, TOP_SCALE_PCT,
            BOTTOM_SCALE_PCT, TOP_THEME, BOTTOM_THEME, TOP_TRANSPARENCY, BOTTOM_TRANSPARENCY,
            BOTTOM_HANDLE_STYLE,
            BOTTOM_HIDE_MODE
    };

    private static final String[] EXTRA_COLUMNS = {
            ThemeProvider.COL_COLOR_SURFACE,
            ThemeProvider.COL_COLOR_TEXT_PRIMARY,
            ThemeProvider.COL_COLOR_TEXT_SECONDARY,
            COL_DAY_SURFACE,
            COL_DAY_TEXT,
            COL_DAY_MUTED,
            COL_NIGHT_SURFACE,
            COL_NIGHT_TEXT,
            COL_NIGHT_MUTED,
            ThemeProvider.COL_THEME_MODE, COL_DAY_ACCENT, COL_NIGHT_ACCENT, BOTTOM_FIXED,
            BarOptions.FUEL_MULTIPLIER, BarOptions.FUEL_OFFSET
    };

    private static final String[] CURSOR_COLUMNS;
    static {
        int base = BOOL_KEYS.length + STRING_KEYS.length + INT_KEYS.length;
        CURSOR_COLUMNS = new String[base + EXTRA_COLUMNS.length];
        System.arraycopy(BOOL_KEYS, 0, CURSOR_COLUMNS, 0, BOOL_KEYS.length);
        System.arraycopy(STRING_KEYS, 0, CURSOR_COLUMNS, BOOL_KEYS.length, STRING_KEYS.length);
        System.arraycopy(INT_KEYS, 0, CURSOR_COLUMNS, BOOL_KEYS.length + STRING_KEYS.length, INT_KEYS.length);
        System.arraycopy(EXTRA_COLUMNS, 0, CURSOR_COLUMNS, base, EXTRA_COLUMNS.length);
    }

    private SystemUiBarsConfig() {
    }

    static boolean defaultBool(String key) {
        if (LauncherTrace.EMULATE.equals(key) || LauncherTrace.LOG.equals(key)) return false;
        if (Backdrop.TIME.enabled.equals(key) || Backdrop.DATE.enabled.equals(key) || Backdrop.TEMP.enabled.equals(key)
                || Backdrop.CONNECTIONS.enabled.equals(key) || Backdrop.PROJECTION.enabled.equals(key)) return false;
        if (BarOptions.FUEL_ICON.equals(key) || BarOptions.FUEL_ONLY.equals(key) || BarOptions.TIME_STACK.equals(key) || BarOptions.TEMP_STACK.equals(key)
                || BarOptions.vehicle(BarOptions.FUEL).equals(key)) return false;
        if (BarOptions.vehicle(BarOptions.TEMPERATURE).equals(key)
                || BarOptions.vehicle(BarOptions.HEATING).equals(key) || BarOptions.HEAT_STACK.equals(key)
                || BarOptions.HEAT_BACKGROUND.equals(key)) return false;
        return !(BarOptions.ONLINE_APP_ICON.equals(key) || BarOptions.WPC_PIN.equals(key) || BarOptions.GPS_COUNT.equals(key) || BarOptions.SPACES.equals(key) || MEDIA_COVER.equals(key) || MEDIA_TWO_LINES.equals(key) || MEDIA_CENTER.equals(key)
                || MEDIA_MARQUEE.equals(key) || CARPLAY_USB_AUTO.equals(key) || BarOptions.AA_NO_UI.equals(key) || BarOptions.AA_BT_AUTO.equals(key)
                || TOP_HIDE_CLOCK_ON_HOME.equals(key)
                || TOP_HIDE_APP_ON_HOME.equals(key)
                || TOP_HIDE_MEDIA_ON_HOME.equals(key)
                || BOTTOM_TEMP_RIGHT.equals(key)
                || BOTTOM_VOLUME_COMPACT.equals(key)
                || BOTTOM_SHORTCUT_NAV.equals(key)
                || BOTTOM_SHORTCUT_MUSIC.equals(key)
                || BOTTOM_SHORTCUT_CUSTOM.equals(key)
                || BOTTOM_SHORTCUT_CUSTOM2.equals(key)
                || BOTTOM_SHORTCUT_CUSTOM3.equals(key)
                || BOTTOM_SHORTCUTS_MONOCHROME.equals(key));
    }

    static String defaultShortcutIcon(String iconKey) {
        if (BOTTOM_SHORTCUT_NAV_ICON.equals(iconKey)) return "nav";
        if (BOTTOM_SHORTCUT_MUSIC_ICON.equals(iconKey)) return "music";
        if (BOTTOM_SHORTCUT_CUSTOM2_ICON.equals(iconKey)) return "phone";
        if (BOTTOM_SHORTCUT_CUSTOM3_ICON.equals(iconKey)) return "camera";
        return "star";
    }

    static String getShortcutIcon(SharedPreferences prefs, String iconKey) {
        String def = defaultShortcutIcon(iconKey);
        String raw = prefs == null ? "" : prefs.getString(iconKey, "");
        return BarShortcutIcons.normalize(raw, def);
    }

    // Before grouping, each indicator had its own position and was off by default.
    static synchronized void migrateVehicleGroups(SharedPreferences prefs) {
        if (prefs.contains(BarOptions.vehicle(BarOptions.TEMPERATURE))
                && prefs.contains(BarOptions.vehicle(BarOptions.HEATING))) return;
        SharedPreferences.Editor editor = prefs.edit();
        List<String> order = new java.util.ArrayList<>(java.util.Arrays.asList(prefs.getString(TOP_ORDER, "").split(",")));
        for (String group : new String[]{BarOptions.TEMPERATURE, BarOptions.HEATING}) {
            String master = BarOptions.vehicle(group);
            if (prefs.contains(master)) continue;
            int first = -1;
            int active = -1;
            boolean enabled = false;
            for (int i = 0; i < BarOptions.VEHICLE.length; i++) {
                if (!group.equals(BarOptions.group(i))) continue;
                String id = BarOptions.VEHICLE[i];
                boolean selected = prefs.getBoolean(BarOptions.vehicle(id), false);
                enabled |= selected;
                int index = order.indexOf(id);
                if (index < 0) continue;
                if (first < 0 || index < first) first = index;
                if (selected && (active < 0 || index < active)) active = index;
            }
            if (first >= 0) order.set(active >= 0 ? active : first, group);
            editor.putBoolean(master, enabled);
            for (int i = 0; i < BarOptions.VEHICLE.length; i++) {
                if (!group.equals(BarOptions.group(i))) continue;
                String key = BarOptions.vehicle(BarOptions.VEHICLE[i]);
                editor.putBoolean(key, !enabled || prefs.getBoolean(key, false));
            }
        }
        order.removeAll(java.util.Arrays.asList(BarOptions.VEHICLE));
        if (order.contains(BarOptions.TEMPERATURE) || order.contains(BarOptions.HEATING)) {
            editor.putString(TOP_ORDER, serializeOrder(order));
        }
        editor.apply();
    }

    static List<String> getOrder(SharedPreferences prefs, String key, String[] defaults) {
        String raw = prefs == null ? "" : prefs.getString(key, "");
        return BarOrder.parse(raw, defaults);
    }

    static String serializeOrder(List<String> order) {
        if (order == null || order.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        return sb.toString();
    }

    static int defaultInt(String key) {
        if (BarOptions.TIME_ALIGN.equals(key)) return 1;
        if (BarOptions.ROUNDING.equals(key)) return BarOptions.DEFAULT_ROUNDING;
        if (BarOptions.CLOCK_TEXT.equals(key) || BarOptions.DATE_TEXT.equals(key)
                || BarOptions.TEMP_TEXT.equals(key) || BarOptions.FUEL_TEXT.equals(key) || BarOptions.TEXT.equals(key)
                || BarOptions.ZONES.equals(key) || BarOptions.BOTTOM_TEMP_SPACING.equals(key)) return 100;
        if (BarOptions.MEDIA_TRANSPARENCY.equals(key) || Backdrop.HEATING.transparency.equals(key)) return 85;
        if (Backdrop.TIME.transparency.equals(key) || Backdrop.DATE.transparency.equals(key) || Backdrop.TEMP.transparency.equals(key)
                || Backdrop.CONNECTIONS.transparency.equals(key) || Backdrop.PROJECTION.transparency.equals(key)) return 35;
        if (TOP_TRANSPARENCY.equals(key) || BOTTOM_TRANSPARENCY.equals(key)) return 60;
        if (TOP_HEIGHT_DP.equals(key)) return DEFAULT_TOP_HEIGHT_DP;
        if (BOTTOM_HEIGHT_DP.equals(key)) return DEFAULT_BOTTOM_HEIGHT_DP;
        if (MEDIA_TEXT_PCT.equals(key) || TOP_SCALE_PCT.equals(key) || BOTTOM_SCALE_PCT.equals(key)) return DEFAULT_SCALE_PCT;
        return 0;
    }

    static int clampTopHeightDp(int dp) {
        return Math.max(56, Math.min(120, dp));
    }

    static int clampBottomHeightDp(int dp) {
        return Math.max(72, Math.min(152, dp));
    }

    static int clampScalePct(int pct) {
        return Math.max(75, Math.min(150, pct));
    }

    static int clampHandleStyle(int style) {
        return style >= HANDLE_LINE && style <= HANDLE_HIDDEN ? style : HANDLE_LINE;
    }

    static int clampHideMode(int mode) {
        return mode == HIDE_ALL_APPS ? HIDE_ALL_APPS : HIDE_SELECTED;
    }

    static Set<String> parsePackageSet(String raw) {
        Set<String> result = new LinkedHashSet<>();
        if (raw == null || raw.isEmpty()) return result;
        for (String token : raw.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return result;
    }

    static String serializePackageSet(Collection<String> packages) {
        if (packages == null || packages.isEmpty()) return "";
        TreeSet<String> sorted = new TreeSet<>();
        for (String pkg : packages) {
            if (pkg == null) continue;
            String trimmed = pkg.trim();
            if (!trimmed.isEmpty()) sorted.add(trimmed);
        }
        StringBuilder sb = new StringBuilder();
        for (String pkg : sorted) {
            if (sb.length() > 0) sb.append(',');
            sb.append(pkg);
        }
        return sb.toString();
    }

    static boolean isEnabled(SharedPreferences prefs, String key) {
        boolean def = defaultBool(key);
        return prefs == null ? def : prefs.getBoolean(key, def);
    }

    static String getTarget(SharedPreferences prefs, String key) {
        if (prefs == null) return "";
        String value = prefs.getString(key, "");
        return value == null ? "" : value;
    }

    static int getInt(SharedPreferences prefs, String key) {
        int def = defaultInt(key);
        if (BarOptions.HEAT_LAYOUT.equals(key) && isEnabled(prefs, BarOptions.HEAT_STACK)) def = 1;
        if (BarOptions.MEDIA_ICON.equals(key) && isEnabled(prefs, MEDIA_COVER)) def = 1;
        // Preserve lower transparency for users who explicitly disabled the old experiment.
        if (prefs != null && !prefs.getBoolean(EDGE_TO_EDGE, true)) {
            if (TOP_TRANSPARENCY.equals(key) || BOTTOM_TRANSPARENCY.equals(key)) def = 10;
        }
        int raw = prefs == null ? def : prefs.getInt(key, def);
        if (TOP_TRANSPARENCY.equals(key) || BOTTOM_TRANSPARENCY.equals(key)) return Math.max(0, Math.min(100, raw));
        if (TOP_THEME.equals(key) || BOTTOM_THEME.equals(key)) return raw == THEME_ATLAS ? THEME_ATLAS : 0;
        if (BOTTOM_HANDLE_STYLE.equals(key)) return clampHandleStyle(raw);
        if (BOTTOM_HIDE_MODE.equals(key)) return clampHideMode(raw);
        if (TOP_HEIGHT_DP.equals(key)) return clampTopHeightDp(raw);
        if (BOTTOM_HEIGHT_DP.equals(key)) return clampBottomHeightDp(raw);
        if (MEDIA_TEXT_PCT.equals(key) || TOP_SCALE_PCT.equals(key) || BOTTOM_SCALE_PCT.equals(key)) return clampScalePct(raw);
        if (BarOptions.CLOCK_TEXT.equals(key) || BarOptions.DATE_TEXT.equals(key)
                || BarOptions.TEMP_TEXT.equals(key) || BarOptions.FUEL_TEXT.equals(key) || BarOptions.TEXT.equals(key)) return clampScalePct(raw);
        if (BarOptions.ROUNDING.equals(key) || key.endsWith("_background_transparency") || BarOptions.MEDIA_TRANSPARENCY.equals(key)
                || BarOptions.ZONES.equals(key) || BarOptions.BOTTOM_TEMP_SPACING.equals(key)) return Math.max(0, Math.min(100, raw));
        if (BarOptions.BOTTOM_TEMP_STYLE.equals(key)) return raw >= 0 && raw <= 2 ? raw : 0;
        if (BarOptions.FUEL_COLOR.equals(key) || BarOptions.HEAT_COLOR.equals(key)) return raw >= 0 && raw <= 3 ? raw : 0;
        if (BarOptions.TIME_ALIGN.equals(key)) return raw >= 0 && raw <= 2 ? raw : 1;
        if (BarOptions.HEAT_ICONS.equals(key)) return raw == 1 ? 1 : 0;
        if (BarOptions.HEAT_LAYOUT.equals(key) || BarOptions.MEDIA_COLOR.equals(key)) return raw >= 0 && raw <= 2 ? raw : 0;
        if (BarOptions.COLORS.equals(key)) return Math.max(0, Math.min(2, raw));
        if (BarOptions.HIDE_DELAY.equals(key)) return BarOptions.clampHideDelay(raw);
        if (BarOptions.GLASS.equals(key) || BarOptions.MEDIA_ICON.equals(key)) return Math.max(0, Math.min(3, raw));
        return raw;
    }

    static boolean emulateBinder(SharedPreferences prefs, boolean pinned) {
        return prefs.getBoolean(LauncherTrace.EMULATE, pinned || prefs.getBoolean(AUTO_ENABLE, false));
    }

    static Bundle toBundle(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        migrateVehicleGroups(prefs);
        Bundle bundle = new Bundle(CURSOR_COLUMNS.length);
        for (String key : BOOL_KEYS) {
            bundle.putBoolean(key, LauncherTrace.EMULATE.equals(key)
                    ? emulateBinder(prefs, SystemUiBarsController.get(context).snapshot().pinned)
                    : isEnabled(prefs, key));
        }
        for (int i = 0; i < BarOptions.VEHICLE.length; i++) {
            if (!bundle.getBoolean(BarOptions.vehicle(BarOptions.group(i)))) {
                bundle.putBoolean(BarOptions.vehicle(BarOptions.VEHICLE[i]), false);
            }
        }
        for (String key : STRING_KEYS) {
            // The theme provider is public. Only Atlas and SystemUI need the paired address.
            if (BarOptions.AA_BT_PHONE.equals(key) && android.os.Binder.getCallingUid() != android.os.Process.myUid()
                    && context.checkCallingPermission("android.permission.GRANT_RUNTIME_PERMISSIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) continue;
            bundle.putString(key, getTarget(prefs, key));
        }
        for (String key : INT_KEYS) {
            bundle.putInt(key, getInt(prefs, key));
        }
        bundle.putBoolean(BarOptions.HEAT_STACK, bundle.getInt(BarOptions.HEAT_LAYOUT) == 1);
        bundle.putFloat(BarOptions.FUEL_MULTIPLIER, TelemetryHub.fuelMultiplier(prefs));
        bundle.putFloat(BarOptions.FUEL_OFFSET, TelemetryHub.fuelOffset(prefs));
        int fixedBottom = SystemUiBarsController.fixedBottomDp(context);
        bundle.putInt(BOTTOM_FIXED, fixedBottom > 0 ? 1 : 0);
        if (fixedBottom > 0) {
            // OneOS reserves the IME area. Keep the dock at the bottom without a second inset.
            bundle.putBoolean(AUTO_INSET, false);
            bundle.putInt(BOTTOM_HEIGHT_DP, fixedBottom);
        }
        AtlasTheme.Palette dayPalette = AtlasTheme.palette(context, false);
        AtlasTheme.Palette nightPalette = AtlasTheme.palette(context, true);
        boolean night = ThemeMode.isNight(context);
        AtlasTheme.Palette palette = night ? nightPalette : dayPalette;
        bundle.putInt(ThemeProvider.COL_COLOR_SURFACE, palette.surface);
        bundle.putInt(ThemeProvider.COL_COLOR_TEXT_PRIMARY, palette.text);
        bundle.putInt(ThemeProvider.COL_COLOR_TEXT_SECONDARY, palette.textMuted);
        bundle.putInt(COL_DAY_SURFACE, dayPalette.surface);
        bundle.putInt(COL_DAY_TEXT, dayPalette.text);
        bundle.putInt(COL_DAY_ACCENT, dayPalette.accent);
        bundle.putInt(COL_DAY_MUTED, dayPalette.textMuted);
        bundle.putInt(COL_NIGHT_SURFACE, nightPalette.surface);
        bundle.putInt(COL_NIGHT_TEXT, nightPalette.text);
        bundle.putInt(COL_NIGHT_ACCENT, nightPalette.accent);
        bundle.putInt(COL_NIGHT_MUTED, nightPalette.textMuted);
        bundle.putInt(ThemeProvider.COL_THEME_MODE, ThemeMode.get(context));
        bundle.putBoolean(EXTRA_ON_HOME, homeVisible);
        return bundle;
    }

    static MatrixCursor toCursor(Context context) {
        Bundle values = toBundle(context);
        MatrixCursor cursor = new MatrixCursor(CURSOR_COLUMNS, 1);
        Object[] row = new Object[CURSOR_COLUMNS.length];
        for (int i = 0; i < CURSOR_COLUMNS.length; i++) {
            String key = CURSOR_COLUMNS[i];
            if (i < BOOL_KEYS.length) row[i] = values.getBoolean(key) ? 1 : 0;
            else if (i < BOOL_KEYS.length + STRING_KEYS.length) row[i] = values.getString(key);
            else row[i] = values.get(key);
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

    static void notifyHomeVisible(Context context, boolean visible) {
        homeVisible = visible;
        if (context == null) return;
        Context app = context.getApplicationContext();
        for (String targetPkg : new String[]{"com.android.systemui", "com.ecarx.systemui.plugin"}) {
            Intent intent = new Intent(ACTION_HOME_VISIBILITY_CHANGED)
                    .setPackage(targetPkg)
                    .putExtra(EXTRA_ON_HOME, visible);
            app.sendBroadcast(intent);
        }
    }
}
