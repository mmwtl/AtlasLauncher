package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.mmwtl.bars.BarAppearance;

import org.junit.Test;

public class BarAppearanceTest {
    private static final BarAppearance.Palette NEUTRAL_LIGHT =
            new BarAppearance.Palette(0xFFEEF2F7, 0xFF1A1F28, 0xFF566070);
    private static final BarAppearance.Palette NEUTRAL_DARK =
            new BarAppearance.Palette(0xFF0B0F17, 0xFFF5F8FC, 0xFFB8C6D8);
    private static final BarAppearance.Palette ATLAS_DAY =
            new BarAppearance.Palette(0xFFF4EFE6, 0xFF241E18, 0xFF695D50, 0xFF805020);
    private static final BarAppearance.Palette ATLAS_NIGHT =
            new BarAppearance.Palette(0xFF1B1614, 0xFFF5EFE9, 0xFFB8ABA0, 0xFFE3AE85);

    @Test
    public void lumaClassificationAndHysteresis() {
        assertTrue(BarAppearance.isEmptyLuma(0.0f));
        assertTrue(BarAppearance.isEmptyLuma(0.004f));
        assertFalse(BarAppearance.isEmptyLuma(0.05f)); // Material dark / night map

        assertTrue(BarAppearance.nextSampleLight(null, 0.50f));
        assertFalse(BarAppearance.nextSampleLight(null, 0.49f));
        // Hysteresis keeps current state inside [0.45, 0.55)
        assertTrue(BarAppearance.nextSampleLight(true, 0.46f));
        assertFalse(BarAppearance.nextSampleLight(true, 0.45f));
        assertFalse(BarAppearance.nextSampleLight(false, 0.54f));
        assertTrue(BarAppearance.nextSampleLight(false, 0.55f));
    }

    @Test
    public void blankBlackBehindAppBecomesOpaqueLightByDayNeutral() {
        BarAppearance.Resolved r = BarAppearance.resolve(
                false, 60, false,
                true, false, true,
                false, false, BarAppearance.THEME_MODE_AUTO,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertTrue(r.light);
        assertEquals(0, r.transparency);
        assertEquals(NEUTRAL_LIGHT.surface, r.surface);
        assertEquals(NEUTRAL_LIGHT.primary, r.primary);
        assertEquals(0, r.accent);
    }

    @Test
    public void blankBlackBehindAppBecomesOpaqueDarkByNightNeutral() {
        BarAppearance.Resolved r = BarAppearance.resolve(
                false, 60, false,
                true, false, true,
                true, true, BarAppearance.THEME_MODE_AUTO,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertFalse(r.light);
        assertEquals(0, r.transparency);
        assertEquals(NEUTRAL_DARK.surface, r.surface);
    }

    @Test
    public void blackWallpaperOnHomeKeepsTransparencyAndDarkContrast() {
        BarAppearance.Resolved r = BarAppearance.resolve(
                false, 60, true,
                true, false, true,
                false, false, BarAppearance.THEME_MODE_AUTO,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertFalse(r.light);
        assertEquals(60, r.transparency);
        assertEquals(NEUTRAL_DARK.surface, r.surface);
    }

    @Test
    public void contentUnderBarKeepsTransparencyAndFollowsSampledContrast() {
        BarAppearance.Resolved dayMap = BarAppearance.resolve(
                false, 60, false,
                true, true, false,
                false, true, BarAppearance.THEME_MODE_AUTO,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertTrue(dayMap.light);
        assertEquals(60, dayMap.transparency);
        assertEquals(NEUTRAL_LIGHT.surface, dayMap.surface);

        BarAppearance.Resolved nightMap = BarAppearance.resolve(
                false, 60, false,
                true, false, false,
                true, false, BarAppearance.THEME_MODE_AUTO,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertFalse(nightMap.light);
        assertEquals(60, nightMap.transparency);
        assertEquals(NEUTRAL_DARK.surface, nightMap.surface);
    }

    @Test
    public void atlasColorsUseDayAndNightPalettesAndRespectFixedThemeMode() {
        BarAppearance.Resolved blankForcedNight = BarAppearance.resolve(
                true, 60, false,
                true, false, true,
                true, false, BarAppearance.THEME_MODE_NIGHT,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertFalse(blankForcedNight.light);
        assertEquals(0, blankForcedNight.transparency);
        assertEquals(ATLAS_NIGHT.surface, blankForcedNight.surface);
        assertEquals(ATLAS_NIGHT.accent, blankForcedNight.accent);
        assertEquals(ATLAS_NIGHT.primary, blankForcedNight.primary);

        BarAppearance.Resolved zeroTransDay = BarAppearance.resolve(
                true, 0, true,
                true, false, false,
                false, false, BarAppearance.THEME_MODE_AUTO,
                NEUTRAL_LIGHT, NEUTRAL_DARK, ATLAS_DAY, ATLAS_NIGHT);
        assertTrue(zeroTransDay.light);
        assertEquals(0, zeroTransDay.transparency);
        assertEquals(ATLAS_DAY.surface, zeroTransDay.surface);
        assertEquals(ATLAS_DAY.accent, zeroTransDay.accent);
    }

    @Test
    public void invertedCustomAtlasThemeFallsBackToNeutralOnTransparentContent() {
        BarAppearance.Palette darkCustomDay =
                new BarAppearance.Palette(0xFF101010, 0xFFFFFFFF, 0xFFAAAAAA);
        BarAppearance.Resolved overLightMap = BarAppearance.resolve(
                true, 60, false,
                true, true, false,
                true, false, BarAppearance.THEME_MODE_DAY,
                NEUTRAL_LIGHT, NEUTRAL_DARK, darkCustomDay, ATLAS_NIGHT);
        assertTrue(overLightMap.light);
        assertEquals(60, overLightMap.transparency);
        assertEquals(NEUTRAL_LIGHT.surface, overLightMap.surface);
    }
}
