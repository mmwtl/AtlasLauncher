package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class DesktopShortcutsTest {
    @Test
    public void paddingDefaultsToAutoAndSupportsZeroAndIndividualOverrides() {
        assertEquals(4, DesktopShortcuts.paddingDp(96, false, -1, -1));
        assertEquals(18, DesktopShortcuts.paddingDp(384, true, -1, -1));
        assertEquals(8, DesktopShortcuts.paddingDp(96, false, 8, -1));
        assertEquals(0, DesktopShortcuts.paddingDp(96, true, 8, 0));
        assertEquals(16, DesktopShortcuts.paddingDp(96, false, 0, 20));
        assertEquals(64, DesktopShortcuts.computeIconDp(96, 96, 16, false, 12, 1, 4, 1f, 0));
    }

    @Test
    public void autoIconAndLabelScaleMonotonicallyBeyondThreeByThree() {
        int[] sizes = {96, 144, 192, 240, 288, 384, 480};
        int prevIcon = 0;
        int prevLabel = 0;
        for (int size : sizes) {
            int pad = DesktopShortcuts.paddingDp(size, false, -1, -1);
            int labelSp = DesktopShortcuts.autoLabelSp(size, size);
            int gap = DesktopShortcuts.labelGapDp(size);
            int maxLines = DesktopShortcuts.labelMaxLines(size, size);
            int iconDp = DesktopShortcuts.computeIconDp(size, size, pad, true, labelSp, maxLines, gap,
                    1f, DesktopShortcuts.ICON_SIZE_AUTO);
            assertTrue("Icon should grow at " + size + "dp: " + iconDp + " <= " + prevIcon, iconDp > prevIcon);
            assertTrue("Label should grow at " + size + "dp: " + labelSp + " <= " + prevLabel, labelSp > prevLabel);
            prevIcon = iconDp;
            prevLabel = labelSp;
        }
        // Previously capped at 144dp even on 3x3 (288dp) and larger tiles.
        assertTrue("Expected > 200dp icon on 288dp tile, got " + prevIcon, prevIcon > 350);
    }

    @Test
    public void hidingLabelGivesFullCellSpaceToIcon() {
        int size = 192;
        int pad = DesktopShortcuts.paddingDp(size, false, -1, -1);
        int labelSp = DesktopShortcuts.autoLabelSp(size, size);
        int gap = DesktopShortcuts.labelGapDp(size);
        int withLabel = DesktopShortcuts.computeIconDp(size, size, pad, true, labelSp, 1, gap,
                1f, DesktopShortcuts.ICON_SIZE_AUTO);
        int withoutLabel = DesktopShortcuts.computeIconDp(size, size, pad, false, labelSp, 1, gap,
                1f, DesktopShortcuts.ICON_SIZE_AUTO);
        assertEquals(size - pad * 2, withoutLabel);
        assertTrue(withoutLabel > withLabel);
    }

    @Test
    public void manualIconSizeIsRespectedUpToCellFit() {
        int size = 192;
        int pad = DesktopShortcuts.paddingDp(size, false, -1, -1);
        int labelSp = DesktopShortcuts.autoLabelSp(size, size);
        int gap = DesktopShortcuts.labelGapDp(size);
        int manualSmall = DesktopShortcuts.computeIconDp(size, size, pad, true, labelSp, 1, gap, 1f, 80);
        int manualHuge = DesktopShortcuts.computeIconDp(size, size, pad, true, labelSp, 1, gap, 1f, 288);
        int auto = DesktopShortcuts.computeIconDp(size, size, pad, true, labelSp, 1, gap,
                1f, DesktopShortcuts.ICON_SIZE_AUTO);
        assertEquals(80, manualSmall);
        assertEquals(auto, manualHuge);
    }
}
