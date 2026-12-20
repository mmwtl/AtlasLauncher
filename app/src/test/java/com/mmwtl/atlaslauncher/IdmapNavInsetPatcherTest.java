package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class IdmapNavInsetPatcherTest {

    @Test
    public void encodesAndDecodesDipDimensions() {
        assertEquals(0x00007801, IdmapNavInsetPatcher.encodeDipDimension(120));
        assertEquals(120, IdmapNavInsetPatcher.decodeDipDimension(
                IdmapNavInsetPatcher.TYPE_DIMENSION, 0x00007801));
        assertEquals(0, IdmapNavInsetPatcher.decodeDipDimension(
                IdmapNavInsetPatcher.TYPE_DIMENSION, 0x00000001));
        assertEquals(-1, IdmapNavInsetPatcher.decodeDipDimension(0x01, 0x7f050021));
        assertEquals(-1, IdmapNavInsetPatcher.decodeDipDimension(
                IdmapNavInsetPatcher.TYPE_DIMENSION, 0x00007800)); // px, not dp
    }

    @Test
    public void patchesPortraitAndLandscapeEntriesWithoutModifyingOtherBytes() throws IOException {
        byte[] sample = buildSyntheticIdmap(4, new int[][]{
                {0x010501bf, 0x01, 0x7f050020},
                {0x010501c0, 0x01, 0x7f050021},
                {0x010501c2, 0x01, 0x7f050022},
                {0x010501c3, 0x01, 0x7f050023}
        });

        assertEquals(-1, IdmapNavInsetPatcher.readNavBarHeightDp(sample, 0x010501c0));

        byte[] patched = IdmapNavInsetPatcher.patchNavBarHeightDp(sample, 0x010501c0, 0x010501c2, 120);
        assertEquals(sample.length, patched.length);
        assertEquals(120, IdmapNavInsetPatcher.readNavBarHeightDp(patched, 0x010501c0));
        assertEquals(120, IdmapNavInsetPatcher.readNavBarHeightDp(patched, 0x010501c2));

        // Original byte array must remain untouched.
        assertEquals(-1, IdmapNavInsetPatcher.readNavBarHeightDp(sample, 0x010501c0));

        // Unrelated entries must remain untouched.
        int entriesStart = 537 + 4 + 18;
        assertEquals(0x01, patched[entriesStart + 4] & 0xFF);
        assertEquals(0x7f050020, ByteBuffer.wrap(patched, entriesStart + 5, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());
        int lastEntry = entriesStart + 3 * 9;
        assertEquals(0x01, patched[lastEntry + 4] & 0xFF);
        assertEquals(0x7f050023, ByteBuffer.wrap(patched, lastEntry + 5, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());

        // Re-patching to another value works cleanly and preserves header CRCs.
        byte[] repatched = IdmapNavInsetPatcher.patchNavBarHeightDp(patched, 0x010501c0, 0x010501c2, 108);
        assertEquals(108, IdmapNavInsetPatcher.readNavBarHeightDp(repatched, 0x010501c0));
        byte[] origHeader = new byte[537];
        byte[] repatchedHeader = new byte[537];
        System.arraycopy(sample, 0, origHeader, 0, 537);
        System.arraycopy(repatched, 0, repatchedHeader, 0, 537);
        assertArrayEquals(origHeader, repatchedHeader);
    }

    @Test
    public void rejectsLandscapeOnlyInsetBeforeRestart() {
        byte[] landscape = buildSyntheticIdmap(0, new int[][]{{0x010501c2, 0x01, 0x7f050021}});
        assertThrows(IOException.class, () -> IdmapNavInsetPatcher.patchNavBarHeightDp(
                landscape, 0x010501c0, 0x010501c2, 96));
    }

    @Test
    public void supportsVariableDebugInfoLength() throws IOException {
        byte[] sample = buildSyntheticIdmap(37, new int[][]{
                {0x010501c0, 0x01, 0x7f050021}
        });
        byte[] patched = IdmapNavInsetPatcher.patchNavBarHeightDp(sample, 0x010501c0, 0x010501c2, 120);
        assertEquals(120, IdmapNavInsetPatcher.readNavBarHeightDp(patched, 0x010501c0));
    }

    @Test
    public void rejectsInvalidMagicVersionOrMissingResource() {
        byte[] badMagic = buildSyntheticIdmap(0, new int[][]{{0x010501c0, 0x01, 0x7f050021}});
        badMagic[0] = 0;
        assertThrows(IOException.class, () -> IdmapNavInsetPatcher.patchNavBarHeightDp(
                badMagic, 0x010501c0, 0x010501c2, 120));

        byte[] badVersion = buildSyntheticIdmap(0, new int[][]{{0x010501c0, 0x01, 0x7f050021}});
        badVersion[4] = 3;
        assertThrows(IOException.class, () -> IdmapNavInsetPatcher.patchNavBarHeightDp(
                badVersion, 0x010501c0, 0x010501c2, 120));

        byte[] missingEntry = buildSyntheticIdmap(4, new int[][]{{0x010501bf, 0x01, 0x7f050020}});
        assertThrows(IOException.class, () -> IdmapNavInsetPatcher.patchNavBarHeightDp(
                missingEntry, 0x010501c0, 0x010501c2, 120));
    }

    @Test
    public void patchesBothNavBarAndStatusBarHeightsIndependently() throws IOException {
        byte[] sample = buildSyntheticIdmap(4, new int[][]{
                {IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_ID, 0x01, 0x7f050021},
                {IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_LANDSCAPE_ID, 0x01, 0x7f050022},
                {IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_ID, 0x01, 0x7f05003b},
                {IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_LANDSCAPE_ID, 0x01, 0x7f05003c},
                {IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_PORTRAIT_ID, 0x01, 0x7f05003d}
        });

        byte[] patched = IdmapNavInsetPatcher.patchNavBarHeightDp(
                sample,
                IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_ID,
                IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_LANDSCAPE_ID,
                96);
        patched = IdmapNavInsetPatcher.patchDimensDp(
                patched,
                new int[]{
                        IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_ID,
                        IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_LANDSCAPE_ID,
                        IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_PORTRAIT_ID
                },
                72);

        assertEquals(96, IdmapNavInsetPatcher.readNavBarHeightDp(patched, IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_ID));
        assertEquals(96, IdmapNavInsetPatcher.readNavBarHeightDp(patched, IdmapNavInsetPatcher.DEFAULT_NAV_BAR_HEIGHT_LANDSCAPE_ID));
        assertEquals(72, IdmapNavInsetPatcher.readNavBarHeightDp(patched, IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_ID));
        assertEquals(72, IdmapNavInsetPatcher.readNavBarHeightDp(patched, IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_LANDSCAPE_ID));
        assertEquals(72, IdmapNavInsetPatcher.readNavBarHeightDp(patched, IdmapNavInsetPatcher.DEFAULT_STATUS_BAR_HEIGHT_PORTRAIT_ID));
    }

    private static byte[] buildSyntheticIdmap(int debugLen, int[][] entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuffer hdr = ByteBuffer.allocate(537 + debugLen + 18).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(IdmapNavInsetPatcher.MAGIC_IDMP);
        hdr.putInt(IdmapNavInsetPatcher.VERSION_V4);
        hdr.putInt(0x5ab801d4); // target_crc
        hdr.putInt(0xae8e16f5); // overlay_crc
        hdr.putInt(0x0000001f); // fulfilled_policies
        hdr.put((byte) 1);      // enforce_overlayable
        hdr.position(21 + 256 + 256);
        hdr.putInt(debugLen);
        hdr.position(537 + debugLen);
        hdr.put((byte) 0x01); // target_pkg_id
        hdr.put((byte) 0x7f); // overlay_pkg_id
        hdr.putInt(entries.length); // target_entry_count
        hdr.putInt(0); // overlay_entry_count
        hdr.putInt(0); // string_pool_index_offset
        hdr.putInt(0); // string_pool_byte_length
        out.write(hdr.array(), 0, hdr.array().length);

        for (int[] e : entries) {
            ByteBuffer eb = ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN);
            eb.putInt(e[0]);
            eb.put((byte) e[1]);
            eb.putInt(e[2]);
            out.write(eb.array(), 0, 9);
        }
        return out.toByteArray();
    }
}
