package com.ecarx.systemui.plugin;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FuelColorTest {
    @Test public void bothThresholdsBelongToYellow() {
        for (boolean light : new boolean[]{true, false}) {
            assertEquals(light ? 0xFFBD2525 : 0xFFFF7373, AccessoryStatus.levelColor(19, light));
            assertEquals(light ? 0xFF896600 : 0xFFFFD54F, AccessoryStatus.levelColor(20, light));
            assertEquals(light ? 0xFF896600 : 0xFFFFD54F, AccessoryStatus.levelColor(40, light));
            assertEquals(light ? 0xFF08773C : 0xFF62D992, AccessoryStatus.levelColor(41, light));
        }
    }
}
