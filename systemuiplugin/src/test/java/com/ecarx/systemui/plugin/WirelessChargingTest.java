package com.ecarx.systemui.plugin;

import static org.junit.Assert.*;

import org.junit.Test;

public class WirelessChargingTest {
    private int mode;
    private int writes;
    private boolean accepted = true;

    public int getFunctionValue(int id) {
        assertEquals(637600000, id);
        return mode;
    }

    public boolean setFunctionValue(int id, int value) {
        assertEquals(637600000, id);
        writes++;
        if (accepted) mode = value;
        return accepted;
    }

    private Boolean tap() throws Exception {
        return AccessoryStatus.toggleWorkMode(this, getClass().getMethod("getFunctionValue", int.class));
    }

    @Test public void togglesGlobalModeInBothDirections() throws Exception {
        assertEquals(Boolean.TRUE, tap());
        assertEquals(637600001, mode);
        assertEquals(Boolean.FALSE, tap());
        assertEquals(0, mode);
        assertEquals(2, writes);
    }

    @Test public void skipsUnknownModeAndReportsRejectedCommand() throws Exception {
        mode = -1;
        assertNull(tap());
        assertEquals(0, writes);
        mode = 637600001;
        accepted = false;
        assertNull(tap());
        assertEquals(1, writes);
        assertEquals(637600001, mode);
    }
}
