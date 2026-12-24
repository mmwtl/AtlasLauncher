package com.ecarx.systemui.plugin;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class HeatingDiagramTest {
    @Test public void wheelAndAirOnlyReserveOneColumn() {
        int air = 1 << 2;
        int wheel = 1 << 5;
        assertEquals(0, HeatingDiagram.viewportWidth(0));
        assertEquals(33, HeatingDiagram.viewportWidth(air));
        assertEquals(33, HeatingDiagram.viewportWidth(wheel));
        assertEquals(33, HeatingDiagram.viewportWidth(air | wheel));
        for (int index : new int[]{3, 4, 6, 7, 8, 9}) {
            int heater = 1 << index;
            assertEquals(73, HeatingDiagram.viewportWidth(heater));
            assertEquals(106, HeatingDiagram.viewportWidth(heater | wheel));
            assertEquals(106, HeatingDiagram.viewportWidth(heater | air));
        }
    }
}
