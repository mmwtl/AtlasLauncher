package com.mmwtl.atlaslauncher;

import java.util.Locale;

/**
 * Tank liters from the car's Fuel Percentage sensor (4211968), matching AtlasAppWidget and
 * AtlasClimateWidget: {@code liters = value * multiplier + offset}. Default formula is
 * {@code 0.5 * value + 4} (54 L tank); at 0 the real level is below the offset so bounds are shown.
 */
public final class FuelCalculator {
    public static final float DEFAULT_MULTIPLIER = 0.5f;
    public static final float DEFAULT_OFFSET = 4f;
    static final float API_MIN = 0f;
    static final float API_MAX = 100f;
    static final float MULTIPLIER_LIMIT = 100f;
    static final float OFFSET_LIMIT = 1_000f;

    final int liters;
    final int freeLiters;
    final int capacityLiters;
    public final int percent;
    final boolean atFloor;

    private FuelCalculator(int liters, int capacityLiters, int percent, boolean atFloor) {
        this.liters = liters;
        this.capacityLiters = capacityLiters;
        this.freeLiters = Math.max(0, capacityLiters - liters);
        this.percent = percent;
        this.atFloor = atFloor;
    }

    public static FuelCalculator of(Double sensorValue, float multiplier, float offset) {
        if (sensorValue == null || !Double.isFinite(sensorValue) || !isValid(multiplier, offset)) {
            return null;
        }
        int capacity = capacityLiters(multiplier, offset);
        float value = Math.max(API_MIN, Math.min(API_MAX, sensorValue.floatValue()));
        int liters = Math.max(0, Math.min(capacity, Math.round(value * multiplier + offset)));
        int pct = capacity == 0 ? 0 : Math.max(0, Math.min(100, Math.round(liters * 100f / capacity)));
        return new FuelCalculator(liters, capacity, pct, value <= API_MIN);
    }

    static boolean isValid(float multiplier, float offset) {
        return Float.isFinite(multiplier) && Float.isFinite(offset)
                && Math.abs(multiplier) <= MULTIPLIER_LIMIT && Math.abs(offset) <= OFFSET_LIMIT;
    }

    static int capacityLiters(float multiplier, float offset) {
        float atMin = API_MIN * multiplier + offset;
        float atMax = API_MAX * multiplier + offset;
        return Math.max(0, Math.round(Math.max(atMin, atMax)));
    }

    static Integer rangeKm(Double sensorValue) {
        if (sensorValue == null || !Double.isFinite(sensorValue) || sensorValue <= 1.0) {
            return null;
        }
        return (int) Math.floor(sensorValue);
    }

    static String formatCoefficient(float value) {
        if (value == Math.rint(value)) {
            return Integer.toString(Math.round(value));
        }
        String text = String.format(Locale.US, "%.3f", value);
        return text.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    public String litersText() {
        return (atFloor ? "<" : "") + liters + " л";
    }

    public String freeText() {
        return (atFloor ? ">" : "") + freeLiters + " л";
    }
}
