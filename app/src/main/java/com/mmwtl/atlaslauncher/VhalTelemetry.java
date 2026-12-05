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
    // Public AOSP VehiclePropertyIds (hardware/interfaces/automotive/vehicle/2.0/types.hal).
    static final int PROP_ENGINE_RPM = 0x11600305;          // 291504901, float, rpm
    static final int PROP_PERF_VEHICLE_SPEED = 0x11600207;  // 291504647, float, m/s
    static final int PROP_ENGINE_COOLANT_TEMP = 0x11600301; // 291504897, float, °C
    static final int PROP_ENGINE_OIL_TEMP = 0x11600304;     // 291504900, float, °C
    static final int PROP_GEAR_SELECTION = 0x11400400;      // 289408000, int bitmask
    static final int PROP_IGNITION_STATE = 0x11400409;      // 289408009, int enum

    static final String VHAL_SERVICE = "android.hardware.automotive.vehicle@2.0::IVehicle/default";
    private static final String MARKER = "__ATLAS_VHAL__:";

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
     * Tries {@code dumpsys IVehicle --get} first and falls back to {@code cmd car_service get-property-value}
     * if VHAL dumpsys returns nothing or an error.
     */
    static String buildBatchCommand(List<Integer> propertyIds) {
        StringBuilder sb = new StringBuilder();
        sb.append("for p in");
        for (int id : propertyIds) {
            sb.append(" 0x").append(Integer.toHexString(id));
        }
        sb.append("; do echo '").append(MARKER).append("'$p; ");
        sb.append("out=$(dumpsys ").append(VHAL_SERVICE).append(" --get $p 2>/dev/null); ");
        sb.append("case \"$out\" in *Values*) printf '%s\\n' \"$out\" ;; ");
        sb.append("*) cmd car_service get-property-value $p 2>/dev/null ;; esac; ");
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
                || lower.contains("exception") || lower.contains("unsupported")) {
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
