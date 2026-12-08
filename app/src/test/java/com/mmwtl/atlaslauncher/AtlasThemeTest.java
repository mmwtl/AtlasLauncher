package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AtlasThemeTest {

    @Test
    public void fromIdResolvesAllThemesAndFallsBackToAtlas() {
        assertEquals(12, AtlasTheme.values().length);
        for (AtlasTheme theme : AtlasTheme.values()) {
            assertEquals(theme, AtlasTheme.fromId(theme.id));
        }
        assertEquals(AtlasTheme.ATLAS, AtlasTheme.fromId(null));
        assertEquals(AtlasTheme.ATLAS, AtlasTheme.fromId("unknown"));
    }

    @Test
    public void glassHasTranslucentDefaultOpacityAndVisibleStroke() {
        assertEquals(65, AtlasTheme.GLASS.day.defaultOpacity);
        assertEquals(60, AtlasTheme.GLASS.night.defaultOpacity);
        assertTrue(AtlasTheme.GLASS.day.strokeAlpha > 0);
        assertTrue(AtlasTheme.GLASS.night.strokeAlpha > 0);
        assertEquals(100, AtlasTheme.ATLAS.day.defaultOpacity);
        assertEquals(100, AtlasTheme.ATLAS.night.defaultOpacity);
    }

    @Test
    public void textAndAccentLabelsKeepReadableContrast() {
        for (AtlasTheme theme : AtlasTheme.values()) {
            for (boolean night : new boolean[]{false, true}) {
                AtlasTheme.Palette p = theme.palette(night);
                assertTrue(theme.id + " text contrast", contrast(p.text, p.surface) >= 7.0);
                assertTrue(theme.id + " muted contrast", contrast(p.textMuted, p.surface) >= 4.0);
                assertTrue(theme.id + " onAccent contrast", contrast(p.onAccent, p.accent) >= 3.0);
                assertTrue(theme.id + " softContent contrast", contrast(p.softContent, p.softTile) >= 4.5);
            }
        }
    }

    private static double contrast(int first, int second) {
        double a = luminance(first) + 0.05;
        double b = luminance(second) + 0.05;
        return Math.max(a, b) / Math.min(a, b);
    }

    private static double luminance(int color) {
        return 0.2126 * linear((color >> 16) & 0xFF)
                + 0.7152 * linear((color >> 8) & 0xFF)
                + 0.0722 * linear(color & 0xFF);
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}
