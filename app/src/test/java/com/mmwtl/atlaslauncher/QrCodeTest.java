package com.mmwtl.atlaslauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class QrCodeTest {

    @Test
    public void encodesAllBuiltInThemeShareCodesWithValidStructure() {
        for (AtlasTheme preset : AtlasTheme.values()) {
            String code = CustomThemes.encode(preset.toSpec());
            QrCode qr = QrCode.encodeText(code);
            assertTrue("version in range for " + preset.id, qr.version >= 7 && qr.version <= 12);
            assertEquals(qr.version * 4 + 17, qr.size);
            assertValidFinderAndTimingPatterns(qr);
        }
    }

    @Test
    public void encodesShortAndLongStringsAcrossVersionBoundaries() {
        QrCode v1 = QrCode.encodeText("ATLAS1:test");
        assertEquals(1, v1.version);
        assertEquals(21, v1.size);
        assertValidFinderAndTimingPatterns(v1);

        // Exceeds version 9 byte capacity at ECC M (180 bytes) -> exercises 16-bit byte count (v10+).
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            sb.append((char) ('A' + (i % 26)));
        }
        QrCode v10 = QrCode.encodeText(sb.toString());
        assertTrue("expected version >= 10, got " + v10.version, v10.version >= 10);
        assertValidFinderAndTimingPatterns(v10);
    }

    @Test
    public void knownDataCodewordCapacityMatchesIso18004Table() {
        // ISO/IEC 18004 Table 9 for ECC level M:
        assertEquals(16, QrCode.getNumDataCodewords(1));
        assertEquals(28, QrCode.getNumDataCodewords(2));
        assertEquals(124, QrCode.getNumDataCodewords(7));
        assertEquals(154, QrCode.getNumDataCodewords(8));
        assertEquals(182, QrCode.getNumDataCodewords(9));
        assertEquals(216, QrCode.getNumDataCodewords(10));
    }

    private static void assertValidFinderAndTimingPatterns(QrCode qr) {
        int s = qr.size;
        assertFinder(qr, 0, 0);
        assertFinder(qr, s - 7, 0);
        assertFinder(qr, 0, s - 7);
        // Dark module at (8, 4 * version + 9)
        assertTrue(qr.getModule(8, 4 * qr.version + 9));
        // Timing patterns on row 6 and column 6 between finder separators
        for (int i = 8; i < s - 8; i++) {
            assertEquals(i % 2 == 0, qr.getModule(i, 6));
            assertEquals(i % 2 == 0, qr.getModule(6, i));
        }
    }

    private static void assertFinder(QrCode qr, int x0, int y0) {
        for (int dy = 0; dy < 7; dy++) {
            for (int dx = 0; dx < 7; dx++) {
                boolean expectedDark = dx == 0 || dx == 6 || dy == 0 || dy == 6
                        || (dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4);
                assertEquals("finder at (" + (x0 + dx) + "," + (y0 + dy) + ")",
                        expectedDark, qr.getModule(x0 + dx, y0 + dy));
            }
        }
        // Check one white separator cell adjacent to finder
        if (x0 == 0) {
            assertFalse(qr.getModule(7, y0 + 3));
        } else {
            assertFalse(qr.getModule(x0 - 1, y0 + 3));
        }
    }
}
