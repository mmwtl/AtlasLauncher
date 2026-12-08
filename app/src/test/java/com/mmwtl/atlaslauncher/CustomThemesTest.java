package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CustomThemesTest {

    @Test
    public void shareCodeRoundTripsEveryBuiltInTheme() {
        for (AtlasTheme preset : AtlasTheme.values()) {
            AtlasTheme.Spec original = preset.toSpec();
            String code = CustomThemes.encode(original);
            assertTrue(code.startsWith(CustomThemes.CODE_PREFIX));
            assertTrue("code should stay compact: " + code.length(), code.length() <= 190);

            AtlasTheme.Spec decoded = CustomThemes.decode(code);
            assertNotNull("failed to decode " + preset.id, decoded);
            assertTrue(decoded.custom);
            assertTrue(decoded.id.startsWith("custom_"));
            assertEquals(original.day, decoded.day);
            assertEquals(original.night, decoded.night);
        }
    }

    @Test
    public void shareCodeTrimsLongUtf8TitleCleanlyAndIgnoresWhitespace() {
        AtlasTheme.Palette day = new AtlasTheme.Palette(
                0xFFF0F4F8, 0xFFFFFFFF, 0xFFD9E2EC, 0xFFBCCCDC, 0,
                0xFF102A43, 0xFF486581, 0xFF2B6CB0, 0xFF3182CE,
                0xFFDBEAFE, 0xFF1E3A8A, 0xFFFFFFFF, 0x33102A43, 75);
        AtlasTheme.Palette night = new AtlasTheme.Palette(
                0xFF0B111A, 0xFF172130, 0xFF111926, 0xFF3A4D66, 180,
                0xFFF0F4F8, 0xFF9FB3C8, 0xFF63B3ED, 0xFF90CDF4,
                0xFF1A365D, 0xFFBEE3F8, 0xFF0B111A, 0x44FFFFFF, 65);
        String longCyrillic = "Очень длинное название пользовательской автомобильной темы для проверки обрезки UTF-8";
        AtlasTheme.Spec spec = new AtlasTheme.Spec("custom_test1234", longCyrillic,
                CustomThemes.DEFAULT_SUBTITLE, day, night, true);

        String code = CustomThemes.encode(spec);
        // Split across lines and lowercase prefix to simulate messenger wrapping.
        String wrapped = "  " + code.substring(0, CustomThemes.CODE_PREFIX.length()).toLowerCase()
                + code.substring(CustomThemes.CODE_PREFIX.length(), 20) + "\n  " + code.substring(20) + "\t";
        AtlasTheme.Spec decoded = CustomThemes.decode(wrapped);
        assertNotNull(decoded);
        assertTrue(decoded.title.startsWith("Очень длинное"));
        assertEquals(day, decoded.day);
        assertEquals(night, decoded.night);
    }

    @Test
    public void decodeRejectsCorruptedOrInvalidCodes() {
        assertNull(CustomThemes.decode(null));
        assertNull(CustomThemes.decode(""));
        assertNull(CustomThemes.decode("OTHER1:AAAA"));
        assertNull(CustomThemes.decode("ATLAS1:not-valid-base64!!!"));

        String valid = CustomThemes.encode(AtlasTheme.COBALT.toSpec());
        assertNull(CustomThemes.decode(valid.substring(0, valid.length() - 2)));

        // Flip one character in the payload to verify CRC-16 check.
        int flipIndex = CustomThemes.CODE_PREFIX.length() + 10;
        char c = valid.charAt(flipIndex);
        char flipped = c == 'A' ? 'B' : 'A';
        String corrupted = valid.substring(0, flipIndex) + flipped + valid.substring(flipIndex + 1);
        assertNull(CustomThemes.decode(corrupted));
    }

    @Test
    public void deriveSecondaryMaintainsReadableContrast() {
        AtlasTheme.Palette lightCustom = new AtlasTheme.Palette(
                0xFFF5F5F5, 0xFFFFFFFF, 0xFFE0E0E0, 0xFFCCCCCC, 120,
                0xFF111111, 0xFF555555, 0xFFFFD54F, 0xFFFFB300,
                0xFF000000, 0xFF000000, 0xFF000000, 0, 90);
        AtlasTheme.Palette derivedLight = CustomThemes.deriveSecondary(lightCustom, false);
        assertTrue(CustomThemes.contrast(derivedLight.onAccent, derivedLight.accent) >= 4.5);
        assertTrue(CustomThemes.contrast(derivedLight.softContent, derivedLight.softTile) >= 4.5);

        AtlasTheme.Palette darkCustom = new AtlasTheme.Palette(
                0xFF121418, 0xFF20242B, 0xFF1A1E24, 0xFF333A45, 110,
                0xFFF5F7FA, 0xFFA0AABB, 0xFF3B82F6, 0xFF60A5FA,
                0xFF000000, 0xFF000000, 0xFF000000, 0, 85);
        AtlasTheme.Palette derivedDark = CustomThemes.deriveSecondary(darkCustom, true);
        assertTrue(CustomThemes.contrast(derivedDark.onAccent, derivedDark.accent) >= 3.0);
        assertTrue(CustomThemes.contrast(derivedDark.softContent, derivedDark.softTile) >= 4.5);
    }

    @Test
    public void themeProviderBuildsSnapshotFromCustomSpec() {
        AtlasTheme.Spec custom = CustomThemes.duplicate(AtlasTheme.EMERALD.toSpec(), "Лес");
        ThemeProvider.Snapshot snap = ThemeProvider.buildSnapshot(
                AtlasTheme.ATLAS.toSpec(), custom, ThemeMode.AUTO,
                AtlasTheme.OPACITY_BY_THEME, AtlasTheme.OPACITY_BY_THEME, true);
        assertEquals(custom.id, snap.themeId);
        assertEquals(custom.id, snap.themeIdNight);
        assertEquals(AtlasTheme.ATLAS.id, snap.themeIdDay);
        assertEquals(custom.night.accent, snap.colorAccent);
        assertEquals(custom.night.surface, snap.colorSurface);
        assertEquals(custom.night.defaultOpacity, snap.effectiveOpacity);
    }
}
