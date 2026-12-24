package com.ecarx.systemui.plugin;

import android.bluetooth.BluetoothDevice;

import org.junit.Test;

import static org.junit.Assert.*;

public class ConnectivityDialogTest {
    @Test public void showsOnlyValidNumericComparisonCodes() {
        int compare = BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION;
        assertEquals("000000", StatusPopupController.pairingCode(compare, 0));
        assertEquals("001234", StatusPopupController.pairingCode(compare, 1234));
        assertEquals("999999", StatusPopupController.pairingCode(compare, 999999));
        assertNull(StatusPopupController.pairingCode(compare, -1));
        assertNull(StatusPopupController.pairingCode(compare, 1000000));
        assertNull(StatusPopupController.pairingCode(BluetoothDevice.PAIRING_VARIANT_PIN, 1234));
    }

    @Test public void allowsPrintableHotspotPasswordsWithoutTrimmingSpaces() {
        assertTrue(StatusPopupController.validHotspotPassword(" ab#123 "));
        assertTrue(StatusPopupController.validHotspotPassword("a".repeat(63)));
        assertFalse(StatusPopupController.validHotspotPassword("a".repeat(64)));
        assertFalse(StatusPopupController.validHotspotPassword("1234567"));
        assertFalse(StatusPopupController.validHotspotPassword("1234567\n"));
        assertFalse(StatusPopupController.validHotspotPassword("1234567я"));
    }
}
