package com.mmwtl.bars;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Both APKs read the same comma-separated order, including two zone boundaries. */
public final class BarOrder {
    public static final String CENTER = "@center";
    public static final String RIGHT = "@right";

    private BarOrder() {}

    public static List<String> parse(String raw, String[] defaults) {
        List<String> remaining = new ArrayList<>(Arrays.asList(defaults));
        List<String> order = new ArrayList<>();
        if (raw != null) {
            for (String part : raw.split(",")) {
                String id = part.trim();
                if (remaining.remove(id) || (CENTER.equals(id) || RIGHT.equals(id)) && !order.contains(id)) {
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
