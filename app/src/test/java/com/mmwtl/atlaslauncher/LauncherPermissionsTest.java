package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.*;

public class LauncherPermissionsTest {
    private static final String PKG = "com.geely.atlaslauncher";
    private static final String SERVICE = PKG + "/com.mmwtl.atlaslauncher.StockHomeRedirectService";

    @Test public void provisionsDeviceOnlyWhenEnablingRecentsFromUnprovisionedState() {
        assertTrue(LauncherPermissions.shouldProvisionDevice(0, true));
        assertFalse(LauncherPermissions.shouldProvisionDevice(1, true));
        assertFalse(LauncherPermissions.shouldProvisionDevice(-1, true));
        assertFalse(LauncherPermissions.shouldProvisionDevice(0, false));
        assertFalse(LauncherPermissions.shouldProvisionDevice(1, false));
        assertEquals(1, LauncherPermissions.targetSetupComplete(true));
        assertEquals(0, LauncherPermissions.targetSetupComplete(false));
        assertEquals("включены", LauncherPermissions.recentsStatusLabel(1));
        assertEquals("выключены", LauncherPermissions.recentsStatusLabel(0));
        assertEquals("неизвестно", LauncherPermissions.recentsStatusLabel(-1));
    }

    @Test public void widgetGrantMatchesOnlyOwnerAndExactPackage() {
        assertTrue(LauncherPermissions.hasWidgetGrant("Grants:\r\n  [1] user=0 package=" + PKG + "\r\ndone", PKG));
        assertFalse(LauncherPermissions.hasWidgetGrant("[1] user=10 package=" + PKG, PKG));
        assertFalse(LauncherPermissions.hasWidgetGrant("[1] user=0 package=" + PKG + ".extra", PKG));
        assertFalse(LauncherPermissions.hasWidgetGrant("Permission denied\ndone", PKG));
    }

    @Test public void preservesOtherServicesWithoutDuplicatingAtlas() {
        String others = "a/.Service:b/.Service";
        assertEquals(SERVICE, LauncherPermissions.withService(null, SERVICE));
        assertEquals(SERVICE, LauncherPermissions.withService("", SERVICE));
        assertEquals(others + ":" + SERVICE, LauncherPermissions.withService(others, SERVICE));
        String enabled = SERVICE + ":" + others;
        assertEquals(enabled, LauncherPermissions.withService(enabled, SERVICE));
    }
}
