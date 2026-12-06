package com.mmwtl.atlaslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Built-in informational telemetry panel ({@link HomeActivity#INFO_WIDGET_ID}) and engine-hours
 * card ({@link HomeActivity#ENGINE_HOURS_WIDGET_ID}). Both follow the active {@link AtlasTheme}
 * palette, card stroke, and widget opacity.
 *
 * <p>Every metric uses one layout: a muted label, a large left-aligned value with a smaller unit,
 * and optional footer lines (bar with caption). One type scale ({@link Type}) is chosen per widget
 * from its size only, so values in neighbouring cells share size and baselines and do not jump
 * when telemetry arrives. Colour is used only for warning states.</p>
 *
 * <p>Встроенная инфопанель и карточка моточасов. Каждый показатель: приглушённая подпись,
 * крупное значение по левому краю с мелкой единицей и необязательные нижние строки (шкала с
 * подписью). Размеры шрифтов выбираются один раз на виджет только по его размеру, поэтому
 * значения в соседних ячейках совпадают по размеру и линии и не прыгают при поступлении данных.
 * Цвет используется только для предупреждений.</p>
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

    // Semantic accents used only where status/threshold meaning matters (fuel, warm/warn, overdue).
    private static final int COLOR_OK = 0xFF6FA87A;
    private static final int COLOR_WARN = 0xFFD9944A;
    private static final int COLOR_OVERDUE = 0xFFE06666;
    private static final double MAX_RPM_SCALE = 6_500.0;

    private static final int STATUS_NORMAL = 0;
    private static final int STATUS_WARN = 1;
    private static final int STATUS_ALERT = 2;

    /** Approximate single-line text height per sp with font padding off. */
    private static final float LINE = 1.2f;

    private InfoWidgets() {
    }

    static boolean isInfoPrefKey(String baseKey) {
        return baseKey != null && baseKey.startsWith("info_");
    }

    static boolean isEngineHoursPrefKey(String baseKey) {
        return baseKey != null && (baseKey.startsWith("eh_") || baseKey.startsWith("engine_hours_"));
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
                880.0
        );
        return new TelemetryHub.Snapshot(
                18.5, 22.0, fuel, 68.0, 420,
                24, 58,
                880.0, 62, 89.0, 94.0, "D4",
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

    /** Clean showcase preview for the widget picker regardless of first-widget user prefs. */
    static View createInfoPreview(Context context, HomeActivity.WidgetPlacement placement) {
        LinearLayout root = new LinearLayout(context);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, INFO_OPACITY, placement.id);
        boolean[] enabled = new boolean[INFO_METRIC_KEYS.length];
        enabled[0] = enabled[2] = enabled[4] = enabled[5] = true;
        renderGrid(context, root, buildMetrics(enabled, true, demoSnapshot()),
                placement.width, placement.height, true, surface, palette, isNight(context));
        return root;
    }

    static void updateInfo(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                           TelemetryHub.Snapshot snapshot) {
        LinearLayout root = (LinearLayout) hostView;
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        boolean joined = prefs.getBoolean(BuiltInWidgets.key(INFO_JOINED, placement.id), true);
        boolean showBars = prefs.getBoolean(BuiltInWidgets.key(INFO_SHOW_BARS, placement.id), true);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, INFO_OPACITY, placement.id);
        boolean[] enabled = new boolean[INFO_METRIC_KEYS.length];
        for (int i = 0; i < enabled.length; i++) enabled[i] = metricEnabled(prefs, placement.id, i);

        int[] dims = effectiveSizeDp(context, placement);
        renderGrid(context, root, buildMetrics(enabled, showBars, snapshot), dims[0], dims[1],
                joined, surface, palette, isNight(context));
    }

    /**
     * Lays metrics out in equal columns; all cells share one {@link Type} and the same reserved
     * footer lines, so labels and values line up across rows and columns.
     */
    private static void renderGrid(Context context, LinearLayout root, List<MetricItem> items,
                                   int widthDp, int heightDp, boolean joinedPref, int surface,
                                   AtlasTheme.Palette palette, boolean night) {
        root.removeAllViews();
        if (items.isEmpty()) return;
        // A single metric is always one card; several follow the "joined card" preference.
        boolean joined = items.size() == 1 || joinedPref;
        int columns = chooseColumns(items.size(), widthDp, heightDp);
        int rows = (items.size() + columns - 1) / columns;
        int minSide = Math.min(widthDp, heightDp);
        int padH = joined ? clamp(minSide / 10, 12, 22) : 0;
        int padV = joined ? clamp(minSide / 12, 10, 18) : 0;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(joined ? AtlasTheme.cardDrawable(context, surface, 24, palette) : null);
        root.setPadding(Ui.dp(context, padH), Ui.dp(context, padV), Ui.dp(context, padH), Ui.dp(context, padV));

        int innerW = Math.max(32, widthDp - padH * 2);
        int innerH = Math.max(24, heightDp - padV * 2);
        int colGap = joined ? clamp(innerW / 16, 10, 24) : 6;
        int rowGap = joined ? clamp(innerH / (rows * 6), 4, 16) : 6;
        int cellW = Math.max(24, (innerW - colGap * (columns - 1)) / columns);
        int cellH = Math.max(20, (innerH - rowGap * (rows - 1)) / rows);
        int cellPadH = joined ? 0 : clamp(cellW / 10, 10, 16);
        int cellPadV = joined ? 0 : clamp(cellH / 10, 6, 14);
        int contentW = Math.max(16, cellW - cellPadH * 2);
        int contentH = Math.max(16, cellH - cellPadV * 2);

        boolean anyFooter = false;
        for (MetricItem item : items) anyFooter |= item.footerSlot;
        Type type = fitType(context, contentW, contentH, anyFooter ? 1 : 0, "888", "км",
                items.size() == 1 ? 72 : 56);

        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < columns; c++) {
                int index = r * columns + c;
                View cell;
                if (index < items.size()) {
                    cell = metricCell(context, items.get(index), type, type.footerLines,
                            contentW, null, palette, night);
                    if (!joined) {
                        cell.setBackground(AtlasTheme.cardDrawable(context, surface, clamp(cellH / 3, 12, 24), palette));
                        cell.setPadding(Ui.dp(context, cellPadH), Ui.dp(context, cellPadV),
                                Ui.dp(context, cellPadH), Ui.dp(context, cellPadV));
                    }
                } else {
                    cell = new View(context); // keeps column widths in a short last row
                }
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (c > 0) cp.leftMargin = Ui.dp(context, colGap);
                row.addView(cell, cp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
            if (r > 0) rp.topMargin = Ui.dp(context, rowGap);
            root.addView(row, rp);
        }
    }

    /** Chooses a balanced column count for {@code count} metrics inside {@code widthDp x heightDp}. */
    static int chooseColumns(int count, int widthDp, int heightDp) {
        if (count <= 1) return 1;
        float aspect = (float) Math.max(1, widthDp) / Math.max(1, heightDp);
        if (aspect >= 1.6f) {
            if (heightDp >= 140 && count >= 4) {
                return Math.min(4, (count + 1) / 2);
            }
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

    private static List<MetricItem> buildMetrics(boolean[] enabled, boolean showBars, TelemetryHub.Snapshot snap) {
        List<MetricItem> items = new ArrayList<>();
        if (enabled[0]) items.add(new MetricItem("Улица", temp(snap == null ? null : snap.ambientTempC), null));
        if (enabled[1]) items.add(new MetricItem("Салон", temp(snap == null ? null : snap.indoorTempC), null));
        if (enabled[2]) {
            FuelCalculator fuel = snap == null ? null : snap.fuel;
            Integer range = snap == null ? null : snap.fuelRangeKm;
            MetricItem item = new MetricItem("Топливо", fuel == null ? null : (fuel.atFloor ? "<" : "") + fuel.liters, "л");
            item.footerSlot = true;
            if (fuel != null) {
                // Range gets its own cell when enabled; otherwise it fills the fuel caption.
                item.caption = !enabled[3] && range != null ? range + " км" : fuel.percent + " %";
                item.progress = showBars ? fuel.percent : -1;
                item.status = fuel.percent <= 15 ? STATUS_ALERT : fuel.percent <= 25 ? STATUS_WARN : STATUS_NORMAL;
            }
            items.add(item);
        }
        if (enabled[3]) {
            Integer range = snap == null ? null : snap.fuelRangeKm;
            items.add(new MetricItem("Запас хода", range == null ? null : String.valueOf(range), "км"));
        }
        if (enabled[4]) items.add(percentItem("CPU", snap == null ? null : snap.cpuPercent, showBars));
        if (enabled[5]) items.add(percentItem("RAM", snap == null ? null : snap.ramPercent, showBars));
        if (enabled[6]) {
            Double rpm = snap == null ? null : snap.rpm;
            MetricItem item = new MetricItem("Обороты", rpm == null ? null : String.valueOf(Math.max(0, Math.round(rpm))), "об/мин");
            item.footerSlot = showBars;
            if (rpm != null) {
                item.progress = showBars ? (int) Math.max(0, Math.min(100, Math.round(rpm * 100.0 / MAX_RPM_SCALE))) : -1;
                item.status = rpm >= 5_000.0 ? STATUS_ALERT : rpm >= 3_500.0 ? STATUS_WARN : STATUS_NORMAL;
            }
            items.add(item);
        }
        if (enabled[7]) {
            Integer speed = snap == null ? null : snap.speedKmh;
            items.add(new MetricItem("Скорость", speed == null ? null : String.valueOf(speed), "км/ч"));
        }
        if (enabled[8]) {
            Double coolant = snap == null ? null : snap.coolantTempC;
            MetricItem item = new MetricItem("Антифриз", temp(coolant), null);
            if (coolant != null) {
                item.status = coolant >= 105.0 ? STATUS_ALERT : coolant >= 98.0 ? STATUS_WARN : STATUS_NORMAL;
            }
            items.add(item);
        }
        if (enabled[9]) items.add(new MetricItem("Передача", snap == null ? null : snap.gear, null));
        if (enabled[10]) items.add(new MetricItem("Режим", snap == null ? null : snap.driveMode, null));
        if (enabled[11]) {
            EngineHoursTracker.Snapshot eh = snap == null ? null : snap.engineHours;
            MetricItem item = new MetricItem("После ТО", eh == null ? null : EngineHoursTracker.formatHours(eh.serviceSeconds), "ч");
            item.footerSlot = true;
            if (eh != null) {
                int pct = eh.serviceProgressPercent();
                item.caption = "из " + eh.serviceIntervalHours + " ч";
                item.progress = showBars ? pct : -1;
                item.status = eh.serviceOverdue() ? STATUS_ALERT : pct >= 85 ? STATUS_WARN : STATUS_NORMAL;
            }
            items.add(item);
        }
        return items;
    }

    private static MetricItem percentItem(String label, Integer percent, boolean showBars) {
        MetricItem item = new MetricItem(label, percent == null ? null : String.valueOf(percent), "%");
        item.footerSlot = showBars;
        if (percent != null) {
            item.progress = showBars ? percent : -1;
            item.status = percent >= 85 ? STATUS_WARN : STATUS_NORMAL;
        }
        return item;
    }

    private static String temp(Double tempC) {
        return tempC == null || !Double.isFinite(tempC) ? null : formatTemp(tempC);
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
        boolean sinceService = prefs.getInt(BuiltInWidgets.key(EH_PRIMARY, placement.id), 0) == 0;
        boolean showBar = prefs.getBoolean(BuiltInWidgets.key(EH_SHOW_BAR, placement.id), true);
        boolean showSession = prefs.getBoolean(BuiltInWidgets.key(EH_SHOW_SESSION, placement.id), true);
        boolean night = isNight(context);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, EH_OPACITY, placement.id);

        EngineHoursTracker.Snapshot eh = snapshot != null && snapshot.engineHours != null
                ? snapshot.engineHours
                : TelemetryHub.get(context).engineHours().snapshot();
        boolean adbEnabled = prefs.getBoolean(TelemetryHub.KEY_ADB_ENABLED, false);

        int[] dims = effectiveSizeDp(context, placement);
        int padH = clamp(dims[0] / 14, 14, 24);
        int padV = clamp(dims[1] / 12, 10, 20);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(AtlasTheme.cardDrawable(context, surface, 24, palette));
        root.setPadding(Ui.dp(context, padH), Ui.dp(context, padV), Ui.dp(context, padH), Ui.dp(context, padV));
        int contentW = Math.max(32, dims[0] - padH * 2);
        int contentH = Math.max(24, dims[1] - padV * 2);

        // Each number appears once: the main counter, the service target, then the other counter and trip.
        int pct = eh.serviceProgressPercent();
        String total = EngineHoursTracker.formatHours(eh.totalSeconds);
        String service = EngineHoursTracker.formatHours(eh.serviceSeconds);
        MetricItem item = new MetricItem(sinceService ? "После ТО" : "Моточасы", sinceService ? service : total, "ч");
        item.footerSlot = true;
        item.caption = sinceService
                ? "из " + eh.serviceIntervalHours + " ч"
                : "ТО " + service + " из " + eh.serviceIntervalHours + " ч";
        item.progress = showBar ? pct : -1;
        item.status = eh.serviceOverdue() ? STATUS_ALERT : pct >= 85 ? STATUS_WARN : STATUS_NORMAL;
        item.tintValue = sinceService; // total hours are not themselves a warning
        if (showSession) {
            String trip = EngineHoursTracker.formatDuration(eh.sessionSeconds);
            item.extra = sinceService ? "Всего " + total + " ч · поездка " + trip : "Поездка " + trip;
        }

        Type type = fitType(context, contentW, contentH, item.extra != null ? 2 : 1, "888,8", "ч", 72);
        int dotColor = eh.running ? themedSemantic(COLOR_OK, night)
                : (!adbEnabled ? palette.textMuted : themedSemantic(COLOR_WARN, night));
        String state = eh.running
                ? (eh.lastRpm != null ? Math.round(eh.lastRpm) + " об/мин" : "Работает")
                : (!adbEnabled ? "ADB выкл"
                : snapshot != null && snapshot.adbConnected ? "Стоп" : "Нет ADB");
        // The state text is shown only when it fits next to the label; the dot alone still shows it.
        boolean stateText = textWidthDp(context, item.label, type.labelSp, false)
                + textWidthDp(context, state, type.labelSp, false) + 24 <= contentW;
        View status = statusDot(context, stateText ? state : null, type.labelSp, dotColor,
                eh.running ? palette.text : palette.textMuted);
        root.addView(metricCell(context, item, type, type.footerLines, contentW, status, palette, night),
                new LinearLayout.LayoutParams(-1, -1));
    }

    // ---- Shared layout ----

    /** Text sizes shared by every cell of one widget. */
    private static final class Type {
        final int valueSp;
        final int labelSp;
        final int unitSp;
        final int footerSp;
        final int footerLines;
        final boolean inline; // one line: label on the left, value on the right

        Type(int valueSp, int footerLines, boolean inline) {
            this.valueSp = valueSp;
            this.labelSp = inline ? 12 : clamp(valueSp * 2 / 5, 12, 20);
            this.unitSp = inline ? labelSp : Math.max(12, valueSp * 9 / 20);
            this.footerSp = Math.max(12, labelSp - 2);
            this.footerLines = footerLines;
            this.inline = inline;
        }

        int valueGapDp() {
            return Math.max(2, valueSp / 10);
        }

        int footerGapDp() {
            return Math.max(4, footerSp / 2);
        }
    }

    /**
     * Picks the largest value size whose stacked cell (label, value, {@code footerLines} footer
     * lines) fits {@code widthDp x heightDp} and whose template value still fits the width. Drops
     * footer lines first and finally falls back to a single inline row. Depends only on geometry,
     * so the scale stays put while live values change.
     */
    private static Type fitType(Context context, int widthDp, int heightDp, int footerLines,
                                String valueTemplate, String unitTemplate, int maxValueSp) {
        float fontScale = context.getResources().getConfiguration().fontScale;
        for (int lines = footerLines; lines >= 0; lines--) {
            // Footer lines are dropped before the main value gets small relative to the cell.
            int minValue = lines > 0 ? Math.max(20, heightDp * 3 / 10) : 16;
            for (int value = maxValueSp; value >= minValue; value -= 2) {
                Type type = new Type(value, lines, false);
                float need = fontScale * LINE * (type.labelSp + type.valueSp + lines * type.footerSp)
                        + type.valueGapDp() + lines * type.footerGapDp();
                float width = textWidthDp(context, valueTemplate, type.valueSp, true)
                        + textWidthDp(context, " " + unitTemplate, type.unitSp, false);
                if (need <= heightDp && width <= widthDp) return type;
            }
        }
        return new Type(clamp(Math.round(heightDp / (LINE * fontScale)), 12, 20), 0, true);
    }

    /**
     * One metric: label, value with unit, then {@code footerLines} lines (bar with caption, extra
     * caption). Lines are reserved even when empty so neighbouring cells keep the same baselines.
     */
    private static LinearLayout metricCell(Context context, MetricItem item, Type type, int footerLines,
                                           int widthDp, View headerEnd, AtlasTheme.Palette palette, boolean night) {
        LinearLayout cell = new LinearLayout(context);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        cell.setContentDescription(item.label + ": " + (item.value == null ? "нет данных"
                : item.unit == null ? item.value : item.value + " " + item.unit));
        TextView label = singleLineText(context, item.label, type.labelSp, palette.textMuted, false, false);
        if (type.inline) {
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            vp.leftMargin = Ui.dp(context, 6);
            cell.addView(valueRow(context, item, type, widthDp / 2, palette, night), vp);
            return cell;
        }

        cell.setOrientation(LinearLayout.VERTICAL);
        if (headerEnd == null) {
            cell.addView(label, new LinearLayout.LayoutParams(-1, -2));
        } else {
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2);
            hp.leftMargin = Ui.dp(context, 8);
            header.addView(headerEnd, hp);
            cell.addView(header, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = Ui.dp(context, type.valueGapDp());
        cell.addView(valueRow(context, item, type, widthDp, palette, night), vp);

        int lineHeight = Math.round(spToPx(context, type.footerSp) * LINE);
        for (int line = 0; line < footerLines; line++) {
            LinearLayout footer = new LinearLayout(context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            String text = line == 0 ? item.caption : item.extra;
            boolean bar = line == 0 && item.progress >= 0;
            if (bar) {
                int barHeight = Ui.dp(context, clamp(type.footerSp / 3, 4, 6));
                footer.addView(progressBar(context, item.progress, barHeight,
                                withAlpha(palette.text, night ? 0x26 : 0x1A),
                                statusColor(item.status, palette.accent, night)),
                        new LinearLayout.LayoutParams(0, barHeight, 1f));
            }
            if (text != null) {
                TextView caption = singleLineText(context, text, type.footerSp, palette.textMuted, false, true);
                LinearLayout.LayoutParams tp = bar
                        ? new LinearLayout.LayoutParams(-2, -2)
                        : new LinearLayout.LayoutParams(0, -2, 1f);
                if (bar) tp.leftMargin = Ui.dp(context, 8);
                footer.addView(caption, tp);
            }
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, lineHeight);
            fp.topMargin = Ui.dp(context, type.footerGapDp());
            cell.addView(footer, fp);
        }
        return cell;
    }

    /** Value with a smaller muted unit on one baseline; the unit is dropped before the digits shrink. */
    private static View valueRow(Context context, MetricItem item, Type type, int widthDp,
                                 AtlasTheme.Palette palette, boolean night) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (item.value == null) {
            row.addView(singleLineText(context, "—", type.valueSp, palette.textMuted, false, false));
            return row;
        }
        int color = item.tintValue ? statusColor(item.status, palette.text, night) : palette.text;
        TextView value = singleLineText(context, item.value, type.valueSp, color, true, true);
        row.addView(value);
        float valueWidth = textWidthDp(context, item.value, type.valueSp, true);
        if (item.unit != null
                && valueWidth + textWidthDp(context, " " + item.unit, type.unitSp, false) <= widthDp) {
            TextView unit = singleLineText(context, item.unit, type.unitSp, palette.textMuted, false, false);
            LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-2, -2);
            up.leftMargin = Ui.dp(context, Math.max(2, type.unitSp / 4));
            row.addView(unit, up);
        } else {
            fitTextWidth(context, value, widthDp);
        }
        return row;
    }

    private static View statusDot(Context context, String text, int textSp, int dotColor, int textColor) {
        LinearLayout status = new LinearLayout(context);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        int dotPx = Ui.dp(context, clamp(textSp / 2, 6, 10));
        View dot = new View(context);
        dot.setBackground(Ui.rounded(dotColor, dotPx / 2f));
        status.addView(dot, new LinearLayout.LayoutParams(dotPx, dotPx));
        if (text != null) {
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.leftMargin = Ui.dp(context, 6);
            status.addView(singleLineText(context, text, textSp, textColor, false, true), tp);
        }
        return status;
    }

    private static int[] effectiveSizeDp(Context context, HomeActivity.WidgetPlacement placement) {
        int width = placement.width;
        int height = placement.height;
        if (context instanceof HomeActivity) {
            Rect hostPadding = AppWidgetHostView.getDefaultPaddingForWidget(context,
                    new ComponentName(context, HomeActivity.class), null);
            float density = context.getResources().getDisplayMetrics().density;
            width = Math.max(48, width - Math.round((hostPadding.left + hostPadding.right) / density));
            height = Math.max(48, height - Math.round((hostPadding.top + hostPadding.bottom) / density));
        }
        return new int[]{Math.max(48, width), Math.max(48, height)};
    }

    /** Shrinks text size only when the measured string exceeds {@code maxWidthDp}, keeping it crisp and unclipped. */
    private static void fitTextWidth(Context context, TextView view, int maxWidthDp) {
        CharSequence text = view.getText();
        if (text == null || text.length() == 0 || maxWidthDp <= 0) return;
        float maxPx = Ui.dp(context, maxWidthDp);
        float measured = view.getPaint().measureText(text.toString());
        if (measured > maxPx && measured > 0f) {
            float scale = maxPx / measured;
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(spToPx(context, 10), view.getTextSize() * scale));
        }
    }

    private static float textWidthDp(Context context, String text, int sp, boolean bold) {
        Paint paint = new Paint();
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        if (bold) paint.setFontFeatureSettings("tnum");
        paint.setTextSize(spToPx(context, sp));
        return paint.measureText(text) / context.getResources().getDisplayMetrics().density;
    }

    private static float spToPx(Context context, int sp) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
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

    private static TextView singleLineText(Context context, String value, int sp, int color,
                                           boolean bold, boolean tabular) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        if (tabular) view.setFontFeatureSettings("tnum");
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

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int statusColor(int status, int normal, boolean night) {
        if (status == STATUS_ALERT) return themedSemantic(COLOR_OVERDUE, night);
        if (status == STATUS_WARN) return themedSemantic(COLOR_WARN, night);
        return normal;
    }

    private static int themedSemantic(int nightColor, boolean night) {
        if (night) return nightColor;
        return Color.rgb(Color.red(nightColor) * 72 / 100,
                Color.green(nightColor) * 72 / 100,
                Color.blue(nightColor) * 72 / 100);
    }

    private static final class MetricItem {
        final String label;
        final String value; // null = no data
        final String unit;
        String caption;      // first footer line, next to the bar
        String extra;        // second footer line
        int progress = -1;   // -1 = no bar, 0..100 = bar
        int status = STATUS_NORMAL;
        boolean tintValue = true;
        boolean footerSlot;  // reserves the footer line even while data is missing

        MetricItem(String label, String value, String unit) {
            this.label = label;
            this.value = value;
            this.unit = unit;
        }
    }
}
