package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ThemeProviderTest {

    @Test
    public void snapshotResolvesCurrentPaletteStrokeAndEffectiveOpacity() {
        ThemeProvider.Snapshot glassNight = ThemeProvider.buildSnapshot(
                AtlasTheme.ATLAS, AtlasTheme.GLASS, ThemeMode.AUTO,
                AtlasTheme.OPACITY_BY_THEME, AtlasTheme.OPACITY_BY_THEME, true);

        assertEquals(ThemeProvider.PROTOCOL_VERSION, glassNight.version);
        assertEquals(AtlasTheme.GLASS.id, glassNight.themeId);
        assertEquals(AtlasTheme.ATLAS.id, glassNight.themeIdDay);
        assertEquals(AtlasTheme.GLASS.id, glassNight.themeIdNight);
        assertTrue(glassNight.isNight);
        assertEquals(AtlasTheme.OPACITY_BY_THEME, glassNight.widgetOpacity);
        assertEquals(AtlasTheme.GLASS.night.defaultOpacity, glassNight.effectiveOpacity);
        assertEquals(ThemeProvider.DEFAULT_CARD_RADIUS_DP, glassNight.cardRadiusDp);
        assertEquals(AtlasTheme.GLASS.night.surface, glassNight.colorSurface);
        assertEquals(AtlasTheme.GLASS.night.raised, glassNight.colorSurfaceRaised);
        assertEquals(AtlasTheme.GLASS.night.tileOff, glassNight.colorTileOff);
        assertEquals(
                AtlasTheme.withAlpha(AtlasTheme.GLASS.night.stroke, AtlasTheme.GLASS.night.strokeAlpha),
                glassNight.colorStroke);
        assertEquals(AtlasTheme.GLASS.night.text, glassNight.colorTextPrimary);
        assertEquals(AtlasTheme.GLASS.night.textMuted, glassNight.colorTextSecondary);
        assertEquals(AtlasTheme.GLASS.night.accent, glassNight.colorAccent);
        assertEquals(AtlasTheme.GLASS.night.mediaAccent, glassNight.colorMediaAccent);
        assertEquals(AtlasTheme.GLASS.night.softTile, glassNight.colorSoftTile);
        assertEquals(AtlasTheme.GLASS.night.softContent, glassNight.colorSoftContent);
        assertEquals(AtlasTheme.GLASS.night.onAccent, glassNight.colorOnAccent);
        assertEquals(AtlasTheme.GLASS.night.ripple, glassNight.colorRipple);
    }

    @Test
    public void snapshotZeroesStrokeWhenStrokeAlphaIsZeroAndClampsOpacity() {
        ThemeProvider.Snapshot atlasDay = ThemeProvider.buildSnapshot(
                AtlasTheme.ATLAS, AtlasTheme.COBALT, ThemeMode.DAY,
                140, 75, false);

        assertFalse(atlasDay.isNight);
        assertEquals(0, atlasDay.colorStroke);
        assertEquals(100, atlasDay.effectiveOpacity);

        Object[] row = atlasDay.cursorRow();
        assertEquals(23, row.length);
        assertEquals(ThemeProvider.PROTOCOL_VERSION, row[0]);
        assertEquals(AtlasTheme.ATLAS.id, row[1]);
        assertEquals(0, row[8]); // is_night = 0
        assertEquals(100, row[9]); // effective_opacity = 100
        assertEquals(ThemeProvider.DEFAULT_CARD_RADIUS_DP, row[10]);
        assertEquals(AtlasTheme.ATLAS.day.surface, row[11]);
        assertEquals(0, row[14]); // color_stroke = 0
    }

    @Test
    public void parseModeTargetMapsDayNightAndCurrent() {
        assertEquals(Boolean.FALSE, ThemeProvider.parseModeTarget("day"));
        assertEquals(Boolean.TRUE, ThemeProvider.parseModeTarget("night"));
        assertNull(ThemeProvider.parseModeTarget("current"));
        assertNull(ThemeProvider.parseModeTarget(null));
        assertNull(ThemeProvider.parseModeTarget("other"));
    }
}
