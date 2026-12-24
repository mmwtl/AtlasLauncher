package com.mmwtl.bars;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Both APKs read the same comma-separated order, including two zone boundaries. */
public final class BarOrder {
    public static final String CENTER = "@center";
    public static final String RIGHT = "@right";

    public static final String TOP_WIDTHS = "sysui_bar_top_widths";
    public static final String BOTTOM_WIDTHS = "sysui_bar_bottom_widths";
    public static final String DIVIDER = "@divider";

    private BarOrder() {}

    public static int[] widths(String raw) {
        if (raw == null || !raw.matches("[1-8][0-9],[1-8][0-9],[1-8][0-9]")) return null;
        int left = Integer.parseInt(raw.substring(0, 2));
        int middle = Integer.parseInt(raw.substring(3, 5));
        int right = Integer.parseInt(raw.substring(6));
        return left + middle + right == 100 ? new int[]{left, middle, right} : null;
    }

    /** A boundary moves only space between its two neighbors. */
    public static void moveBoundary(int[] widths, int leftZone, int leftPercent) {
        int total = widths[leftZone] + widths[leftZone + 1];
        widths[leftZone] = Math.max(10, Math.min(total - 10, leftPercent));
        widths[leftZone + 1] = total - widths[leftZone];
    }

    public static List<String> parse(String raw, String[] defaults) {
        List<String> remaining = new ArrayList<>(Arrays.asList(defaults));
        List<String> order = new ArrayList<>();
        List<String> markers = new ArrayList<>(Arrays.asList(CENTER, RIGHT));
        // Preserve divider IDs from layouts with eight individual vehicle indicators.
        int dividerCount = defaults.length + (remaining.contains(BarOptions.HEATING) ? BarOptions.VEHICLE.length - 2 : 0);
        for (int i = 0; i < dividerCount; i++) markers.add(DIVIDER + i);
        if (raw != null) {
            for (String part : raw.split(",")) {
                String id = part.trim();
                if (remaining.remove(id) || markers.remove(id)) {
                    order.add(id);
                }
            }
        }
        // Place newly available indicators on the left without moving saved items.
        List<String> indicators = new ArrayList<>();
        if (remaining.remove(BarOptions.TEMPERATURE)) indicators.add(BarOptions.TEMPERATURE);
        if (remaining.remove(BarOptions.HEATING)) indicators.add(BarOptions.HEATING);
        if (remaining.remove(BarOptions.FUEL)) indicators.add(BarOptions.FUEL);
        order.addAll(remaining);
        if (order.contains(CENTER) && order.indexOf(RIGHT) > order.indexOf(CENTER)) {
            order.addAll(order.indexOf(CENTER), indicators);
            return order;
        }
        order.remove(CENTER);
        order.remove(RIGHT);
        // Legacy top orders pivot around media. Keep the two temperature controls with climate.
        int start = order.indexOf("media");
        if (start < 0) start = Math.min(order.indexOf("temp_left"), order.indexOf("climate"));
        int end = start + 1;
        if (end < order.size() && "climate".equals(order.get(end))) end++;
        if (end < order.size() && "temp_right".equals(order.get(end))) end++;
        order.add(end, RIGHT);
        order.add(start, CENTER);
        order.addAll(start, indicators);
        return order;
    }
}
