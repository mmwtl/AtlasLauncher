package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OneOsLauncherServiceTest {

    @Test
    public void buttonRecoveryRequiresSuspendWithinSameBoot() {
        assertTrue(ButtonWake.shouldWakeButton(15, 15, 400, 1400));
        assertFalse(ButtonWake.shouldWakeButton(15, 15, 400, 405));
        assertFalse(ButtonWake.shouldWakeButton(15, 16, 400, 5000));
        assertFalse(ButtonWake.shouldWakeButton(15, 15, -1, 5000));
    }

    @Test
    public void serviceIdsAndWireTransactionsMatchOneOsContract() {
        assertEquals(20, OneOsLauncherService.SERVICE_SHORTCUTS);
        assertEquals(22, OneOsLauncherService.SERVICE_LAUNCHER);
        assertEquals(1, OneOsLauncherService.TX_ADD_SERVICE);
        assertEquals(8, OneOsLauncherService.TX_REGISTER_HOME_LISTENER);
        assertEquals(9, OneOsLauncherService.TX_UNREGISTER_HOME_LISTENER);
        assertEquals(12, OneOsLauncherService.TX_REGISTER_WIDGET_LISTENER);
        assertEquals(13, OneOsLauncherService.TX_UNREGISTER_WIDGET_LISTENER);
        assertEquals(14, OneOsLauncherService.TX_REGISTER_PAGE_LISTENER);
        assertEquals(15, OneOsLauncherService.TX_UNREGISTER_PAGE_LISTENER);
        assertEquals(20, OneOsLauncherService.TX_IS_WIDGETS_SHOWING);
        assertEquals(21, OneOsLauncherService.TX_OPEN_APPLETS_WITH_DISPLAY);
        assertEquals(1, OneOsLauncherService.TX_GET_SHORTCUTS);
    }

    @Test
    public void widgetsShowingRequiresMainDisplayVisibleHomeAndVisibleWidgets() {
        assertTrue(OneOsLauncherService.isWidgetsShowing(false, true, true));
        assertFalse(OneOsLauncherService.isWidgetsShowing(true, true, true));
        assertFalse(OneOsLauncherService.isWidgetsShowing(false, false, true));
        assertFalse(OneOsLauncherService.isWidgetsShowing(false, true, false));
    }
}
