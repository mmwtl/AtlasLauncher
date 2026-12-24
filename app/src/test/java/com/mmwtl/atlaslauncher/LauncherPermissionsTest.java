package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.*;

public class LauncherPermissionsTest {
    private static final String PKG = "com.geely.atlaslauncher";
    private static final String SERVICE = PKG + "/com.mmwtl.atlaslauncher.StockHomeRedirectService";

    @Test public void fixesIncompleteDeviceOrUserSetupOnlyOnOneOs() {
        assertTrue(LauncherPermissions.needsRecentsFix(true, 1, 0));
        assertFalse(LauncherPermissions.needsRecentsFix(false, 1, 0));
        assertTrue(LauncherPermissions.needsRecentsFix(true, 0, 0));
        assertTrue(LauncherPermissions.needsRecentsFix(true, 0, 1));
        assertFalse(LauncherPermissions.needsRecentsFix(false, 0, 0));
        assertFalse(LauncherPermissions.needsRecentsFix(true, 0, -1));
        assertFalse(LauncherPermissions.needsRecentsFix(true, 1, 1));
        assertFalse(LauncherPermissions.needsRecentsFix(true, -1, 0));
        assertFalse(LauncherPermissions.needsRecentsFix(true, 1, -1));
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
