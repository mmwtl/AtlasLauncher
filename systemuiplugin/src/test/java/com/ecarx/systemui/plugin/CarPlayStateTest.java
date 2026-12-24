package com.ecarx.systemui.plugin;

import org.junit.Test;

import static org.junit.Assert.*;

public class CarPlayStateTest {
    private final CarPlayState state = new CarPlayState();

    @Test public void sessionAloneShowsProgressAndThenTransport() {
        state.update(1, 0);
        assertTrue(state.connecting());
        assertFalse(state.active());
        state.update(2, 2);
        assertFalse(state.connecting());
        assertTrue(state.active());
        assertEquals("Без проводов • Подключено", state.subtitle());
        state.update(3, 0);
        assertFalse(state.active());
        assertEquals("Отключение…", state.subtitle());
        state.update(4, 0);
        assertEquals("Подключить", state.subtitle());
    }

    @Test public void wiredProgressSurvivesPollingBeforeSessionStarts() {
        state.update(4, 0);
        state.device("usb", 2, 1);
        state.update(4, 0);
        assertTrue(state.usbConnecting());
        state.update(1, 0);
        assertTrue(state.connecting());
        assertEquals("USB • Подключение…", state.subtitle());
        state.update(2, 0);
        state.device("usb", 1, 1);
        state.name = "Phone";
        assertEquals("USB • Phone", state.subtitle());
    }

    @Test public void requestStaysPendingThroughDcmAndSessionUntilTimeoutOrSuccess() {
        state.update(CarPlayState.DISCONNECTED, 0);
        state.beginConnection("usb", CarPlayState.USB);
        assertTrue(state.connecting());
        state.device("usb", CarPlayState.DCM_CONNECTING, CarPlayState.USB);
        state.device("usb", CarPlayState.DCM_CONNECTED, CarPlayState.USB);
        assertTrue(state.usbConnecting());
        state.update(CarPlayState.CONNECTING, 0);
        assertTrue(state.connecting());
        state.fail();
        state.update(CarPlayState.CONNECTING, 0);
        assertFalse(state.connecting());
        state.beginConnection("usb", CarPlayState.USB);
        assertTrue(state.connecting());
        state.update(CarPlayState.ACTIVE, CarPlayState.USB);
        assertFalse(state.connecting());
        assertTrue(state.active());
    }

    @Test public void lateProgressCannotRenewTimedOutRequest() {
        state.update(CarPlayState.DISCONNECTED, 0);
        state.beginConnection("usb", CarPlayState.USB);
        state.fail();
        assertFalse(state.device("usb", CarPlayState.DCM_CONNECTING, CarPlayState.USB));
        state.update(CarPlayState.CONNECTING, 0);
        assertFalse(state.connecting());
        state.beginConnection("usb", CarPlayState.USB);
        assertTrue(state.usbConnecting());
        state.fail();
        assertFalse(state.device("usb", CarPlayState.DCM_CONNECTING, CarPlayState.USB));
        assertFalse(state.connecting());
        assertTrue(state.device("other", CarPlayState.DCM_CONNECTING, CarPlayState.WIRELESS));
        assertTrue(state.connecting());
    }

    @Test public void unplugBeforeFirstDcmReplyEndsPendingUsbRequest() {
        state.beginConnection("phone", CarPlayState.USB);
        assertTrue(state.usbConnecting());
        assertFalse(state.device("other", CarPlayState.DCM_DISCONNECTED, 0));
        assertTrue(state.device("phone", CarPlayState.DCM_DISCONNECTED, 0));
        assertFalse(state.connecting());
        state.beginConnection("phone", CarPlayState.USB);
        assertTrue(state.usbConnecting());
    }

    @Test public void failedSessionStaysHiddenUntilRetry() {
        state.update(1, 0);
        state.fail();
        state.update(1, 0);
        assertFalse(state.connecting());
        state.device("bt", 2, 2);
        assertTrue(state.connecting());
        state.device("bt", 3, 2);
        assertFalse(state.connecting());
    }

    @Test public void switchWaitsForOriginalDeviceToDisconnect() {
        state.device("usb", 1, 1);
        state.update(2, 1);
        state.switchTo = "bt";
        assertFalse(state.device("other", 3, 2));
        assertEquals("usb", state.id);
        state.device("usb", 4, 1);
        assertEquals("usb", state.id);
        assertTrue(state.device("usb", 3, 1));
        assertEquals("", state.id);
        assertNull(state.takeSwitch());
        state.update(4, 0);
        assertEquals("bt", state.takeSwitch());
        assertNull(state.takeSwitch());
    }

    @Test public void sessionCanStopFirst() {
        state.device("bt", 1, 2);
        state.update(2, 2);
        state.switchTo = "usb";
        state.update(4, 0);
        assertNull(state.takeSwitch());
        state.device("bt", 3, 2);
        assertEquals("usb", state.takeSwitch());
    }

    @Test public void anotherDeviceOrErrorCancelsSwitch() {
        state.device("usb", 1, 1);
        state.switchTo = "bt";
        state.device("other", 2, 2);
        assertNull(state.switchTo);
        state.switchTo = "bt";
        state.fail();
        assertNull(state.switchTo);
    }
}
