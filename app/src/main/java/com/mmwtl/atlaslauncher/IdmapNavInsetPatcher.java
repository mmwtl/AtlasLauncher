package com.mmwtl.atlaslauncher;

import java.io.IOException;
import java.util.Arrays;

/**
 * Pure-Java parser and patcher for Android 11 {@code idmap2} v4 binary files stored in
 * {@code /data/resource-cache/}. Patches {@code navigation_bar_height} and
 * {@code navigation_bar_height_landscape} entries in-place to a fixed {@code dp} dimension without
 * modifying any read-only system/product/vendor partitions.
 */
final class IdmapNavInsetPatcher {
    /** Little-endian {@code "IDMP"} header magic. */
    static final int MAGIC_IDMP = 0x504d4449;
    static final int VERSION_V4 = 4;
    /** {@code android.util.TypedValue.TYPE_DIMENSION}. */
    static final int TYPE_DIMENSION = 0x05;
    /** {@code android.util.TypedValue.COMPLEX_UNIT_DIP} with radix 0 (23p0 integer mantissa). */
    static final int COMPLEX_UNIT_DIP = 0x01;

    static final int DEFAULT_NAV_BAR_HEIGHT_ID = 0x010501c0;
    static final int DEFAULT_NAV_BAR_HEIGHT_LANDSCAPE_ID = 0x010501c2;
    static final int DEFAULT_STATUS_BAR_HEIGHT_ID = 0x0105025a;
    static final int DEFAULT_STATUS_BAR_HEIGHT_LANDSCAPE_ID = 0x0105025b;
    static final int DEFAULT_STATUS_BAR_HEIGHT_PORTRAIT_ID = 0x0105025c;

    // Header layout: magic(4) + version(4) + target_crc(4) + overlay_crc(4) + policies(4)
    // + enforce_overlayable(1) + target_path(256) + overlay_path(256) + debug_info_len(4) = 537 bytes.
    private static final int DEBUG_LEN_OFFSET = 533;
    private static final int FIXED_HEADER_SIZE = 537;
    // Data header: target_pkg_id(1) + overlay_pkg_id(1) + target_entry_count(4)
    // + overlay_entry_count(4) + string_pool_index_offset(4) + string_pool_byte_length(4) = 18 bytes.
    private static final int DATA_HEADER_SIZE = 18;
    // Each target entry: target_id(4) + data_type(1) + data_value(4) = 9 bytes.
    private static final int TARGET_ENTRY_SIZE = 9;
    private static final int MAX_DP_VALUE = 0x7FFFFF;

    private IdmapNavInsetPatcher() {
    }

    static int encodeDipDimension(int dp) {
        if (dp < 0 || dp > MAX_DP_VALUE) {
            throw new IllegalArgumentException("Invalid dp value: " + dp);
        }
        return (dp << 8) | COMPLEX_UNIT_DIP;
    }

    static int decodeDipDimension(int dataType, int dataValue) {
        if ((dataType & 0xFF) != TYPE_DIMENSION) return -1;
        if ((dataValue & 0x3F) != COMPLEX_UNIT_DIP) return -1;
        return dataValue >>> 8;
    }

    /**
     * Returns a copy of {@code original} with {@code navHeightResId} (and optionally
     * {@code navHeightLandscapeResId}) patched to {@code heightDp} dp.
     */
    static byte[] patchNavBarHeightDp(byte[] original, int navHeightResId, int navHeightLandscapeResId,
                                      int heightDp) throws IOException {
        int id = navHeightResId != 0 ? navHeightResId : DEFAULT_NAV_BAR_HEIGHT_ID;
        byte[] patched = patchDimensDp(original, new int[]{id, navHeightLandscapeResId}, heightDp);
        if (readNavBarHeightDp(patched, id) != heightDp) {
            throw new IOException("В idmap нет высоты нижнего бара для портретного экрана");
        }
        return patched;
    }

    /**
     * Returns a copy of {@code original} with every non-zero entry in {@code resIds} patched to
     * {@code heightDp} dp. Fails if none of the requested resource IDs exist in the idmap.
     */
    static byte[] patchDimensDp(byte[] original, int[] resIds, int heightDp) throws IOException {
        TableBounds bounds = parseBounds(original);
        int encoded = encodeDipDimension(heightDp);
        byte[] patched = Arrays.copyOf(original, original.length);
        int patchedCount = 0;

        for (int i = 0; i < bounds.targetEntryCount; i++) {
            int offset = bounds.entriesStart + i * TARGET_ENTRY_SIZE;
            int targetId = readIntLe(patched, offset);
            if (matchesAny(targetId, resIds)) {
                patched[offset + 4] = (byte) TYPE_DIMENSION;
                writeIntLe(patched, offset + 5, encoded);
                patchedCount++;
            }
        }
        if (patchedCount == 0) {
            throw new IOException("Запрошенные ресурсы высоты не найдены в idmap");
        }
        return patched;
    }

    private static boolean matchesAny(int targetId, int[] resIds) {
        if (resIds == null) return false;
        for (int id : resIds) {
            if (id != 0 && id == targetId) return true;
        }
        return false;
    }

    /**
     * Reads the patched {@code dp} value of {@code navHeightResId} from an {@code idmap2} v4 file,
     * or returns {@code -1} if that entry is still a resource reference (unpatched) or absent.
     */
    static int readNavBarHeightDp(byte[] data, int navHeightResId) throws IOException {
        TableBounds bounds = parseBounds(data);
        if (navHeightResId == 0) {
            navHeightResId = DEFAULT_NAV_BAR_HEIGHT_ID;
        }
        for (int i = 0; i < bounds.targetEntryCount; i++) {
            int offset = bounds.entriesStart + i * TARGET_ENTRY_SIZE;
            int targetId = readIntLe(data, offset);
            if (targetId == navHeightResId) {
                int dataType = data[offset + 4] & 0xFF;
                int dataValue = readIntLe(data, offset + 5);
                return decodeDipDimension(dataType, dataValue);
            }
        }
        return -1;
    }

    private static TableBounds parseBounds(byte[] data) throws IOException {
        if (data == null || data.length < FIXED_HEADER_SIZE) {
            throw new IOException("Файл idmap повреждён или слишком мал");
        }
        int magic = readIntLe(data, 0);
        if (magic != MAGIC_IDMP) {
            throw new IOException("Неподдерживаемая сигнатура idmap: 0x" + Integer.toHexString(magic));
        }
        int version = readIntLe(data, 4);
        if (version != VERSION_V4) {
            throw new IOException("Неподдерживаемая версия idmap: " + version);
        }
        int debugLen = readIntLe(data, DEBUG_LEN_OFFSET);
        if (debugLen < 0 || debugLen > data.length - FIXED_HEADER_SIZE) {
            throw new IOException("Некорректная длина debug_info в idmap: " + debugLen);
        }
        int dataHeaderStart = FIXED_HEADER_SIZE + debugLen;
        if (dataHeaderStart + DATA_HEADER_SIZE > data.length) {
            throw new IOException("Неполный заголовок таблицы idmap");
        }
        int targetEntryCount = readIntLe(data, dataHeaderStart + 2);
        int entriesStart = dataHeaderStart + DATA_HEADER_SIZE;
        long entriesEnd = entriesStart + (long) targetEntryCount * TARGET_ENTRY_SIZE;
        if (targetEntryCount < 0 || entriesEnd > data.length) {
            throw new IOException("Некорректное число записей в idmap: " + targetEntryCount);
        }
        return new TableBounds(entriesStart, targetEntryCount);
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

    private static final class TableBounds {
        final int entriesStart;
        final int targetEntryCount;

        TableBounds(int entriesStart, int targetEntryCount) {
            this.entriesStart = entriesStart;
            this.targetEntryCount = targetEntryCount;
        }
    }
}
