package com.mmwtl.atlaslauncher;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Pure-Java helper for Android 11 ART {@code /data/dalvik-cache/arm64/} plugin pinning:
 * reads the stock plugin APK's {@code classes*.dex} CRC32 checksums, builds a matching-count
 * multi-dex staging APK (padding with valid minimal empty DEX 035 files), and patches the
 * generated {@code .vdex} and {@code .odex} headers so ART loads the compiled custom plugin
 * directly from RW {@code /data/dalvik-cache/arm64/} without modifying RO partitions or using
 * {@code mount --bind}.
 */
final class DalvikCachePluginPatcher {
    static final String DALVIK_CACHE_ARM64_DIR = "/data/dalvik-cache/arm64";
    static final String STAGED_DEX2OAT_APK_NAME = "atlas_dalvik_stage.apk";

    private static final byte[] VDEX_MAGIC_021 = "vdex021\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] VDEX_DEX_SECTION_002 = "002\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] STAGED_MARKER_BYTES = STAGED_DEX2OAT_APK_NAME.getBytes(StandardCharsets.US_ASCII);
    private static final int LOCAL_PIN_SCAN_BYTES = 16 * 1024;
    private static final int VDEX_DEX_COUNT_OFFSET = 0x0c;
    private static final int VDEX_CHECKSUMS_OFFSET = 0x1c;

    private static final byte[] OAT_MAGIC_183 = {'o', 'a', 't', '\n', '1', '8', '3', 0};
    private static final int OAT_DEX_COUNT_OFFSET = 0x14;
    private static final int OAT_DEX_FILES_OFFSET = 0x18;
    // In ART oat 183, each OatDexFile entry has 7 uint32 fields after dex_file_location_checksum:
    // dex_file_offset, class_offsets, lookup_table, dex_layout_sections, method_bss, type_bss, string_bss.
    private static final int OAT183_POST_CHECKSUM_BYTES = 7 * 4;

    private static final int DEX_HEADER_SIZE = 0x70;
    private static final int DEX_ENDIAN_CONSTANT = 0x12345678;
    private static final int DEX_TYPE_HEADER_ITEM = 0x0000;
    private static final int DEX_TYPE_MAP_LIST = 0x1000;

    private DalvikCachePluginPatcher() {
    }

    static String dexEntryName(int index) {
        return index == 0 ? "classes.dex" : "classes" + (index + 1) + ".dex";
    }

    static String dalvikCacheDexPath(String targetApkPath) {
        return DALVIK_CACHE_ARM64_DIR + "/" + flattenPath(targetApkPath) + "@classes.dex";
    }

    static String dalvikCacheVdexPath(String targetApkPath) {
        return DALVIK_CACHE_ARM64_DIR + "/" + flattenPath(targetApkPath) + "@classes.vdex";
    }

    /**
     * Synchronously verifies from local filesystem reads (without ADB/Telnet or root) whether
     * Atlas's pinned {@code .dex}/{@code .vdex} files are present in {@code /data/dalvik-cache/arm64/}
     * and their {@code .vdex} checksums still match {@code targetApkPath} (so an OTA update
     * invalidating the cache is detected immediately).
     */
    static boolean isPinnedLocally(String targetApkPath) {
        if (targetApkPath == null || targetApkPath.isEmpty()) return false;
        try {
            return isPinnedFiles(
                    new File(targetApkPath),
                    new File(dalvikCacheDexPath(targetApkPath)),
                    new File(dalvikCacheVdexPath(targetApkPath)));
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static boolean isPinnedFiles(File stockApk, File dexFile, File vdexFile) {
        if (stockApk == null || dexFile == null || vdexFile == null) return false;
        if (!dexFile.isFile() || !vdexFile.isFile() || !stockApk.isFile()) return false;
        try {
            byte[] dexHead = readPrefix(dexFile, LOCAL_PIN_SCAN_BYTES);
            if (indexOf(dexHead, STAGED_MARKER_BYTES, dexHead.length - STAGED_MARKER_BYTES.length) < 0) {
                return false;
            }
            int[] stockCrcs = readDexCrcs(stockApk);
            int vdexNeeded = VDEX_CHECKSUMS_OFFSET + stockCrcs.length * 4;
            byte[] vdexHead = readPrefix(vdexFile, vdexNeeded);
            if (vdexHead.length < vdexNeeded) return false;
            if (!matchesAt(vdexHead, 0, VDEX_MAGIC_021) || !matchesAt(vdexHead, 8, VDEX_DEX_SECTION_002)) {
                return false;
            }
            if (readIntLe(vdexHead, VDEX_DEX_COUNT_OFFSET) != stockCrcs.length) return false;
            for (int i = 0; i < stockCrcs.length; i++) {
                if (readIntLe(vdexHead, VDEX_CHECKSUMS_OFFSET + i * 4) != stockCrcs[i]) {
                    return false;
                }
            }
            return true;
        } catch (IOException | SecurityException ignored) {
            return false;
        }
    }

    private static byte[] readPrefix(File file, int maxBytes) throws IOException {
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[maxBytes];
            int total = 0;
            while (total < maxBytes) {
                int read = in.read(buf, total, maxBytes - total);
                if (read < 0) break;
                total += read;
            }
            return total == maxBytes ? buf : Arrays.copyOf(buf, total);
        }
    }

    private static String flattenPath(String path) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("Пустой путь APK");
        }
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        return trimmed.replace('/', '@');
    }

    /**
     * Reads the ZIP CRC32 checksums of {@code classes.dex}, {@code classes2.dex}, ... from
     * {@code apkFile} in ART multi-dex order.
     */
    static int[] readDexCrcs(File apkFile) throws IOException {
        if (apkFile == null || !apkFile.isFile()) {
            throw new IOException("Не найден APK плагина: " + apkFile);
        }
        List<Integer> crcs = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apkFile)) {
            for (int i = 0; ; i++) {
                ZipEntry entry = zip.getEntry(dexEntryName(i));
                if (entry == null) break;
                long crc = entry.getCrc();
                if (crc < 0) {
                    crc = crc32(readAll(zip.getInputStream(entry)));
                }
                crcs.add((int) crc);
            }
        }
        if (crcs.isEmpty()) {
            throw new IOException("В APK нет classes.dex: " + apkFile);
        }
        int[] out = new int[crcs.size()];
        for (int i = 0; i < crcs.size(); i++) {
            out[i] = crcs.get(i);
        }
        return out;
    }

    /**
     * Builds an uncompressed staging APK containing all {@code classes*.dex} from {@code pluginApk},
     * padded with valid minimal empty DEX 035 files to match {@code targetDexCount}, and returns
     * the resulting CRC32 checksums of every dex entry in the staged APK.
     */
    static int[] buildStagedMultiDexApk(File pluginApk, int targetDexCount, File outputApk) throws IOException {
        if (targetDexCount < 1) {
            throw new IllegalArgumentException("Invalid targetDexCount: " + targetDexCount);
        }
        List<byte[]> dexPayloads = new ArrayList<>();
        try (ZipFile zip = new ZipFile(pluginApk)) {
            for (int i = 0; ; i++) {
                ZipEntry entry = zip.getEntry(dexEntryName(i));
                if (entry == null) break;
                dexPayloads.add(readAll(zip.getInputStream(entry)));
            }
        }
        if (dexPayloads.isEmpty()) {
            throw new IOException("В плагине Atlas отсутствует classes.dex");
        }
        if (dexPayloads.size() > targetDexCount) {
            throw new IOException("В плагине Atlas больше dex-файлов (" + dexPayloads.size()
                    + "), чем в штатном APK (" + targetDexCount + ")");
        }
        byte[] emptyDex = dexPayloads.size() < targetDexCount ? makeEmptyDex() : null;
        while (dexPayloads.size() < targetDexCount) {
            dexPayloads.add(emptyDex);
        }

        int[] stagedCrcs = new int[targetDexCount];
        File tmpFile = new File(outputApk.getParentFile(), outputApk.getName() + ".tmp");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tmpFile))) {
            for (int i = 0; i < targetDexCount; i++) {
                byte[] dex = dexPayloads.get(i);
                long crc = crc32(dex);
                stagedCrcs[i] = (int) crc;
                ZipEntry entry = new ZipEntry(dexEntryName(i));
                entry.setMethod(ZipEntry.STORED);
                entry.setSize(dex.length);
                entry.setCompressedSize(dex.length);
                entry.setCrc(crc);
                zos.putNextEntry(entry);
                zos.write(dex);
                zos.closeEntry();
            }
        }
        if (outputApk.exists() && !outputApk.delete()) {
            // Best effort cleanup before rename.
        }
        if (!tmpFile.renameTo(outputApk)) {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
            throw new IOException("Не удалось подготовить " + outputApk.getName());
        }
        return stagedCrcs;
    }

    /**
     * Constructs a spec-compliant 140-byte empty DEX 035 file (header + 2-entry map_list) with
     * valid SHA-1 signature and Adler-32 checksum.
     */
    static byte[] makeEmptyDex() {
        byte[] mapList = new byte[4 + 2 * 12];
        writeIntLe(mapList, 0, 2);
        writeShortLe(mapList, 4, DEX_TYPE_HEADER_ITEM);
        writeShortLe(mapList, 6, 0);
        writeIntLe(mapList, 8, 1);
        writeIntLe(mapList, 12, 0);
        writeShortLe(mapList, 16, DEX_TYPE_MAP_LIST);
        writeShortLe(mapList, 18, 0);
        writeIntLe(mapList, 20, 1);
        writeIntLe(mapList, 24, DEX_HEADER_SIZE);

        int fileSize = DEX_HEADER_SIZE + mapList.length;
        byte[] dex = new byte[fileSize];
        byte[] magic = {'d', 'e', 'x', '\n', '0', '3', '5', 0};
        System.arraycopy(magic, 0, dex, 0, magic.length);
        writeIntLe(dex, 0x20, fileSize);
        writeIntLe(dex, 0x24, DEX_HEADER_SIZE);
        writeIntLe(dex, 0x28, DEX_ENDIAN_CONSTANT);
        writeIntLe(dex, 0x34, DEX_HEADER_SIZE); // map_off
        writeIntLe(dex, 0x68, mapList.length);  // data_size
        writeIntLe(dex, 0x6c, DEX_HEADER_SIZE); // data_off
        System.arraycopy(mapList, 0, dex, DEX_HEADER_SIZE, mapList.length);

        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update(dex, 32, dex.length - 32);
            byte[] digest = sha1.digest();
            System.arraycopy(digest, 0, dex, 12, digest.length);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
        Adler32 adler = new Adler32();
        adler.update(dex, 12, dex.length - 12);
        writeIntLe(dex, 8, (int) adler.getValue());
        return dex;
    }

    /**
     * Patches the {@code location_checksums[]} table in an Android 11 {@code vdex021/002} file
     * from {@code expectedCrcs} to {@code targetCrcs}.
     */
    static byte[] patchVdex(byte[] original, int[] expectedCrcs, int[] targetCrcs) throws IOException {
        validateCrcArrays(expectedCrcs, targetCrcs);
        int needed = VDEX_CHECKSUMS_OFFSET + expectedCrcs.length * 4;
        if (original == null || original.length < needed) {
            throw new IOException("Файл vdex повреждён или слишком мал");
        }
        if (!matchesAt(original, 0, VDEX_MAGIC_021)) {
            throw new IOException("Неподдерживаемая версия vdex (ожидается vdex021)");
        }
        if (!matchesAt(original, 8, VDEX_DEX_SECTION_002)) {
            throw new IOException("В vdex отсутствует встроенная dex-секция (002)");
        }
        int dexCount = readIntLe(original, VDEX_DEX_COUNT_OFFSET);
        if (dexCount != expectedCrcs.length) {
            throw new IOException("Несовпадение числа dex в vdex: " + dexCount + " != " + expectedCrcs.length);
        }
        byte[] patched = Arrays.copyOf(original, original.length);
        for (int i = 0; i < dexCount; i++) {
            int off = VDEX_CHECKSUMS_OFFSET + i * 4;
            int actual = readIntLe(patched, off);
            if (actual != expectedCrcs[i]) {
                throw new IOException("Неожиданный CRC32 в vdex[" + i + "]: 0x"
                        + Integer.toHexString(actual));
            }
            writeIntLe(patched, off, targetCrcs[i]);
        }
        return patched;
    }

    /**
     * Patches the {@code OatDexFile.dex_file_location_checksum} entries in an Android 11
     * {@code oat 183} ELF file from {@code expectedCrcs} to {@code targetCrcs}.
     */
    static byte[] patchOdex(byte[] original, int[] expectedCrcs, int[] targetCrcs) throws IOException {
        validateCrcArrays(expectedCrcs, targetCrcs);
        if (original == null || original.length < 0x100) {
            throw new IOException("Файл odex повреждён или слишком мал");
        }
        int searchLimit = Math.min(original.length - OAT_MAGIC_183.length, 64 * 1024);
        int oatOff = indexOf(original, OAT_MAGIC_183, searchLimit);
        if (oatOff < 0) {
            throw new IOException("Не найден заголовок oat 183 в odex");
        }
        if (oatOff + OAT_DEX_FILES_OFFSET + 4 > original.length) {
            throw new IOException("Неполный заголовок oat 183");
        }
        int dexCount = readIntLe(original, oatOff + OAT_DEX_COUNT_OFFSET);
        if (dexCount != expectedCrcs.length) {
            throw new IOException("Несовпадение числа dex в odex: " + dexCount + " != " + expectedCrcs.length);
        }
        int dexFilesRel = readIntLe(original, oatOff + OAT_DEX_FILES_OFFSET);
        long posLong = (long) oatOff + (dexFilesRel & 0xFFFFFFFFL);
        if (posLong < oatOff || posLong >= original.length) {
            throw new IOException("Некорректное смещение OatDexFiles в odex: 0x" + Integer.toHexString(dexFilesRel));
        }

        byte[] patched = Arrays.copyOf(original, original.length);
        int pos = (int) posLong;
        for (int i = 0; i < dexCount; i++) {
            if (pos + 4 > patched.length) {
                throw new IOException("Обрыв таблицы OatDexFiles на записи " + i);
            }
            int locLen = readIntLe(patched, pos);
            pos += 4;
            if (locLen <= 0 || locLen > 4096 || pos + locLen + 4 > patched.length) {
                throw new IOException("Некорректная длина пути в OatDexFiles[" + i + "]: " + locLen);
            }
            pos += locLen;
            int actual = readIntLe(patched, pos);
            if (actual != expectedCrcs[i]) {
                throw new IOException("Неожиданный CRC32 в odex[" + i + "]: 0x"
                        + Integer.toHexString(actual));
            }
            writeIntLe(patched, pos, targetCrcs[i]);
            pos += 4;
            if (i + 1 < dexCount) {
                if (pos + OAT183_POST_CHECKSUM_BYTES > patched.length) {
                    throw new IOException("Обрыв записи OatDexFiles[" + i + "]");
                }
                pos += OAT183_POST_CHECKSUM_BYTES;
            }
        }
        return patched;
    }

    private static void validateCrcArrays(int[] expectedCrcs, int[] targetCrcs) throws IOException {
        if (expectedCrcs == null || targetCrcs == null || expectedCrcs.length == 0
                || expectedCrcs.length != targetCrcs.length) {
            throw new IOException("Некорректные массивы контрольных сумм dex");
        }
    }

    private static long crc32(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16 * 1024];
            int read;
            while ((read = stream.read(buf)) >= 0) {
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static boolean matchesAt(byte[] data, int offset, byte[] pattern) {
        if (offset < 0 || offset + pattern.length > data.length) return false;
        for (int i = 0; i < pattern.length; i++) {
            if (data[offset + i] != pattern[i]) return false;
        }
        return true;
    }

    private static int indexOf(byte[] data, byte[] pattern, int maxStart) {
        for (int i = 0; i <= maxStart; i++) {
            if (matchesAt(data, i, pattern)) return i;
        }
        return -1;
    }

    private static int readIntLe(byte[] buf, int off) {
        return (buf[off] & 0xFF)
                | ((buf[off + 1] & 0xFF) << 8)
                | ((buf[off + 2] & 0xFF) << 16)
                | ((buf[off + 3] & 0xFF) << 24);
    }

    private static void writeIntLe(byte[] buf, int off, int value) {
        buf[off] = (byte) (value & 0xFF);
        buf[off + 1] = (byte) ((value >>> 8) & 0xFF);
        buf[off + 2] = (byte) ((value >>> 16) & 0xFF);
        buf[off + 3] = (byte) ((value >>> 24) & 0xFF);
    }

    private static void writeShortLe(byte[] buf, int off, int value) {
        buf[off] = (byte) (value & 0xFF);
        buf[off + 1] = (byte) ((value >>> 8) & 0xFF);
    }
}
