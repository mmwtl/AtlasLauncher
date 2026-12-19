package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
    public void squareAutoIconsKeepTwelveDpInsetsAsCellsGrow() {
        for (int density : new int[]{1, 2, 3}) {
            for (int size = 96; size <= 960; size += 48) {
                int preferred = DesktopShortcuts.autoLabelSp(size, size);
                int sp = DesktopShortcuts.fitLabelSp(preferred, 22 * density,
                        value -> Math.round(value * 1.2f * density));
                int text = Math.round(sp * 1.2f * density);
                int gap = Math.min(DesktopShortcuts.labelGapDp(size) * density, 24 * density - text);
                assertTrue(gap >= 2 * density);
                assertEquals(Math.min(preferred, 18), sp);
                int width = (size - 24) * density;
                assertEquals(width, DesktopShortcuts.computeIconPx(width, size * density, text + gap, 0, 24 * density));
            }
        }
    }

    @Test
    public void insufficientCaptionSpaceKeepsMinimumReadableSize() {
        assertEquals(DesktopShortcuts.MIN_LABEL_SP, DesktopShortcuts.fitLabelSp(32, 0, sp -> sp + 3));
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

    @Test
    public void defaultShortcutSizeClampsAndSnapsToGridStep() {
        assertEquals(96, DesktopShortcuts.clampDefaultSizeDp(0));
        assertEquals(96, DesktopShortcuts.clampDefaultSizeDp(48));
        assertEquals(96, DesktopShortcuts.clampDefaultSizeDp(96));
        assertEquals(144, DesktopShortcuts.clampDefaultSizeDp(144));
        assertEquals(144, DesktopShortcuts.clampDefaultSizeDp(150));
        assertEquals(192, DesktopShortcuts.clampDefaultSizeDp(192));
        assertEquals(288, DesktopShortcuts.clampDefaultSizeDp(400));

        assertEquals(144, DesktopShortcuts.DEFAULT_SIZE_DP);
        assertEquals(1, DesktopShortcuts.defaultSizeOptionIndex(DesktopShortcuts.DEFAULT_SIZE_DP));

        assertEquals(0, DesktopShortcuts.defaultSizeOptionIndex(96));
        assertEquals(1, DesktopShortcuts.defaultSizeOptionIndex(144));
        assertEquals(4, DesktopShortcuts.defaultSizeOptionIndex(288));
        assertEquals(4, DesktopShortcuts.defaultSizeOptionIndex(500));

        assertFalse(DesktopShortcuts.isShortcutPrefKey(DesktopShortcuts.DEFAULT_WIDTH));
        assertFalse(DesktopShortcuts.isShortcutPrefKey(DesktopShortcuts.DEFAULT_HEIGHT));
        assertTrue(DesktopShortcuts.isShortcutPrefKey(DesktopShortcuts.ICON_SHAPE));
    }
}
