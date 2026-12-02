package com.mmwtl.atlaslauncher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executor;

/** The clock, volume, Wi-Fi/Bluetooth/hotspot and text widgets built into HOME; settings show them as previews. */
final class BuiltInWidgets {
    static final String CLOCK_FORMAT = "clock_format";
    static final String CLOCK_WEIGHT = "clock_weight";
    static final String CLOCK_FONT = "clock_font";
    static final String CLOCK_DATE = "clock_date";
    static final String CLOCK_COLOR_DAY = "clock_color_day";
    static final String CLOCK_COLOR_NIGHT = "clock_color_night";
    static final String TEXT_CONTENT = "text_content";
    static final String TEXT_FONT = "text_font";
    static final String TEXT_WEIGHT = "text_weight";
    static final String TEXT_SIZE = "text_size";
    static final String TEXT_COLOR_DAY = "text_color_day";
    static final String TEXT_COLOR_NIGHT = "text_color_night";
    static final String TEXT_OPACITY = "text_opacity";
    static final String TEXT_DEFAULT = "Текст";
    static final int TEXT_DEFAULT_SIZE = 32;
    private static final int TEXT_MIN_SIZE = 8;
    static final String VOLUME_MUTE = "volume_mute";
    static final String VOLUME_ICONS = "volume_icons";
    static final String VOLUME_JOINED = "volume_joined";
    private static final String MUTE_TAG = "volume_mute_button";
    private static final int PRESS_FADE_IN_MS = 120;
    private static final int PRESS_FADE_OUT_MS = 400;
    static final String CONNECTIVITY_WIFI = "connectivity_wifi";
    static final String CONNECTIVITY_BLUETOOTH = "connectivity_bluetooth";
    static final String CONNECTIVITY_HOTSPOT = "connectivity_hotspot";
    static final String CONNECTIVITY_GPS = "connectivity_gps";
    static final String CONNECTIVITY_GPS_CLICKABLE = "connectivity_gps_clickable";
    static final String CONNECTIVITY_STYLE = "connectivity_style";
    static final long GPS_FIX_STALE_MS = 5_000L;
    private static final long WHITELIST_PROBE_COOLDOWN_MS = 15_000L;
    private static final String WHITELIST_PROBE_URL = "https://ya.ru/";
    private static long lastGpsFixAt;
    private static volatile boolean wifiWhitelist;
    private static volatile long wifiWhitelistCheckedAt;
    private static volatile boolean wifiWhitelistProbing;
    // Opacity of the volume and Wi-Fi/Bluetooth cards in percent; switched-on tiles stay opaque. Each kind has its own
    // key: the first widget of every kind keeps the plain one.
    static final String VOLUME_OPACITY = "volume_opacity";
    static final String CONNECTIVITY_OPACITY = "connectivity_opacity";
    static final int STYLE_ICONS = 0;
    static final int STYLE_STATE = 1;
    static final int STYLE_NETWORK = 2;
    // Hidden WifiManager constants: the sticky hotspot state broadcast and its states.
    static final String WIFI_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED";
    private static final int WIFI_AP_STATE_DISABLING = 10;
    private static final int WIFI_AP_STATE_ENABLING = 12;
    private static final int WIFI_AP_STATE_ENABLED = 13;
    // Volume up, volume down for each icon style; mute uses one icon in every style.
    private static final int[][] VOLUME_ICON_STYLES = {
            {R.drawable.ic_volume_up, R.drawable.ic_volume_down},
            {R.drawable.ic_plus, R.drawable.ic_minus},
            {R.drawable.ic_chevron_up, R.drawable.ic_chevron_down}
    };

    private BuiltInWidgets() {
    }

    /** Settings key of a widget: the first of its kind keeps the plain key, later ones add their ID. */
    static String key(String base, int widgetId) {
        return widgetId > -HomeActivity.BUILT_IN_STEP ? base : base + widgetId;
    }

    static String baseKey(String key) {
        return key.replaceFirst("-\\d+$", "");
    }

    /** The card color of a widget with its opacity setting, or the active theme's default opacity. */
    static int surface(Context context, int baseColor, SharedPreferences prefs, String opacityKey, int widgetId) {
        String prefKey = key(opacityKey, widgetId);
        int opacity = prefs.contains(prefKey)
                ? Math.max(0, Math.min(100, prefs.getInt(prefKey, 100)))
                : AtlasTheme.effectiveOpacity(context, night(context));
        return Color.argb(Color.alpha(baseColor) * opacity / 100,
                Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor));
    }

    static View createClock(Context context, HomeActivity.WidgetPlacement placement) {
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setGravity(Gravity.CENTER);
        LinearLayout timeLine = new LinearLayout(context);
        timeLine.setGravity(Gravity.CENTER);
        TextClock clock = new TextClock(context);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setGravity(Gravity.CENTER);
        timeLine.addView(clock);
        TextClock period = new TextClock(context);
        period.setFormat24Hour("a");
        period.setFormat12Hour("a");
        LinearLayout.LayoutParams periodParams = new LinearLayout.LayoutParams(-2, -2);
        periodParams.leftMargin = Ui.dp(context, 6);
        timeLine.addView(period, periodParams);
        group.addView(timeLine, new LinearLayout.LayoutParams(-1, -2));
        TextClock date = new TextClock(context);
        date.setFormat24Hour("EEE, d MMM, yyyy");
        date.setFormat12Hour("EEE, d MMM, yyyy");
        date.setTextSize(18);
        date.setGravity(Gravity.CENTER);
        group.addView(date, new LinearLayout.LayoutParams(-1, -2));
        updateClock(context, group, placement);
        return group;
    }

    static void updateClock(Context context, View hostView, HomeActivity.WidgetPlacement placement) {
        LinearLayout group = (LinearLayout) hostView;
        LinearLayout timeLine = (LinearLayout) group.getChildAt(0);
        boolean showDate = placement.height >= 2 * HomeActivity.WIDGET_CELL_DP;
        if (placement.clockSize == 0)
            placement.clockSize = Math.max(28, Math.min(placement.width / 5,
                    Math.round(placement.height / (showDate ? 2.2f : 1.3f))));
        int clockSize = Math.min(placement.clockSize,
                Math.max(28, Math.round(placement.height / (showDate ? 2.2f : 1.3f))));
        ((TextClock) timeLine.getChildAt(0)).setTextSize(clockSize);
        if (timeLine.getChildCount() > 1)
            ((TextClock) timeLine.getChildAt(1)).setTextSize(Math.max(16, clockSize / 4));
        TextClock date = (TextClock) group.getChildAt(1);
        date.setTextSize(Math.max(18, clockSize / 5));
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        int format = prefs.getInt(key(CLOCK_FORMAT, placement.id), 0);
        TextClock clock = (TextClock) timeLine.getChildAt(0);
        clock.setFormat24Hour(format == 2 ? "h:mm" : "HH:mm");
        clock.setFormat12Hour(format == 1 ? "HH:mm" : "h:mm");
        if (timeLine.getChildCount() > 1) {
            boolean periodVisible = format == 2 || (format == 0 && !android.text.format.DateFormat.is24HourFormat(context));
            timeLine.getChildAt(1).setVisibility(periodVisible ? View.VISIBLE : View.GONE);
        }
        Typeface face = typeface(prefs.getInt(key(CLOCK_FONT, placement.id), 0), prefs.getInt(key(CLOCK_WEIGHT, placement.id), 0));
        clock.setTypeface(face);
        ((TextClock) timeLine.getChildAt(1)).setTypeface(face);
        date.setTypeface(face);
        // Like the text widget, the color follows the day or night resources; AM/PM and the date are dimmer.
        int color = night(context) ? prefs.getInt(key(CLOCK_COLOR_NIGHT, placement.id), Color.WHITE)
                : prefs.getInt(key(CLOCK_COLOR_DAY, placement.id), Color.BLACK);
        int muted = Color.argb(Color.alpha(color) * 3 / 4, Color.red(color), Color.green(color), Color.blue(color));
        clock.setTextColor(color);
        ((TextClock) timeLine.getChildAt(1)).setTextColor(muted);
        date.setTextColor(muted);
        date.setVisibility(showDate && prefs.getBoolean(key(CLOCK_DATE, placement.id), true) ? View.VISIBLE : View.GONE);
        TextClock period = (TextClock) timeLine.getChildAt(1);
        float availableWidth = Ui.dp(context, Math.max(1, placement.width - 16));
        float timeWidth = clockTimeWidth(context, clock, period);
        if (timeWidth > availableWidth) {
            float scale = availableWidth / timeWidth;
            clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, clock.getTextSize() * scale);
            period.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, period.getTextSize() * scale);
        }
    }

    /** Font of the clock and text widgets: sans-serif, serif or monospace; thin, regular or bold. */
    static Typeface typeface(int font, int weight) {
        String[] fonts = {"sans-serif", "serif", "monospace"};
        font = Math.max(0, Math.min(2, font));
        weight = Math.max(0, Math.min(2, weight));
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? Typeface.create(Typeface.create(fonts[font], Typeface.NORMAL), weight == 0 ? 300 : weight == 1 ? 400 : 700, false)
                : Typeface.create(weight == 0 && font == 0 ? "sans-serif-light" : fonts[font], weight == 2 ? Typeface.BOLD : Typeface.NORMAL);
    }

    static View createText(Context context, HomeActivity.WidgetPlacement placement) {
        TextView view = new TextView(context);
        view.setGravity(Gravity.CENTER);
        updateText(context, view, placement);
        return view;
    }

    /** The text color follows the day or night resources of the context, like the card under it. */
    static void updateText(Context context, View hostView, HomeActivity.WidgetPlacement placement) {
        TextView view = (TextView) hostView;
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        view.setText(prefs.getString(key(TEXT_CONTENT, placement.id), TEXT_DEFAULT));
        view.setTypeface(typeface(prefs.getInt(key(TEXT_FONT, placement.id), 0), prefs.getInt(key(TEXT_WEIGHT, placement.id), 1)));
        // The chosen size is the largest one: text that does not fit a small widget shrinks to fit it.
        view.setAutoSizeTextTypeUniformWithConfiguration(TEXT_MIN_SIZE,
                Math.max(TEXT_MIN_SIZE, prefs.getInt(key(TEXT_SIZE, placement.id), TEXT_DEFAULT_SIZE)), 1, TypedValue.COMPLEX_UNIT_SP);
        view.setTextColor(night(context) ? prefs.getInt(key(TEXT_COLOR_NIGHT, placement.id), Color.WHITE)
                : prefs.getInt(key(TEXT_COLOR_DAY, placement.id), Color.BLACK));
        int bg = surface(context, palette.tileOff, prefs, TEXT_OPACITY, placement.id);
        view.setBackground(AtlasTheme.cardDrawable(context, bg, 24, palette));
        // Text shrinks to the space inside the padding; the font's own extra spacing would leave even less.
        view.setIncludeFontPadding(false);
        view.setPadding(Ui.dp(context, 12), Ui.dp(context, 2), Ui.dp(context, 12), Ui.dp(context, 2));
    }

    private static boolean night(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static float clockTimeWidth(Context context, TextClock clock, TextClock period) {
        // Reserve the widest digits so the block does not change width every minute.
        float digitWidth = 0;
        for (int digit = 0; digit <= 9; digit++)
            digitWidth = Math.max(digitWidth, clock.getPaint().measureText(Integer.toString(digit)));
        float width = digitWidth * 4 + clock.getPaint().measureText(":");
        if (period.getVisibility() == View.VISIBLE) {
            float periodWidth = 0;
            for (String label : new java.text.DateFormatSymbols().getAmPmStrings())
                periodWidth = Math.max(periodWidth, period.getPaint().measureText(label));
            width += Ui.dp(context, 6) + periodWidth;
        }
        return width;
    }

    static View createVolume(Context context, HomeActivity.WidgetPlacement placement) {
        LinearLayout panel = new LinearLayout(context);
        updateVolume(context, panel, placement);
        return panel;
    }

    /** Rebuilds the buttons: in a row for a wide widget, in a column for a tall one. */
    static void updateVolume(Context context, View hostView, HomeActivity.WidgetPlacement placement) {
        LinearLayout panel = (LinearLayout) hostView;
        panel.removeAllViews();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        AudioManager audio = context.getSystemService(AudioManager.class);
        boolean horizontal = placement.width >= placement.height;
        boolean showMute = prefs.getBoolean(key(VOLUME_MUTE, placement.id), true);
        boolean joined = prefs.getBoolean(key(VOLUME_JOINED, placement.id), false);
        int[] icons = VOLUME_ICON_STYLES[Math.max(0, Math.min(VOLUME_ICON_STYLES.length - 1, prefs.getInt(key(VOLUME_ICONS, placement.id), 0)))];
        panel.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        // A joined block draws one card behind the buttons; separate buttons have a card each.
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int surface = surface(context, palette.tileOff, prefs, VOLUME_OPACITY, placement.id);
        panel.setBackground(joined ? AtlasTheme.cardDrawable(context, surface, 24, palette) : null);
        panel.setPadding(joined ? Ui.dp(context, 4) : 0, joined ? Ui.dp(context, 4) : 0, joined ? Ui.dp(context, 4) : 0, joined ? Ui.dp(context, 4) : 0);
        int buttonLength = (horizontal ? placement.width : placement.height) / (showMute ? 3 : 2);
        int iconSize = Math.max(16, Math.min(64, Math.min(buttonLength, horizontal ? placement.height : placement.width) / 2));
        // Volume down is on the left of a row and at the bottom of a column.
        int[] directions = horizontal
                ? new int[]{AudioManager.ADJUST_LOWER, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.ADJUST_RAISE}
                : new int[]{AudioManager.ADJUST_RAISE, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.ADJUST_LOWER};
        ColorStateList iconTint = new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_selected},
                        new int[]{android.R.attr.state_pressed},
                        new int[0]
                },
                new int[]{palette.onAccent, palette.onAccent, palette.text}
        );
        for (int direction : directions) {
            boolean mute = direction == AudioManager.ADJUST_TOGGLE_MUTE;
            if (mute && !showMute) continue;
            FrameLayout button = new FrameLayout(context);
            int radius = joined ? 20 : 24;
            // Volume buttons hold no state, so they light up only while pressed; the mute button stays lit while muted.
            StateListDrawable tile = new StateListDrawable();
            tile.addState(new int[]{android.R.attr.state_pressed}, Ui.rounded(palette.accent, Ui.dp(context, radius)));
            tile.addState(new int[]{android.R.attr.state_selected}, Ui.rounded(palette.accent, Ui.dp(context, radius)));
            if (!joined) tile.addState(new int[0], AtlasTheme.cardDrawable(context, surface, radius, palette));
            tile.setEnterFadeDuration(PRESS_FADE_IN_MS);
            tile.setExitFadeDuration(PRESS_FADE_OUT_MS);
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple), tile,
                    Ui.rounded(Color.WHITE, Ui.dp(context, radius))));
            if (mute) button.setTag(MUTE_TAG);
            else button.setContentDescription(direction == AudioManager.ADJUST_RAISE ? "Прибавить громкость" : "Убавить громкость");
            button.setOnClickListener(v -> {
                // FLAG_SHOW_UI shows the system volume panel, as hardware keys do.
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
                panel.post(() -> updateVolumeMute(context, panel));
            });
            ImageView image = new ImageView(context);
            image.setImageResource(direction == AudioManager.ADJUST_RAISE ? icons[0]
                    : direction == AudioManager.ADJUST_LOWER ? icons[1] : R.drawable.ic_volume_off);
            image.setDuplicateParentStateEnabled(true);
            image.setImageTintList(iconTint);
            button.addView(image, new FrameLayout.LayoutParams(Ui.dp(context, iconSize), Ui.dp(context, iconSize), Gravity.CENTER));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(horizontal ? 0 : -1, horizontal ? -1 : 0, 1);
            // Separate cards keep a gap between them but reach the widget edges, level with the neighbours.
            if (!joined && panel.getChildCount() > 0) {
                if (horizontal) params.leftMargin = Ui.dp(context, 6);
                else params.topMargin = Ui.dp(context, 6);
            }
            panel.addView(button, params);
        }
        updateVolumeMute(context, panel);
    }

    /** Shows the mute state in place: rebuilding the buttons on every volume change would cut their fade short. */
    static void updateVolumeMute(Context context, View hostView) {
        View button = hostView.findViewWithTag(MUTE_TAG);
        if (button == null) return;
        boolean muted = context.getSystemService(AudioManager.class).isStreamMute(AudioManager.STREAM_MUSIC);
        button.setSelected(muted);
        button.setContentDescription(muted ? "Включить звук" : "Выключить звук");
    }

    static View createConnectivity(Context context, HomeActivity.WidgetPlacement placement) {
        LinearLayout panel = new LinearLayout(context);
        updateConnectivity(context, panel, placement);
        return panel;
    }

    /**
     * Rebuilds the Wi-Fi, Bluetooth, hotspot and GPS tiles: in a row for a wide widget, in a column for a tall one.
     * A wide tile puts its text beside the icon, a narrow one under it.
     */
    // BLUETOOTH_CONNECT exists from API 31; with targetSdk 28 the BLUETOOTH and BLUETOOTH_ADMIN grants apply.
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static void updateConnectivity(Context context, View hostView, HomeActivity.WidgetPlacement placement) {
        LinearLayout panel = (LinearLayout) hostView;
        panel.removeAllViews();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        WifiManager wifi = prefs.getBoolean(key(CONNECTIVITY_WIFI, placement.id), true)
                ? context.getApplicationContext().getSystemService(WifiManager.class) : null;
        BluetoothAdapter bluetooth = prefs.getBoolean(key(CONNECTIVITY_BLUETOOTH, placement.id), true) ? BluetoothAdapter.getDefaultAdapter() : null;
        boolean hotspot = prefs.getBoolean(key(CONNECTIVITY_HOTSPOT, placement.id), false);
        LocationManager location = prefs.getBoolean(key(CONNECTIVITY_GPS, placement.id), false)
                ? context.getSystemService(LocationManager.class) : null;
        boolean gpsClickable = prefs.getBoolean(key(CONNECTIVITY_GPS_CLICKABLE, placement.id), false);
        int style = prefs.getInt(key(CONNECTIVITY_STYLE, placement.id), STYLE_STATE);
        int tiles = (wifi == null ? 0 : 1) + (bluetooth == null ? 0 : 1) + (hotspot ? 1 : 0) + (location == null ? 0 : 1);
        if (tiles == 0) return;
        int width = placement.width;
        int height = placement.height;
        if (context instanceof HomeActivity) {
            // On the desktop the widget sits inside the default widget padding.
            Rect hostPadding = AppWidgetHostView.getDefaultPaddingForWidget(context,
                    new ComponentName(context, HomeActivity.class), null);
            float density = context.getResources().getDisplayMetrics().density;
            width -= Math.round((hostPadding.left + hostPadding.right) / density);
            height -= Math.round((hostPadding.top + hostPadding.bottom) / density);
        }
        boolean horizontal = width >= height;
        panel.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int tileWidth = horizontal ? width / tiles : width;
        int tileHeight = horizontal ? height : height / tiles;
        int tileSize = Math.max(1, Math.min(tileWidth, tileHeight));
        int besideIcon = Math.max(16, Math.min(48, tileSize * 2 / 5));
        // Beside its text the icon keeps its place: a centred row would shift as the text changes.
        int start = Math.max(10, Math.min(32, (tileHeight - besideIcon) / 2));
        // Text goes beside the icon in a wide tile (from 3:2) with room for "Bluetooth"; longer names are ellipsized.
        boolean beside = style != STYLE_ICONS && tileWidth * 2 >= tileHeight * 3
                && tileWidth - start - besideIcon - 12 - 10 >= 80;
        boolean below = style != STYLE_ICONS && !beside;
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int offSurface = surface(context, palette.tileOff, prefs, CONNECTIVITY_OPACITY, placement.id);
        int iconSize = beside ? besideIcon : Math.max(16, Math.min(48, below ? tileSize / 3 : tileSize * 2 / 5));
        for (int i = 0; i < 4; i++) {
            boolean isWifi = i == 0;
            boolean isHotspot = i == 2;
            boolean isGps = i == 3;
            if (isWifi ? wifi == null : isHotspot ? !hotspot : isGps ? location == null : bluetooth == null) continue;
            boolean on, off, turningOn, active, soft = false;
            String name = isWifi ? "Wi-Fi" : isHotspot ? "Точка доступа" : isGps ? "GPS" : "Bluetooth";
            String status;
            if (isWifi) {
                int state = wifi.getWifiState();
                on = state == WifiManager.WIFI_STATE_ENABLED;
                off = state == WifiManager.WIFI_STATE_DISABLED;
                turningOn = state == WifiManager.WIFI_STATE_ENABLING;
                boolean connected = on && isWifiConnected(wifi);
                boolean internet = connected && wifiHasInternet(context);
                if (!connected || internet) clearWifiWhitelist();
                boolean whitelist = connected && !internet && wifiWhitelist;
                active = internet;
                soft = whitelist;
                status = off ? "Выкл"
                        : !on ? turningOn ? "Включается…" : "Выключается…"
                        : !connected ? "Нет сети"
                        : whitelist ? "Белые списки"
                        : !internet ? "Без интернета"
                        : style == STYLE_NETWORK ? wifiNetwork(wifi) : "Вкл";
            } else if (isHotspot) {
                // The sticky broadcast keeps the current state; a failed start counts as off.
                Intent ap = context.registerReceiver(null, new IntentFilter(WIFI_AP_STATE_CHANGED));
                int state = ap == null ? 0 : ap.getIntExtra("wifi_state", 0);
                on = state == WIFI_AP_STATE_ENABLED;
                turningOn = state == WIFI_AP_STATE_ENABLING;
                off = !on && !turningOn && state != WIFI_AP_STATE_DISABLING;
                active = on;
                status = off ? "Выкл"
                        : !on ? turningOn ? "Включается…" : "Выключается…"
                        : "Вкл";
            } else if (isGps) {
                on = isGpsEnabled(location);
                if (!on) clearGpsFix();
                off = !on;
                turningOn = false;
                active = on && hasGpsFix(context, location);
                status = off ? "Выкл"
                        : !active ? "Поиск…"
                        : style == STYLE_NETWORK ? "Активен" : "Вкл";
            } else {
                int state = bluetooth.getState();
                on = state == BluetoothAdapter.STATE_ON;
                off = state == BluetoothAdapter.STATE_OFF;
                turningOn = state == BluetoothAdapter.STATE_TURNING_ON;
                String device = on ? bluetoothConnectedDevice(bluetooth) : null;
                active = device != null;
                status = off ? "Выкл"
                        : !on ? turningOn ? "Включается…" : "Выключается…"
                        : device == null ? "Не подключено"
                        : style == STYLE_NETWORK ? device : "Вкл";
            }
            LinearLayout button = new LinearLayout(context);
            button.setOrientation(below ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            button.setGravity(beside ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
            button.setPadding(Ui.dp(context, beside ? start : 10), 0, Ui.dp(context, 10), 0);
            int radius = Ui.dp(context, 24);
            boolean filled = active;
            boolean outlined = on && !active && !soft;
            int iconColor = filled ? palette.onAccent : soft ? palette.softContent : outlined ? palette.accent : palette.text;
            int textColor = filled ? palette.onAccent : soft ? palette.softContent : palette.text;
            int statusColor = filled ? palette.onAccent : soft ? palette.softContent : palette.textMuted;
            Drawable shape;
            if (filled) {
                shape = Ui.rounded(palette.accent, radius);
            } else if (soft) {
                GradientDrawable card = new GradientDrawable();
                card.setColor(blendColor(offSurface, palette.accent, 0.30f));
                card.setCornerRadius(radius);
                card.setStroke(Ui.dp(context, 2), palette.accent, Ui.dp(context, 8), Ui.dp(context, 6));
                shape = card;
            } else if (outlined) {
                GradientDrawable card = new GradientDrawable();
                card.setColor(offSurface);
                card.setCornerRadius(radius);
                card.setStroke(Ui.dp(context, 2), palette.accent);
                shape = card;
            } else {
                shape = AtlasTheme.cardDrawable(context, offSurface, 24, palette);
            }
            boolean clickable = !isGps || gpsClickable;
            button.setBackground(clickable
                    ? new RippleDrawable(ColorStateList.valueOf(palette.ripple), shape, Ui.rounded(Color.WHITE, radius))
                    : shape);
            button.setContentDescription(name + ": " + status);
            if (clickable) {
                button.setOnClickListener(v -> {
                    if (!on && !off) return;
                    if (isHotspot) {
                        setHotspotEnabled(context, !on);
                        return;
                    }
                    if (isGps) {
                        toggleGps(context, !on);
                        return;
                    }
                    // Android 10+ lets only apps targeting API 28 or lower switch Wi-Fi.
                    if (!(isWifi ? wifi.setWifiEnabled(!on) : on ? bluetooth.disable() : bluetooth.enable()))
                        Toast.makeText(context, isWifi ? "Не удалось переключить Wi-Fi"
                                : "Не удалось переключить Bluetooth", Toast.LENGTH_SHORT).show();
                });
            }
            ImageView image = new ImageView(context);
            image.setImageResource(isWifi ? R.drawable.ic_wifi : isHotspot ? R.drawable.ic_hotspot
                    : isGps ? R.drawable.ic_gps : R.drawable.ic_bluetooth);
            image.setAlpha(on || off ? 1f : 0.5f);
            image.setImageTintList(ColorStateList.valueOf(iconColor));
            button.addView(image, new LinearLayout.LayoutParams(Ui.dp(context, iconSize), Ui.dp(context, iconSize)));
            if (beside) {
                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.addView(tileText(context, name, 18, textColor));
                texts.addView(tileText(context, status, 14, statusColor));
                LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(-2, -2);
                textParams.leftMargin = Ui.dp(context, 12);
                button.addView(texts, textParams);
            } else if (below) {
                // The icon already names the tile; only its state goes under it.
                LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(-2, -2);
                textParams.topMargin = Ui.dp(context, 4);
                button.addView(tileText(context, status, 14, statusColor), textParams);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(horizontal ? 0 : -1, horizontal ? -1 : 0, 1);
            // A gap between the tiles, none at the widget edges, level with the neighbours.
            if (panel.getChildCount() > 0) {
                if (horizontal) params.leftMargin = Ui.dp(context, 6);
                else params.topMargin = Ui.dp(context, 6);
            }
            panel.addView(button, params);
        }
    }

    /**
     * Starts or stops the Wi-Fi hotspot like the system settings do. TetheringManager is a system API; apps may call
     * it with the "modify system settings" access when the operator needs no tethering check, as in the car.
     */
    @SuppressLint("WrongConstant")
    private static void setHotspotEnabled(Context context, boolean enable) {
        if (!Settings.System.canWrite(context)) {
            Toast.makeText(context, "Разрешите изменение системных настроек, чтобы переключать точку доступа",
                    Toast.LENGTH_LONG).show();
            context.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + context.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        try {
            Object tethering = context.getSystemService("tethering");
            Class<?> manager = Class.forName("android.net.TetheringManager");
            if (!enable) {
                manager.getMethod("stopTethering", int.class).invoke(tethering, 0 /* TETHERING_WIFI */);
                return;
            }
            Class<?> callback = Class.forName("android.net.TetheringManager$StartTetheringCallback");
            Object listener = Proxy.newProxyInstance(callback.getClassLoader(), new Class<?>[]{callback}, (proxy, method, args) -> {
                if ("onTetheringFailed".equals(method.getName()))
                    Toast.makeText(context, "Не удалось включить точку доступа", Toast.LENGTH_SHORT).show();
                return null;
            });
            manager.getMethod("startTethering", int.class, Executor.class, callback)
                    .invoke(tethering, 0 /* TETHERING_WIFI */, (Executor) new Handler(Looper.getMainLooper())::post, listener);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Toast.makeText(context, "Не удалось переключить точку доступа", Toast.LENGTH_SHORT).show();
        }
    }

    private static int blendColor(int base, int accent, float ratio) {
        int r = Math.round(Color.red(base) + (Color.red(accent) - Color.red(base)) * ratio);
        int g = Math.round(Color.green(base) + (Color.green(accent) - Color.green(base)) * ratio);
        int b = Math.round(Color.blue(base) + (Color.blue(accent) - Color.blue(base)) * ratio);
        return Color.argb(Color.alpha(base), r, g, b);
    }

    private static TextView tileText(Context context, String value, float sizeSp, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    /** The connected network; Android hides its name without location access or with location off. */
    private static String wifiNetwork(WifiManager wifi) {
        WifiInfo info = wifi.getConnectionInfo();
        if (info == null || info.getSupplicantState() != SupplicantState.COMPLETED) return "Нет сети";
        String ssid = info.getSSID();
        if (ssid == null || "<unknown ssid>".equals(ssid)) return "Подключено";
        return ssid.length() > 1 && ssid.startsWith("\"") && ssid.endsWith("\"") ? ssid.substring(1, ssid.length() - 1) : ssid;
    }

    private static boolean isWifiConnected(WifiManager wifi) {
        WifiInfo info = wifi.getConnectionInfo();
        return info != null && info.getSupplicantState() == SupplicantState.COMPLETED;
    }

    /** True when the active Wi-Fi network has validated internet connectivity. */
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private static boolean wifiHasInternet(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        try {
            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    static void clearWifiWhitelist() {
        wifiWhitelist = false;
        wifiWhitelistCheckedAt = 0;
    }

    /**
     * Checks whether ya.ru responds over an unvalidated Wi-Fi connection (carrier/network whitelist mode).
     * Runs at most once per cooldown interval on a short-lived background thread and notifies on state change.
     */
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static void probeWifiWhitelistIfNeeded(Context context, Runnable onChanged) {
        WifiManager wifi = context.getApplicationContext().getSystemService(WifiManager.class);
        if (wifi == null || wifi.getWifiState() != WifiManager.WIFI_STATE_ENABLED || !isWifiConnected(wifi)) {
            if (wifiWhitelist) {
                clearWifiWhitelist();
                if (onChanged != null) onChanged.run();
            }
            return;
        }
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return;
        Network wifiNet = null;
        try {
            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                        if (wifiWhitelist) {
                            clearWifiWhitelist();
                            if (onChanged != null) onChanged.run();
                        }
                        return;
                    }
                    wifiNet = network;
                }
            }
        } catch (RuntimeException ignored) {
        }
        if (wifiNet == null || wifiWhitelistProbing) return;
        long now = SystemClock.elapsedRealtime();
        if (wifiWhitelistCheckedAt != 0 && now - wifiWhitelistCheckedAt < WHITELIST_PROBE_COOLDOWN_MS) return;
        wifiWhitelistProbing = true;
        final Network target = wifiNet;
        final Context appContext = context.getApplicationContext();
        new Thread(() -> {
            boolean reachable = false;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) target.openConnection(new URL(WHITELIST_PROBE_URL));
                conn.setRequestMethod("HEAD");
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3000);
                int code = conn.getResponseCode();
                reachable = code >= 200 && code < 500;
            } catch (IOException | RuntimeException ignored) {
            } finally {
                if (conn != null) conn.disconnect();
                if (wifiHasInternet(appContext)) reachable = false;
                boolean prev = wifiWhitelist;
                wifiWhitelist = reachable;
                wifiWhitelistCheckedAt = SystemClock.elapsedRealtime();
                wifiWhitelistProbing = false;
                if (prev != reachable && onChanged != null) {
                    new Handler(Looper.getMainLooper()).post(onChanged);
                }
            }
        }, "atlas-whitelist-probe").start();
    }

    /** Records a received GPS or mock fix; returns true when the tile state should refresh. */
    @SuppressWarnings("deprecation")
    static boolean recordLocation(Location location) {
        if (location == null) return false;
        if (!location.isFromMockProvider() && !LocationManager.GPS_PROVIDER.equals(location.getProvider())) return false;
        boolean wasFresh = isGpsFixFresh();
        lastGpsFixAt = SystemClock.elapsedRealtime();
        return !wasFresh;
    }

    static boolean isGpsFixFresh() {
        return gpsFixRemainingMs() > 0;
    }

    static long gpsFixRemainingMs() {
        if (lastGpsFixAt == 0) return 0;
        long remaining = GPS_FIX_STALE_MS - (SystemClock.elapsedRealtime() - lastGpsFixAt);
        return Math.max(0, remaining);
    }

    static void clearGpsFix() {
        lastGpsFixAt = 0;
    }

    private static boolean isGpsEnabled(LocationManager location) {
        if (location == null) return false;
        boolean enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? location.isLocationEnabled()
                : location.isProviderEnabled(LocationManager.GPS_PROVIDER);
        return enabled && location.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    @SuppressLint("MissingPermission")
    private static boolean hasGpsFix(Context context, LocationManager location) {
        if (isGpsFixFresh()) return true;
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                Location last = location.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (last != null) {
                    long fixAtMs = last.getElapsedRealtimeNanos() / 1_000_000L;
                    long ageMs = SystemClock.elapsedRealtime() - fixAtMs;
                    if (ageMs >= 0 && ageMs < GPS_FIX_STALE_MS) {
                        lastGpsFixAt = fixAtMs;
                        return true;
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }
        return false;
    }

    /**
     * Switches location directly when WRITE_SECURE_SETTINGS was granted via ADB; otherwise opens the system location
     * settings screen.
     */
    @SuppressWarnings("deprecation")
    private static void toggleGps(Context context, boolean enable) {
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) {
            try {
                int mode = enable ? Settings.Secure.LOCATION_MODE_HIGH_ACCURACY : Settings.Secure.LOCATION_MODE_OFF;
                if (Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.LOCATION_MODE, mode)) {
                    if (!enable) clearGpsFix();
                    return;
                }
            } catch (RuntimeException ignored) {
            }
        }
        try {
            context.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Toast.makeText(context, "Не удалось открыть настройки геолокации", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressLint("MissingPermission")
    private static String bluetoothConnectedDevice(BluetoothAdapter bluetooth) {
        for (BluetoothDevice device : bluetooth.getBondedDevices()) {
            try {
                // isConnected is hidden on API 30 but open to apps; the public API reports only per profile.
                if ((boolean) BluetoothDevice.class.getMethod("isConnected").invoke(device)) {
                    return device.getName() != null ? device.getName() : device.getAddress();
                }
            } catch (ReflectiveOperationException e) {
                return "Вкл";
            }
        }
        return null;
    }
}
