package com.ecarx.systemui.plugin;

import org.junit.Test;

import static org.junit.Assert.*;

public class AndroidAutoStateTest {
    private final AndroidAutoState state = new AndroidAutoState();

    @Test public void eventFlowShowsProgressAndTransport() {
        assertTrue(state.updateFromEvent("connecting", "wifi", ""));
        assertTrue(state.connecting());
        assertFalse(state.active());
        assertEquals("Wi-Fi • Подключение…", state.subtitle());

        assertTrue(state.updateFromEvent("connected", "wifi", ""));
        assertTrue(state.active());
        assertFalse(state.connecting());
        assertEquals("Wi-Fi • Подключено", state.subtitle());

        assertTrue(state.updateFromEvent("projecting", "wifi", ""));
        assertTrue(state.active());
        assertTrue(state.updateFromEvent("disconnected", "wifi", "phone_left"));
        assertFalse(state.active());
        assertFalse(state.connecting());
        assertEquals("", state.transport());
        assertEquals("Подключить", state.subtitle());
    }

    @Test public void failureShowsReasonAndClearsOnRetry() {
        state.updateFromEvent("connecting", "usb", "");
        assertTrue(state.updateFromEvent("failed", "usb", "handshake_failed"));
        assertTrue(state.failed());
        assertFalse(state.active());
        assertEquals("Не удалось выполнить подключение", state.subtitle());

        state.updateFromEvent("failed", "usb", "peer_silent");
        assertEquals("Телефон не отвечает", state.reasonText());

        assertTrue(state.markConnecting());
        assertTrue(state.connecting());
        assertFalse(state.failed());
        assertEquals("", state.reason());
        assertEquals("Подключение…", state.subtitle());
    }

    @Test public void queryCoversOlderBuildsWithoutEvents() {
        assertTrue(state.updateFromQuery(false, true, "Connecting"));
        assertTrue(state.connecting());
        assertEquals("wifi", state.transport());

        assertTrue(state.updateFromQuery(true, true, "Connected"));
        assertTrue(state.active());
        assertEquals("Wi-Fi • Подключено", state.subtitle());

        assertTrue(state.updateFromQuery(true, true, "TransportStarted"));
        assertEquals(AndroidAutoState.PROJECTING, state.state());
        assertTrue(state.active());

        assertTrue(state.updateFromQuery(false, false, "Error"));
        assertTrue(state.failed());
        assertEquals(AndroidAutoState.FAILED, state.state());

        assertTrue(state.updateFromQuery(false, false, "Disconnected"));
        assertFalse(state.failed());
        assertFalse(state.active());
        assertEquals("Подключить", state.subtitle());
    }

    @Test public void timeoutAllowsRetryEvenIfServiceStillReportsConnecting() {
        state.markConnecting();
        assertTrue(state.expire());
        assertTrue(state.failed());
        assertFalse(state.updateFromQuery(false, true, "Connecting"));
        assertFalse(state.updateFromEvent("connecting", "wifi", ""));
        assertFalse(state.connecting());
        assertTrue(state.markConnecting());
        assertTrue(state.updateFromQuery(true, true, "TransportStarted"));
        assertTrue(state.active());
    }

    @Test public void lostSessionExpiresAndCanRecover() {
        state.updateFromEvent("projecting", "wifi", "");
        assertTrue(state.expire());
        assertFalse(state.active());
        assertFalse(state.expire());
        assertTrue(state.updateFromQuery(true, true, "TransportStarted"));
        assertTrue(state.active());
        assertTrue(state.updateFromQuery(false, false, "Disconnected"));
        assertFalse(state.active());
    }

    @Test public void obfuscatedQueryDoesNotCancelPendingAttempt() {
        state.markConnecting();
        assertFalse(state.updateFromQuery(false, false, "c"));
        assertTrue(state.connecting());
        assertTrue(state.updateFromQuery(true, true, "a"));
        assertTrue(state.active());
        assertTrue(state.updateFromQuery(false, false, "c"));
        assertFalse(state.active());
    }

    @Test public void unknownEventIsIgnored() {
        state.updateFromEvent("connecting", "", "");
        assertFalse(state.updateFromEvent("something-else", "", ""));
        assertTrue(state.connecting());
    }

    @Test public void onlySelectedOpenHeadUnitCanSupplySessionEvents() {
        String selected = "com.geely.headunitrevived";
        String alternate = "com.andrerinas.openheadunit";
        assertTrue(ProjectionController.matchesOhuSender(selected, new String[]{selected}));
        assertFalse(ProjectionController.matchesOhuSender(selected, new String[]{alternate}));
        assertFalse(ProjectionController.matchesOhuSender(selected, new String[]{alternate, selected}));
        assertFalse(ProjectionController.matchesOhuSender(selected, null));
        assertFalse(ProjectionController.matchesOhuSender(null, new String[]{selected}));
    }

    @Test public void recognizesGeelyAndUpstreamOpenHeadUnitPackages() {
        assertTrue(ProjectionController.isOpenHeadUnitPackage("com.geely.headunitrevived"));
        assertTrue(ProjectionController.isOpenHeadUnitPackage("com.andrerinas.headunitrevived.geely"));
        assertTrue(ProjectionController.isOpenHeadUnitPackage("com.andrerinas.headunitrevived"));
        assertTrue(ProjectionController.isOpenHeadUnitPackage("com.andrerinas.openheadunit"));
        assertFalse(ProjectionController.isOpenHeadUnitPackage(null));
        assertFalse(ProjectionController.isOpenHeadUnitPackage(""));
        assertFalse(ProjectionController.isOpenHeadUnitPackage("com.google.android.projection.gearhead"));
    }
}
