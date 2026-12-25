package com.ecarx.systemui.plugin;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OemHeatIconsTest {
    @Test
    public void supportsOnlyTopBarHeatingKinds() {
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.FRONT_AIR));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.WINDSHIELD));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.REAR_HEAT));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.WHEEL));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.DRIVER_HEAT));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.PASSENGER_HEAT));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.REAR_LEFT_HEAT));
        assertTrue(OemHeatIcons.supports(BarIcons.Kind.REAR_RIGHT_HEAT));

        assertFalse(OemHeatIcons.supports(null));
        assertFalse(OemHeatIcons.supports(BarIcons.Kind.OUTSIDE));
        assertFalse(OemHeatIcons.supports(BarIcons.Kind.CABIN));
        assertFalse(OemHeatIcons.supports(BarIcons.Kind.WIFI));
    }

    @Test
    public void levelCountClampsHeatLevels() {
        assertEquals(0, OemHeatIcons.levelCount(null));
        assertEquals(0, OemHeatIcons.levelCount(""));
        assertEquals(0, OemHeatIcons.levelCount("0"));
        assertEquals(1, OemHeatIcons.levelCount("1"));
        assertEquals(2, OemHeatIcons.levelCount("2"));
        assertEquals(3, OemHeatIcons.levelCount("3"));
        assertEquals(3, OemHeatIcons.levelCount("5"));
        assertEquals(0, OemHeatIcons.levelCount("-1"));
        assertEquals(0, OemHeatIcons.levelCount("high"));
    }

    @Test
    public void allOemPathContoursParseWithinViewport() {
        String[] all = OemHeatIcons.allPathData();
        assertEquals(15, all.length);
        for (String data : all) {
            int[] commands = {0, 0}; // [moves, closes]
            OemHeatIcons.parseInto(data, new OemHeatIcons.PathSink() {
                private void check(float x, float y) {
                    assertTrue("x out of bounds: " + x, x >= 0f && x <= OemHeatIcons.VIEWPORT);
                    assertTrue("y out of bounds: " + y, y >= 0f && y <= OemHeatIcons.VIEWPORT);
                }

                @Override public void moveTo(float x, float y) {
                    commands[0]++;
                    check(x, y);
                }

                @Override public void lineTo(float x, float y) {
                    check(x, y);
                }

                @Override public void cubicTo(float x1, float y1, float x2, float y2, float x, float y) {
                    check(x1, y1);
                    check(x2, y2);
                    check(x, y);
                }

                @Override public void close() {
                    commands[1]++;
                }
            });
            assertTrue("expected at least one subpath", commands[0] > 0);
            assertEquals("every subpath should close", commands[0], commands[1]);
        }
    }
}
