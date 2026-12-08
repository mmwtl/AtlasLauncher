package com.mmwtl.atlaslauncher;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Standard AOSP Vehicle HAL (VHAL 2.0) property IDs, batched shell command builder and parser
 * for reading live telemetry (engine RPM, speed, coolant/oil temperature, gear, ignition) over
 * {@link LocalAdbClient}.
 */
final class VhalTelemetry {
    // Verified Geely/OneOS G636 vendor VHAL properties (confirmed on live G636 via local ADB).
    /** CLUSTER_POWERFLOW_ENGSPDDISPD: int32 raw value, RPM = raw * 0.5 (standard ENGINE_RPM stays 0 on G636). */
    static final int PROP_G636_ENGINE_RPM = 0x21401DA3;     // 557850019, int32, 0.5 rpm/unit
    static final double G636_RPM_SCALE = 0.5;
    /** Selector position on G636: 0=P, 1=R, 2=N, 3=D. */
    static final int PROP_G636_SELECTOR = 0x21401A01;
    /** Active drive gear number on G636 (1..8 while selector is D). */
    static final int PROP_G636_DRIVE_GEAR = 0x21403204;

    // Public AOSP VehiclePropertyIds (hardware/interfaces/automotive/vehicle/2.0/types.hal).
    static final int PROP_ENGINE_RPM = 0x11600305;          // 291504901, float, rpm
    static final int PROP_PERF_VEHICLE_SPEED = 0x11600207;  // 291504647, float, m/s
    static final int PROP_ENGINE_COOLANT_TEMP = 0x11600301; // 291504897, float, °C
    static final int PROP_ENGINE_OIL_TEMP = 0x11600304;     // 291504900, float, °C
    static final int PROP_GEAR_SELECTION = 0x11400400;      // 289408000, int bitmask
    static final int PROP_IGNITION_STATE = 0x11400409;      // 289408009, int enum

    static final String VHAL_SERVICE = "android.hardware.automotive.vehicle@2.0::IVehicle/default";
    private static final String MARKER = "__ATLAS_VHAL__:";
    private static final String G636_SELECTORS = "PRND";

    private static final Pattern NON_ZERO_STATUS = Pattern.compile("status\\s*[:=]\\s*([1-9][0-9]*)");

    private static final Pattern FLOAT_ARRAY = Pattern.compile("floatValues\\s*[:=]\\s*\\[([^\\]]+)\\]");
    private static final Pattern INT32_ARRAY = Pattern.compile("int32Values\\s*[:=]\\s*\\[([^\\]]+)\\]");
    private static final Pattern INT64_ARRAY = Pattern.compile("int64Values\\s*[:=]\\s*\\[([^\\]]+)\\]");
    private static final Pattern CAR_PROP_VALUE = Pattern.compile("mValue\\s*=\\s*\\[?\\s*([-+]?[0-9]+(?:\\.[0-9]+)?(?:[eE][-+]?[0-9]+)?)");
    private static final Pattern GENERIC_VALUE = Pattern.compile("(?:^|\\s)value\\s*[:=]\\s*\\[?\\s*([-+]?[0-9]+(?:\\.[0-9]+)?(?:[eE][-+]?[0-9]+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FIRST_NUMBER = Pattern.compile("([-+]?[0-9]+(?:\\.[0-9]+)?(?:[eE][-+]?[0-9]+)?)");

    private VhalTelemetry() {
    }

    /**
     * Builds one shell command that queries every requested VHAL property ID in a single ADB round-trip.
     * Tries {@code cmd car_service get-property-value <id> 0} first (confirmed on G636 OneOS) and falls
     * back to {@code dumpsys IVehicle --get} if car_service returns nothing or an error.
     */
    static String buildBatchCommand(List<Integer> propertyIds) {
        StringBuilder sb = new StringBuilder();
        sb.append("for p in");
        for (int id : propertyIds) {
            sb.append(" 0x").append(Integer.toHexString(id));
        }
        sb.append("; do echo '").append(MARKER).append("'$p; ");
        sb.append("out=$(cmd car_service get-property-value $p 0 2>/dev/null); ");
        sb.append("case \"$out\" in *Values*|*mValue*) printf '%s\\n' \"$out\" ;; ");
        sb.append("*) dumpsys ").append(VHAL_SERVICE).append(" --get $p 2>/dev/null ;; esac; ");
        sb.append("done");
        return sb.toString();
    }

    /** Parses the stdout of {@link #buildBatchCommand(List)} into a map of propertyId -> numeric value. */
    static Map<Integer, Double> parseBatchOutput(String output) {
        Map<Integer, Double> result = new HashMap<>();
        if (output == null || output.isEmpty()) return result;
        int currentProp = -1;
        StringBuilder section = new StringBuilder();
        String[] lines = output.split("\\r?\\n");
        for (String line : lines) {
            if (line.startsWith(MARKER)) {
                if (currentProp != -1) {
                    Double parsed = parsePropertyOutput(section.toString());
                    if (parsed != null) result.put(currentProp, parsed);
                }
                currentProp = parsePropertyId(line.substring(MARKER.length()).trim());
                section.setLength(0);
            } else if (currentProp != -1) {
                section.append(line).append('\n');
            }
        }
        if (currentProp != -1) {
            Double parsed = parsePropertyOutput(section.toString());
            if (parsed != null) result.put(currentProp, parsed);
        }
        return result;
    }

    /**
     * Extracts the first finite numeric value from {@code dumpsys IVehicle --get} or
     * {@code cmd car_service get-property-value} output. Returns {@code null} on error or missing value.
     */
    static Double parsePropertyOutput(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String lower = text.toLowerCase(Locale.US);
        if (lower.contains("status: error") || lower.contains("status: not_available")
                || lower.contains("status: invalid_arg") || lower.contains("can't find service")
                || lower.contains("exception") || lower.contains("unsupported")
                || NON_ZERO_STATUS.matcher(lower).find()) {
            return null;
        }
        Double fromFloat = matchFirstNumberInGroup(FLOAT_ARRAY, text);
        if (fromFloat != null) return fromFloat;
        Double fromInt32 = matchFirstNumberInGroup(INT32_ARRAY, text);
        if (fromInt32 != null) return fromInt32;
        Double fromInt64 = matchFirstNumberInGroup(INT64_ARRAY, text);
        if (fromInt64 != null) return fromInt64;
        Double fromCarProp = matchDirectNumber(CAR_PROP_VALUE, text);
        if (fromCarProp != null) return fromCarProp;
        return matchDirectNumber(GENERIC_VALUE, text);
    }

    static int parsePropertyId(String raw) {
        if (raw == null) return -1;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return -1;
        try {
            if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
                return (int) Long.parseLong(trimmed.substring(2), 16);
            }
            return (int) Long.parseLong(trimmed);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Resolves engine RPM from a parsed VHAL batch: prefers G636 {@link #PROP_G636_ENGINE_RPM}
     * ({@code raw * 0.5}) because standard {@link #PROP_ENGINE_RPM} always reads 0 on G636,
     * falling back to {@link #PROP_ENGINE_RPM} on other head units.
     */
    static Double resolveRpm(Map<Integer, Double> values) {
        if (values == null) return null;
        Double g636Raw = values.get(PROP_G636_ENGINE_RPM);
        if (g636Raw != null && Double.isFinite(g636Raw) && g636Raw >= 0.0) {
            return g636Raw * G636_RPM_SCALE;
        }
        Double stdRpm = values.get(PROP_ENGINE_RPM);
        if (stdRpm != null && Double.isFinite(stdRpm) && stdRpm >= 0.0) {
            return stdRpm;
        }
        return null;
    }

    /**
     * Resolves transmission gear from a parsed VHAL batch: prefers G636 selector + drive gear
     * ({@code P/R/N/D} and {@code D1..D8}), falling back to standard AOSP {@link #PROP_GEAR_SELECTION}.
     */
    static String resolveGear(Map<Integer, Double> values) {
        if (values == null) return null;
        Double selectorVal = values.get(PROP_G636_SELECTOR);
        if (selectorVal != null && Double.isFinite(selectorVal)) {
            int selector = (int) Math.round(selectorVal);
            if (selector >= 0 && selector < G636_SELECTORS.length()) {
                String base = String.valueOf(G636_SELECTORS.charAt(selector));
                if (selector == 3) {
                    Double gearVal = values.get(PROP_G636_DRIVE_GEAR);
                    if (gearVal != null && Double.isFinite(gearVal)) {
                        int gearNum = (int) Math.round(gearVal);
                        if (gearNum >= 1 && gearNum <= 8) return base + gearNum;
                    }
                }
                return base;
            }
        }
        Double stdGear = values.get(PROP_GEAR_SELECTION);
        return stdGear == null ? null : formatGear(stdGear.intValue());
    }

    /** Formats a standard AOSP {@link #PROP_GEAR_SELECTION} bitmask as P/R/N/D/M. */
    static String formatGear(Integer gearMask) {
        if (gearMask == null || gearMask <= 0) return null;
        if ((gearMask & 4) != 0) return "P";
        if ((gearMask & 2) != 0) return "R";
        if ((gearMask & 1) != 0) return "N";
        if ((gearMask & 8) != 0) return "D";
        // Manual gears 1..9 start at 0x0010.
        for (int i = 0; i < 9; i++) {
            if ((gearMask & (0x10 << i)) != 0) return "M" + (i + 1);
        }
        return null;
    }

    /** Converts VHAL speed (m/s) to km/h, returning {@code null} for invalid/negative readings. */
    static Integer speedKmh(Double speedMs) {
        if (speedMs == null || !Double.isFinite(speedMs) || speedMs < -0.5) return null;
        return Math.max(0, (int) Math.round(speedMs * 3.6));
    }

    private static Double matchFirstNumberInGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) return null;
        String inside = matcher.group(1);
        if (inside == null) return null;
        Matcher num = FIRST_NUMBER.matcher(inside);
        if (!num.find()) return null;
        return parseFiniteDouble(num.group(1));
    }

    private static Double matchDirectNumber(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) return null;
        return parseFiniteDouble(matcher.group(1));
    }

    private static Double parseFiniteDouble(String raw) {
        try {
            double value = Double.parseDouble(raw);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
