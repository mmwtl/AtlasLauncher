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
        assertTrue(state.waitingForSession());
        state.update(1, 0);
        assertFalse(state.waitingForSession());
        assertEquals("USB • Подключение…", state.subtitle());
        state.update(2, 0);
        state.device("usb", 1, 1);
        state.name = "Phone";
        assertEquals("USB • Phone", state.subtitle());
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
