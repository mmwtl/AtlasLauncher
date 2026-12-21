package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.Adler32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class DalvikCachePluginPatcherTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void buildsCanonicalDalvikCachePaths() {
        assertEquals(
                "/data/dalvik-cache/arm64/system@priv-app@oneOS_SystemUIPlugin@oneOS_SystemUIPlugin.apk@classes.dex",
                DalvikCachePluginPatcher.dalvikCacheDexPath(SystemUiBarsController.TARGET_APK_PATH));
        assertEquals(
                "/data/dalvik-cache/arm64/system@priv-app@oneOS_SystemUIPlugin@oneOS_SystemUIPlugin.apk@classes.vdex",
                DalvikCachePluginPatcher.dalvikCacheVdexPath(SystemUiBarsController.TARGET_APK_PATH));
    }

    @Test
    public void emptyDexHasValidHeaderSha1AndAdler32() throws Exception {
        byte[] dex = DalvikCachePluginPatcher.makeEmptyDex();
        assertEquals(140, dex.length);
        assertEquals("dex\n035\0", new String(dex, 0, 8, StandardCharsets.US_ASCII));

        ByteBuffer buf = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(140, buf.getInt(0x20));
        assertEquals(0x70, buf.getInt(0x24));
        assertEquals(0x12345678, buf.getInt(0x28));
        assertEquals(0x70, buf.getInt(0x34)); // map_off
        assertEquals(28, buf.getInt(0x68));   // data_size
        assertEquals(0x70, buf.getInt(0x6c)); // data_off
        assertEquals(2, buf.getInt(0x70));    // map_list size

        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        sha1.update(dex, 32, dex.length - 32);
        assertArrayEquals(sha1.digest(), Arrays.copyOfRange(dex, 12, 32));

        Adler32 adler = new Adler32();
        adler.update(dex, 12, dex.length - 12);
        assertEquals((int) adler.getValue(), buf.getInt(8));
    }

    @Test
    public void readsDexCrcsAndBuildsMultiDexStagingApk() throws Exception {
        File pluginApk = tmp.newFile("plugin.apk");
        byte[] fakeDex = DalvikCachePluginPatcher.makeEmptyDex();
        fakeDex[0] = 'd';
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(pluginApk))) {
            zos.putNextEntry(new ZipEntry("classes.dex"));
            zos.write(fakeDex);
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            zos.write(new byte[]{1, 2, 3, 4});
            zos.closeEntry();
        }

        File stagedApk = new File(tmp.getRoot(), "staged.apk");
        int[] stagedCrcs = DalvikCachePluginPatcher.buildStagedMultiDexApk(pluginApk, 2, stagedApk);
        assertEquals(2, stagedCrcs.length);
        assertArrayEquals(stagedCrcs, DalvikCachePluginPatcher.readDexCrcs(stagedApk));

        try (ZipFile zip = new ZipFile(stagedApk)) {
            assertEquals(ZipEntry.STORED, zip.getEntry("classes.dex").getMethod());
            assertEquals(ZipEntry.STORED, zip.getEntry("classes2.dex").getMethod());
            assertTrue(zip.getEntry("AndroidManifest.xml") == null);
        }

        assertThrows(IOException.class,
                () -> DalvikCachePluginPatcher.buildStagedMultiDexApk(stagedApk, 1, tmp.newFile("bad.apk")));
    }

    @Test
    public void patchesVdex021ChecksumsAndRejectsMismatch() throws Exception {
        int[] expected = {0x49a93126, 0x8bd76d86};
        int[] target = {0x1e40ba75, 0x8b7cca62};

        byte[] vdex = new byte[64];
        System.arraycopy("vdex021\0".getBytes(StandardCharsets.US_ASCII), 0, vdex, 0, 8);
        System.arraycopy("002\0".getBytes(StandardCharsets.US_ASCII), 0, vdex, 8, 4);
        ByteBuffer.wrap(vdex).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x0c, 2)
                .putInt(0x1c, expected[0])
                .putInt(0x20, expected[1]);

        byte[] patched = DalvikCachePluginPatcher.patchVdex(vdex, expected, target);
        ByteBuffer out = ByteBuffer.wrap(patched).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(target[0], out.getInt(0x1c));
        assertEquals(target[1], out.getInt(0x20));

        assertThrows(IOException.class,
                () -> DalvikCachePluginPatcher.patchVdex(vdex, new int[]{0x11111111, expected[1]}, target));
        assertThrows(IOException.class,
                () -> DalvikCachePluginPatcher.patchVdex(vdex, new int[]{expected[0]}, new int[]{target[0]}));

        byte[] stripped = Arrays.copyOf(vdex, vdex.length);
        System.arraycopy("000\0".getBytes(StandardCharsets.US_ASCII), 0, stripped, 8, 4);
        assertThrows(IOException.class, () -> DalvikCachePluginPatcher.patchVdex(stripped, expected, target));
    }

    @Test
    public void patchesOat183DexFileChecksums() throws Exception {
        int[] expected = {0x49a93126, 0x8bd76d86};
        int[] target = {0x1e40ba75, 0x8b7cca62};

        byte[] odex = buildSyntheticOat183(
                new String[]{
                        SystemUiBarsController.TARGET_APK_PATH,
                        SystemUiBarsController.TARGET_APK_PATH + "!classes2.dex"
                },
                expected);

        byte[] patched = DalvikCachePluginPatcher.patchOdex(odex, expected, target);
        // Re-patching from target back to expected must succeed cleanly, proving both offsets matched.
        byte[] roundTrip = DalvikCachePluginPatcher.patchOdex(patched, target, expected);
        assertArrayEquals(odex, roundTrip);

        assertThrows(IOException.class,
                () -> DalvikCachePluginPatcher.patchOdex(odex, new int[]{0xdeadbeef, expected[1]}, target));
    }

    @Test
    public void detectsLocalPinnedFilesOnlyWhenMarkerAndStockCrcsMatch() throws Exception {
        File stockApk = tmp.newFile("stock.apk");
        byte[] dex1 = DalvikCachePluginPatcher.makeEmptyDex();
        byte[] dex2 = DalvikCachePluginPatcher.makeEmptyDex();
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(stockApk))) {
            zos.putNextEntry(new ZipEntry("classes.dex"));
            zos.write(dex1);
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("classes2.dex"));
            zos.write(dex2);
            zos.closeEntry();
        }
        int[] stockCrcs = DalvikCachePluginPatcher.readDexCrcs(stockApk);

        File dexFile = tmp.newFile("cached.dex");
        File vdexFile = tmp.newFile("cached.vdex");
        try (FileOutputStream out = new FileOutputStream(dexFile)) {
            out.write(new byte[0x1000]);
            out.write("oat\n183\0--dex-file=/data/local/tmp/atlas_dalvik_stage.apk\0"
                    .getBytes(StandardCharsets.US_ASCII));
        }
        byte[] vdex = new byte[64];
        System.arraycopy("vdex021\0".getBytes(StandardCharsets.US_ASCII), 0, vdex, 0, 8);
        System.arraycopy("002\0".getBytes(StandardCharsets.US_ASCII), 0, vdex, 8, 4);
        ByteBuffer.wrap(vdex).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x0c, 2)
                .putInt(0x1c, stockCrcs[0])
                .putInt(0x20, stockCrcs[1]);
        try (FileOutputStream out = new FileOutputStream(vdexFile)) {
            out.write(vdex);
        }

        assertTrue(DalvikCachePluginPatcher.isPinnedFiles(stockApk, dexFile, vdexFile));

        // Mismatched CRC (e.g., after an OTA updated the stock APK) must report not pinned.
        ByteBuffer.wrap(vdex).order(ByteOrder.LITTLE_ENDIAN).putInt(0x1c, stockCrcs[0] ^ 1);
        try (FileOutputStream out = new FileOutputStream(vdexFile)) {
            out.write(vdex);
        }
        org.junit.Assert.assertFalse(DalvikCachePluginPatcher.isPinnedFiles(stockApk, dexFile, vdexFile));

        // Stock dexopt output without Atlas marker must report not pinned even if CRCs match.
        ByteBuffer.wrap(vdex).order(ByteOrder.LITTLE_ENDIAN).putInt(0x1c, stockCrcs[0]);
        try (FileOutputStream out = new FileOutputStream(vdexFile)) {
            out.write(vdex);
        }
        try (FileOutputStream out = new FileOutputStream(dexFile)) {
            out.write("oat\n183\0--dex-file=oneOS_SystemUIPlugin.apk\0".getBytes(StandardCharsets.US_ASCII));
        }
        org.junit.Assert.assertFalse(DalvikCachePluginPatcher.isPinnedFiles(stockApk, dexFile, vdexFile));
    }

    private static byte[] buildSyntheticOat183(String[] locations, int[] crcs) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Simulated ELF header padding before oatdata at 0x1000
        out.write(new byte[0x1000]);
        byte[] oatHeader = new byte[0x80];
        System.arraycopy(new byte[]{'o', 'a', 't', '\n', '1', '8', '3', 0}, 0, oatHeader, 0, 8);
        ByteBuffer.wrap(oatHeader).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x14, locations.length)
                .putInt(0x18, oatHeader.length);
        out.write(oatHeader);

        for (int i = 0; i < locations.length; i++) {
            byte[] locBytes = locations[i].getBytes(StandardCharsets.UTF_8);
            ByteBuffer entry = ByteBuffer.allocate(4 + locBytes.length + 4 + 7 * 4)
                    .order(ByteOrder.LITTLE_ENDIAN);
            entry.putInt(locBytes.length);
            entry.put(locBytes);
            entry.putInt(crcs[i]);
            for (int f = 0; f < 7; f++) {
                entry.putInt(0x100 + f);
            }
            out.write(entry.array());
        }
        return out.toByteArray();
    }
}
