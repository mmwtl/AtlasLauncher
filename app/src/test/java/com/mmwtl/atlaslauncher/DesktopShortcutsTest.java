package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class DesktopShortcutsTest {
    @Test
    public void paddingDefaultsToAutoAndSupportsZeroAndIndividualOverrides() {
        assertEquals(-1, DesktopShortcuts.paddingDp(-1, -1));
        assertEquals(18, DesktopShortcuts.verticalPaddingDp(384, -1,
                new DesktopShortcuts.Style(0, 0, true, 0, true, true, 100)));
        assertEquals(8, DesktopShortcuts.paddingDp(8, -1));
        assertEquals(0, DesktopShortcuts.paddingDp(8, 0));
        assertEquals(16, DesktopShortcuts.paddingDp(0, 20));
        assertEquals(64, DesktopShortcuts.computeIconPx(64, 64, 0, 0, 24));
    }

    @Test
    public void smallSquareUsesWidgetSideInsetsWithoutChangingVerticalPadding() {
        int vertical = DesktopShortcuts.verticalPaddingDp(96, -1,
                new DesktopShortcuts.Style(0, 0, false, 0, true, false, 100));
        assertEquals(4, vertical);
        assertEquals(80, DesktopShortcuts.computeIconPx(96 - 2 * 8, 96 - 2 * vertical, 0, 0, 24));
    }

    @Test
    public void captionUsesVerticalSpaceWithGlobalAndIndividualSideInsets() {
        DesktopShortcuts.Style style = new DesktopShortcuts.Style(0, 0, true, 0, true, false, 100);
        for (int inset : new int[]{DesktopShortcuts.paddingDp(12, -1), DesktopShortcuts.paddingDp(8, 12)}) {
            int vertical = DesktopShortcuts.verticalPaddingDp(144, inset, style);
            int icon = DesktopShortcuts.computeIconPx(144 - 2 * inset, 144 - 2 * vertical, 19 + 5, 0, 24);
            assertEquals(120, icon);
            assertEquals(12, (144 - icon) / 2);
        }
        assertEquals(12, DesktopShortcuts.verticalPaddingDp(144, 12,
                new DesktopShortcuts.Style(0, 0, false, 0, true, false, 100)));
    }

    @Test
    public void autoIconAndLabelScaleMonotonicallyBeyondThreeByThree() {
        int[] sizes = {96, 144, 192, 240, 288, 384, 480};
        int prevIcon = 0;
        int prevLabel = 0;
        for (int size : sizes) {
            int labelSp = DesktopShortcuts.autoLabelSp(size, size);
            int iconDp = DesktopShortcuts.computeIconPx(size - 16, size,
                    labelSp + DesktopShortcuts.labelGapDp(size), 0, 24);
            assertTrue("Icon should grow at " + size + "dp: " + iconDp + " <= " + prevIcon, iconDp > prevIcon);
            assertTrue("Label should grow at " + size + "dp: " + labelSp + " <= " + prevLabel, labelSp > prevLabel);
            prevIcon = iconDp;
            prevLabel = labelSp;
        }
        // Previously capped at 144dp even on 3x3 (288dp) and larger tiles.
        assertTrue("Expected > 200dp icon on 288dp tile, got " + prevIcon, prevIcon > 350);
    }

    @Test
    public void measuredCaptionFitsBetweenWidgetSideInsets() {
        // 144 px cell, 12 px on either side, 19 px of text and a 5 px gap.
        assertEquals(120, DesktopShortcuts.computeIconPx(120, 144, 24, 0, 24));
        assertEquals(110, DesktopShortcuts.computeIconPx(120, 144, 34, 0, 24));
        assertEquals(120, DesktopShortcuts.computeIconPx(120, 144, 0, 0, 24));
    }

    @Test
    public void manualIconSizeIsRespectedUpToCellFit() {
        assertEquals(80, DesktopShortcuts.computeIconPx(176, 176, 30, 80, 24));
        assertEquals(146, DesktopShortcuts.computeIconPx(176, 176, 30, 288, 24));
    }
}
