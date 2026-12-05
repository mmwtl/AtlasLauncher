package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Map;

public class VhalTelemetryTest {
    @Test
    public void parsesDumpsysAndCarServiceBatchOutputs() {
        String output = "__ATLAS_VHAL__:0x11600305\n"
                + "status: OK\n"
                + "prop: 0x11600305, areaId: 0, floatValues: [842.5]\n"
                + "__ATLAS_VHAL__:0x11600207\n"
                + "CarPropertyValue{mPropertyId=291504647, mAreaId=0, mStatus=0, mTimestamp=123, mValue=17.5}\n"
                + "__ATLAS_VHAL__:0x11600301\n"
                + "status: OK\n"
                + "floatValues=[90.0]\n"
                + "__ATLAS_VHAL__:0x11400400\n"
                + "int32Values: [8]\n"
                + "__ATLAS_VHAL__:0x11600304\n"
                + "status: NOT_AVAILABLE\n";

        Map<Integer, Double> parsed = VhalTelemetry.parseBatchOutput(output);
        assertEquals(842.5, parsed.get(VhalTelemetry.PROP_ENGINE_RPM), 0.01);
        assertEquals(17.5, parsed.get(VhalTelemetry.PROP_PERF_VEHICLE_SPEED), 0.01);
        assertEquals(90.0, parsed.get(VhalTelemetry.PROP_ENGINE_COOLANT_TEMP), 0.01);
        assertEquals(8.0, parsed.get(VhalTelemetry.PROP_GEAR_SELECTION), 0.01);
        assertNull(parsed.get(VhalTelemetry.PROP_ENGINE_OIL_TEMP));
    }

    @Test
    public void convertsSpeedAndFormatsGears() {
        assertEquals(Integer.valueOf(63), VhalTelemetry.speedKmh(17.5));
        assertEquals(Integer.valueOf(0), VhalTelemetry.speedKmh(0.0));
        assertNull(VhalTelemetry.speedKmh(-5.0));

        assertEquals("P", VhalTelemetry.formatGear(4));
        assertEquals("R", VhalTelemetry.formatGear(2));
        assertEquals("N", VhalTelemetry.formatGear(1));
        assertEquals("D", VhalTelemetry.formatGear(8));
        assertEquals("M3", VhalTelemetry.formatGear(0x40));
        assertNull(VhalTelemetry.formatGear(0));
    }

    @Test
    public void buildsSingleBatchCommandForMultipleProperties() {
        String cmd = VhalTelemetry.buildBatchCommand(Arrays.asList(
                VhalTelemetry.PROP_ENGINE_RPM, VhalTelemetry.PROP_PERF_VEHICLE_SPEED));
        assertTrue(cmd.contains("0x11600305"));
        assertTrue(cmd.contains("0x11600207"));
        assertTrue(cmd.contains("IVehicle/default"));
        assertTrue(cmd.contains("car_service get-property-value"));
    }

    @Test
    public void parsesHexAndDecimalPropertyIds() {
        assertEquals(0x11600305, VhalTelemetry.parsePropertyId("0x11600305"));
        assertEquals(291504901, VhalTelemetry.parsePropertyId("291504901"));
        assertEquals(-1, VhalTelemetry.parsePropertyId("bad"));
    }
}
