package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Built-in informational telemetry panel ({@link HomeActivity#INFO_WIDGET_ID}) and engine-hours
 * card ({@link HomeActivity#ENGINE_HOURS_WIDGET_ID}). Both follow the launcher day/night theme
 * ({@code neutral_text}, {@code neutral_muted}, {@code tile_off}) and support per-widget settings.
 */
final class InfoWidgets {
    // Info panel metric toggle keys (multi-instance via BuiltInWidgets.key).
    static final String INFO_AMBIENT = "info_ambient";
    static final String INFO_INDOOR = "info_indoor";
    static final String INFO_FUEL = "info_fuel";
    static final String INFO_RANGE = "info_range";
    static final String INFO_CPU = "info_cpu";
    static final String INFO_RAM = "info_ram";
    static final String INFO_RPM = "info_rpm";
    static final String INFO_SPEED = "info_speed";
    static final String INFO_COOLANT = "info_coolant";
    static final String INFO_GEAR = "info_gear";
    static final String INFO_DRIVE_MODE = "info_drive_mode";
    static final String INFO_ENGINE_HOURS = "info_engine_hours";

    static final String INFO_JOINED = "info_joined";
    static final String INFO_SHOW_BARS = "info_show_bars";
    static final String INFO_OPACITY = "info_opacity";

    // Engine hours widget keys (multi-instance via BuiltInWidgets.key).
    static final String EH_PRIMARY = "eh_primary"; // 0 = since service, 1 = total
    static final String EH_SHOW_BAR = "eh_show_bar";
    static final String EH_SHOW_SESSION = "eh_show_session";
    static final String EH_OPACITY = "eh_opacity";

    static final String[] INFO_METRIC_KEYS = {
            INFO_AMBIENT, INFO_INDOOR, INFO_FUEL, INFO_RANGE,
            INFO_CPU, INFO_RAM, INFO_RPM, INFO_SPEED,
            INFO_COOLANT, INFO_GEAR, INFO_DRIVE_MODE, INFO_ENGINE_HOURS
    };
    static final String[] INFO_METRIC_NAMES = {
            "Температура на улице (GIB / ГУ)",
            "Температура в салоне (GIB / ГУ)",
            "Топливо (GIB / ГУ)",
            "Запас хода (GIB / ГУ)",
            "Нагрузка CPU",
            "Память RAM",
            "Обороты двигателя (ADB VHAL)",
            "Скорость (ADB VHAL)",
            "Температура ОЖ (ADB VHAL)",
            "Передача (ADB VHAL)",
            "Режим езды (GIB / ГУ)",
            "Моточасы"
    };
    static final boolean[] INFO_METRIC_DEFAULTS = {
            true, true, true, false,
            true, true, false, false,
            false, false, false, false
    };

    // Atlas muted metric accents (darkened 30% on light day theme for contrast, as in AtlasAppWidget).
    private static final int COLOR_CPU = 0xFF7893A0;
    private static final int COLOR_RAM = 0xFFC49A62;
    private static final int COLOR_FUEL = 0xFF8BA37A;
    private static final int COLOR_RPM = 0xFFD08770;
    private static final int COLOR_OK = 0xFF7FA67A;
    private static final int COLOR_WARN = 0xFFD08770;
    private static final int COLOR_OVERDUE = 0xFFDF6B6B;

    private static final double MAX_RPM_SCALE = 6_500.0;

    private InfoWidgets() {
    }

    static boolean isInfoPrefKey(String baseKey) {
        if (baseKey == null) return false;
        return baseKey.startsWith("info_");
    }

    static boolean isEngineHoursPrefKey(String baseKey) {
        if (baseKey == null) return false;
        return baseKey.startsWith("eh_") || baseKey.startsWith("engine_hours_");
    }

    /** Returns the {@link TelemetryHub} demand bitmask required by a single info widget. */
    static int demandForInfoWidget(SharedPreferences prefs, int widgetId) {
        int mask = 0;
        if (metricEnabled(prefs, widgetId, 0) || metricEnabled(prefs, widgetId, 1)
                || metricEnabled(prefs, widgetId, 2) || metricEnabled(prefs, widgetId, 3)) {
            mask |= TelemetryHub.NEED_CAR_SENSORS;
        }
        if (metricEnabled(prefs, widgetId, 4) || metricEnabled(prefs, widgetId, 5)) {
            mask |= TelemetryHub.NEED_SYSTEM_METRICS;
        }
        if (metricEnabled(prefs, widgetId, 6) || metricEnabled(prefs, widgetId, 11)) {
            mask |= TelemetryHub.NEED_VHAL_RPM;
        }
        if (metricEnabled(prefs, widgetId, 7)) mask |= TelemetryHub.NEED_VHAL_SPEED;
        if (metricEnabled(prefs, widgetId, 8)) mask |= TelemetryHub.NEED_VHAL_COOLANT;
        if (metricEnabled(prefs, widgetId, 9)) mask |= TelemetryHub.NEED_VHAL_GEAR;
        if (metricEnabled(prefs, widgetId, 10)) mask |= TelemetryHub.NEED_DRIVE_MODE;
        return mask;
    }

    static boolean metricEnabled(SharedPreferences prefs, int widgetId, int index) {
        return prefs.getBoolean(BuiltInWidgets.key(INFO_METRIC_KEYS[index], widgetId), INFO_METRIC_DEFAULTS[index]);
    }

    static TelemetryHub.Snapshot demoSnapshot() {
        FuelCalculator fuel = FuelCalculator.of(68.0, FuelCalculator.DEFAULT_MULTIPLIER, FuelCalculator.DEFAULT_OFFSET);
        EngineHoursTracker.Snapshot eh = new EngineHoursTracker.Snapshot(
                Math.round(312.4 * 3600),
                Math.round(64.5 * 3600),
                42 * 60L,
                EngineHoursTracker.DEFAULT_SERVICE_INTERVAL_HOURS,
                true,
                820.0
        );
        return new TelemetryHub.Snapshot(
                18.5, 22.0, fuel, 68.0, 420,
                24, 58,
                820.0, 62, 89.0, 94.0, "D",
                "Комфорт",
                true, "Подключено",
                11, 16, true,
                eh
        );
    }

    // ---- Info panel widget ----

    static View createInfo(Context context, HomeActivity.WidgetPlacement placement, TelemetryHub.Snapshot snapshot) {
        LinearLayout root = new LinearLayout(context);
        updateInfo(context, root, placement, snapshot);
        return root;
    }

    static void updateInfo(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                           TelemetryHub.Snapshot snapshot) {
        LinearLayout root = (LinearLayout) hostView;
        root.removeAllViews();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        boolean joined = prefs.getBoolean(BuiltInWidgets.key(INFO_JOINED, placement.id), true);
        boolean showBars = prefs.getBoolean(BuiltInWidgets.key(INFO_SHOW_BARS, placement.id), true);
        int surface = BuiltInWidgets.surface(context, R.color.tile_off, prefs, INFO_OPACITY, placement.id);
        boolean night = isNight(context);

        List<MetricItem> items = buildMetrics(prefs, placement.id, snapshot, night);
        if (items.isEmpty()) return;

        int columns = chooseColumns(items.size(), placement.width, placement.height);
        int rows = (items.size() + columns - 1) / columns;

        root.setOrientation(LinearLayout.VERTICAL);
        if (joined) {
            root.setBackground(Ui.rounded(surface, Ui.dp(context, 24)));
            int pad = Ui.dp(context, 8);
            root.setPadding(pad, pad, pad, pad);
        } else {
            root.setBackground(null);
            root.setPadding(0, 0, 0, 0);
        }

        int cellW = Math.max(48, placement.width / columns);
        int cellH = Math.max(48, placement.height / rows);
        int dividerColor = night ? 0x28FFFFFF : 0x1F202124;

        for (int r = 0; r < rows; r++) {
            if (joined && r > 0) {
                View hDiv = new View(context);
                hDiv.setBackgroundColor(dividerColor);
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(context, 1)));
                dp.setMargins(Ui.dp(context, 8), Ui.dp(context, 2), Ui.dp(context, 8), Ui.dp(context, 2));
                root.addView(hDiv, dp);
            }
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int c = 0; c < columns; c++) {
                int index = r * columns + c;
                if (joined && c > 0 && index < items.size()) {
                    View vDiv = new View(context);
                    vDiv.setBackgroundColor(dividerColor);
                    LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Math.max(1, Ui.dp(context, 1)), -1);
                    dp.setMargins(Ui.dp(context, 2), Ui.dp(context, 8), Ui.dp(context, 2), Ui.dp(context, 8));
                    row.addView(vDiv, dp);
                }
                if (index < items.size()) {
                    View cell = buildMetricCell(context, items.get(index), cellW, cellH, joined, surface, showBars, night);
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1f);
                    if (!joined) {
                        int m = Ui.dp(context, 3);
                        cp.setMargins(m, m, m, m);
                    }
                    row.addView(cell, cp);
                } else {
                    row.addView(new View(context), new LinearLayout.LayoutParams(0, -1, 1f));
                }
            }
            root.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
    }

    /** Chooses a balanced column count for {@code count} metrics inside {@code widthDp x heightDp}. */
    static int chooseColumns(int count, int widthDp, int heightDp) {
        if (count <= 1) return 1;
        float aspect = (float) Math.max(1, widthDp) / Math.max(1, heightDp);
        if (aspect >= 1.6f) {
            if (count <= 5) return count;
            return Math.min(4, (count + 1) / 2);
        }
        if (aspect <= 0.65f) {
            return count <= 5 ? 1 : 2;
        }
        if (count == 2) return widthDp >= heightDp ? 2 : 1;
        if (count <= 4) return 2;
        return widthDp >= heightDp ? 3 : 2;
    }

    private static View buildMetricCell(Context context, MetricItem item, int cellW, int cellH,
                                        boolean joined, int surface, boolean showBars, boolean night) {
        LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        int padH = Ui.dp(context, Math.max(6, Math.min(12, cellW / 12)));
        int padV = Ui.dp(context, Math.max(4, Math.min(10, cellH / 12)));
        cell.setPadding(padH, padV, padH, padV);
        if (!joined) {
            cell.setBackground(Ui.rounded(surface, Ui.dp(context, 24)));
        }

        int textColor = context.getColor(R.color.neutral_text);
        int mutedColor = context.getColor(R.color.neutral_muted);
        int minSide = Math.min(cellW, cellH);
        int labelSp = Math.max(11, Math.min(14, minSide / 7));
        int valueSp = Math.max(16, Math.min(28, minSide / 4));
        int iconDp = Math.max(14, Math.min(20, minSide / 5));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER);
        if (item.iconRes != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(item.iconRes);
            icon.setImageTintList(ColorStateList.valueOf(item.accentColor != 0 ? item.accentColor : mutedColor));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, iconDp), Ui.dp(context, iconDp));
            ip.rightMargin = Ui.dp(context, 4);
            header.addView(icon, ip);
        }
        TextView title = singleLineText(context, item.label, labelSp, mutedColor, false);
        header.addView(title);
        cell.addView(header, new LinearLayout.LayoutParams(-2, -2));

        TextView value = singleLineText(context, item.value, valueSp, textColor, true);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
        vp.topMargin = Ui.dp(context, 2);
        cell.addView(value, vp);

        if (item.subValue != null && !item.subValue.isEmpty() && cellH >= 74) {
            TextView sub = singleLineText(context, item.subValue, Math.max(10, labelSp - 1), mutedColor, false);
            cell.addView(sub, new LinearLayout.LayoutParams(-2, -2));
        }

        if (showBars && item.progress >= 0 && cellH >= 64) {
            int barHeight = Ui.dp(context, 5);
            int trackColor = night ? 0x2AFFFFFF : 0x26202124;
            int fillColor = item.accentColor != 0 ? item.accentColor : themedAccent(COLOR_CPU, night);
            View bar = progressBar(context, item.progress, barHeight, trackColor, fillColor);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, barHeight);
            bp.topMargin = Ui.dp(context, 5);
            bp.leftMargin = Ui.dp(context, 4);
            bp.rightMargin = Ui.dp(context, 4);
            cell.addView(bar, bp);
        }

        cell.setContentDescription(item.label + ": " + item.value);
        return cell;
    }

    private static List<MetricItem> buildMetrics(SharedPreferences prefs, int widgetId,
                                                 TelemetryHub.Snapshot snap, boolean night) {
        List<MetricItem> items = new ArrayList<>();
        if (metricEnabled(prefs, widgetId, 0)) {
            items.add(new MetricItem("Улица", formatTemp(snap == null ? null : snap.ambientTempC),
                    null, R.drawable.ic_temperature, -1, 0));
        }
        if (metricEnabled(prefs, widgetId, 1)) {
            items.add(new MetricItem("Салон", formatTemp(snap == null ? null : snap.indoorTempC),
                    null, R.drawable.ic_temperature, -1, 0));
        }
        if (metricEnabled(prefs, widgetId, 2)) {
            FuelCalculator fuel = snap == null ? null : snap.fuel;
            String val = fuel == null ? "—" : fuel.litersText();
            String sub = null;
            if (snap != null && snap.fuelRangeKm != null) {
                sub = "~" + snap.fuelRangeKm + " км";
            } else if (fuel != null) {
                sub = fuel.percent + "%";
            }
            items.add(new MetricItem("Топливо", val, sub, R.drawable.ic_fuel,
                    fuel == null ? 0 : fuel.percent, themedAccent(COLOR_FUEL, night)));
        }
        if (metricEnabled(prefs, widgetId, 3)) {
            Integer range = snap == null ? null : snap.fuelRangeKm;
            items.add(new MetricItem("Запас", range == null ? "—" : range + " км",
                    null, R.drawable.ic_fuel, -1, themedAccent(COLOR_FUEL, night)));
        }
        if (metricEnabled(prefs, widgetId, 4)) {
            Integer cpu = snap == null ? null : snap.cpuPercent;
            items.add(new MetricItem("CPU", cpu == null ? "—" : cpu + "%",
                    null, R.drawable.ic_cpu, cpu == null ? 0 : cpu, themedAccent(COLOR_CPU, night)));
        }
        if (metricEnabled(prefs, widgetId, 5)) {
            Integer ram = snap == null ? null : snap.ramPercent;
            items.add(new MetricItem("RAM", ram == null ? "—" : ram + "%",
                    null, R.drawable.ic_cpu, ram == null ? 0 : ram, themedAccent(COLOR_RAM, night)));
        }
        if (metricEnabled(prefs, widgetId, 6)) {
            Double rpm = snap == null ? null : snap.rpm;
            int pct = rpm == null ? 0 : (int) Math.max(0, Math.min(100, Math.round(rpm * 100.0 / MAX_RPM_SCALE)));
            String val = rpm == null ? "—" : String.valueOf(Math.max(0, Math.round(rpm)));
            items.add(new MetricItem("Обороты", val, rpm == null ? null : "об/мин", R.drawable.ic_rpm,
                    pct, themedAccent(COLOR_RPM, night)));
        }
        if (metricEnabled(prefs, widgetId, 7)) {
            Integer speed = snap == null ? null : snap.speedKmh;
            items.add(new MetricItem("Скорость", speed == null ? "—" : speed + " км/ч",
                    null, R.drawable.ic_rpm, -1, 0));
        }
        if (metricEnabled(prefs, widgetId, 8)) {
            items.add(new MetricItem("ОЖ", formatTemp(snap == null ? null : snap.coolantTempC),
                    null, R.drawable.ic_temperature, -1, themedAccent(COLOR_RPM, night)));
        }
        if (metricEnabled(prefs, widgetId, 9)) {
            String gear = snap == null || snap.gear == null ? "—" : snap.gear;
            items.add(new MetricItem("Передача", gear, null, R.drawable.ic_rpm, -1, 0));
        }
        if (metricEnabled(prefs, widgetId, 10)) {
            String mode = snap == null || snap.driveMode == null ? "—" : snap.driveMode;
            items.add(new MetricItem("Режим", mode, null, R.drawable.ic_rpm, -1, themedAccent(COLOR_CPU, night)));
        }
        if (metricEnabled(prefs, widgetId, 11)) {
            EngineHoursTracker.Snapshot eh = snap == null ? null : snap.engineHours;
            String val = eh == null ? "0.0 ч" : EngineHoursTracker.formatHoursDecimal(eh.serviceSeconds);
            int pct = eh == null ? 0 : eh.serviceProgressPercent();
            int barColor = eh != null && eh.serviceOverdue() ? themedAccent(COLOR_OVERDUE, night)
                    : themedAccent(COLOR_OK, night);
            items.add(new MetricItem("Моточасы", val, eh == null ? null : "до " + eh.serviceIntervalHours + " ч",
                    R.drawable.ic_engine_hours, pct, barColor));
        }
        return items;
    }

    // ---- Engine hours widget ----

    static View createEngineHours(Context context, HomeActivity.WidgetPlacement placement,
                                  TelemetryHub.Snapshot snapshot) {
        LinearLayout root = new LinearLayout(context);
        updateEngineHours(context, root, placement, snapshot);
        return root;
    }

    static void updateEngineHours(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                                  TelemetryHub.Snapshot snapshot) {
        LinearLayout root = (LinearLayout) hostView;
        root.removeAllViews();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        int primaryMode = prefs.getInt(BuiltInWidgets.key(EH_PRIMARY, placement.id), 0);
        boolean showBar = prefs.getBoolean(BuiltInWidgets.key(EH_SHOW_BAR, placement.id), true);
        boolean showSession = prefs.getBoolean(BuiltInWidgets.key(EH_SHOW_SESSION, placement.id), true);
        int surface = BuiltInWidgets.surface(context, R.color.tile_off, prefs, EH_OPACITY, placement.id);
        boolean night = isNight(context);

        EngineHoursTracker.Snapshot eh = snapshot != null && snapshot.engineHours != null
                ? snapshot.engineHours
                : TelemetryHub.get(context).engineHours().snapshot();
        boolean adbEnabled = prefs.getBoolean(TelemetryHub.KEY_ADB_ENABLED, false);

        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setBackground(Ui.rounded(surface, Ui.dp(context, 24)));
        int padH = Ui.dp(context, 16);
        int padV = Ui.dp(context, 10);
        root.setPadding(padH, padV, padH, padV);

        int textColor = context.getColor(R.color.neutral_text);
        int mutedColor = context.getColor(R.color.neutral_muted);
        boolean compact = placement.height < HomeActivity.WIDGET_CELL_DP * 2;

        // Top row: icon + title + running status badge.
        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_engine_hours);
        icon.setImageTintList(ColorStateList.valueOf(mutedColor));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, 18), Ui.dp(context, 18));
        ip.rightMargin = Ui.dp(context, 6);
        top.addView(icon, ip);
        TextView title = singleLineText(context, primaryMode == 0 ? "Моточасы ТО" : "Моточасы всего",
                13, mutedColor, false);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        View dot = new View(context);
        int dotColor = eh.running ? themedAccent(COLOR_OK, night)
                : (!adbEnabled ? mutedColor : themedAccent(COLOR_WARN, night));
        dot.setBackground(Ui.rounded(dotColor, Ui.dp(context, 4)));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(context, 8), Ui.dp(context, 8));
        dp.rightMargin = Ui.dp(context, 5);
        top.addView(dot, dp);
        String stateText = eh.running
                ? (eh.lastRpm != null ? Math.round(eh.lastRpm) + " об/м" : "Работает")
                : (!adbEnabled ? "ADB выкл"
                : snapshot != null && snapshot.adbConnected ? "Стоп" : "Нет ADB");
        top.addView(singleLineText(context, stateText, 12, mutedColor, false));
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // Middle row: main value + secondary summary.
        LinearLayout mid = new LinearLayout(context);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.BOTTOM);
        String mainText = primaryMode == 0
                ? EngineHoursTracker.formatHoursDecimal(eh.serviceSeconds)
                : EngineHoursTracker.formatHoursDecimal(eh.totalSeconds);
        TextView big = singleLineText(context, mainText, compact ? 24 : 32, textColor, true);
        mid.addView(big, new LinearLayout.LayoutParams(0, -2, 1f));

        String rightText = primaryMode == 0
                ? "из " + eh.serviceIntervalHours + " ч"
                : "ТО: " + EngineHoursTracker.formatHoursDecimal(eh.serviceSeconds);
        mid.addView(singleLineText(context, rightText, 13, mutedColor, false));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = Ui.dp(context, compact ? 2 : 6);
        root.addView(mid, mp);

        if (showBar) {
            int pct = eh.serviceProgressPercent();
            int fillColor = eh.serviceOverdue() ? themedAccent(COLOR_OVERDUE, night)
                    : pct >= 85 ? themedAccent(COLOR_WARN, night)
                    : themedAccent(COLOR_OK, night);
            int barHeight = Ui.dp(context, 6);
            View bar = progressBar(context, pct, barHeight, night ? 0x2AFFFFFF : 0x26202124, fillColor);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, barHeight);
            bp.topMargin = Ui.dp(context, compact ? 4 : 8);
            root.addView(bar, bp);
        }

        if (showSession && !compact) {
            String footerText = "Всего: " + EngineHoursTracker.formatHoursDecimal(eh.totalSeconds)
                    + "  ·  Поездка: " + EngineHoursTracker.formatDuration(eh.sessionSeconds);
            TextView footer = singleLineText(context, footerText, 13, mutedColor, false);
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
            fp.topMargin = Ui.dp(context, 8);
            root.addView(footer, fp);
        }
        root.setContentDescription("Моточасы: " + mainText);
    }

    private static View progressBar(Context context, int percent, int heightPx, int trackColor, int fillColor) {
        int clamped = Math.max(0, Math.min(100, percent));
        LinearLayout track = new LinearLayout(context);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(Ui.rounded(trackColor, heightPx / 2f));
        if (clamped > 0) {
            View fill = new View(context);
            fill.setBackground(Ui.rounded(fillColor, heightPx / 2f));
            track.addView(fill, new LinearLayout.LayoutParams(0, -1, clamped));
        }
        if (clamped < 100) {
            track.addView(new View(context), new LinearLayout.LayoutParams(0, -1, 100 - clamped));
        }
        return track;
    }

    private static TextView singleLineText(Context context, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setIncludeFontPadding(false);
        return view;
    }

    static String formatTemp(Double tempC) {
        if (tempC == null || !Double.isFinite(tempC)) return "—";
        long rounded = Math.round(tempC);
        return (rounded > 0 ? "+" : "") + rounded + "°";
    }

    private static boolean isNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int themedAccent(int nightColor, boolean night) {
        if (night) return nightColor;
        return Color.rgb(Color.red(nightColor) * 7 / 10,
                Color.green(nightColor) * 7 / 10,
                Color.blue(nightColor) * 7 / 10);
    }

    private static final class MetricItem {
        final String label;
        final String value;
        final String subValue;
        final int iconRes;
        final int progress; // -1 = no bar, 0..100 = bar
        final int accentColor;

        MetricItem(String label, String value, String subValue, int iconRes, int progress, int accentColor) {
            this.label = label;
            this.value = value;
            this.subValue = subValue;
            this.iconRes = iconRes;
            this.progress = progress;
            this.accentColor = accentColor;
        }
    }
}
