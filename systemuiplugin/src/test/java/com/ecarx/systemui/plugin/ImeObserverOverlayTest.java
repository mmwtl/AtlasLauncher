package com.ecarx.systemui.plugin;

import android.view.WindowManager;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class ImeObserverOverlayTest {

    @Test
    public void nonPreviewPrefersTrustedSecureSystemOverlay() {
        assertEquals(2015, NavBarController.TYPE_SECURE_SYSTEM_OVERLAY);
        assertArrayEquals(
                new int[]{NavBarController.TYPE_SECURE_SYSTEM_OVERLAY, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY},
                NavBarController.imeObserverWindowTypes(false)
        );
    }

    @Test
    public void previewUsesApplicationOverlayOnly() {
        assertArrayEquals(
                new int[]{WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY},
                NavBarController.imeObserverWindowTypes(true)
        );
    }
}
