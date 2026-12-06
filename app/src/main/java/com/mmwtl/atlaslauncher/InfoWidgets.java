package com.mmwtl.atlaslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Built-in informational telemetry panel ({@link HomeActivity#INFO_WIDGET_ID}) and engine-hours
 * card ({@link HomeActivity#ENGINE_HOURS_WIDGET_ID}). Both follow the active {@link AtlasTheme}
 * palette, card stroke, and widget opacity, adapting cleanly across single, split, and joined layouts.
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

    /** Clean 2x2 showcase preview for the widget picker regardless of first-widget user prefs. */
    static View createInfoPreview(Context context, HomeActivity.WidgetPlacement placement) {
        LinearLayout root = new LinearLayout(context);
        boolean night = isNight(context);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, INFO_OPACITY, placement.id);
        TelemetryHub.Snapshot snap = demoSnapshot();
        List<MetricItem> items = new ArrayList<>();
        items.add(new MetricItem("Улица", formatTemp(snap.ambientTempC), null, R.drawable.ic_temperature, -1, palette.accent));
        items.add(new MetricItem("Топливо", snap.fuel.litersText(), null, R.drawable.ic_fuel, snap.fuel.percent, themedSemantic(COLOR_OK, night)));
        items.add(new MetricItem("CPU", snap.cpuPercent + "%", null, R.drawable.ic_cpu, snap.cpuPercent, palette.accent));
        items.add(new MetricItem("RAM", snap.ramPercent + "%", null, R.drawable.ic_cpu, snap.ramPercent, palette.accent));
        renderMetricsGrid(context, root, items, placement.width, placement.height, true, true, surface, palette, night);
        return root;
    }

    static void updateInfo(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                           TelemetryHub.Snapshot snapshot) {
        LinearLayout root = (LinearLayout) hostView;
        root.removeAllViews();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        boolean joinedPref = prefs.getBoolean(BuiltInWidgets.key(INFO_JOINED, placement.id), true);
        boolean showBars = prefs.getBoolean(BuiltInWidgets.key(INFO_SHOW_BARS, placement.id), true);
        boolean night = isNight(context);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, INFO_OPACITY, placement.id);

        List<MetricItem> items = buildMetrics(prefs, placement.id, snapshot, palette, night);
        if (items.isEmpty()) return;

        int[] dims = effectiveSizeDp(context, placement);
        renderMetricsGrid(context, root, items, dims[0], dims[1], joinedPref, showBars, surface, palette, night);
    }

    private static void renderMetricsGrid(Context context, LinearLayout root, List<MetricItem> items,
                                          int widthDp, int heightDp, boolean joinedPref, boolean showBars,
                                          int surface, AtlasTheme.Palette palette, boolean night) {
        root.removeAllViews();
        // A single metric is always rendered as one standalone card without inner dividers.
        boolean single = items.size() == 1;
        boolean joined = !single && joinedPref;
        int columns = chooseColumns(items.size(), widthDp, heightDp);
        int rows = (items.size() + columns - 1) / columns;

        root.setOrientation(LinearLayout.VERTICAL);
        int padDp = joined ? Math.max(4, Math.min(12, Math.min(widthDp, heightDp) / 20)) : 0;
        if (joined) {
            root.setBackground(AtlasTheme.cardDrawable(context, surface, 24, palette));
            int pad = Ui.dp(context, padDp);
            root.setPadding(pad, pad, pad, pad);
        } else {
            root.setBackground(null);
            root.setPadding(0, 0, 0, 0);
        }

        int gapDp = (!joined && heightDp / Math.max(1, rows) < 48) ? 4 : 6;
        int gapPx = Ui.dp(context, gapDp);
        int dividerColor = withAlpha(palette.text, night ? 0x20 : 0x16);
        int innerW = Math.max(32, widthDp - padDp * 2);
        int innerH = Math.max(24, heightDp - padDp * 2);
        int cellH = Math.max(20, (innerH - (!joined ? gapDp * (rows - 1) : 0)) / Math.max(1, rows));

        for (int r = 0; r < rows; r++) {
            int rowStart = r * columns;
            int rowCount = Math.min(columns, items.size() - rowStart);
            if (joined && r > 0) {
                View hDiv = new View(context);
                hDiv.setBackgroundColor(dividerColor);
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(context, 1)));
                int divMargin = cellH < 48 ? 2 : 3;
                dp.setMargins(Ui.dp(context, 8), Ui.dp(context, divMargin), Ui.dp(context, 8), Ui.dp(context, divMargin));
                root.addView(hDiv, dp);
            }
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            int cellW = Math.max(32, (innerW - (!joined ? gapDp * (rowCount - 1) : 0)) / Math.max(1, rowCount));

            for (int c = 0; c < rowCount; c++) {
                if (joined && c > 0) {
                    View vDiv = new View(context);
                    vDiv.setBackgroundColor(dividerColor);
                    LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Math.max(1, Ui.dp(context, 1)), -1);
                    dp.setMargins(Ui.dp(context, 3), Ui.dp(context, cellH < 48 ? 4 : 10), Ui.dp(context, 3), Ui.dp(context, cellH < 48 ? 4 : 10));
                    row.addView(vDiv, dp);
                }
                MetricItem item = items.get(rowStart + c);
                View cell = buildMetricCell(context, item, cellW, cellH, joined, surface, showBars, palette, night);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (!joined && c > 0) {
                    cp.leftMargin = gapPx;
                }
                row.addView(cell, cp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
            if (!joined && r > 0) {
                rp.topMargin = gapPx;
            }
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

    private static View buildMetricCell(Context context, MetricItem item, int cellW, int cellH,
                                        boolean joined, int surface, boolean showBars,
                                        AtlasTheme.Palette palette, boolean night) {
        LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        if (!joined) {
            int radiusDp = Math.max(12, Math.min(24, cellH / 2));
            cell.setBackground(AtlasTheme.cardDrawable(context, surface, radiusDp, palette));
        }

        int accent = item.accentColor != 0 ? item.accentColor : palette.accent;
        boolean ultraCompact = cellH < 52;
        boolean wideRow = !ultraCompact && cellW * 10 >= cellH * 17 && cellH < 200 && cellW >= 136;
        boolean compact = cellH < 72 || cellW < 84;
        boolean hasSub = item.subValue != null && !item.subValue.isEmpty() && cellH >= 72;
        boolean hasBar = showBars && item.progress >= 0 && cellH >= 62;
        boolean denseVertical = !ultraCompact && !wideRow && hasSub && hasBar && cellH < 96;
        int padHDp = ultraCompact ? 6 : wideRow ? clamp(cellW / 18, 12, 24) : clamp(cellW / 12, 6, 20);
        int padVDp = ultraCompact || denseVertical ? 2 : clamp(cellH / 12, 4, 18);
        cell.setPadding(Ui.dp(context, padHDp), Ui.dp(context, padVDp), Ui.dp(context, padHDp), Ui.dp(context, padVDp));

        int barHeight = Ui.dp(context, compact || denseVertical ? 4 : clamp(cellH / 20, 4, 8));
        int trackColor = withAlpha(palette.text, night ? 0x26 : 0x1A);
        int innerW = Math.max(24, cellW - padHDp * 2);

        if (ultraCompact) {
            // Single-line ultra-compact row so values never clip even in dense grids.
            LinearLayout line = new LinearLayout(context);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            int iconDp = clamp(cellH / 2, 11, 16);
            if (item.iconRes != 0) {
                ImageView icon = new ImageView(context);
                icon.setImageResource(item.iconRes);
                icon.setImageTintList(ColorStateList.valueOf(accent));
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, iconDp), Ui.dp(context, iconDp));
                ip.rightMargin = Ui.dp(context, 4);
                line.addView(icon, ip);
            }
            if (cellW >= 96) {
                line.addView(singleLineText(context, item.label, 10, palette.textMuted, false, false),
                        new LinearLayout.LayoutParams(0, -2, 1f));
            }
            int valSp = clamp(cellH / 3 + 3, 11, 15);
            TextView value = singleLineText(context, item.value, valSp, palette.text, true, true);
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            if (cellW >= 96) vp.leftMargin = Ui.dp(context, 4);
            line.addView(value, vp);
            cell.addView(line, new LinearLayout.LayoutParams(cellW >= 96 ? -1 : -2, -2));
        } else if (wideRow) {
            // Wide single-row tile: icon badge + label on the left, tabular value on the right.
            LinearLayout mainRow = new LinearLayout(context);
            mainRow.setOrientation(LinearLayout.HORIZONTAL);
            mainRow.setGravity(Gravity.CENTER_VERTICAL);

            int badgeDp = clamp(cellH * 46 / 100, 24, 56);
            int iconDp = Math.max(14, badgeDp * 58 / 100);
            if (item.iconRes != 0) {
                View badge = iconBadge(context, item.iconRes, badgeDp, iconDp, accent, palette, night);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Ui.dp(context, badgeDp), Ui.dp(context, badgeDp));
                bp.rightMargin = Ui.dp(context, clamp(cellH / 8, 8, 16));
                mainRow.addView(badge, bp);
            }

            LinearLayout labels = new LinearLayout(context);
            labels.setOrientation(LinearLayout.VERTICAL);
            int labelSp = clamp(Math.min(cellH * 22 / 100, cellW / 14), 12, 26);
            labels.addView(singleLineText(context, item.label, labelSp, palette.textMuted, false, false));
            if (item.subValue != null && !item.subValue.isEmpty() && cellH >= 64) {
                TextView sub = singleLineText(context, item.subValue, clamp(labelSp * 82 / 100, 11, 21),
                        withAlpha(palette.textMuted, 0xCC), false, false);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                sp.topMargin = Ui.dp(context, 1);
                labels.addView(sub, sp);
            }
            mainRow.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));

            int valueSp = clamp(Math.min(cellH * 40 / 100, cellW / 6), 18, 52);
            TextView value = singleLineText(context, item.value, valueSp, palette.text, true, true);
            fitTextWidth(context, value, Math.max(48, innerW * 45 / 100));
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            vp.leftMargin = Ui.dp(context, 8);
            mainRow.addView(value, vp);
            cell.addView(mainRow, new LinearLayout.LayoutParams(-1, -2));

            if (hasBar) {
                View bar = progressBar(context, item.progress, barHeight, trackColor, accent);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, barHeight);
                bp.topMargin = Ui.dp(context, clamp(cellH / 12, 6, 12));
                cell.addView(bar, bp);
            }
        } else {
            // Balanced vertical card/cell: scales smoothly with available width and height.
            int minSide = Math.min(cellW, cellH);
            int labelSp = clamp(Math.min(cellH * 14 / 100, cellW * 13 / 100), 11, 26);
            int valueByH = denseVertical ? cellH * 23 / 100
                    : (hasSub && hasBar) ? cellH * 28 / 100
                    : (hasSub || hasBar) ? cellH * 33 / 100
                    : cellH * 40 / 100;
            int valueByW = item.value.length() >= 6 ? cellW * 22 / 100 : cellW * 28 / 100;
            int valueSp = clamp(Math.min(valueByH, valueByW), 15, 64);
            boolean showBadge = !compact && !denseVertical && minSide >= 92 && item.iconRes != 0;

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER);
            if (item.iconRes != 0) {
                if (showBadge) {
                    int badgeDp = clamp(minSide * 24 / 100, 22, 48);
                    int iconDp = Math.max(13, badgeDp * 58 / 100);
                    View badge = iconBadge(context, item.iconRes, badgeDp, iconDp, accent, palette, night);
                    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, badgeDp), Ui.dp(context, badgeDp));
                    ip.rightMargin = Ui.dp(context, clamp(badgeDp / 4, 6, 10));
                    header.addView(badge, ip);
                } else {
                    int iconDp = clamp(minSide * 18 / 100, 13, 24);
                    ImageView icon = new ImageView(context);
                    icon.setImageResource(item.iconRes);
                    icon.setImageTintList(ColorStateList.valueOf(accent));
                    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, iconDp), Ui.dp(context, iconDp));
                    ip.rightMargin = Ui.dp(context, 4);
                    header.addView(icon, ip);
                }
            }
            header.addView(singleLineText(context, item.label, labelSp, palette.textMuted, false, false));
            cell.addView(header, new LinearLayout.LayoutParams(-2, -2));

            TextView value = singleLineText(context, item.value, valueSp, palette.text, true, true);
            fitTextWidth(context, value, innerW);
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            vp.topMargin = Ui.dp(context, compact || denseVertical ? 1 : clamp(cellH / 28, 3, 10));
            cell.addView(value, vp);

            if (hasSub) {
                TextView sub = singleLineText(context, item.subValue, clamp(labelSp * 86 / 100, 10, 22),
                        palette.textMuted, false, false);
                fitTextWidth(context, sub, innerW);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                sp.topMargin = Ui.dp(context, denseVertical ? 1 : clamp(cellH / 40, 2, 6));
                cell.addView(sub, sp);
            }

            if (hasBar) {
                View bar = progressBar(context, item.progress, barHeight, trackColor, accent);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, barHeight);
                bp.topMargin = Ui.dp(context, compact || denseVertical ? 3 : clamp(cellH / 18, 6, 14));
                int barInset = Ui.dp(context, compact ? 2 : clamp(cellW / 24, 4, 14));
                bp.leftMargin = barInset;
                bp.rightMargin = barInset;
                cell.addView(bar, bp);
            }
        }

        cell.setContentDescription(item.label + ": " + item.value);
        return cell;
    }

    private static List<MetricItem> buildMetrics(SharedPreferences prefs, int widgetId,
                                                 TelemetryHub.Snapshot snap, AtlasTheme.Palette palette,
                                                 boolean night) {
        List<MetricItem> items = new ArrayList<>();
        int primaryAccent = palette.accent;
        int softOk = themedSemantic(COLOR_OK, night);
        int softWarn = themedSemantic(COLOR_WARN, night);
        int softOverdue = themedSemantic(COLOR_OVERDUE, night);

        if (metricEnabled(prefs, widgetId, 0)) {
            items.add(new MetricItem("Улица", formatTemp(snap == null ? null : snap.ambientTempC),
                    null, R.drawable.ic_temperature, -1, primaryAccent));
        }
        if (metricEnabled(prefs, widgetId, 1)) {
            items.add(new MetricItem("Салон", formatTemp(snap == null ? null : snap.indoorTempC),
                    null, R.drawable.ic_temperature, -1, primaryAccent));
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
            int fuelColor = fuel != null && fuel.percent <= 15 ? softOverdue
                    : fuel != null && fuel.percent <= 25 ? softWarn : softOk;
            items.add(new MetricItem("Топливо", val, sub, R.drawable.ic_fuel,
                    fuel == null ? 0 : fuel.percent, fuelColor));
        }
        if (metricEnabled(prefs, widgetId, 3)) {
            Integer range = snap == null ? null : snap.fuelRangeKm;
            items.add(new MetricItem("Запас", range == null ? "—" : range + " км",
                    null, R.drawable.ic_fuel, -1, softOk));
        }
        if (metricEnabled(prefs, widgetId, 4)) {
            Integer cpu = snap == null ? null : snap.cpuPercent;
            int cpuColor = cpu != null && cpu >= 85 ? softWarn : primaryAccent;
            items.add(new MetricItem("CPU", cpu == null ? "—" : cpu + "%",
                    null, R.drawable.ic_cpu, cpu == null ? 0 : cpu, cpuColor));
        }
        if (metricEnabled(prefs, widgetId, 5)) {
            Integer ram = snap == null ? null : snap.ramPercent;
            int ramColor = ram != null && ram >= 85 ? softWarn : primaryAccent;
            items.add(new MetricItem("RAM", ram == null ? "—" : ram + "%",
                    null, R.drawable.ic_cpu, ram == null ? 0 : ram, ramColor));
        }
        if (metricEnabled(prefs, widgetId, 6)) {
            Double rpm = snap == null ? null : snap.rpm;
            int pct = rpm == null ? 0 : (int) Math.max(0, Math.min(100, Math.round(rpm * 100.0 / MAX_RPM_SCALE)));
            String val = rpm == null ? "—" : String.valueOf(Math.max(0, Math.round(rpm)));
            int rpmColor = rpm != null && rpm >= 5_000.0 ? softOverdue
                    : rpm != null && rpm >= 3_500.0 ? softWarn : primaryAccent;
            items.add(new MetricItem("Обороты", val, rpm == null ? null : "об/мин", R.drawable.ic_rpm,
                    pct, rpmColor));
        }
        if (metricEnabled(prefs, widgetId, 7)) {
            Integer speed = snap == null ? null : snap.speedKmh;
            items.add(new MetricItem("Скорость", speed == null ? "—" : speed + " км/ч",
                    null, R.drawable.ic_rpm, -1, primaryAccent));
        }
        if (metricEnabled(prefs, widgetId, 8)) {
            Double coolant = snap == null ? null : snap.coolantTempC;
            int coolColor = coolant != null && coolant >= 105.0 ? softOverdue
                    : coolant != null && coolant >= 98.0 ? softWarn : primaryAccent;
            items.add(new MetricItem("ОЖ", formatTemp(coolant),
                    null, R.drawable.ic_temperature, -1, coolColor));
        }
        if (metricEnabled(prefs, widgetId, 9)) {
            String gear = snap == null || snap.gear == null ? "—" : snap.gear;
            items.add(new MetricItem("Передача", gear, null, R.drawable.ic_rpm, -1, primaryAccent));
        }
        if (metricEnabled(prefs, widgetId, 10)) {
            String mode = snap == null || snap.driveMode == null ? "—" : snap.driveMode;
            items.add(new MetricItem("Режим", mode, null, R.drawable.ic_rpm, -1, primaryAccent));
        }
        if (metricEnabled(prefs, widgetId, 11)) {
            EngineHoursTracker.Snapshot eh = snap == null ? null : snap.engineHours;
            String val = eh == null ? "0.0 ч" : EngineHoursTracker.formatHoursDecimal(eh.serviceSeconds);
            int pct = eh == null ? 0 : eh.serviceProgressPercent();
            int barColor = eh != null && eh.serviceOverdue() ? softOverdue
                    : pct >= 85 ? softWarn : primaryAccent;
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
        boolean night = isNight(context);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, EH_OPACITY, placement.id);

        EngineHoursTracker.Snapshot eh = snapshot != null && snapshot.engineHours != null
                ? snapshot.engineHours
                : TelemetryHub.get(context).engineHours().snapshot();
        boolean adbEnabled = prefs.getBoolean(TelemetryHub.KEY_ADB_ENABLED, false);

        int[] dims = effectiveSizeDp(context, placement);
        int widthDp = dims[0];
        int heightDp = dims[1];
        boolean compact = heightDp < 126;
        boolean showFooter = showSession && !compact;

        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setBackground(AtlasTheme.cardDrawable(context, surface, 24, palette));
        int padHDp = clamp(widthDp / 16, 12, 26);
        int padVDp = clamp(heightDp / 15, 7, 20);
        root.setPadding(Ui.dp(context, padHDp), Ui.dp(context, padVDp), Ui.dp(context, padHDp), Ui.dp(context, padVDp));
        int innerW = Math.max(64, widthDp - padHDp * 2);
        int rowGapDp = clamp(heightDp / 26, 4, 14);

        // Top row: icon badge + title + status pill.
        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        int badgeDp = clamp(heightDp / 6, 20, 42);
        int iconDp = Math.max(12, badgeDp * 58 / 100);
        View badge = iconBadge(context, R.drawable.ic_engine_hours, badgeDp, iconDp, palette.accent, palette, night);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, badgeDp), Ui.dp(context, badgeDp));
        ip.rightMargin = Ui.dp(context, clamp(badgeDp / 3, 7, 12));
        top.addView(badge, ip);

        int titleSp = clamp(Math.min(heightDp / 10, widthDp / 19), 12, 24);
        String titleText = primaryMode == 0
                ? (widthDp < 230 ? "Моточасы" : "Моточасы ТО")
                : (widthDp < 230 ? "Всего" : "Моточасы всего");
        TextView title = singleLineText(context, titleText, titleSp, palette.textMuted, false, false);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        int statusDotColor = eh.running ? themedSemantic(COLOR_OK, night)
                : (!adbEnabled ? palette.textMuted : themedSemantic(COLOR_WARN, night));
        String stateText = eh.running
                ? (eh.lastRpm != null ? Math.round(eh.lastRpm) + " об/м" : "Работает")
                : (!adbEnabled ? "ADB выкл"
                : snapshot != null && snapshot.adbConnected ? "Стоп" : "Нет ADB");
        int pillSp = clamp(Math.min(heightDp / 12, widthDp / 23), 11, 18);
        View pill = statusPill(context, stateText, pillSp, statusDotColor, eh.running, palette, night);
        LinearLayout.LayoutParams pillParams = new LinearLayout.LayoutParams(-2, -2);
        pillParams.leftMargin = Ui.dp(context, 6);
        top.addView(pill, pillParams);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // Middle row: main tabular hours value + right-side target/service caption.
        LinearLayout mid = new LinearLayout(context);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.BOTTOM);
        String mainText = primaryMode == 0
                ? EngineHoursTracker.formatHoursDecimal(eh.serviceSeconds)
                : EngineHoursTracker.formatHoursDecimal(eh.totalSeconds);
        int mainByH = showFooter ? heightDp * 22 / 100 : heightDp * 30 / 100;
        int mainSp = clamp(Math.min(mainByH, widthDp / 6), 20, 68);
        TextView big = singleLineText(context, mainText, mainSp, palette.text, true, true);
        fitTextWidth(context, big, Math.max(60, innerW * 64 / 100));
        mid.addView(big, new LinearLayout.LayoutParams(0, -2, 1f));

        String rightText = primaryMode == 0
                ? "из " + eh.serviceIntervalHours + " ч"
                : "ТО: " + EngineHoursTracker.formatHoursDecimal(eh.serviceSeconds);
        int rightSp = clamp(Math.min(heightDp / 11, widthDp / 20), 12, 24);
        TextView right = singleLineText(context, rightText, rightSp, palette.textMuted, false, true);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
        rp.leftMargin = Ui.dp(context, 8);
        rp.bottomMargin = Ui.dp(context, compact ? 2 : clamp(heightDp / 40, 2, 7));
        mid.addView(right, rp);

        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = Ui.dp(context, rowGapDp);
        root.addView(mid, mp);

        if (showBar) {
            int pct = eh.serviceProgressPercent();
            int fillColor = eh.serviceOverdue() ? themedSemantic(COLOR_OVERDUE, night)
                    : pct >= 85 ? themedSemantic(COLOR_WARN, night)
                    : palette.accent;
            int barHeight = Ui.dp(context, compact ? 5 : clamp(heightDp / 24, 5, 10));
            int trackColor = withAlpha(palette.text, night ? 0x26 : 0x1A);
            View bar = progressBar(context, pct, barHeight, trackColor, fillColor);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, barHeight);
            bp.topMargin = Ui.dp(context, rowGapDp);
            root.addView(bar, bp);
        }

        if (showFooter) {
            String footerText = "Всего: " + EngineHoursTracker.formatHoursDecimal(eh.totalSeconds)
                    + "  ·  Поездка: " + EngineHoursTracker.formatDuration(eh.sessionSeconds);
            int footerSp = clamp(Math.min(heightDp / 12, widthDp / 22), 11, 22);
            TextView footer = singleLineText(context, footerText, footerSp, palette.textMuted, false, true);
            fitTextWidth(context, footer, innerW);
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
            fp.topMargin = Ui.dp(context, rowGapDp);
            root.addView(footer, fp);
        }
        root.setContentDescription("Моточасы: " + mainText);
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

    private static View iconBadge(Context context, int iconRes, int badgeDp, int iconDp,
                                  int accentColor, AtlasTheme.Palette palette, boolean night) {
        FrameLayout badge = new FrameLayout(context);
        int bgColor = withAlpha(accentColor, night ? 0x28 : 0x1E);
        badge.setBackground(Ui.rounded(bgColor, Ui.dp(context, badgeDp / 3)));
        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(accentColor));
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(context, iconDp), Ui.dp(context, iconDp), Gravity.CENTER));
        return badge;
    }

    private static View statusPill(Context context, String label, int textSp, int dotColor, boolean active,
                                   AtlasTheme.Palette palette, boolean night) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        int pillBg = active ? withAlpha(dotColor, night ? 0x2B : 0x1F)
                : withAlpha(palette.text, night ? 0x18 : 0x10);
        int padH = clamp(textSp * 7 / 10, 7, 12);
        int padV = clamp(textSp / 4, 3, 6);
        pill.setBackground(Ui.rounded(pillBg, Ui.dp(context, padH + 6)));
        pill.setPadding(Ui.dp(context, padH), Ui.dp(context, padV), Ui.dp(context, padH), Ui.dp(context, padV));

        int dotDp = clamp(textSp * 6 / 10, 6, 10);
        View dot = new View(context);
        dot.setBackground(Ui.rounded(dotColor, Ui.dp(context, dotDp) / 2f));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(context, dotDp), Ui.dp(context, dotDp));
        dp.rightMargin = Ui.dp(context, 5);
        pill.addView(dot, dp);

        int textColor = active ? palette.text : palette.textMuted;
        pill.addView(singleLineText(context, label, textSp, textColor, active, true));
        return pill;
    }

    /** Shrinks text size only when the measured string exceeds {@code maxWidthDp}, keeping it crisp and unclipped. */
    private static void fitTextWidth(Context context, TextView view, int maxWidthDp) {
        CharSequence text = view.getText();
        if (text == null || text.length() == 0 || maxWidthDp <= 0) return;
        float maxPx = Ui.dp(context, maxWidthDp);
        float measured = view.getPaint().measureText(text.toString());
        if (measured > maxPx && measured > 0f) {
            float scale = maxPx / measured;
            float minPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f,
                    context.getResources().getDisplayMetrics());
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(minPx, view.getTextSize() * scale));
        }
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

    private static int themedSemantic(int nightColor, boolean night) {
        if (night) return nightColor;
        return Color.rgb(Color.red(nightColor) * 72 / 100,
                Color.green(nightColor) * 72 / 100,
                Color.blue(nightColor) * 72 / 100);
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
