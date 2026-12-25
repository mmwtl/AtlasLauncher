package com.ecarx.systemui.plugin;

import com.mmwtl.bars.LauncherTrace;
import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.BarOptions.Backdrop;
import com.mmwtl.bars.BarAppearance;
import com.mmwtl.bars.BarOrder;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Immutable visibility and target configuration for the custom top status bar and bottom navigation
 * bar, fetched from AtlasLauncher's {@code ThemeProvider} ({@code content://com.geely.atlaslauncher.theme/bars})
 * or received via {@link #ACTION_CONFIG_CHANGED} broadcast.
 */
final class BarConfig {
    static final String AUTHORITY = "com.geely.atlaslauncher.theme";
    static final Uri BARS_URI = Uri.parse("content://" + AUTHORITY + "/bars");
    static final String METHOD_GET_BARS_CONFIG = "getBarsConfig";
    static final String ACTION_CONFIG_CHANGED = "com.geely.atlaslauncher.action.SYSTEM_UI_BARS_CONFIG_CHANGED";
    static final String ACTION_HOME_VISIBILITY_CHANGED = "com.geely.atlaslauncher.action.SYSTEM_UI_HOME_VISIBILITY_CHANGED";
    static final String EXTRA_ON_HOME = "on_home";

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

    static final String BOTTOM_ALL_APPS_TARGET = "sysui_bar_bottom_all_apps_target";
    static final String BOTTOM_CLIMATE_TARGET = "sysui_bar_bottom_climate_target";
    static final String BOTTOM_SHORTCUT_NAV_TARGET = "sysui_bar_bottom_shortcut_nav_target";
    static final String BOTTOM_SHORTCUT_MUSIC_TARGET = "sysui_bar_bottom_shortcut_music_target";
    static final String BOTTOM_SHORTCUT_CUSTOM_TARGET = "sysui_bar_bottom_shortcut_custom_target";
    static final String BOTTOM_SHORTCUT_CUSTOM2_TARGET = "sysui_bar_bottom_shortcut_custom2_target";
    static final String BOTTOM_SHORTCUT_CUSTOM3_TARGET = "sysui_bar_bottom_shortcut_custom3_target";

    static final String BOTTOM_SHORTCUT_NAV_ICON = "sysui_bar_bottom_shortcut_nav_icon";
    static final String BOTTOM_SHORTCUT_MUSIC_ICON = "sysui_bar_bottom_shortcut_music_icon";
    static final String BOTTOM_SHORTCUT_CUSTOM_ICON = "sysui_bar_bottom_shortcut_custom_icon";
    static final String BOTTOM_SHORTCUT_CUSTOM2_ICON = "sysui_bar_bottom_shortcut_custom2_icon";
    static final String BOTTOM_SHORTCUT_CUSTOM3_ICON = "sysui_bar_bottom_shortcut_custom3_icon";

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

    static final String TOP_HEIGHT_DP = "sysui_bar_top_height_dp";
    static final String BOTTOM_HEIGHT_DP = "sysui_bar_bottom_height_dp";
    static final int DEFAULT_TOP_HEIGHT_DP = 96;
    static final int DEFAULT_BOTTOM_HEIGHT_DP = 120;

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
    static final int HIDE_SELECTED = 0;
    static final int HIDE_ALL_APPS = 1;
    static final String COL_DAY_SURFACE = "color_day_surface";
    static final String COL_DAY_TEXT = "color_day_text";
    static final String COL_DAY_ACCENT = "color_day_accent";
    static final String COL_DAY_MUTED = "color_day_muted";
    static final String COL_NIGHT_SURFACE = "color_night_surface";
    static final String COL_NIGHT_TEXT = "color_night_text";
    static final String COL_NIGHT_ACCENT = "color_night_accent";
    static final String COL_NIGHT_MUTED = "color_night_muted";
    static final String COL_THEME_MODE = "theme_mode";
    static final String BOTTOM_SCALE_PCT = "sysui_bar_bottom_scale_pct";
    static final int DEFAULT_SCALE_PCT = 100;

    static final BarConfig DEFAULT = new BarConfig(
            true, true, false, false, false, true, false, true, true, true, false, true, true, true, true, true, true, true, true, true, true,
            true, true, true, true, true, true, true, false, true, false,
            false, false, false, false, false, false,
            "", "", "", "", "", "", "",
            "nav", "music", "star", "phone", "camera",
            "", "", "", "",
            DEFAULT_TOP_HEIGHT_DP, DEFAULT_BOTTOM_HEIGHT_DP,
            DEFAULT_SCALE_PCT, DEFAULT_SCALE_PCT, true, false,
            false, false, false, false, DEFAULT_SCALE_PCT,
            0, 0, 60, 60, HANDLE_LINE, HIDE_SELECTED, "", 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, BarAppearance.THEME_MODE_AUTO, Bundle.EMPTY
    );

    final boolean topClock;
    final boolean topDate;
    final boolean topHideClockOnHome;
    final boolean topHideAppOnHome;
    final boolean topHideMediaOnHome;
    final boolean topKeepSpace;
    final boolean onHomeHint;
    final boolean topAppChip;
    final boolean topMedia;
    final boolean mediaCover;
    final boolean mediaTwoLines;
    final boolean mediaCenter;
    final boolean mediaMarquee;
    final int mediaTextPct;
    final boolean topCarPlay;
    final boolean carPlayUsbAuto;
    final boolean topAndroidAuto;
    final boolean topVolume;
    final boolean topWpc;
    final boolean topUsb;
    final boolean topGps;
    final boolean topHotspot;
    final boolean topWifi;
    final boolean topBluetooth;
    final boolean topNetwork;
    final boolean topSettings;

    final boolean bottomBack;
    final boolean bottomHome;
    final boolean bottomRecents;
    final boolean bottomAllApps;
    final boolean bottomCarSettings;
    final boolean bottomTempLeft;
    final boolean bottomClimate;
    final boolean bottomTempRight;
    final boolean bottomVolume;
    final boolean bottomVolumeCompact;
    final boolean bottomShortcutNav;
    final boolean bottomShortcutMusic;
    final boolean bottomShortcutCustom;
    final boolean bottomShortcutCustom2;
    final boolean bottomShortcutCustom3;
    final boolean bottomShortcutsMonochrome;

    final String bottomAllAppsTarget;
    final String bottomClimateTarget;
    final String bottomShortcutNavTarget;
    final String bottomShortcutMusicTarget;
    final String bottomShortcutCustomTarget;
    final String bottomShortcutCustom2Target;
    final String bottomShortcutCustom3Target;

    final String bottomShortcutNavIcon;
    final String bottomShortcutMusicIcon;
    final String bottomShortcutCustomIcon;
    final String bottomShortcutCustom2Icon;
    final String bottomShortcutCustom3Icon;

    final int[] topWidths;
    final int[] bottomWidths;
    final List<String> topOrder;
    final List<String> bottomOrder;

    final int topHeightDp;
    final int bottomHeightDp;
    final int topScalePct;
    final int bottomScalePct;
    final boolean autoInset;
    final boolean bottomFixed;
    final int topTheme, bottomTheme, topTransparency, bottomTransparency;
    final int bottomHandleStyle;
    final int bottomHideMode;
    final Set<String> bottomHideApps;
    final int atlasThemeMode;
    final BarAppearance.Palette atlasDay;
    final BarAppearance.Palette atlasNight;

    BarConfig(boolean topClock, boolean topDate, boolean topHideClockOnHome,
              boolean topHideAppOnHome, boolean topHideMediaOnHome, boolean topKeepSpace, boolean onHomeHint,
              boolean topAppChip, boolean topMedia,
              boolean topCarPlay, boolean carPlayUsbAuto, boolean topAndroidAuto, boolean topVolume,
              boolean topWpc, boolean topUsb, boolean topGps, boolean topHotspot,
              boolean topWifi, boolean topBluetooth, boolean topNetwork, boolean topSettings,
              boolean bottomBack, boolean bottomHome, boolean bottomRecents, boolean bottomAllApps,
              boolean bottomCarSettings, boolean bottomTempLeft, boolean bottomClimate,
              boolean bottomTempRight, boolean bottomVolume, boolean bottomVolumeCompact,
              boolean bottomShortcutNav, boolean bottomShortcutMusic, boolean bottomShortcutCustom,
              boolean bottomShortcutCustom2, boolean bottomShortcutCustom3,
              boolean bottomShortcutsMonochrome,
              String bottomAllAppsTarget, String bottomClimateTarget, String bottomShortcutNavTarget,
              String bottomShortcutMusicTarget, String bottomShortcutCustomTarget,
              String bottomShortcutCustom2Target, String bottomShortcutCustom3Target,
              String bottomShortcutNavIcon, String bottomShortcutMusicIcon,
              String bottomShortcutCustomIcon, String bottomShortcutCustom2Icon,
              String bottomShortcutCustom3Icon,
              String topOrderRaw, String bottomOrderRaw, String topWidths, String bottomWidths,
              int topHeightDp, int bottomHeightDp,
              int topScalePct, int bottomScalePct, boolean autoInset, boolean bottomFixed,
              boolean mediaCover, boolean mediaTwoLines, boolean mediaCenter, boolean mediaMarquee, int mediaTextPct,
              int topTheme, int bottomTheme, int topTransparency, int bottomTransparency,
              int bottomHandleStyle, int bottomHideMode, String bottomHideAppsRaw,
              int surface, int text, int muted,
              int daySurface, int dayText, int dayMuted, int dayAccent,
              int nightSurface, int nightText, int nightMuted, int nightAccent,
              int atlasThemeMode, Bundle options) {
        this.options = options;
        this.mediaIcon = options.getInt(BarOptions.MEDIA_ICON, mediaCover ? 1 : 0);
        this.topClock = topClock;
        this.topDate = topDate;
        this.topHideClockOnHome = topHideClockOnHome;
        this.topHideAppOnHome = topHideAppOnHome;
        this.topHideMediaOnHome = topHideMediaOnHome;
        this.topKeepSpace = topKeepSpace;
        this.onHomeHint = onHomeHint;
        this.topAppChip = topAppChip;
        this.topMedia = topMedia;
        this.mediaCover = mediaIcon == 1;
        this.mediaTwoLines = mediaTwoLines;
        this.mediaCenter = mediaCenter;
        this.mediaMarquee = mediaMarquee;
        this.mediaTextPct = clamp(mediaTextPct, 75, 150);
        this.topCarPlay = topCarPlay;
        this.carPlayUsbAuto = carPlayUsbAuto;
        this.topAndroidAuto = topAndroidAuto;
        this.topVolume = topVolume;
        this.topWpc = topWpc;
        this.topUsb = topUsb;
        this.topGps = topGps;
        this.topHotspot = topHotspot;
        this.topWifi = topWifi;
        this.topBluetooth = topBluetooth;
        this.topNetwork = topNetwork;
        this.topSettings = topSettings;
        this.bottomBack = bottomBack;
        this.bottomHome = bottomHome;
        this.bottomRecents = bottomRecents;
        this.bottomAllApps = bottomAllApps;
        this.bottomCarSettings = bottomCarSettings;
        this.bottomTempLeft = bottomTempLeft;
        this.bottomClimate = bottomClimate;
        this.bottomTempRight = bottomTempRight;
        this.bottomVolume = bottomVolume;
        this.bottomVolumeCompact = bottomVolumeCompact;
        this.bottomShortcutNav = bottomShortcutNav;
        this.bottomShortcutMusic = bottomShortcutMusic;
        this.bottomShortcutCustom = bottomShortcutCustom;
        this.bottomShortcutCustom2 = bottomShortcutCustom2;
        this.bottomShortcutCustom3 = bottomShortcutCustom3;
        this.bottomShortcutsMonochrome = bottomShortcutsMonochrome;
        this.bottomAllAppsTarget = safe(bottomAllAppsTarget);
        this.bottomClimateTarget = safe(bottomClimateTarget);
        this.bottomShortcutNavTarget = safe(bottomShortcutNavTarget);
        this.bottomShortcutMusicTarget = safe(bottomShortcutMusicTarget);
        this.bottomShortcutCustomTarget = safe(bottomShortcutCustomTarget);
        this.bottomShortcutCustom2Target = safe(bottomShortcutCustom2Target);
        this.bottomShortcutCustom3Target = safe(bottomShortcutCustom3Target);
        this.bottomShortcutNavIcon = safeDefault(bottomShortcutNavIcon, "nav");
        this.bottomShortcutMusicIcon = safeDefault(bottomShortcutMusicIcon, "music");
        this.bottomShortcutCustomIcon = safeDefault(bottomShortcutCustomIcon, "star");
        this.bottomShortcutCustom2Icon = safeDefault(bottomShortcutCustom2Icon, "phone");
        this.bottomShortcutCustom3Icon = safeDefault(bottomShortcutCustom3Icon, "camera");
        this.topWidths = BarOrder.widths(topWidths);
        this.bottomWidths = BarOrder.widths(bottomWidths);
        this.topOrder = BarOrder.parse(topOrderRaw, DEFAULT_TOP_ORDER);
        this.bottomOrder = BarOrder.parse(bottomOrderRaw, DEFAULT_BOTTOM_ORDER);
        this.topHeightDp = clamp(topHeightDp, 56, 120);
        this.bottomHeightDp = clamp(bottomHeightDp, 72, 152);
        this.topScalePct = clamp(topScalePct, 75, 150);
        this.autoInset = autoInset;
        this.bottomFixed = bottomFixed;
        this.topTheme = topTheme == THEME_ATLAS ? THEME_ATLAS : 0;
        this.bottomTheme = bottomTheme == THEME_ATLAS ? THEME_ATLAS : 0;
        this.topTransparency = clamp(topTransparency, 0, 100);
        this.bottomTransparency = clamp(bottomTransparency, 0, 100);
        this.bottomHandleStyle = bottomHandleStyle >= HANDLE_LINE && bottomHandleStyle <= HANDLE_HIDDEN
                ? bottomHandleStyle : HANDLE_LINE;
        this.bottomHideMode = bottomHideMode == HIDE_ALL_APPS ? HIDE_ALL_APPS : HIDE_SELECTED;
        this.bottomHideApps = parsePackageSet(bottomHideAppsRaw);
        this.atlasDay = daySurface != 0
                ? new BarAppearance.Palette(daySurface, dayText, dayMuted, dayAccent)
                : new BarAppearance.Palette(surface, text, muted);
        this.atlasNight = nightSurface != 0
                ? new BarAppearance.Palette(nightSurface, nightText, nightMuted, nightAccent)
                : new BarAppearance.Palette(surface, text, muted);
        this.atlasThemeMode = atlasThemeMode;
        this.bottomScalePct = clamp(bottomScalePct, 75, 150);
    }

    static boolean isSystemNight(Context context) {
        if (context == null) return false;
        int uiMode = context.getResources().getConfiguration().uiMode;
        return (uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    static int background(int color, int transparency) {
        return (color & 0x00FFFFFF) | (Math.round(255 * (100 - transparency) / 100f) << 24);
    }

    final Bundle options;
    final int mediaIcon;

    private static Bundle readOptions(Cursor c) {
        Bundle options = new Bundle();
        for (String id : BarOptions.VEHICLE) {
            String key = BarOptions.vehicle(id);
            options.putBoolean(key, colBool(c, key, false));
        }
        for (String id : BarOptions.ACTIONS) {
            String key = BarOptions.icon(id);
            options.putString(key, colStr(c, key));
        }
        for (Backdrop group : Backdrop.values()) {
            options.putBoolean(group.enabled, colBool(c, group.enabled, group == Backdrop.FUEL));
            if (c.getColumnIndex(group.transparency) >= 0) {
                options.putInt(group.transparency, colInt(c, group.transparency, 0));
            }
        }
        for (String key : new String[]{BarOptions.FUEL_ICON, BarOptions.FUEL_ONLY, BarOptions.TEMP_STACK, BarOptions.TIME_STACK, BarOptions.vehicle(BarOptions.FUEL)}) {
            options.putBoolean(key, colBool(c, key, false));
        }
        options.putBoolean(BarOptions.TEMP_ICONS, colBool(c, BarOptions.TEMP_ICONS, true));
        for (String key : new String[]{BarOptions.FUEL_MULTIPLIER, BarOptions.FUEL_OFFSET}) {
            int index = c.getColumnIndex(key);
            if (index >= 0) options.putFloat(key, c.getFloat(index));
        }
        options.putBoolean(BarOptions.ONLINE_APP_ICON, colBool(c, BarOptions.ONLINE_APP_ICON, false));
        options.putBoolean(BarOptions.HEAT_STACK, colBool(c, BarOptions.HEAT_STACK, false));
        options.putBoolean(BarOptions.AA_BT_AUTO, colBool(c, BarOptions.AA_BT_AUTO, false));
        options.putString(BarOptions.HEAT_ORDER, colStr(c, BarOptions.HEAT_ORDER));
        options.putString(BarOptions.HEAT_ROWS, colStr(c, BarOptions.HEAT_ROWS));
        options.putString(BarOptions.AA_BT_PHONE, colStr(c, BarOptions.AA_BT_PHONE));
        options.putBoolean(LauncherTrace.EMULATE, colBool(c, LauncherTrace.EMULATE, false));
        options.putBoolean(LauncherTrace.LOG, colBool(c, LauncherTrace.LOG, false));
        options.putBoolean(BarOptions.AA_NO_UI, colBool(c, BarOptions.AA_NO_UI, false));
        options.putBoolean(BarOptions.WPC_PIN, colBool(c, BarOptions.WPC_PIN, false));
        options.putBoolean(BarOptions.GPS_COUNT, colBool(c, BarOptions.GPS_COUNT, false));
        options.putBoolean(BarOptions.SPACES, colBool(c, BarOptions.SPACES, false));
        for (String key : new String[]{BarOptions.CLOCK_TEXT, BarOptions.DATE_TEXT, BarOptions.TEMP_TEXT, BarOptions.FUEL_TEXT,
                BarOptions.FUEL_COLOR, BarOptions.HEAT_COLOR, BarOptions.HEAT_ICONS, BarOptions.HEAT_LAYOUT, BarOptions.TIME_ALIGN, BarOptions.ROUNDING, BarOptions.TEXT, BarOptions.COLORS, BarOptions.MEDIA_COLOR, BarOptions.MEDIA_ICON,
                BarOptions.MEDIA_TRANSPARENCY, BarOptions.ZONES, BarOptions.BOTTOM_TEMP_STYLE, BarOptions.BOTTOM_TEMP_SPACING,
                BarOptions.HIDE_DELAY, BarOptions.GLASS}) {
            if (c.getColumnIndex(key) >= 0) options.putInt(key, colInt(c, key, 0));
        }
        return options;
    }

    static BarConfig fromBundle(Bundle b) {
        if (b == null) return DEFAULT;
        return new BarConfig(
                b.getBoolean(TOP_CLOCK, true),
                b.getBoolean(TOP_DATE, true),
                b.getBoolean(TOP_HIDE_CLOCK_ON_HOME, false),
                b.getBoolean(TOP_HIDE_APP_ON_HOME, false),
                b.getBoolean(TOP_HIDE_MEDIA_ON_HOME, false),
                b.getBoolean(TOP_KEEP_SPACE, true),
                b.getBoolean(EXTRA_ON_HOME, false),
                b.getBoolean(TOP_APP_CHIP, true),
                b.getBoolean(TOP_MEDIA, true),
                b.getBoolean(TOP_CARPLAY, true),
                b.getBoolean(CARPLAY_USB_AUTO, false),
                b.getBoolean(TOP_ANDROID_AUTO, true),
                b.getBoolean(TOP_VOLUME, true),
                b.getBoolean(TOP_WPC, true),
                b.getBoolean(TOP_USB, true),
                b.getBoolean(TOP_GPS, true),
                b.getBoolean(TOP_HOTSPOT, true),
                b.getBoolean(TOP_WIFI, true),
                b.getBoolean(TOP_BLUETOOTH, true),
                b.getBoolean(TOP_NETWORK, true),
                b.getBoolean(TOP_SETTINGS, true),
                b.getBoolean(BOTTOM_BACK, true),
                b.getBoolean(BOTTOM_HOME, true),
                b.getBoolean(BOTTOM_RECENTS, true),
                b.getBoolean(BOTTOM_ALL_APPS, true),
                b.getBoolean(BOTTOM_CAR_SETTINGS, true),
                b.getBoolean(BOTTOM_TEMP_LEFT, true),
                b.getBoolean(BOTTOM_CLIMATE, true),
                b.getBoolean(BOTTOM_TEMP_RIGHT, false),
                b.getBoolean(BOTTOM_VOLUME, true),
                b.getBoolean(BOTTOM_VOLUME_COMPACT, false),
                b.getBoolean(BOTTOM_SHORTCUT_NAV, false),
                b.getBoolean(BOTTOM_SHORTCUT_MUSIC, false),
                b.getBoolean(BOTTOM_SHORTCUT_CUSTOM, false),
                b.getBoolean(BOTTOM_SHORTCUT_CUSTOM2, false),
                b.getBoolean(BOTTOM_SHORTCUT_CUSTOM3, false),
                b.getBoolean(BOTTOM_SHORTCUTS_MONOCHROME, false),
                b.getString(BOTTOM_ALL_APPS_TARGET, ""),
                b.getString(BOTTOM_CLIMATE_TARGET, ""),
                b.getString(BOTTOM_SHORTCUT_NAV_TARGET, ""),
                b.getString(BOTTOM_SHORTCUT_MUSIC_TARGET, ""),
                b.getString(BOTTOM_SHORTCUT_CUSTOM_TARGET, ""),
                b.getString(BOTTOM_SHORTCUT_CUSTOM2_TARGET, ""),
                b.getString(BOTTOM_SHORTCUT_CUSTOM3_TARGET, ""),
                b.getString(BOTTOM_SHORTCUT_NAV_ICON, "nav"),
                b.getString(BOTTOM_SHORTCUT_MUSIC_ICON, "music"),
                b.getString(BOTTOM_SHORTCUT_CUSTOM_ICON, "star"),
                b.getString(BOTTOM_SHORTCUT_CUSTOM2_ICON, "phone"),
                b.getString(BOTTOM_SHORTCUT_CUSTOM3_ICON, "camera"),
                b.getString(TOP_ORDER, ""),
                b.getString(BOTTOM_ORDER, ""),
                b.getString(BarOrder.TOP_WIDTHS), b.getString(BarOrder.BOTTOM_WIDTHS),
                b.getInt(TOP_HEIGHT_DP, DEFAULT_TOP_HEIGHT_DP),
                b.getInt(BOTTOM_HEIGHT_DP, DEFAULT_BOTTOM_HEIGHT_DP),
                b.getInt(TOP_SCALE_PCT, DEFAULT_SCALE_PCT),
                b.getInt(BOTTOM_SCALE_PCT, DEFAULT_SCALE_PCT),
                b.getBoolean(AUTO_INSET, true), b.getInt(BOTTOM_FIXED, 0) != 0,
                b.getBoolean(MEDIA_COVER), b.getBoolean(MEDIA_TWO_LINES), b.getBoolean(MEDIA_CENTER),
                b.getBoolean(MEDIA_MARQUEE),
                b.getInt(MEDIA_TEXT_PCT, DEFAULT_SCALE_PCT),
                b.getInt(TOP_THEME), b.getInt(BOTTOM_THEME),
                b.getInt(TOP_TRANSPARENCY, 60), b.getInt(BOTTOM_TRANSPARENCY, 60),
                b.getInt(BOTTOM_HANDLE_STYLE, HANDLE_LINE),
                b.getInt(BOTTOM_HIDE_MODE, HIDE_SELECTED),
                b.getString(BOTTOM_HIDE_APPS, ""),
                b.getInt("color_surface"), b.getInt("color_text_primary"), b.getInt("color_text_secondary"),
                b.getInt(COL_DAY_SURFACE), b.getInt(COL_DAY_TEXT), b.getInt(COL_DAY_MUTED), b.getInt(COL_DAY_ACCENT),
                b.getInt(COL_NIGHT_SURFACE), b.getInt(COL_NIGHT_TEXT), b.getInt(COL_NIGHT_MUTED), b.getInt(COL_NIGHT_ACCENT),
                b.getInt(COL_THEME_MODE, BarAppearance.THEME_MODE_AUTO), b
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
                        colBool(c, TOP_CLOCK, true),
                        colBool(c, TOP_DATE, true),
                        colBool(c, TOP_HIDE_CLOCK_ON_HOME, false),
                        colBool(c, TOP_HIDE_APP_ON_HOME, false),
                        colBool(c, TOP_HIDE_MEDIA_ON_HOME, false),
                        colBool(c, TOP_KEEP_SPACE, true),
                        false,
                        colBool(c, TOP_APP_CHIP, true),
                        colBool(c, TOP_MEDIA, true),
                        colBool(c, TOP_CARPLAY, true),
                        colBool(c, CARPLAY_USB_AUTO, false),
                        colBool(c, TOP_ANDROID_AUTO, true),
                        colBool(c, TOP_VOLUME, true),
                        colBool(c, TOP_WPC, true),
                        colBool(c, TOP_USB, true),
                        colBool(c, TOP_GPS, true),
                        colBool(c, TOP_HOTSPOT, true),
                        colBool(c, TOP_WIFI, true),
                        colBool(c, TOP_BLUETOOTH, true),
                        colBool(c, TOP_NETWORK, true),
                        colBool(c, TOP_SETTINGS, true),
                        colBool(c, BOTTOM_BACK, true),
                        colBool(c, BOTTOM_HOME, true),
                        colBool(c, BOTTOM_RECENTS, true),
                        colBool(c, BOTTOM_ALL_APPS, true),
                        colBool(c, BOTTOM_CAR_SETTINGS, true),
                        colBool(c, BOTTOM_TEMP_LEFT, true),
                        colBool(c, BOTTOM_CLIMATE, true),
                        colBool(c, BOTTOM_TEMP_RIGHT, false),
                        colBool(c, BOTTOM_VOLUME, true),
                        colBool(c, BOTTOM_VOLUME_COMPACT, false),
                        colBool(c, BOTTOM_SHORTCUT_NAV, false),
                        colBool(c, BOTTOM_SHORTCUT_MUSIC, false),
                        colBool(c, BOTTOM_SHORTCUT_CUSTOM, false),
                        colBool(c, BOTTOM_SHORTCUT_CUSTOM2, false),
                        colBool(c, BOTTOM_SHORTCUT_CUSTOM3, false),
                        colBool(c, BOTTOM_SHORTCUTS_MONOCHROME, false),
                        colStr(c, BOTTOM_ALL_APPS_TARGET),
                        colStr(c, BOTTOM_CLIMATE_TARGET),
                        colStr(c, BOTTOM_SHORTCUT_NAV_TARGET),
                        colStr(c, BOTTOM_SHORTCUT_MUSIC_TARGET),
                        colStr(c, BOTTOM_SHORTCUT_CUSTOM_TARGET),
                        colStr(c, BOTTOM_SHORTCUT_CUSTOM2_TARGET),
                        colStr(c, BOTTOM_SHORTCUT_CUSTOM3_TARGET),
                        colStr(c, BOTTOM_SHORTCUT_NAV_ICON),
                        colStr(c, BOTTOM_SHORTCUT_MUSIC_ICON),
                        colStr(c, BOTTOM_SHORTCUT_CUSTOM_ICON),
                        colStr(c, BOTTOM_SHORTCUT_CUSTOM2_ICON),
                        colStr(c, BOTTOM_SHORTCUT_CUSTOM3_ICON),
                        colStr(c, TOP_ORDER),
                        colStr(c, BOTTOM_ORDER),
                        colStr(c, BarOrder.TOP_WIDTHS), colStr(c, BarOrder.BOTTOM_WIDTHS),
                        colInt(c, TOP_HEIGHT_DP, DEFAULT_TOP_HEIGHT_DP),
                        colInt(c, BOTTOM_HEIGHT_DP, DEFAULT_BOTTOM_HEIGHT_DP),
                        colInt(c, TOP_SCALE_PCT, DEFAULT_SCALE_PCT),
                        colInt(c, BOTTOM_SCALE_PCT, DEFAULT_SCALE_PCT),
                        colBool(c, AUTO_INSET, true), colBool(c, BOTTOM_FIXED, false),
                        colBool(c, MEDIA_COVER, false), colBool(c, MEDIA_TWO_LINES, false),
                        colBool(c, MEDIA_CENTER, false), colBool(c, MEDIA_MARQUEE, false),
                        colInt(c, MEDIA_TEXT_PCT, DEFAULT_SCALE_PCT),
                        colInt(c, TOP_THEME, 0), colInt(c, BOTTOM_THEME, 0),
                        colInt(c, TOP_TRANSPARENCY, 60), colInt(c, BOTTOM_TRANSPARENCY, 60),
                        colInt(c, BOTTOM_HANDLE_STYLE, HANDLE_LINE),
                        colInt(c, BOTTOM_HIDE_MODE, HIDE_SELECTED),
                        colStr(c, BOTTOM_HIDE_APPS),
                        colInt(c, "color_surface", 0), colInt(c, "color_text_primary", 0),
                        colInt(c, "color_text_secondary", 0),
                        colInt(c, COL_DAY_SURFACE, 0), colInt(c, COL_DAY_TEXT, 0), colInt(c, COL_DAY_MUTED, 0), colInt(c, COL_DAY_ACCENT, 0),
                        colInt(c, COL_NIGHT_SURFACE, 0), colInt(c, COL_NIGHT_TEXT, 0), colInt(c, COL_NIGHT_MUTED, 0), colInt(c, COL_NIGHT_ACCENT, 0),
                        colInt(c, COL_THEME_MODE, BarAppearance.THEME_MODE_AUTO), readOptions(c)
                );
            }
        } catch (Throwable t) {
            Log.d(SystemActions.TAG, "BarConfig query() unavailable, using defaults: " + t.getMessage());
        }
        return DEFAULT;
    }

    private static boolean colBool(Cursor c, String name, boolean def) {
        int idx = c.getColumnIndex(name);
        return idx < 0 ? def : c.getInt(idx) != 0;
    }

    private static int colInt(Cursor c, String name, int def) {
        int idx = c.getColumnIndex(name);
        return idx < 0 ? def : c.getInt(idx);
    }

    private static String colStr(Cursor c, String name) {
        int idx = c.getColumnIndex(name);
        return idx < 0 ? "" : safe(c.getString(idx));
    }

    private static Set<String> parsePackageSet(String raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptySet();
        Set<String> out = new LinkedHashSet<>();
        for (String token : raw.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(out);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String safeDefault(String s, String fallback) {
        return (s == null || s.trim().isEmpty()) ? fallback : s.trim();
    }
}
