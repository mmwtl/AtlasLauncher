package com.mmwtl.bars;

/** Preference names shared by the launcher editor and the OneOS plugin. */
public final class BarOptions {
    private BarOptions() {}

    public static final String TEMPERATURE = "temperature";
    public static final String FUEL = "fuel";
    public static final String FUEL_MULTIPLIER = "telemetry_fuel_multiplier";
    public static final String FUEL_OFFSET = "telemetry_fuel_offset";
    public static final String FUEL_BACKGROUND = "sysui_bar_fuel_background";
    public static final String FUEL_ICON = "sysui_bar_fuel_icon";
    public static final String FUEL_ONLY = "sysui_bar_fuel_remaining_only";
    public static final String FUEL_TEXT = "sysui_bar_fuel_text_pct";
    public static final String FUEL_COLOR = "sysui_bar_fuel_color";
    public static final String TEMP_TEXT = "sysui_bar_temperature_text_pct";
    public static final String TEMP_STACK = "sysui_bar_temperature_stack";
    public static final String TEMP_ICONS = "sysui_bar_temperature_icons";
    public static final String TIME_STACK = "sysui_bar_time_stack";
    public static final String CLOCK_TEXT = "sysui_bar_clock_text_pct";
    public static final String DATE_TEXT = "sysui_bar_date_text_pct";
    public static final String TIME_ALIGN = "sysui_bar_time_align";
    public static final String HEAT_ORDER = "sysui_bar_heat_order";
    public static final String HEAT_ROWS = "sysui_bar_heat_rows";

    // VEHICLE indices in reading order, four per row when stacked.
    public static String heatOrder(String value, boolean stacked) {
        String fallback = stacked ? "23485679" : "23456789";
        if (value == null || value.length() != fallback.length()) return fallback;
        for (int i = 0; i < fallback.length(); i++) {
            if (value.indexOf(fallback.charAt(i)) < 0) return fallback;
        }
        return value;
    }

    public static final String HEATING = "heating";
    public static final String HEAT_COLOR = "sysui_bar_heating_color";
    public static final String HEAT_ICONS = "sysui_bar_heating_icons";
    public static final String HEAT_LAYOUT = "sysui_bar_heating_layout";
    public static final String HEAT_STACK = "sysui_bar_heating_stack";
    public static final String HEAT_BACKGROUND = "sysui_bar_heating_background";
    public static final String[] VEHICLE = {"ambient", "indoor", "front_air", "windshield",
            "rear_heat", "wheel_heat", "driver_heat", "passenger_heat", "rear_left_heat", "rear_right_heat"};
    public static final String[] LABELS = {"На улице", "В салоне", "Обдув лобового", "Обогрев лобового",
            "Обогрев заднего стекла", "Обогрев руля", "Обогрев сиденья водителя", "Обогрев сиденья пассажира",
            "Обогрев заднего левого сиденья", "Обогрев заднего правого сиденья"};
    public static final String[] ACTIONS = {"back", "home", "recents", "all_apps", "car_settings", "climate"};
    public static final String AA_BT_AUTO = "sysui_bar_aa_bt_auto";
    public static final String AA_BT_PHONE = "sysui_bar_aa_bt_phone";
    public static final String AA_NO_UI = "sysui_bar_aa_no_ui";
    public static final String WPC_PIN = "sysui_bar_wpc_pin";
    public static final String GPS_COUNT = "sysui_bar_gps_count";
    public static final String ROUNDING = "sysui_bar_top_rounding_pct";
    public static final int DEFAULT_ROUNDING = 75;
    public static final String TEXT = "sysui_bar_top_text_pct";
    public static final String COLORS = "sysui_bar_colors";
    public static final String MEDIA_COLOR = "sysui_bar_media_color";
    public static final String ONLINE_APP_ICON = "sysui_bar_online_app_icon";
    public static final String MEDIA_ICON = "sysui_bar_media_icon";
    public static final String MEDIA_TRANSPARENCY = "sysui_bar_media_transparency";
    public static final String ZONES = "sysui_bar_bottom_zone_transparency";
    public static final String SPACES = "sysui_bar_bottom_spaces";
    public static final String BOTTOM_TEMP_STYLE = "sysui_bar_bottom_temp_style";
    public static final String BOTTOM_TEMP_SPACING = "sysui_bar_bottom_temp_spacing_pct";
    public static final String HIDE_DELAY = "sysui_bar_bottom_hide_delay_sec";
    public static final int MAX_HIDE_DELAY = 30;
    public static final int HIDE_DELAY_NEVER = -1;
    public static final int[] HIDE_DELAY_VALUES = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 20, 25, 30, HIDE_DELAY_NEVER
    };
    public static final String GLASS = "sysui_bar_windshield_model";

    public static int clampHideDelay(int seconds) {
        if (seconds == HIDE_DELAY_NEVER) return HIDE_DELAY_NEVER;
        if (seconds <= 0) return 0;
        if (seconds >= MAX_HIDE_DELAY) return MAX_HIDE_DELAY;
        int nearest = 0;
        int bestDiff = Integer.MAX_VALUE;
        for (int value : HIDE_DELAY_VALUES) {
            if (value < 0) continue;
            int diff = Math.abs(value - seconds);
            if (diff < bestDiff) {
                bestDiff = diff;
                nearest = value;
            }
        }
        return nearest;
    }

    public static int hideDelayIndex(int seconds) {
        int clamped = clampHideDelay(seconds);
        for (int i = 0; i < HIDE_DELAY_VALUES.length; i++) {
            if (HIDE_DELAY_VALUES[i] == clamped) return i;
        }
        return 0;
    }

    public static float backdropRadius(int height, int rounding) {
        return height * (rounding / 200f);
    }

    public enum Backdrop {
        TIME("time"), DATE("date"), TEMP("temperature"), CONNECTIONS("connections"), PROJECTION("projection"),
        FUEL("fuel"), HEATING("heating");

        public final String enabled;
        public final String transparency;

        Backdrop(String id) {
            enabled = "sysui_bar_" + id + "_background";
            transparency = enabled + "_transparency";
        }

        public static Backdrop forItem(String id) {
            switch (id) {
                case "clock": return TIME;
                case "date": return DATE;
                case "temperature": return TEMP;
                case "gps": case "hotspot": case "wifi": case "bluetooth": case "network": return CONNECTIONS;
                case "carplay": case "android_auto": return PROJECTION;
                case "fuel": return FUEL;
                case "heating": return HEATING;
                default: return null;
            }
        }
    }

    /** Returns the indicator palette mode: monochrome (0), accent (1) or color (2). */
    public static int mediaColorMode(int choice, int indicators) {
        return choice == 1 ? 0 : choice == 2 ? 2 : indicators;
    }

    public static String chargingMessage(Boolean enabled) {
        if (enabled == null) return "ГУ не подтвердило переключение зарядки";
        return enabled ? "Беспроводная зарядка включена" : "Беспроводная зарядка выключена";
    }

    public static String group(int index) { return index < 2 ? TEMPERATURE : HEATING; }
    public static String vehicle(String id) { return "sysui_bar_top_" + id; }
    public static String icon(String id) { return "sysui_bar_bottom_" + id + "_icon"; }

    public static final String CUSTOM_ICON_PREFIX = "custom:";
    public static final String CUSTOM_ICON_PATH = "bar_icon";

    public static String customIconId(String token) {
        String valid = validCustomIconToken(token);
        return valid == null ? null : CUSTOM_ICON_PREFIX + valid;
    }

    public static String customIconToken(String id) {
        if (id == null) return null;
        String trimmed = id.trim();
        if (!trimmed.startsWith(CUSTOM_ICON_PREFIX)) return null;
        return validCustomIconToken(trimmed.substring(CUSTOM_ICON_PREFIX.length()));
    }

    public static String validCustomIconToken(String token) {
        if (token == null) return null;
        String trimmed = token.trim();
        int len = trimmed.length();
        if (len < 8 || len > 36) return null;
        for (int i = 0; i < len; i++) {
            char c = trimmed.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || c == '-';
            if (!ok) return null;
        }
        return trimmed;
    }
}
