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

    public static void adjust(int[] widths, int[] initial, int zone, int percent) {
        int a = (zone + 1) % 3;
        int b = (zone + 2) % 3;
        int rest = 100 - percent;
        int share = Math.round((float) rest * initial[a] / (initial[a] + initial[b]));
        widths[zone] = percent;
        widths[a] = Math.max(10, Math.min(rest - 10, share));
        widths[b] = rest - widths[a];
    }

    public static List<String> parse(String raw, String[] defaults) {
        List<String> remaining = new ArrayList<>(Arrays.asList(defaults));
        List<String> order = new ArrayList<>();
        List<String> markers = new ArrayList<>(Arrays.asList(CENTER, RIGHT));
        for (int i = 0; i < defaults.length; i++) markers.add(DIVIDER + i);
        if (raw != null) {
            for (String part : raw.split(",")) {
                String id = part.trim();
                if (remaining.remove(id) || markers.remove(id)) {
                    order.add(id);
                }
            }
        }
        order.addAll(remaining);
        if (order.contains(CENTER) && order.indexOf(RIGHT) > order.indexOf(CENTER)) return order;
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
        return order;
    }
}
