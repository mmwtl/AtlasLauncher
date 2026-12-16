package com.mmwtl.atlaslauncher;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Built-in informational telemetry panel ({@link HomeActivity#INFO_WIDGET_ID}) and engine-hours
 * card ({@link HomeActivity#ENGINE_HOURS_WIDGET_ID}). Both follow the active {@link AtlasTheme}
 * palette, card stroke, and widget opacity.
 *
 * <p>Uses a clean cockpit aesthetic: one unified card with subtle fading hairline dividers (no
 * nested frames), balanced rows without trailing holes, header-top / value-bottom cell discipline,
 * smooth gradient gauges, subtle status washes on alerts/cold, and a refined engine-hours card
 * with either a 270-degree ring gauge or balanced summary chips. One type scale ({@link Type}) is
 * computed per widget from its geometry so values share size and baselines and do not jump as
 * telemetry arrives.</p>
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
    static final String INFO_GEAR = "info_gear";
    static final String INFO_DRIVE_MODE = "info_drive_mode";
    static final String INFO_ENGINE_HOURS = "info_engine_hours";

    static final String INFO_JOINED = "info_joined";
    static final String INFO_SHOW_BARS = "info_show_bars";
    static final String INFO_TEXT_SCALE = "info_text_scale";
    static final String INFO_OPACITY = "info_opacity";
    static final String INFO_ORDER = "info_order";

    // Engine hours widget keys (multi-instance via BuiltInWidgets.key).
    static final String EH_PRIMARY = "eh_primary"; // 0 = since service, 1 = total
    static final String EH_SHOW_BAR = "eh_show_bar";
    static final String EH_SHOW_SESSION = "eh_show_session";
    static final String EH_TEXT_SCALE = "eh_text_scale";
    static final String EH_OPACITY = "eh_opacity";

    static final String[] INFO_METRIC_KEYS = {
            INFO_AMBIENT, INFO_INDOOR, INFO_FUEL, INFO_RANGE,
            INFO_CPU, INFO_RAM, INFO_RPM, INFO_SPEED,
            INFO_GEAR, INFO_DRIVE_MODE, INFO_ENGINE_HOURS
    };
    static final String[] INFO_METRIC_NAMES = {
            "Температура на улице (GIB / ГУ)",
            "Температура в салоне (GIB / ГУ)",
            "Топливо (GIB / ГУ)",
            "Запас хода (GIB / ГУ)",
            "Нагрузка CPU",
            "Память RAM",
            "Обороты двигателя (VHAL)",
            "Скорость (GIB / ГУ)",
            "Передача (GIB / ГУ; D1–D8 через VHAL)",
            "Режим езды (GIB / ГУ)",
            "Моточасы"
    };
    static final boolean[] INFO_METRIC_DEFAULTS = {
            true, true, true, false,
            true, true, false, false,
            false, false, false
    };

    // Semantic accents used only where status/threshold meaning matters (fuel, warm/warn, overdue).
    private static final int COLOR_OK = 0xFF6CD081;
    private static final int COLOR_COLD = 0xFF6BBCEB;
    private static final int COLOR_WARN = 0xFFE39C4B;
    private static final int COLOR_OVERDUE = 0xFFEB6B6B;
    private static final double MAX_RPM_SCALE = 6_500.0;

    private static final int STATUS_NORMAL = 0;
    private static final int STATUS_WARN = 1;
    private static final int STATUS_ALERT = 2;
    private static final int STATUS_COLD = 3;

    /** Approximate single-line text height per sp with font padding off. */
    private static final float LINE = 1.16f;

    private InfoWidgets() {
    }

    static final int MIN_TEXT_SCALE = 70;
    static final int MAX_TEXT_SCALE = 130;

    static int textScale(SharedPreferences prefs, String key) {
        return clamp(prefs.getInt(key, 100), MIN_TEXT_SCALE, MAX_TEXT_SCALE);
    }

    static boolean isInfoPrefKey(String baseKey) {
        return baseKey != null && baseKey.startsWith("info_");
    }

    static boolean isEngineHoursPrefKey(String baseKey) {
        return baseKey != null && baseKey.startsWith("eh_");
    }

    /** Returns the {@link TelemetryHub} demand bitmask required by a single info widget. */
    static int demandForInfoWidget(SharedPreferences prefs, int widgetId) {
        int mask = 0;
        if (metricEnabled(prefs, widgetId, 0) || metricEnabled(prefs, widgetId, 1)
                || metricEnabled(prefs, widgetId, 2) || metricEnabled(prefs, widgetId, 3)) {
            mask |= TelemetryHub.NEED_CAR_SENSORS;
        }
        if (metricEnabled(prefs, widgetId, 4)) mask |= TelemetryHub.NEED_CPU;
        if (metricEnabled(prefs, widgetId, 5)) mask |= TelemetryHub.NEED_RAM;
        if (metricEnabled(prefs, widgetId, 6)) mask |= TelemetryHub.NEED_VHAL_RPM;
        if (metricEnabled(prefs, widgetId, 7)) mask |= TelemetryHub.NEED_SPEED;
        if (metricEnabled(prefs, widgetId, 8)) mask |= TelemetryHub.NEED_GEAR;
        if (metricEnabled(prefs, widgetId, 9)) mask |= TelemetryHub.NEED_DRIVE_MODE;
        if (metricEnabled(prefs, widgetId, 10)) mask |= TelemetryHub.NEED_ENGINE_HOURS;
        return mask;
    }

    static boolean metricEnabled(SharedPreferences prefs, int widgetId, int index) {
        return prefs.getBoolean(BuiltInWidgets.key(INFO_METRIC_KEYS[index], widgetId), INFO_METRIC_DEFAULTS[index]);
    }

    static int[] defaultMetricOrder() {
        int[] order = new int[INFO_METRIC_KEYS.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        return order;
    }

    private static int metricIndexForKey(String key) {
        for (int i = 0; i < INFO_METRIC_KEYS.length; i++) {
            if (INFO_METRIC_KEYS[i].equals(key)) return i;
        }
        return -1;
    }

    /** Parses a saved comma-separated order into a full valid permutation of metric indices. */
    static int[] parseMetricOrder(String raw) {
        int n = INFO_METRIC_KEYS.length;
        int[] result = new int[n];
        boolean[] seen = new boolean[n];
        int pos = 0;
        if (raw != null && !raw.isEmpty()) {
            for (String part : raw.split(",")) {
                int idx = metricIndexForKey(part.trim());
                if (idx >= 0 && !seen[idx]) {
                    seen[idx] = true;
                    result[pos++] = idx;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            if (!seen[i]) result[pos++] = i;
        }
        return result;
    }

    /** Serializes a metric order permutation as comma-separated keys. */
    static String formatMetricOrder(int[] order) {
        int n = INFO_METRIC_KEYS.length;
        boolean[] seen = new boolean[n];
        StringBuilder sb = new StringBuilder();
        if (order != null) {
            for (int idx : order) {
                if (idx >= 0 && idx < n && !seen[idx]) {
                    seen[idx] = true;
                    if (sb.length() > 0) sb.append(',');
                    sb.append(INFO_METRIC_KEYS[idx]);
                }
            }
        }
        for (int i = 0; i < n; i++) {
            if (!seen[i]) {
                if (sb.length() > 0) sb.append(',');
                sb.append(INFO_METRIC_KEYS[i]);
            }
        }
        return sb.toString();
    }

    static int[] metricOrder(SharedPreferences prefs, int widgetId) {
        return parseMetricOrder(prefs.getString(BuiltInWidgets.key(INFO_ORDER, widgetId), null));
    }

    static boolean isDefaultOrder(int[] order) {
        if (order == null || order.length != INFO_METRIC_KEYS.length) return true;
        for (int i = 0; i < order.length; i++) {
            if (order[i] != i) return false;
        }
        return true;
    }

    /** Moves {@code fromMetricIndex} to the slot currently occupied by {@code toMetricIndex}. */
    static int[] moveMetric(int[] order, int fromMetricIndex, int toMetricIndex) {
        int[] normalized = order != null && order.length == INFO_METRIC_KEYS.length
                ? order.clone() : defaultMetricOrder();
        if (fromMetricIndex == toMetricIndex) return normalized;
        int fromPos = -1;
        int toPos = -1;
        for (int i = 0; i < normalized.length; i++) {
            if (normalized[i] == fromMetricIndex) fromPos = i;
            if (normalized[i] == toMetricIndex) toPos = i;
        }
        if (fromPos < 0 || toPos < 0 || fromPos == toPos) return normalized;
        if (fromPos < toPos) {
            System.arraycopy(normalized, fromPos + 1, normalized, fromPos, toPos - fromPos);
        } else {
            System.arraycopy(normalized, toPos, normalized, toPos + 1, fromPos - toPos);
        }
        normalized[toPos] = fromMetricIndex;
        return normalized;
    }

    static void saveMetricOrder(SharedPreferences prefs, int widgetId, int[] order) {
        String prefKey = BuiltInWidgets.key(INFO_ORDER, widgetId);
        if (isDefaultOrder(order)) {
            prefs.edit().remove(prefKey).apply();
        } else {
            prefs.edit().putString(prefKey, formatMetricOrder(order)).apply();
        }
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
        renderGrid(context, root, buildMetrics(enabled, defaultMetricOrder(), true, demoSnapshot()),
                placement.width, placement.height, true, surface, palette, isNight(context), -1,
                textScale(prefs, BuiltInWidgets.key(INFO_TEXT_SCALE, placement.id)));
        return root;
    }

    static ReorderablePreview createReorderablePreview(Context context, HomeActivity.WidgetPlacement placement,
                                                       TelemetryHub.Snapshot snapshot, Runnable onOrderChanged) {
        return new ReorderablePreview(context, placement, snapshot, onOrderChanged);
    }

    /** Only the selected metrics can invalidate this instance. Fuel also shows range in its caption. */
    static boolean infoChanged(SharedPreferences prefs, int id, TelemetryHub.Snapshot old, TelemetryHub.Snapshot next) {
        if (old == null) return true;
        boolean[] enabled = new boolean[INFO_METRIC_KEYS.length];
        for (int i = 0; i < enabled.length; i++) enabled[i] = metricEnabled(prefs, id, i);
        boolean bars = prefs.getBoolean(BuiltInWidgets.key(INFO_SHOW_BARS, id), true);
        for (int i = 0; i < enabled.length; i++) {
            if (!enabled[i]) continue;
            MetricItem a = buildMetric(i, enabled, bars, old);
            MetricItem b = buildMetric(i, enabled, bars, next);
            if (!Objects.equals(a.value, b.value) || !Objects.equals(a.caption, b.caption)
                    || a.progress != b.progress || a.status != b.status) return true;
        }
        return false;
    }

    static boolean engineHoursChanged(TelemetryHub.Snapshot old, TelemetryHub.Snapshot next, int widthDp) {
        if (old == null || old.adbConnected != next.adbConnected) return true;
        if (!Objects.equals(old.rpm, next.rpm)) {
            if (old.rpm == null || next.rpm == null) return true;
            boolean running = next.rpm >= EngineHoursTracker.RPM_RUNNING_THRESHOLD;
            if (running != (old.rpm >= EngineHoursTracker.RPM_RUNNING_THRESHOLD)) return true;
            // Small cards only show the state, so changing RPM alone cannot invalidate them.
            if (running && widthDp >= 280 && Math.round(old.rpm) != Math.round(next.rpm)) return true;
        }
        EngineHoursTracker.Snapshot a = old.engineHours;
        EngineHoursTracker.Snapshot b = next.engineHours;
        return a.serviceIntervalHours != b.serviceIntervalHours || a.serviceOverdue() != b.serviceOverdue()
                || a.serviceProgressPercent() != b.serviceProgressPercent()
                || (a.serviceSeconds == a.serviceIntervalHours * 3600L)
                    != (b.serviceSeconds == b.serviceIntervalHours * 3600L)
                || a.sessionSeconds / 60 != b.sessionSeconds / 60
                || Math.round(a.totalSeconds / 360.0) != Math.round(b.totalSeconds / 360.0)
                || Math.round(a.serviceSeconds / 360.0) != Math.round(b.serviceSeconds / 360.0);
    }

    static void updateInfo(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                           TelemetryHub.Snapshot snapshot) {
        updateInfo(context, (LinearLayout) hostView, placement, snapshot, null, -1);
    }

    private static void updateInfo(Context context, LinearLayout root, HomeActivity.WidgetPlacement placement,
                                   TelemetryHub.Snapshot snapshot, int[] orderOverride, int hiddenMetricIndex) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        boolean joined = prefs.getBoolean(BuiltInWidgets.key(INFO_JOINED, placement.id), true);
        boolean showBars = prefs.getBoolean(BuiltInWidgets.key(INFO_SHOW_BARS, placement.id), true);
        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        int surface = BuiltInWidgets.surface(context, palette.tileOff, prefs, INFO_OPACITY, placement.id);
        boolean[] enabled = new boolean[INFO_METRIC_KEYS.length];
        for (int i = 0; i < enabled.length; i++) enabled[i] = metricEnabled(prefs, placement.id, i);
        int[] order = orderOverride != null ? orderOverride : metricOrder(prefs, placement.id);

        int[] dims = effectiveSizeDp(context, placement);
        renderGrid(context, root, buildMetrics(enabled, order, showBars, snapshot), dims[0], dims[1],
                joined, surface, palette, isNight(context), hiddenMetricIndex,
                textScale(prefs, BuiltInWidgets.key(INFO_TEXT_SCALE, placement.id)));
    }

    /**
     * Lays metrics out in balanced rows without trailing holes. In joined mode, one clean card is
     * subdivided by fading hairline dividers; in separate mode, each metric gets its own card.
     * Every cell shares one {@link Type} so values keep matching size and baselines.
     */
    private static void renderGrid(Context context, LinearLayout root, List<MetricItem> items,
                                   int widthDp, int heightDp, boolean joinedPref, int surface,
                                   AtlasTheme.Palette palette, boolean night, int hiddenMetricIndex, int scale) {
        root.removeAllViews();
        if (items.isEmpty()) return;
        boolean single = items.size() == 1;
        boolean joined = single || joinedPref;
        int columns = chooseColumns(items.size(), widthDp, heightDp);
        int[] rowCounts = distributeRows(items.size(), columns);
        int rows = rowCounts.length;
        int maxColsInRow = rowCounts[0];

        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, 0);
        if (joined) {
            root.setBackground(cardBackground(context, surface, 24, palette, night));
            root.setClipToOutline(true);
        } else {
            root.setBackground(null);
            root.setClipToOutline(false);
        }

        int gap = joined ? 0 : 8;
        int cellW = Math.max(24, (widthDp - gap * (maxColsInRow - 1)) / maxColsInRow);
        int cellH = Math.max(20, (heightDp - gap * (rows - 1)) / rows);
        int cellPadH = single ? clamp(Math.min(widthDp, heightDp) / 9, 12, 24) : clamp(cellW / 11, 10, 20);
        int cellPadV = single ? clamp(Math.min(widthDp, heightDp) / 10, 10, 22) : clamp(cellH / 11, 7, 18);
        int extra = extraSpace(cellPadV, scale);
        int contentW = Math.max(16, cellW - cellPadH * 2);
        int contentH = Math.max(16, cellH - cellPadV * 2);
        cellPadV -= extra;

        boolean anyBar = false;
        for (MetricItem item : items) anyBar |= item.barSlot;
        boolean spacious = contentH >= 118 && contentW >= 124;
        MetricItem first = items.get(0);
        boolean verticalRing = contentH >= 260 && contentW >= 124 && contentH > contentW;
        boolean ring = single && (verticalRing || (contentW >= 300 && contentH >= 108))
                && first.progress >= 0 && first.caption != null;
        int diameter = !ring ? 0 : verticalRing ? Math.min(contentW, contentH / 2)
                : Math.min(contentH, contentW * 43 / 100);
        int valueWidth = verticalRing ? contentW : contentW - diameter;
        int valueHeight = verticalRing ? contentH - diameter : contentH;
        int maxSp = spacious ? clamp(Math.min(valueHeight * 2 / 3, valueWidth / 2), 76, 144)
                : single ? 76 : 58;
        Type type = fitType(context, valueWidth, valueHeight, anyBar && !ring, 0, "888", "км",
                maxSp, scale, extra);

        int dividerColor = withAlpha(palette.text, night ? 0x1F : 0x16);
        int cardRadius = clamp(Math.min(cellW, cellH) / 3, 14, 24);
        int offset = 0;

        for (int r = 0; r < rows; r++) {
            int countInRow = rowCounts[r];
            boolean rowHasBar = false;
            for (int c = 0; c < countInRow; c++) {
                rowHasBar |= items.get(offset + c).barSlot;
            }
            if (joined && r > 0) {
                root.addView(fadingDivider(context, true, dividerColor, clamp(widthDp / 24, 10, 18)));
            }

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            int rowCellW = Math.max(24, (widthDp - gap * (countInRow - 1)) / countInRow);
            int rowContentW = Math.max(16, rowCellW - cellPadH * 2);

            for (int c = 0; c < countInRow; c++) {
                if (joined && c > 0) {
                    row.addView(fadingDivider(context, false, dividerColor, clamp(cellH / 8, 8, 16)));
                }
                MetricItem item = items.get(offset + c);
                String gaugeCaption = null;
                if (ring) {
                    gaugeCaption = INFO_FUEL.equals(INFO_METRIC_KEYS[item.metricIndex]) ? item.shortCaption : item.caption;
                    item.caption = null;
                }
                LinearLayout cell = metricCell(context, item, type, rowHasBar && !ring, 0, ring ? valueWidth : rowContentW,
                        null, palette, night, spacious || ring);
                if (ring) {
                    LinearLayout summary = cell;
                    cell = new LinearLayout(context);
                    cell.setOrientation(verticalRing ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                    cell.setGravity(Gravity.CENTER);
                    cell.addView(summary, verticalRing ? new LinearLayout.LayoutParams(-1, 0, 1f)
                            : new LinearLayout.LayoutParams(0, -1, 1f));
                    int size = Ui.dp(context, diameter);
                    cell.addView(new RingGaugeView(context, item.progress, statusColor(item.status, palette.accent, night),
                            withAlpha(palette.text, night ? 0x24 : 0x18), palette.text, palette.textMuted,
                            item.progress + "%", gaugeCaption, night, scale), size, size);
                }
                cell.setTag(item.metricIndex);
                cell.setPadding(Ui.dp(context, cellPadH), Ui.dp(context, cellPadV),
                        Ui.dp(context, cellPadH), Ui.dp(context, cellPadV));
                if (item.metricIndex >= 0 && item.metricIndex == hiddenMetricIndex) {
                    for (int ch = 0; ch < cell.getChildCount(); ch++) {
                        cell.getChildAt(ch).setVisibility(View.INVISIBLE);
                    }
                    cell.setBackground(placeholderBackground(context, joined, cardRadius, palette, night));
                    cell.setClipToOutline(!joined);
                } else if (joined) {
                    Drawable wash = statusWash(item.status, item.value != null, night);
                    cell.setBackground(wash);
                } else {
                    cell.setBackground(cardWithWash(context, surface, cardRadius, palette,
                            item.status, item.value != null, night));
                    cell.setClipToOutline(true);
                }

                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (!joined && c > 0) cp.leftMargin = Ui.dp(context, gap);
                row.addView(cell, cp);
            }
            offset += countInRow;

            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
            if (!joined && r > 0) rp.topMargin = Ui.dp(context, gap);
            root.addView(row, rp);
        }
    }

    private static Drawable placeholderBackground(Context context, boolean joined, int cardRadius,
                                                  AtlasTheme.Palette palette, boolean night) {
        GradientDrawable dash = new GradientDrawable();
        dash.setColor(withAlpha(palette.accent, night ? 0x1E : 0x12));
        int radius = joined ? clamp(cardRadius - 4, 10, 16) : cardRadius;
        dash.setCornerRadius(Ui.dp(context, radius));
        dash.setStroke(Math.max(1, Ui.dp(context, 2)),
                withAlpha(palette.accent, night ? 0x99 : 0x80),
                Ui.dp(context, 6), Ui.dp(context, 4));
        return joined ? new InsetDrawable(dash, Ui.dp(context, 4)) : dash;
    }

    /** Chooses a balanced column count for {@code count} metrics inside {@code widthDp x heightDp}. */
    static int chooseColumns(int count, int widthDp, int heightDp) {
        if (count <= 1) return 1;
        float aspect = (float) Math.max(1, widthDp) / Math.max(1, heightDp);
        if (aspect >= 3f && widthDp / count >= 150) return count;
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

    /**
     * Splits {@code count} items across {@code ceil(count / columns)} balanced rows (largest rows
     * first) so the last row never ends with an empty hole.
     */
    static int[] distributeRows(int count, int columns) {
        if (count <= 0) return new int[0];
        int cols = Math.max(1, Math.min(columns, count));
        int rows = (count + cols - 1) / cols;
        int base = count / rows;
        int extra = count % rows;
        int[] result = new int[rows];
        for (int r = 0; r < rows; r++) {
            result[r] = base + (r < extra ? 1 : 0);
        }
        return result;
    }

    private static List<MetricItem> buildMetrics(boolean[] enabled, int[] order, boolean showBars,
                                                 TelemetryHub.Snapshot snap) {
        List<MetricItem> items = new ArrayList<>();
        for (int idx : order) {
            if (idx < 0 || idx >= enabled.length || !enabled[idx]) continue;
            MetricItem item = buildMetric(idx, enabled, showBars, snap);
            if (item != null) {
                item.metricIndex = idx;
                items.add(item);
            }
        }
        return items;
    }

    private static MetricItem buildMetric(int idx, boolean[] enabled, boolean showBars, TelemetryHub.Snapshot snap) {
        switch (idx) {
            case 0: {
                Double t = snap == null ? null : snap.ambientTempC;
                MetricItem item = new MetricItem("Улица", temp(t), null, R.drawable.ic_temperature);
                if (t != null && t <= 0.0) item.status = STATUS_COLD;
                item.tintValue = false;
                return item;
            }
            case 1:
                return new MetricItem("Салон", temp(snap == null ? null : snap.indoorTempC), null, R.drawable.ic_cabin);
            case 2: {
                FuelCalculator fuel = snap == null ? null : snap.fuel;
                Integer range = snap == null ? null : snap.fuelRangeKm;
                MetricItem item = new MetricItem("Топливо", fuel == null ? null : (fuel.atFloor ? "<" : "") + fuel.liters,
                        "л", R.drawable.ic_fuel);
                item.barSlot = showBars;
                if (fuel != null) {
                    if (!enabled[3] && range != null) {
                        item.caption = fuel.percent + "% · " + range + " км";
                        item.shortCaption = range + " км";
                    } else {
                        item.caption = fuel.percent + "%";
                    }
                    item.progress = showBars ? fuel.percent : -1;
                    item.status = fuel.percent <= 15 ? STATUS_ALERT : fuel.percent <= 25 ? STATUS_WARN : STATUS_NORMAL;
                }
                return item;
            }
            case 3: {
                Integer range = snap == null ? null : snap.fuelRangeKm;
                return new MetricItem("Запас хода", range == null ? null : String.valueOf(range), "км", R.drawable.ic_range);
            }
            case 4:
                return percentItem("CPU", snap == null ? null : snap.cpuPercent, showBars, R.drawable.ic_cpu);
            case 5:
                return percentItem("RAM", snap == null ? null : snap.ramPercent, showBars, R.drawable.ic_ram);
            case 6: {
                Double rpm = snap == null ? null : snap.rpm;
                MetricItem item = new MetricItem("Обороты", rpm == null ? null : String.valueOf(Math.max(0, Math.round(rpm))),
                        "об/м", R.drawable.ic_rpm);
                item.barSlot = showBars;
                if (rpm != null) {
                    item.progress = showBars ? (int) Math.max(0, Math.min(100, Math.round(rpm * 100.0 / MAX_RPM_SCALE))) : -1;
                    item.status = rpm >= 5_000.0 ? STATUS_ALERT : rpm >= 3_500.0 ? STATUS_WARN : STATUS_NORMAL;
                }
                return item;
            }
            case 7: {
                Integer speed = snap == null ? null : snap.speedKmh;
                return new MetricItem("Скорость", speed == null ? null : String.valueOf(speed), "км/ч", R.drawable.ic_speed);
            }
            case 8: {
                MetricItem item = new MetricItem("Передача", snap == null ? null : snap.gear, null, R.drawable.ic_gear);
                item.badgeValue = true;
                return item;
            }
            case 9: {
                MetricItem item = new MetricItem("Режим", snap == null ? null : snap.driveMode, null, R.drawable.ic_drive_mode);
                item.badgeValue = true;
                return item;
            }
            case 10: {
                EngineHoursTracker.Snapshot eh = snap == null ? null : snap.engineHours;
                MetricItem item = new MetricItem("После ТО", eh == null ? null : EngineHoursTracker.formatHours(eh.serviceSeconds),
                        "ч", R.drawable.ic_engine_hours);
                item.barSlot = showBars;
                if (eh != null) {
                    int pct = eh.serviceProgressPercent();
                    item.caption = "из " + eh.serviceIntervalHours + " ч";
                    item.shortCaption = pct + "%";
                    item.progress = showBars ? pct : -1;
                    item.status = eh.serviceOverdue() ? STATUS_ALERT : pct >= 85 ? STATUS_WARN : STATUS_NORMAL;
                }
                return item;
            }
            default:
                return null;
        }
    }

    private static MetricItem percentItem(String label, Integer percent, boolean showBars, int iconRes) {
        MetricItem item = new MetricItem(label, percent == null ? null : String.valueOf(percent), "%", iconRes);
        item.barSlot = showBars;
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

    static String engineState(boolean adbEnabled, boolean connected, Double rpm) {
        if (!adbEnabled) return "VHAL выкл";
        if (!connected) return "Нет связи";
        if (rpm == null) return "Нет данных";
        return rpm >= EngineHoursTracker.RPM_RUNNING_THRESHOLD ? "Работает" : "Стоп";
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
        int padV = clamp(dims[1] / 11, 10, 20);
        int scale = textScale(prefs, BuiltInWidgets.key(EH_TEXT_SCALE, placement.id));
        int extra = extraSpace(padV, scale);
        int pct = eh.serviceProgressPercent();
        int status = eh.serviceOverdue() ? STATUS_ALERT : pct >= 85 ? STATUS_WARN : STATUS_NORMAL;

        root.setBackground(cardWithWash(context, surface, 24, palette, status, true, night));
        root.setClipToOutline(true);
        root.setPadding(Ui.dp(context, padH), Ui.dp(context, padV - extra), Ui.dp(context, padH), Ui.dp(context, padV - extra));
        int contentW = Math.max(32, dims[0] - padH * 2);
        int contentH = Math.max(24, dims[1] - padV * 2);

        String total = EngineHoursTracker.formatHours(eh.totalSeconds);
        String service = EngineHoursTracker.formatHours(eh.serviceSeconds);
        String trip = EngineHoursTracker.formatDuration(eh.sessionSeconds);

        boolean connected = snapshot != null && snapshot.adbConnected;
        Double rpm = connected && adbEnabled ? snapshot.rpm : null;
        boolean running = rpm != null && rpm >= EngineHoursTracker.RPM_RUNNING_THRESHOLD;
        int dotColor = running ? themedSemantic(COLOR_OK, night)
                : rpm == null ? palette.textMuted : themedSemantic(COLOR_WARN, night);
        String shortState = engineState(adbEnabled, connected, rpm);
        String state = running && contentW >= 280 ? shortState + " · " + Math.round(rpm) + " об/м" : shortState;

        boolean tall = contentW >= 132 && contentH >= 272 && contentH > contentW * 1.15f;
        boolean wide = contentW >= 352 && contentH >= 96;
        boolean large = contentW >= 224 && contentH >= 176;
        if (tall || wide || large) {
            // A wide, short card has room for a third column. Taller cards use a bottom row.
            boolean columns = wide && contentW >= 2 * contentH;
            int gap = clamp(contentH / 12, 8, 20);
            int statsH = showSession && !columns ? clamp(contentH / 4, 54, tall ? 68 : 88) : 0;
            int summaryH = tall ? clamp(contentH / 3, 92, 176) : contentH - statsH;
            int gaugeW = tall ? contentW : columns && showSession ? contentW / 3 : contentW * 45 / 100;
            int gaugeH = tall ? contentH - summaryH - statsH : contentH;
            int statsW = columns && showSession ? contentW / 4 : 0;
            int summaryW = tall ? contentW : contentW - gaugeW - statsW;
            int color = statusColor(status, palette.accent, night);
            int captionSp = clamp(Math.round(Math.min(summaryH, summaryW) * scale / 850f), 11, 24);
            float fontScale = context.getResources().getConfiguration().fontScale;

            root.setOrientation(tall ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER);
            LinearLayout summary = new LinearLayout(context);
            summary.setOrientation(LinearLayout.VERTICAL);
            summary.setGravity(tall ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            root.addView(summary, new LinearLayout.LayoutParams(Ui.dp(context, summaryW),
                    tall ? Ui.dp(context, summaryH) : -1));

            String title = sinceService ? "После ТО" : "Моточасы";
            String hours = (sinceService ? service : total) + " ч";
            LinearLayout main = new LinearLayout(context);
            main.setOrientation(LinearLayout.VERTICAL);
            main.setGravity(tall ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            int mainW = tall ? summaryW : summaryW - gap;
            summary.addView(main, new LinearLayout.LayoutParams(Ui.dp(context, mainW), 0, 1));
            int labelSp = Math.min(captionSp, (int) (summaryH / (7 * fontScale)));
            main.addView(singleLineText(context, title, labelSp, palette.textMuted, false, false, false), -2, -2);
            int valueSp = Math.min(Math.round(summaryH * 0.42f * scale / 100),
                    (int) ((summaryH - 12) / (LINE * fontScale) - 2 * labelSp));
            TextView counter = singleLineText(context, hours, valueSp,
                    sinceService ? statusColor(status, palette.text, night) : palette.text, true, true, true);
            SpannableString display = new SpannableString(hours);
            display.setSpan(new RelativeSizeSpan(0.5f), hours.length() - 2, hours.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            counter.setText(display);
            fitTextWidth(context, counter, mainW);
            main.addView(counter, -2, -2);
            int pillSp = Math.min(labelSp, (int) ((mainW - 40) * labelSp / textWidthDp(context, state, labelSp, running)));
            boolean fullState = pillSp >= 12;
            main.addView(statusPill(context, fullState ? state : shortState, fullState ? pillSp : labelSp,
                    dotColor, running, palette, night), -2, -2);

            LinearLayout stats = null;
            if (showSession) {
                stats = new LinearLayout(context);
                stats.setOrientation(columns ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                stats.setGravity(Gravity.CENTER_VERTICAL);
                int width = columns ? statsW - gap : summaryW / 2;
                int height = columns ? contentH / 2 : statsH;
                addHourStat(stats, sinceService ? "Всего" : "После ТО", (sinceService ? total : service) + " ч",
                        width, height, scale, palette, tall);
                addHourStat(stats, "Поездка", trip, width, height, scale, palette, tall);
                if (columns) root.addView(stats, new LinearLayout.LayoutParams(Ui.dp(context, statsW), -1));
                else if (!tall) summary.addView(stats, new LinearLayout.LayoutParams(-1, Ui.dp(context, statsH)));
            }

            LinearLayout progress = new LinearLayout(context);
            progress.setOrientation(LinearLayout.VERTICAL);
            progress.setGravity(Gravity.CENTER);
            root.addView(progress, new LinearLayout.LayoutParams(Ui.dp(context, gaugeW), Ui.dp(context, gaugeH)));
            long left = eh.serviceIntervalHours * 3600L - eh.serviceSeconds;
            String remaining = left == 0 ? "Пора пройти ТО" : (left > 0 ? "До ТО " : "Просрочка ")
                    + (Math.abs(left) < 180 ? "< 0,1 ч" : EngineHoursTracker.formatHoursDecimal(Math.abs(left)));
            if (showBar) {
                int size = Math.min(gaugeW, gaugeH - Math.round(captionSp * 2 * fontScale));
                RingGaugeView gauge = new RingGaugeView(context, pct, color,
                        withAlpha(palette.text, night ? 0x24 : 0x18), palette.text, palette.textMuted,
                        pct + "%", "из " + eh.serviceIntervalHours + " ч", night, scale);
                progress.addView(gauge, new LinearLayout.LayoutParams(Ui.dp(context, size), Ui.dp(context, size)));
            } else {
                TextView interval = singleLineText(context, "Интервал ТО", captionSp, palette.textMuted, false, false, false);
                fitTextWidth(context, interval, gaugeW);
                progress.addView(interval, -2, -2);
                TextView limit = singleLineText(context, eh.serviceIntervalHours + " ч", captionSp * 2,
                        palette.text, true, true, false);
                fitTextWidth(context, limit, gaugeW);
                progress.addView(limit, -2, -2);
            }
            TextView balance = singleLineText(context, remaining, captionSp, statusColor(status, palette.text, night), true, true, false);
            fitTextWidth(context, balance, gaugeW);
            progress.addView(balance, -2, -2);
            if (tall && stats != null) root.addView(stats, new LinearLayout.LayoutParams(-1, Ui.dp(context, statsH)));
            root.setContentDescription(title + ": " + hours + ". " + remaining);
            return;
        }

        // Wide card with progress enabled: crisp left summary + 270-degree automotive ring gauge.
        boolean useRingGauge = showBar && contentW >= 184 && contentH >= 84;
        if (useRingGauge) {
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER_VERTICAL);
            int gaugeDp = clamp(Math.min(contentH, contentW * 34 / 100), 74, 148);
            int gapDp = clamp(contentW / 18, 12, 20);
            int leftW = Math.max(84, contentW - gaugeDp - gapDp);

            MetricItem item = new MetricItem(sinceService ? "После ТО" : "Моточасы",
                    sinceService ? service : total, "ч", R.drawable.ic_engine_hours);
            item.status = status;
            item.tintValue = sinceService;
            String subLine = sinceService
                    ? (showSession ? "Всего " + total + " ч · поездка " + trip : null)
                    : (showSession ? "ТО " + service + " / " + eh.serviceIntervalHours + " ч · " + trip
                            : "ТО " + service + " из " + eh.serviceIntervalHours + " ч");
            boolean pillInSubRow = contentH >= 118;
            int footerLines = (subLine != null ? 1 : 0) + (pillInSubRow ? 1 : 0);
            Type type = fitType(context, leftW, contentH, false, footerLines, "888,8", "ч", 62, scale, extra);

            LinearLayout left = new LinearLayout(context);
            left.setOrientation(LinearLayout.VERTICAL);

            LinearLayout top = new LinearLayout(context);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            int iconPx = Ui.dp(context, clamp(type.labelSp + 2, 13, 20));
            ImageView icon = new ImageView(context);
            icon.setImageResource(R.drawable.ic_engine_hours);
            icon.setImageTintList(ColorStateList.valueOf(statusColor(status, palette.accent, night)));
            LinearLayout.LayoutParams icp = new LinearLayout.LayoutParams(iconPx, iconPx);
            icp.rightMargin = Ui.dp(context, 6);
            top.addView(icon, icp);
            top.addView(singleLineText(context, item.label, type.labelSp, palette.textMuted, false, false, false),
                    new LinearLayout.LayoutParams(pillInSubRow ? 0 : -2, -2, pillInSubRow ? 1f : 0f));
            if (!pillInSubRow) {
                int pillSp = Math.max(10, type.labelSp - 1);
                String chosen = textWidthDp(context, item.label, type.labelSp, false)
                        + textWidthDp(context, shortState, pillSp, false) + 44 <= leftW ? shortState : null;
                View pill = statusPill(context, chosen, pillSp, dotColor, running, palette, night);
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
                pp.leftMargin = Ui.dp(context, 10);
                top.addView(pill, pp);
            }
            left.addView(top, new LinearLayout.LayoutParams(-1, -2));

            left.addView(new Space(context), new LinearLayout.LayoutParams(-1, 0, 1f));
            left.addView(valueRow(context, item, type, leftW, palette, night),
                    new LinearLayout.LayoutParams(-1, -2));

            if (pillInSubRow) {
                int pillSp = Math.max(11, type.footerSp);
                String chosen = textWidthDp(context, state, pillSp, running) + 28 <= leftW ? state : shortState;
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
                pp.topMargin = Ui.dp(context, type.footerGapDp());
                left.addView(statusPill(context, chosen, pillSp, dotColor, running, palette, night), pp);
            }
            if (subLine != null && type.footerLines > 0) {
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
                fp.topMargin = Ui.dp(context, pillInSubRow ? Math.max(4, type.footerGapDp() - 1) : type.footerGapDp());
                if (sinceService && textWidthDp(context, subLine, 10, false) > leftW) {
                    subLine = total + " ч · поездка " + trip;
                }
                TextView footer = singleLineText(context, subLine, type.footerSp, palette.textMuted, false, true, false);
                fitTextWidth(context, footer, leftW);
                left.addView(footer, fp);
            }
            root.addView(left, new LinearLayout.LayoutParams(0, -1, 1f));

            RingGaugeView gauge = new RingGaugeView(context, pct,
                    statusColor(status, palette.accent, night),
                    withAlpha(palette.text, night ? 0x24 : 0x18),
                    palette.text, palette.textMuted,
                    pct + "%", "из " + eh.serviceIntervalHours + " ч", night, scale);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(Ui.dp(context, gaugeDp), Ui.dp(context, gaugeDp));
            gp.leftMargin = Ui.dp(context, gapDp);
            root.addView(gauge, gp);
            root.setContentDescription(item.label + ": " + item.value + " ч");
            return;
        }

        // Stacked card (bar disabled or compact size): full-width summary chips avoid dead right space.
        root.setOrientation(LinearLayout.VERTICAL);
        MetricItem item = new MetricItem(sinceService ? "После ТО" : "Моточасы",
                sinceService ? service : total, "ч", R.drawable.ic_engine_hours);
        item.barSlot = showBar;
        item.progress = showBar ? pct : -1;
        item.status = status;
        item.tintValue = sinceService;

        boolean useChips = contentW >= 200 && contentH >= 104;
        if (useChips) {
            Type type = fitType(context, contentW, contentH - 36, showBar, 0, "888,8", "ч", 68, scale, extra);
            int pillSp = Math.max(11, type.labelSp - 1);
            String chosen = textWidthDp(context, item.label, type.labelSp, false)
                    + textWidthDp(context, state, pillSp, running) + 52 <= contentW ? state
                    : (textWidthDp(context, item.label, type.labelSp, false)
                            + textWidthDp(context, shortState, pillSp, running) + 46 <= contentW ? shortState : null);
            View pill = statusPill(context, chosen, pillSp, dotColor, running, palette, night);

            LinearLayout top = new LinearLayout(context);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            int iconPx = Ui.dp(context, clamp(type.labelSp + 2, 14, 20));
            ImageView icon = new ImageView(context);
            icon.setImageResource(R.drawable.ic_engine_hours);
            icon.setImageTintList(ColorStateList.valueOf(statusColor(status, palette.accent, night)));
            LinearLayout.LayoutParams icp = new LinearLayout.LayoutParams(iconPx, iconPx);
            icp.rightMargin = Ui.dp(context, 6);
            top.addView(icon, icp);
            top.addView(singleLineText(context, item.label, type.labelSp, palette.textMuted, false, false, false),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
            pp.leftMargin = Ui.dp(context, 8);
            top.addView(pill, pp);
            root.addView(top, new LinearLayout.LayoutParams(-1, -2));

            root.addView(new Space(context), new LinearLayout.LayoutParams(-1, 0, 1f));
            root.addView(valueRow(context, item, type, contentW, palette, night),
                    new LinearLayout.LayoutParams(-1, -2));

            if (showBar) {
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.dp(context, type.barHeightDp()));
                bp.topMargin = Ui.dp(context, type.barGapDp());
                root.addView(new GaugeBarView(context, pct,
                        withAlpha(palette.text, night ? 0x24 : 0x18),
                        statusColor(status, palette.accent, night), night), bp);
            }

            LinearLayout chips = new LinearLayout(context);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            int chipSp = clamp(type.labelSp - 1, 12, 15);
            String firstLabel = "ТО";
            String firstVal = sinceService
                    ? (showSession ? "из " + eh.serviceIntervalHours + " ч · всего " + total + " ч"
                            : "из " + eh.serviceIntervalHours + " ч")
                    : service + " / " + eh.serviceIntervalHours + " ч";
            chips.addView(infoChip(context, firstLabel, firstVal, chipSp, palette, night, true),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            if (showSession) {
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                sp.leftMargin = Ui.dp(context, 8);
                chips.addView(infoChip(context, "Поездка", trip, chipSp, palette, night, false), sp);
            }
            LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(-1, -2);
            chp.topMargin = Ui.dp(context, clamp(contentH / 12, 8, 14));
            root.addView(chips, chp);
            root.setContentDescription(item.label + ": " + item.value + " ч");
            return;
        }

        item.caption = sinceService
                ? "из " + eh.serviceIntervalHours + " ч"
                : "ТО " + service + " / " + eh.serviceIntervalHours + " ч";
        if (showSession) {
            item.extra = sinceService ? "Всего " + total + " ч · " + trip : "Поездка " + trip;
        }
        int footerLines = (item.extra != null ? 2 : 1);
        Type type = fitType(context, contentW, contentH, showBar, footerLines, "888,8", "ч", 64, scale, extra);
        int pillSp = Math.max(10, type.labelSp - 1);
        String chosen = textWidthDp(context, item.label, type.labelSp, false)
                + textWidthDp(context, shortState, pillSp, running) + 38 <= contentW ? shortState : null;
        View pill = statusPill(context, chosen, pillSp, dotColor, running, palette, night);
        root.addView(metricCell(context, item, type, showBar, type.footerLines, contentW, pill, palette, night, false),
                new LinearLayout.LayoutParams(-1, -1));
    }

    private static void addHourStat(LinearLayout parent, String label, String value, int width, int height,
                                    int scale, AtlasTheme.Palette palette, boolean centered) {
        Context context = parent.getContext();
        LinearLayout stat = new LinearLayout(context);
        stat.setOrientation(LinearLayout.VERTICAL);
        stat.setGravity(centered ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        int sp = clamp(Math.round(height * 0.32f * scale / 100), 14, Math.min(36, height * 44 / 100));
        TextView caption = singleLineText(context, label, sp * 2 / 3, palette.textMuted, false, false, false);
        TextView number = singleLineText(context, value, sp, palette.text, true, true, false);
        fitTextWidth(context, caption, width - 10);
        fitTextWidth(context, number, width - 10);
        stat.addView(caption, -2, -2);
        stat.addView(number, -2, -2);
        parent.addView(stat, new LinearLayout.LayoutParams(Ui.dp(context, width), Ui.dp(context, height)));
    }

    // ---- Shared layout ----

    // Spend up to half of the vertical padding on larger text.
    private static int extraSpace(int padding, int scale) {
        return padding * Math.max(0, scale - 100) / (2 * (MAX_TEXT_SCALE - 100));
    }

    /** Text sizes shared by every cell of one widget. */
    private static final class Type {
        final int valueSp;
        final int labelSp;
        final int unitSp;
        final int footerSp;
        final int footerLines;
        final boolean enlarged;
        final boolean inline; // one line: label on the left, value on the right

        Type(int valueSp, int footerLines, boolean inline) {
            enlarged = false;
            this.valueSp = valueSp;
            this.labelSp = inline ? 12 : clamp(valueSp * 34 / 100, 11, 18);
            this.unitSp = inline ? labelSp : clamp(valueSp * 42 / 100, 11, 26);
            this.footerSp = Math.max(11, labelSp - 1);
            this.footerLines = footerLines;
            this.inline = inline;
        }

        Type(Type base, int scale) {
            enlarged = scale > 100;
            valueSp = Math.round(base.valueSp * scale / 100f);
            labelSp = Math.round(base.labelSp * scale / 100f);
            unitSp = Math.round(base.unitSp * scale / 100f);
            footerSp = Math.round(base.footerSp * scale / 100f);
            footerLines = base.footerLines;
            inline = base.inline;
        }

        float height(float fontScale, boolean reserveBar) {
            if (inline) return fontScale * LINE * valueSp;
            return fontScale * LINE * (labelSp + valueSp + footerLines * footerSp)
                    + valueGapDp() + (reserveBar ? barReserveDp() : 0) + footerLines * footerGapDp();
        }

        Type scaled(int scale, float fontScale, int heightDp, boolean reserveBar) {
            // Keep the automatic layout and its footer lines even when enlargement is limited.
            while (scale != 100) {
                Type candidate = new Type(this, scale);
                if (scale < 100 || candidate.height(fontScale, reserveBar) <= heightDp) return candidate;
                scale = Math.max(100, scale - 5);
            }
            return this;
        }

        int valueGapDp() {
            return Math.max(3, valueSp / 10);
        }

        int barHeightDp() {
            return clamp(valueSp / 9, 4, 6);
        }

        int barGapDp() {
            return clamp(valueSp / 5, 5, 10);
        }

        int barReserveDp() {
            return barHeightDp() + barGapDp();
        }

        int footerGapDp() {
            return Math.max(4, footerSp / 2);
        }
    }

    /**
     * Picks the largest value size whose stacked cell fits {@code widthDp x heightDp} and whose
     * template value still fits the width. Drops extra footer lines before shrinking too small, and
     * finally falls back to a single inline row. Depends only on geometry, so the scale stays put
     * while live values change.
     */
    private static Type fitType(Context context, int widthDp, int heightDp, boolean reserveBar,
                                int footerLines, String valueTemplate, String unitTemplate, int maxValueSp,
                                int scale, int extra) {
        float fontScale = context.getResources().getConfiguration().fontScale;
        for (int lines = footerLines; lines >= 0; lines--) {
            int minValue = lines > 0 ? Math.min(maxValueSp, Math.max(18, Math.min(widthDp, heightDp) / 4)) : 16;
            for (int value = maxValueSp; value >= minValue; value -= 2) {
                Type type = new Type(value, lines, false);
                float need = type.height(fontScale, reserveBar);
                float width = textWidthDp(context, valueTemplate, type.valueSp, true)
                        + textWidthDp(context, " " + unitTemplate, type.unitSp, false);
                if (need <= heightDp && width <= widthDp) {
                    return type.scaled(scale, fontScale, heightDp + 2 * extra, reserveBar);
                }
            }
        }
        return new Type(clamp(Math.round(heightDp / (LINE * fontScale)), 12, 20), 0, true)
                .scaled(scale, fontScale, heightDp + 2 * extra, false);
    }

    /**
     * One metric cell: icon + label + optional right caption/pill pinned to the top, large value
     * with baseline-aligned unit anchored at the bottom, and an optional full-width smooth gauge
     * bar underneath. Empty bar slots keep neighbouring values on the same baseline within a row.
     */
    private static LinearLayout metricCell(Context context, MetricItem item, Type type, boolean reserveBar,
                                           int footerLines, int widthDp, View headerEnd,
                                           AtlasTheme.Palette palette, boolean night, boolean centered) {
        LinearLayout cell = new LinearLayout(context);
        boolean missing = item.value == null;
        cell.setContentDescription(item.label + ": " + (missing ? "нет данных"
                : item.unit == null ? item.value : item.value + " " + item.unit));

        int labelColor = missing ? withAlpha(palette.textMuted, night ? 0x99 : 0x8C) : palette.textMuted;
        TextView label = singleLineText(context, item.label, type.labelSp, labelColor, false, false, false);

        if (type.inline) {
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            if (item.iconRes != 0 && widthDp >= 90) {
                int iconPx = Ui.dp(context, 14);
                ImageView icon = new ImageView(context);
                icon.setImageResource(item.iconRes);
                icon.setImageTintList(ColorStateList.valueOf(iconColor(item, palette, night)));
                LinearLayout.LayoutParams icp = new LinearLayout.LayoutParams(iconPx, iconPx);
                icp.rightMargin = Ui.dp(context, 5);
                cell.addView(icon, icp);
            }
            cell.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
            vp.leftMargin = Ui.dp(context, 6);
            cell.addView(valueRow(context, item, type, widthDp / 2, palette, night), vp);
            return cell;
        }

        cell.setOrientation(LinearLayout.VERTICAL);

        // Top header: [icon] [label] .... [headerEnd or caption]
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(centered ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        int iconReserveDp = 0;
        if (item.iconRes != 0 && widthDp >= 56) {
            int iconDp = clamp(type.labelSp + 1, 12, 18);
            int iconPx = Ui.dp(context, iconDp);
            ImageView icon = new ImageView(context);
            icon.setImageResource(item.iconRes);
            icon.setImageTintList(ColorStateList.valueOf(iconColor(item, palette, night)));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(iconPx, iconPx);
            ip.rightMargin = Ui.dp(context, 5);
            header.addView(icon, ip);
            iconReserveDp = iconDp + 5;
        }
        header.addView(label, centered ? new LinearLayout.LayoutParams(-2, -2)
                : new LinearLayout.LayoutParams(0, -2, 1f));

        String headerCaption = null;
        if (headerEnd != null) {
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2);
            hp.leftMargin = Ui.dp(context, 6);
            header.addView(headerEnd, hp);
        } else if (footerLines == 0 && item.caption != null) {
            int capSp = Math.max(10, type.labelSp - 1);
            float labelW = textWidthDp(context, item.label, type.labelSp, false);
            float avail = widthDp - iconReserveDp - labelW - 8;
            if (textWidthDp(context, item.caption, capSp, false) <= avail) {
                headerCaption = item.caption;
            } else if (item.shortCaption != null && textWidthDp(context, item.shortCaption, capSp, false) <= avail) {
                headerCaption = item.shortCaption;
            }
            if (headerCaption != null) {
                int capColor = item.status == STATUS_ALERT || item.status == STATUS_WARN
                        ? withAlpha(statusColor(item.status, palette.textMuted, night), 0xE6)
                        : withAlpha(palette.textMuted, night ? 0xCC : 0xBF);
                TextView capView = singleLineText(context, headerCaption, capSp, capColor, false, true, false);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
                cp.leftMargin = Ui.dp(context, 6);
                header.addView(capView, cp);
            }
        }
        if (centered) cell.setGravity(Gravity.CENTER);
        cell.addView(header, new LinearLayout.LayoutParams(-1, -2));
        if (!centered) cell.addView(new Space(context), new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = Ui.dp(context, type.valueGapDp());
        LinearLayout values = valueRow(context, item, type, widthDp, palette, night);
        if (centered) values.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.addView(values, vp);

        if (reserveBar) {
            int barHeightPx = Ui.dp(context, type.barHeightDp());
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, barHeightPx);
            bp.topMargin = Ui.dp(context, type.barGapDp());
            if (item.progress >= 0) {
                cell.addView(new GaugeBarView(context, item.progress,
                        withAlpha(palette.text, night ? 0x24 : 0x18),
                        statusColor(item.status, palette.accent, night), night), bp);
            } else {
                cell.addView(new View(context), bp);
            }
        }

        if (footerLines > 0) {
            int lineHeight = Math.round(spToPx(context, type.footerSp) * LINE);
            for (int line = 0; line < footerLines; line++) {
                String text = line == 0 ? item.caption : item.extra;
                if (text == null) continue;
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, lineHeight);
                fp.topMargin = Ui.dp(context, line == 0 ? type.footerGapDp() : Math.max(2, type.footerGapDp() / 2));
                cell.addView(singleLineText(context, text, type.footerSp, palette.textMuted, false, true, false), fp);
            }
        }
        return cell;
    }

    /** Value with a smaller muted unit on one baseline (or a dashboard badge for gear/drive mode). */
    private static LinearLayout valueRow(Context context, MetricItem item, Type type, int widthDp,
                                 AtlasTheme.Palette palette, boolean night) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(true);
        if (item.value == null) {
            int dashColor = withAlpha(palette.textMuted, night ? 0x7A : 0x6B);
            row.addView(singleLineText(context, "—", type.valueSp, dashColor, false, false, false));
            return row;
        }
        if (item.badgeValue && !type.inline) {
            int badgeSp = Math.max(14, type.valueSp * 72 / 100);
            TextView badge = singleLineText(context, item.value, badgeSp, palette.text, true, false, false);
            int padH = Ui.dp(context, clamp(badgeSp / 2, 10, 16));
            int padV = Ui.dp(context, clamp(badgeSp / 5, 3, 6));
            badge.setPadding(padH, padV, padH, padV);
            GradientDrawable bg = Ui.rounded(withAlpha(palette.accent, night ? 0x26 : 0x1A), Ui.dp(context, 10));
            bg.setStroke(Math.max(1, Ui.dp(context, 1)), withAlpha(palette.accent, night ? 0x66 : 0x4D));
            badge.setBackground(bg);
            fitTextWidth(context, badge, Math.max(24, widthDp - clamp(badgeSp, 16, 28)));
            row.addView(badge, new LinearLayout.LayoutParams(-2, -2));
            return row;
        }
        int color = item.tintValue ? statusColor(item.status, palette.text, night) : palette.text;
        TextView value = singleLineText(context, item.value, type.valueSp, color, true, true, type.valueSp >= 24);
        row.addView(value);
        float valueWidth = textWidthDp(context, item.value, type.valueSp, true);
        float unitWidth = item.unit == null ? 0 : textWidthDp(context, " " + item.unit, type.unitSp, false);
        if (item.unit != null && (valueWidth + unitWidth <= widthDp
                || (type.enlarged && valueWidth + unitWidth <= widthDp * MAX_TEXT_SCALE / 100f))) {
            if (type.enlarged) fitTextWidth(context, value, widthDp - (int) Math.ceil(unitWidth) - 2);
            TextView unit = singleLineText(context, item.unit, type.unitSp,
                    withAlpha(palette.textMuted, night ? 0xCC : 0xBF), false, false, false);
            LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-2, -2);
            up.leftMargin = Ui.dp(context, clamp(type.unitSp / 4, 3, 6));
            row.addView(unit, up);
        } else {
            fitTextWidth(context, value, widthDp);
        }
        return row;
    }

    private static View statusPill(Context context, String text, int textSp, int dotColor, boolean active,
                                   AtlasTheme.Palette palette, boolean night) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        int dotPx = Ui.dp(context, clamp(textSp / 2, 6, 8));
        View dot = new View(context);
        dot.setBackground(Ui.rounded(dotColor, dotPx / 2f));
        if (text == null) {
            pill.addView(dot, new LinearLayout.LayoutParams(dotPx, dotPx));
            return pill;
        }
        int bg = active ? withAlpha(dotColor, night ? 0x26 : 0x1A)
                : withAlpha(palette.text, night ? 0x12 : 0x0C);
        int padH = Ui.dp(context, clamp(textSp * 6 / 10, 8, 12));
        int padV = Ui.dp(context, clamp(textSp / 4, 2, 5));
        pill.setBackground(Ui.rounded(bg, Ui.dp(context, 99)));
        pill.setPadding(padH, padV, padH, padV);
        pill.addView(dot, new LinearLayout.LayoutParams(dotPx, dotPx));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.leftMargin = Ui.dp(context, 6);
        int textColor = active ? (night ? blend(dotColor, Color.WHITE, 0.35f) : dotColor) : palette.textMuted;
        pill.addView(singleLineText(context, text, textSp, textColor, active, true, false), tp);
        return pill;
    }

    private static LinearLayout infoChip(Context context, String label, String value, int sp,
                                         AtlasTheme.Palette palette, boolean night, boolean fillWidth) {
        LinearLayout chip = new LinearLayout(context);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(Ui.rounded(withAlpha(palette.text, night ? 0x10 : 0x09), Ui.dp(context, 10)));
        chip.setPadding(Ui.dp(context, 12), Ui.dp(context, 7), Ui.dp(context, 12), Ui.dp(context, 7));

        TextView lbl = singleLineText(context, label, sp, palette.textMuted, false, false, false);
        TextView val = singleLineText(context, value, sp, palette.text, true, true, false);
        chip.addView(lbl, fillWidth ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
        vp.leftMargin = Ui.dp(context, 8);
        chip.addView(val, vp);
        return chip;
    }

    private static View fadingDivider(Context context, boolean horizontal, int color, int insetDp) {
        View line = new View(context);
        GradientDrawable d = new GradientDrawable(
                horizontal ? GradientDrawable.Orientation.LEFT_RIGHT : GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, color, color, 0x00000000}
        );
        line.setBackground(d);
        int thickness = Math.max(1, Ui.dp(context, 1));
        int inset = Ui.dp(context, insetDp);
        LinearLayout.LayoutParams lp = horizontal
                ? new LinearLayout.LayoutParams(-1, thickness)
                : new LinearLayout.LayoutParams(thickness, -1);
        if (horizontal) {
            lp.leftMargin = inset;
            lp.rightMargin = inset;
        } else {
            lp.topMargin = inset;
            lp.bottomMargin = inset;
        }
        line.setLayoutParams(lp);
        return line;
    }

    /** Card surface with a subtle top sheen that respects widget opacity and theme card stroke. */
    private static GradientDrawable cardBackground(Context context, int surface, int radiusDp,
                                                   AtlasTheme.Palette palette, boolean night) {
        int alpha = Color.alpha(surface);
        if (alpha == 0) return AtlasTheme.cardDrawable(context, surface, radiusDp, palette);
        int top = withAlpha(blend(surface, Color.WHITE, night ? 0.06f : 0.04f), alpha);
        int bottom = withAlpha(blend(surface, Color.BLACK, night ? 0.08f : 0.02f), alpha);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        d.setCornerRadius(Ui.dp(context, radiusDp));
        if (palette.strokeAlpha > 0) {
            d.setStroke(Math.max(1, Ui.dp(context, 1)), AtlasTheme.withAlpha(palette.stroke, palette.strokeAlpha));
        }
        return d;
    }

    private static Drawable cardWithWash(Context context, int surface, int radiusDp, AtlasTheme.Palette palette,
                                         int status, boolean hasValue, boolean night) {
        GradientDrawable base = cardBackground(context, surface, radiusDp, palette, night);
        GradientDrawable wash = statusWash(status, hasValue, night);
        if (wash == null) return base;
        wash.setCornerRadius(Ui.dp(context, radiusDp));
        return new LayerDrawable(new Drawable[]{base, wash});
    }

    private static GradientDrawable statusWash(int status, boolean hasValue, boolean night) {
        if (!hasValue || status == STATUS_NORMAL) return null;
        int color = statusColor(status, 0, night);
        int alpha = status == STATUS_ALERT ? (night ? 0x26 : 0x1A)
                : status == STATUS_WARN ? (night ? 0x1E : 0x14)
                : (night ? 0x18 : 0x12);
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{withAlpha(color, alpha), 0x00000000});
    }

    private static int iconColor(MetricItem item, AtlasTheme.Palette palette, boolean night) {
        if (item.value == null) return withAlpha(palette.textMuted, night ? 0x66 : 0x55);
        int base = statusColor(item.status, palette.accent, night);
        return item.status == STATUS_NORMAL ? withAlpha(base, night ? 0xE6 : 0xD8) : base;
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

    private static Typeface valueTypeface(boolean bold) {
        if (!bold) return Typeface.SANS_SERIF;
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? Typeface.create(Typeface.SANS_SERIF, 600, false)
                : Typeface.DEFAULT_BOLD;
    }

    private static float textWidthDp(Context context, String text, int sp, boolean bold) {
        Paint paint = new Paint();
        paint.setTypeface(valueTypeface(bold));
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

    private static TextView singleLineText(Context context, String value, int sp, int color,
                                           boolean bold, boolean tabular, boolean tight) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(valueTypeface(bold));
        if (tabular) view.setFontFeatureSettings("tnum");
        if (tight) view.setLetterSpacing(-0.02f);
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

    private static int blend(int base, int mix, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(base) * inv + Color.red(mix) * ratio);
        int g = Math.round(Color.green(base) * inv + Color.green(mix) * ratio);
        int b = Math.round(Color.blue(base) * inv + Color.blue(mix) * ratio);
        return Color.rgb(clamp(r, 0, 255), clamp(g, 0, 255), clamp(b, 0, 255));
    }

    private static int statusColor(int status, int normal, boolean night) {
        if (status == STATUS_ALERT) return themedSemantic(COLOR_OVERDUE, night);
        if (status == STATUS_WARN) return themedSemantic(COLOR_WARN, night);
        if (status == STATUS_COLD) return themedSemantic(COLOR_COLD, night);
        return normal;
    }

    private static int themedSemantic(int nightColor, boolean night) {
        if (night) return nightColor;
        return Color.rgb(Color.red(nightColor) * 72 / 100,
                Color.green(nightColor) * 72 / 100,
                Color.blue(nightColor) * 72 / 100);
    }

    /** Sleek horizontal cockpit gauge with an exact proportional fill and subtle gradient sheen. */
    private static final class GaugeBarView extends View {
        private final int percent;
        private final int fillStart;
        private final int fillEnd;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float lastFillWidth = -1f;

        GaugeBarView(Context context, int percent, int trackColor, int fillColor, boolean night) {
            super(context);
            this.percent = Math.max(0, Math.min(100, percent));
            this.fillStart = night ? blend(fillColor, Color.BLACK, 0.14f) : fillColor;
            this.fillEnd = night ? blend(fillColor, Color.WHITE, 0.22f) : blend(fillColor, Color.WHITE, 0.10f);
            trackPaint.setColor(trackColor);
            fillPaint.setColor(fillColor);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = h / 2f;
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, trackPaint);
            if (percent > 0) {
                float fillW = Math.max(h, w * percent / 100f);
                if (fillW != lastFillWidth) {
                    fillPaint.setShader(new LinearGradient(0, 0, fillW, 0, fillStart, fillEnd, Shader.TileMode.CLAMP));
                    lastFillWidth = fillW;
                }
                rect.set(0, 0, fillW, h);
                canvas.drawRoundRect(rect, r, r, fillPaint);
            }
        }
    }

    /** Open 270-degree automotive arc gauge with a centered percentage and caption. */
    private static final class RingGaugeView extends View {
        private static final float START_ANGLE = 135f;
        private static final float SWEEP_MAX = 270f;
        private final int percent;
        private final int fillColor;
        private final int fillBright;
        private final float textScale;
        private final String centerText;
        private final String subText;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        private int lastSize = -1;

        RingGaugeView(Context context, int percent, int fillColor, int trackColor,
                      int textColor, int subColor, String centerText, String subText, boolean night, int scale) {
            super(context);
            this.percent = Math.max(0, Math.min(100, percent));
            this.fillColor = fillColor;
            this.fillBright = night ? blend(fillColor, Color.WHITE, 0.22f) : fillColor;
            this.textScale = scale / 100f;
            this.centerText = centerText;
            this.subText = subText;

            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            trackPaint.setColor(trackColor);

            fillPaint.setStyle(Paint.Style.STROKE);
            fillPaint.setStrokeCap(Paint.Cap.ROUND);
            fillPaint.setColor(fillColor);

            textPaint.setColor(textColor);
            textPaint.setTypeface(valueTypeface(true));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setFontFeatureSettings("tnum");

            subPaint.setColor(subColor);
            subPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setFontFeatureSettings("tnum");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int size = Math.min(getWidth(), getHeight());
            if (size <= 0) return;
            float stroke = Math.max(6f, size * 0.095f);
            trackPaint.setStrokeWidth(stroke);
            fillPaint.setStrokeWidth(stroke);

            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float half = size / 2f - stroke * 0.65f;
            arc.set(cx - half, cy - half, cx + half, cy + half);

            if (size != lastSize) {
                fillPaint.setShader(new LinearGradient(cx - half, cy + half, cx + half, cy - half,
                        fillColor, fillBright, Shader.TileMode.CLAMP));
                lastSize = size;
            }

            canvas.drawArc(arc, START_ANGLE, SWEEP_MAX, false, trackPaint);
            if (percent > 0) {
                float sweep = Math.max(6f, SWEEP_MAX * percent / 100f);
                canvas.drawArc(arc, START_ANGLE, sweep, false, fillPaint);
            }

            textPaint.setTextSize(size * 0.24f * textScale);
            float width = textPaint.measureText(centerText);
            if (textScale > 1f && width > size * 0.76f) textPaint.setTextSize(textPaint.getTextSize() * size * 0.76f / width);
            float textY = cy + textPaint.getTextSize() * 0.10f;
            canvas.drawText(centerText, cx, textY, textPaint);

            if (subText != null && size >= 68) {
                subPaint.setTextSize(Math.max(10f, size * 0.125f * textScale));
                float subWidth = subPaint.measureText(subText);
                if (subWidth > size * 0.48f) subPaint.setTextSize(subPaint.getTextSize() * size * 0.48f / subWidth);
                canvas.drawText(subText, cx, cy + half * 0.88f, subPaint);
            }
        }
    }

    /**
     * Settings preview wrapper that lets the user drag metric cells directly inside the live
     * preview to reorder them. Slot rectangles stay constant throughout a drag because balanced
     * row counts depend only on metric count and widget geometry.
     */
    @SuppressLint("ViewConstructor") // Programmatic settings preview, never inflated from XML.
    static final class ReorderablePreview extends FrameLayout {
        private static final long HOLD_PICKUP_MS = 160L;
        private static final long SHIFT_ANIM_MS = 150L;
        private static final long DROP_ANIM_MS = 130L;

        private final HomeActivity.WidgetPlacement placement;
        private final TelemetryHub.Snapshot snapshot;
        private final Runnable onOrderChanged;
        private final LinearLayout gridView;
        private final int touchSlop;

        private final List<Rect> dragSlotRects = new ArrayList<>();
        private int[] initialOrder;
        private int[] workingOrder;
        private int pressedMetric = -1;
        private View pressedCell;
        private int draggedMetric = -1;
        private float downX;
        private float downY;
        private float grabOffsetX;
        private float grabOffsetY;
        private boolean dragging;
        private boolean dropping;
        private ImageView ghostView;
        private Bitmap ghostBitmap;

        private final Runnable holdPickup = () -> {
            if (!dragging && pressedMetric >= 0) {
                beginDrag(downX, downY);
            }
        };

        ReorderablePreview(Context context, HomeActivity.WidgetPlacement placement,
                           TelemetryHub.Snapshot snapshot, Runnable onOrderChanged) {
            super(context);
            this.placement = placement;
            this.snapshot = snapshot;
            this.onOrderChanged = onOrderChanged;
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            setClipChildren(false);
            setClipToPadding(false);

            gridView = new LinearLayout(context);
            addView(gridView, new LayoutParams(-1, -1));
            refresh();
        }

        int preferredHeightDp() {
            SharedPreferences prefs = getContext().getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
            int enabledCount = 0;
            for (int i = 0; i < INFO_METRIC_KEYS.length; i++) {
                if (metricEnabled(prefs, placement.id, i)) enabledCount++;
            }
            int cols = chooseColumns(enabledCount, placement.width, 144);
            int rows = enabledCount > 0 ? distributeRows(enabledCount, cols).length : 1;
            return rows >= 3 ? 192 : 144;
        }

        void refresh() {
            cancelActiveInteraction(false);
            int heightDp = preferredHeightDp();
            placement.height = heightDp;
            ViewGroup.LayoutParams lp = getLayoutParams();
            int heightPx = Ui.dp(getContext(), heightDp);
            if (lp != null && lp.height != heightPx) {
                lp.height = heightPx;
                setLayoutParams(lp);
            }
            updateInfo(getContext(), gridView, placement, snapshot, null, -1);
        }

        @Override
        protected void onDetachedFromWindow() {
            cancelActiveInteraction(false);
            super.onDetachedFromWindow();
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                if (dropping) cancelActiveInteraction(true);
                List<CellSlot> slots = collectCells();
                if (slots.size() < 2) return false;
                float x = event.getX();
                float y = event.getY();
                CellSlot hit = findSlotAt(slots, x, y, Ui.dp(getContext(), 8));
                if (hit == null) return false;
                pressedMetric = hit.metricIndex;
                pressedCell = hit.view;
                downX = x;
                downY = y;
                grabOffsetX = x - hit.rect.left;
                grabOffsetY = y - hit.rect.top;
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                removeCallbacks(holdPickup);
                postDelayed(holdPickup, HOLD_PICKUP_MS);
                return true;
            }
            if (pressedMetric < 0 && !dragging) return false;

            if (action == MotionEvent.ACTION_MOVE) {
                float x = event.getX();
                float y = event.getY();
                if (!dragging) {
                    if (Math.hypot(x - downX, y - downY) >= touchSlop) {
                        beginDrag(x, y);
                    } else {
                        return true;
                    }
                }
                updateDrag(x, y);
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                removeCallbacks(holdPickup);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (!dragging) {
                    pressedMetric = -1;
                    pressedCell = null;
                    return true;
                }
                finishDragWithDrop();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                cancelActiveInteraction(true);
                return true;
            }
            return true;
        }

        private void beginDrag(float currentX, float currentY) {
            if (dragging || pressedMetric < 0 || pressedCell == null) return;
            int cellW = pressedCell.getWidth();
            int cellH = pressedCell.getHeight();
            if (cellW <= 0 || cellH <= 0) return;

            List<CellSlot> slots = collectCells();
            if (slots.size() < 2) return;
            dragSlotRects.clear();
            for (CellSlot slot : slots) dragSlotRects.add(new Rect(slot.rect));

            removeCallbacks(holdPickup);
            dragging = true;
            draggedMetric = pressedMetric;
            SharedPreferences prefs = getContext().getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
            initialOrder = metricOrder(prefs, placement.id);
            workingOrder = initialOrder.clone();

            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            ghostView = createGhost(pressedCell, cellW, cellH);
            addView(ghostView, new LayoutParams(cellW, cellH));
            positionGhost(currentX, currentY);

            updateInfo(getContext(), gridView, placement, snapshot, workingOrder, draggedMetric);
        }

        private void updateDrag(float x, float y) {
            if (!dragging || ghostView == null || dragSlotRects.isEmpty()) return;
            positionGhost(x, y);

            float cx = Math.max(0f, Math.min(Math.max(0, getWidth() - 1), x));
            float cy = Math.max(0f, Math.min(Math.max(0, getHeight() - 1), y));
            int targetSlotIndex = findNearestSlotRectIndex(cx, cy);
            if (targetSlotIndex < 0) return;

            List<Integer> activeOrder = activeMetricsInOrder(workingOrder);
            if (targetSlotIndex >= activeOrder.size()) return;
            int targetMetric = activeOrder.get(targetSlotIndex);
            if (targetMetric == draggedMetric) return;

            // Record visual centers before re-rendering so shifted cells smoothly glide into place.
            Map<Integer, float[]> oldCenters = new HashMap<>();
            List<CellSlot> before = collectCells();
            for (int i = 0; i < before.size() && i < dragSlotRects.size(); i++) {
                CellSlot slot = before.get(i);
                Rect rect = dragSlotRects.get(i);
                oldCenters.put(slot.metricIndex, new float[]{
                        rect.centerX() + slot.view.getTranslationX(),
                        rect.centerY() + slot.view.getTranslationY()
                });
            }

            workingOrder = moveMetric(workingOrder, draggedMetric, targetMetric);
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            updateInfo(getContext(), gridView, placement, snapshot, workingOrder, draggedMetric);

            List<CellSlot> after = collectCells();
            for (int i = 0; i < after.size() && i < dragSlotRects.size(); i++) {
                CellSlot slot = after.get(i);
                if (slot.metricIndex == draggedMetric) continue;
                float[] prev = oldCenters.get(slot.metricIndex);
                if (prev == null) continue;
                Rect targetRect = dragSlotRects.get(i);
                float dx = prev[0] - targetRect.centerX();
                float dy = prev[1] - targetRect.centerY();
                if (Math.abs(dx) > 1f || Math.abs(dy) > 1f) {
                    slot.view.setTranslationX(dx);
                    slot.view.setTranslationY(dy);
                    slot.view.animate().translationX(0f).translationY(0f).setDuration(SHIFT_ANIM_MS).start();
                }
            }
        }

        private void finishDragWithDrop() {
            dragging = false;
            SharedPreferences prefs = getContext().getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
            boolean changed = initialOrder != null && workingOrder != null && !Arrays.equals(initialOrder, workingOrder);
            if (changed) {
                saveMetricOrder(prefs, placement.id, workingOrder);
                if (onOrderChanged != null) onOrderChanged.run();
            }

            int finalSlotIndex = activeMetricsInOrder(workingOrder).indexOf(draggedMetric);
            if (ghostView != null && finalSlotIndex >= 0 && finalSlotIndex < dragSlotRects.size()) {
                dropping = true;
                Rect target = dragSlotRects.get(finalSlotIndex);
                float tx = target.centerX() - ghostView.getWidth() / 2f;
                float ty = target.centerY() - ghostView.getHeight() / 2f;
                ghostView.animate()
                        .translationX(tx)
                        .translationY(ty)
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(DROP_ANIM_MS)
                        .withEndAction(() -> {
                            dropping = false;
                            clearGhostAndState();
                            updateInfo(getContext(), gridView, placement, snapshot, null, -1);
                        })
                        .start();
            } else {
                clearGhostAndState();
                updateInfo(getContext(), gridView, placement, snapshot, null, -1);
            }
        }

        private void cancelActiveInteraction(boolean rerender) {
            removeCallbacks(holdPickup);
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            boolean hadActive = dragging || dropping || ghostView != null;
            dragging = false;
            dropping = false;
            clearGhostAndState();
            if (rerender && hadActive) {
                updateInfo(getContext(), gridView, placement, snapshot, null, -1);
            }
        }

        private void clearGhostAndState() {
            if (ghostView != null) {
                ghostView.animate().cancel();
                removeView(ghostView);
                ghostView = null;
            }
            if (ghostBitmap != null) {
                ghostBitmap.recycle();
                ghostBitmap = null;
            }
            dragSlotRects.clear();
            draggedMetric = -1;
            pressedMetric = -1;
            pressedCell = null;
            workingOrder = null;
            initialOrder = null;
        }

        private void positionGhost(float x, float y) {
            if (ghostView == null) return;
            float gw = ghostView.getLayoutParams().width;
            float gh = ghostView.getLayoutParams().height;
            float gx = Math.max(-gw * 0.25f, Math.min(getWidth() - gw * 0.75f, x - grabOffsetX));
            float gy = Math.max(-gh * 0.25f, Math.min(getHeight() - gh * 0.75f, y - grabOffsetY));
            ghostView.setTranslationX(gx);
            ghostView.setTranslationY(gy);
        }

        private ImageView createGhost(View cell, int width, int height) {
            ghostBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            cell.draw(new Canvas(ghostBitmap));

            Context ctx = getContext();
            SharedPreferences prefs = ctx.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
            boolean joinedPref = prefs.getBoolean(BuiltInWidgets.key(INFO_JOINED, placement.id), true);
            boolean night = isNight(ctx);
            AtlasTheme.Palette palette = AtlasTheme.palette(ctx);
            int surface = BuiltInWidgets.surface(ctx, palette.tileOff, prefs, INFO_OPACITY, placement.id);
            int ghostSurface = Color.alpha(surface) < 0xB0 ? withAlpha(palette.tileOff, 0xD9) : surface;

            int cellMinDp = Math.round(Math.min(width, height) / ctx.getResources().getDisplayMetrics().density);
            int radiusDp = joinedPref ? 16 : clamp(cellMinDp / 3, 14, 24);

            ImageView ghost = new ImageView(ctx);
            ghost.setImageBitmap(ghostBitmap);
            ghost.setBackground(cardBackground(ctx, ghostSurface, radiusDp, palette, night));
            GradientDrawable border = new GradientDrawable();
            border.setColor(Color.TRANSPARENT);
            border.setCornerRadius(Ui.dp(ctx, radiusDp));
            border.setStroke(Math.max(1, Ui.dp(ctx, 2)), palette.accent);
            ghost.setForeground(border);
            ghost.setClipToOutline(true);
            ghost.setElevation(Ui.dp(ctx, 8));
            ghost.setScaleX(1.04f);
            ghost.setScaleY(1.04f);
            ghost.setAlpha(0.96f);
            return ghost;
        }

        private List<Integer> activeMetricsInOrder(int[] order) {
            SharedPreferences prefs = getContext().getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
            int[] effective = order != null ? order : metricOrder(prefs, placement.id);
            List<Integer> active = new ArrayList<>();
            for (int idx : effective) {
                if (idx >= 0 && idx < INFO_METRIC_KEYS.length && metricEnabled(prefs, placement.id, idx)) {
                    active.add(idx);
                }
            }
            return active;
        }

        private List<CellSlot> collectCells() {
            List<CellSlot> cells = new ArrayList<>();
            for (int r = 0; r < gridView.getChildCount(); r++) {
                View rowChild = gridView.getChildAt(r);
                if (!(rowChild instanceof LinearLayout)) continue;
                LinearLayout row = (LinearLayout) rowChild;
                for (int c = 0; c < row.getChildCount(); c++) {
                    View cell = row.getChildAt(c);
                    Object tag = cell.getTag();
                    if (!(tag instanceof Integer)) continue;
                    int left = gridView.getLeft() + row.getLeft() + cell.getLeft();
                    int top = gridView.getTop() + row.getTop() + cell.getTop();
                    Rect rect = new Rect(left, top, left + cell.getWidth(), top + cell.getHeight());
                    cells.add(new CellSlot(cell, (Integer) tag, rect));
                }
            }
            return cells;
        }

        private static CellSlot findSlotAt(List<CellSlot> slots, float x, float y, int slopPx) {
            int ix = Math.round(x);
            int iy = Math.round(y);
            for (CellSlot slot : slots) {
                if (slot.rect.contains(ix, iy)) return slot;
            }
            CellSlot nearest = null;
            float bestDistSq = (float) slopPx * slopPx;
            for (CellSlot slot : slots) {
                float d2 = distSqToRect(x, y, slot.rect);
                if (d2 <= bestDistSq) {
                    bestDistSq = d2;
                    nearest = slot;
                }
            }
            return nearest;
        }

        private int findNearestSlotRectIndex(float x, float y) {
            int ix = Math.round(x);
            int iy = Math.round(y);
            for (int i = 0; i < dragSlotRects.size(); i++) {
                if (dragSlotRects.get(i).contains(ix, iy)) return i;
            }
            int best = -1;
            float bestDistSq = Float.MAX_VALUE;
            for (int i = 0; i < dragSlotRects.size(); i++) {
                float d2 = distSqToRect(x, y, dragSlotRects.get(i));
                if (d2 < bestDistSq) {
                    bestDistSq = d2;
                    best = i;
                }
            }
            return best;
        }

        private static float distSqToRect(float x, float y, Rect r) {
            float dx = x < r.left ? r.left - x : x > r.right ? x - r.right : 0f;
            float dy = y < r.top ? r.top - y : y > r.bottom ? y - r.bottom : 0f;
            return dx * dx + dy * dy;
        }

        private static final class CellSlot {
            final View view;
            final int metricIndex;
            final Rect rect;

            CellSlot(View view, int metricIndex, Rect rect) {
                this.view = view;
                this.metricIndex = metricIndex;
                this.rect = rect;
            }
        }
    }

    private static final class MetricItem {
        final String label;
        final String value; // null = no data
        final String unit;
        final int iconRes;
        int metricIndex = -1;
        String caption;      // secondary text on the right side of header (or first footer line)
        String shortCaption; // compact fallback when header space is tight
        String extra;        // second footer line
        int progress = -1;   // -1 = no bar, 0..100 = bar
        int status = STATUS_NORMAL;
        boolean tintValue = true;
        boolean badgeValue;  // renders value inside a compact accent pill
        boolean barSlot;     // reserves the gauge bar slot even while data is missing

        MetricItem(String label, String value, String unit, int iconRes) {
            this.label = label;
            this.value = value;
            this.unit = unit;
            this.iconRes = iconRes;
        }
    }
}
