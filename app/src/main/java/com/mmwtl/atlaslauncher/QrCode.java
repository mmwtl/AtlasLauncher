package com.mmwtl.atlaslauncher;

import android.graphics.Bitmap;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Minimal ISO/IEC 18004 QR Code encoder (Byte mode, versions 1-20, ECC level M)
 * with zero external dependencies. Used to display shareable theme codes on the head unit
 * so they can be scanned with a phone.
 */
final class QrCode {
    private static final int MIN_VERSION = 1;
    private static final int MAX_VERSION = 20;

    // ECC level M (15% recovery): format bits = 00 (index 0 in ISO table: L=1, M=0, Q=3, H=2).
    private static final int ECC_FORMAT_BITS_M = 0;

    // Number of ECC codewords per block for ECC level M, indexed by version (1..20).
    private static final int[] ECC_CODEWORDS_PER_BLOCK_M = {
            -1,
            10, 16, 26, 18, 24, 16, 18, 22, 22, 26,
            30, 22, 22, 24, 24, 28, 28, 26, 26, 26
    };

    // Number of error correction blocks for ECC level M, indexed by version (1..20).
    private static final int[] NUM_ERROR_CORRECTION_BLOCKS_M = {
            -1,
            1, 1, 1, 2, 2, 4, 4, 4, 5, 5,
            5, 8, 9, 9, 10, 10, 11, 13, 14, 16
    };

    final int version;
    final int size;
    private final boolean[][] modules;
    private final boolean[][] isFunction;

    private QrCode(int version, byte[] dataCodewords) {
        this.version = version;
        this.size = version * 4 + 17;
        this.modules = new boolean[size][size];
        this.isFunction = new boolean[size][size];

        drawFunctionPatterns();
        byte[] allCodewords = addEccAndInterleave(dataCodewords);
        drawCodewords(allCodewords);

        int bestMask = 0;
        int minPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(mask);
            drawFormatBits(mask);
            int penalty = getPenaltyScore();
            if (penalty < minPenalty) {
                bestMask = mask;
                minPenalty = penalty;
            }
            applyMask(mask);
        }
        applyMask(bestMask);
        drawFormatBits(bestMask);
    }

    /** Encodes a UTF-8 string into a QR code at ECC level M. */
    static QrCode encodeText(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int version = -1;
        for (int v = MIN_VERSION; v <= MAX_VERSION; v++) {
            int countBits = v <= 9 ? 8 : 16;
            int neededBits = 4 + countBits + bytes.length * 8;
            if (neededBits <= getNumDataCodewords(v) * 8) {
                version = v;
                break;
            }
        }
        if (version == -1) {
            throw new IllegalArgumentException("Data too long for QR code: " + bytes.length + " bytes");
        }

        int dataCapacityBits = getNumDataCodewords(version) * 8;
        BitBuffer bb = new BitBuffer();
        bb.appendBits(0b0100, 4); // Byte mode
        bb.appendBits(bytes.length, version <= 9 ? 8 : 16);
        for (byte b : bytes) {
            bb.appendBits(b & 0xFF, 8);
        }
        bb.appendBits(0, Math.min(4, dataCapacityBits - bb.length));
        bb.appendBits(0, (8 - bb.length % 8) % 8);
        for (int padByte = 0xEC; bb.length < dataCapacityBits; padByte ^= 0xEC ^ 0x11) {
            bb.appendBits(padByte, 8);
        }

        byte[] dataCodewords = new byte[dataCapacityBits / 8];
        for (int i = 0; i < bb.length; i++) {
            if (bb.getBit(i)) {
                dataCodewords[i >>> 3] |= (byte) (1 << (7 - (i & 7)));
            }
        }
        return new QrCode(version, dataCodewords);
    }

    boolean getModule(int x, int y) {
        return x >= 0 && x < size && y >= 0 && y < size && modules[y][x];
    }

    /** Renders the QR code into an ARGB_8888 Bitmap with a white quiet zone. */
    Bitmap toBitmap(int scalePx, int borderModules) {
        int scale = Math.max(1, scalePx);
        int border = Math.max(0, borderModules);
        int imgSize = (size + border * 2) * scale;
        int[] pixels = new int[imgSize * imgSize];
        Arrays.fill(pixels, 0xFFFFFFFF);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!modules[y][x]) continue;
                int pxStart = (x + border) * scale;
                int pyStart = (y + border) * scale;
                for (int dy = 0; dy < scale; dy++) {
                    int rowOffset = (pyStart + dy) * imgSize + pxStart;
                    Arrays.fill(pixels, rowOffset, rowOffset + scale, 0xFF000000);
                }
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(imgSize, imgSize, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, imgSize, 0, 0, imgSize, imgSize);
        return bitmap;
    }

    // ---- Function patterns ----

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) {
            setFunctionModule(6, i, i % 2 == 0);
            setFunctionModule(i, 6, i % 2 == 0);
        }
        drawFinderPattern(3, 3);
        drawFinderPattern(size - 4, 3);
        drawFinderPattern(3, size - 4);

        int[] alignPos = getAlignmentPatternPositions(version);
        int numAlign = alignPos.length;
        for (int i = 0; i < numAlign; i++) {
            for (int j = 0; j < numAlign; j++) {
                if (!((i == 0 && j == 0) || (i == 0 && j == numAlign - 1) || (i == numAlign - 1 && j == 0))) {
                    drawAlignmentPattern(alignPos[i], alignPos[j]);
                }
            }
        }

        drawFormatBits(0);
        drawVersion();
    }

    private void drawFinderPattern(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                int xx = cx + dx;
                int yy = cy + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) {
                    setFunctionModule(xx, yy, dist != 2 && dist != 4);
                }
            }
        }
    }

    private void drawAlignmentPattern(int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setFunctionModule(cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private void drawFormatBits(int mask) {
        int data = (ECC_FORMAT_BITS_M << 3) | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;

        for (int i = 0; i <= 5; i++) setFunctionModule(8, i, getBit(bits, i));
        setFunctionModule(8, 7, getBit(bits, 6));
        setFunctionModule(8, 8, getBit(bits, 7));
        setFunctionModule(7, 8, getBit(bits, 8));
        for (int i = 9; i < 15; i++) setFunctionModule(14 - i, 8, getBit(bits, i));

        for (int i = 0; i < 8; i++) setFunctionModule(size - 1 - i, 8, getBit(bits, i));
        for (int i = 8; i < 15; i++) setFunctionModule(8, size - 15 + i, getBit(bits, i));
        setFunctionModule(8, size - 8, true); // Dark module
    }

    private void drawVersion() {
        if (version < 7) return;
        int rem = version;
        for (int i = 0; i < 12; i++) {
            rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        }
        int bits = (version << 12) | rem;
        for (int i = 0; i < 18; i++) {
            boolean bit = getBit(bits, i);
            int a = size - 11 + i % 3;
            int b = i / 3;
            setFunctionModule(a, b, bit);
            setFunctionModule(b, a, bit);
        }
    }

    private void setFunctionModule(int x, int y, boolean isDark) {
        modules[y][x] = isDark;
        isFunction[y][x] = true;
    }

    // ---- Reed-Solomon ECC & Interleaving ----

    private byte[] addEccAndInterleave(byte[] data) {
        int numBlocks = NUM_ERROR_CORRECTION_BLOCKS_M[version];
        int blockEccLen = ECC_CODEWORDS_PER_BLOCK_M[version];
        int rawCodewords = getNumRawDataModules(version) / 8;
        int numShortBlocks = numBlocks - rawCodewords % numBlocks;
        int shortBlockLen = rawCodewords / numBlocks;

        byte[][] blocks = new byte[numBlocks][];
        byte[] rsDiv = reedSolomonComputeDivisor(blockEccLen);
        for (int i = 0, k = 0; i < numBlocks; i++) {
            byte[] dat = Arrays.copyOfRange(data, k, k + shortBlockLen - blockEccLen + (i < numShortBlocks ? 0 : 1));
            k += dat.length;
            byte[] ecc = reedSolomonComputeRemainder(dat, rsDiv);
            if (i < numShortBlocks) {
                dat = Arrays.copyOf(dat, shortBlockLen - blockEccLen + 1);
            }
            byte[] block = Arrays.copyOf(dat, dat.length + ecc.length);
            System.arraycopy(ecc, 0, block, dat.length, ecc.length);
            blocks[i] = block;
        }

        byte[] result = new byte[rawCodewords];
        for (int i = 0, k = 0; i < blocks[0].length; i++) {
            for (int j = 0; j < blocks.length; j++) {
                if (i != shortBlockLen - blockEccLen || j >= numShortBlocks) {
                    result[k++] = blocks[j][i];
                }
            }
        }
        return result;
    }

    private static byte[] reedSolomonComputeDivisor(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < result.length; j++) {
                result[j] = (byte) reedSolomonMultiply(result[j] & 0xFF, root);
                if (j + 1 < result.length) {
                    result[j] ^= result[j + 1];
                }
            }
            root = reedSolomonMultiply(root, 0x02);
        }
        return result;
    }

    private static byte[] reedSolomonComputeRemainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++) {
                result[i] ^= (byte) reedSolomonMultiply(divisor[i] & 0xFF, factor);
            }
        }
        return result;
    }

    private static int reedSolomonMultiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    // ---- Placement & Masking ----

    private void drawCodewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!isFunction[y][x] && i < data.length * 8) {
                        modules[y][x] = getBit(data[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (isFunction[y][x]) continue;
                boolean invert;
                switch (mask) {
                    case 0: invert = (x + y) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (x + y) % 3 == 0; break;
                    case 4: invert = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: invert = (x * y) % 2 + (x * y) % 3 == 0; break;
                    case 6: invert = ((x * y) % 2 + (x * y) % 3) % 2 == 0; break;
                    default: invert = ((x + y) % 2 + (x * y) % 3) % 2 == 0; break;
                }
                modules[y][x] ^= invert;
            }
        }
    }

    private int getPenaltyScore() {
        int result = 0;

        // Adjacent modules in row having same color, and finder-like patterns.
        for (int y = 0; y < size; y++) {
            boolean runColor = false;
            int runX = 0;
            int[] runHistory = new int[7];
            for (int x = 0; x < size; x++) {
                if (modules[y][x] == runColor) {
                    runX++;
                    if (runX == 5) result += 3;
                    else if (runX > 5) result++;
                } else {
                    finderPenaltyAddHistory(runX, runHistory);
                    if (!runColor) result += finderPenaltyCountPatterns(runHistory) * 40;
                    runColor = modules[y][x];
                    runX = 1;
                }
            }
            result += finderPenaltyTerminateAndCount(runColor, runX, runHistory) * 40;
        }

        // Adjacent modules in column having same color, and finder-like patterns.
        for (int x = 0; x < size; x++) {
            boolean runColor = false;
            int runY = 0;
            int[] runHistory = new int[7];
            for (int y = 0; y < size; y++) {
                if (modules[y][x] == runColor) {
                    runY++;
                    if (runY == 5) result += 3;
                    else if (runY > 5) result++;
                } else {
                    finderPenaltyAddHistory(runY, runHistory);
                    if (!runColor) result += finderPenaltyCountPatterns(runHistory) * 40;
                    runColor = modules[y][x];
                    runY = 1;
                }
            }
            result += finderPenaltyTerminateAndCount(runColor, runY, runHistory) * 40;
        }

        // 2x2 blocks of modules having same color.
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean color = modules[y][x];
                if (color == modules[y][x + 1] && color == modules[y + 1][x] && color == modules[y + 1][x + 1]) {
                    result += 3;
                }
            }
        }

        // Balance of dark and light modules.
        int dark = 0;
        for (boolean[] row : modules) {
            for (boolean color : row) {
                if (color) dark++;
            }
        }
        int total = size * size;
        int k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1;
        result += Math.max(0, k) * 10;
        return result;
    }

    private int finderPenaltyCountPatterns(int[] runHistory) {
        int n = runHistory[1];
        boolean core = n > 0 && runHistory[2] == n && runHistory[3] == n * 3
                && runHistory[4] == n && runHistory[5] == n;
        return (core && runHistory[0] >= n * 4 && runHistory[6] >= n ? 1 : 0)
                + (core && runHistory[6] >= n * 4 && runHistory[0] >= n ? 1 : 0);
    }

    private int finderPenaltyTerminateAndCount(boolean currentRunColor, int currentRunLength, int[] runHistory) {
        if (currentRunColor) {
            finderPenaltyAddHistory(currentRunLength, runHistory);
            currentRunLength = 0;
        }
        currentRunLength += size;
        finderPenaltyAddHistory(currentRunLength, runHistory);
        return finderPenaltyCountPatterns(runHistory);
    }

    private void finderPenaltyAddHistory(int currentRunLength, int[] runHistory) {
        if (runHistory[0] == 0) currentRunLength += size;
        System.arraycopy(runHistory, 0, runHistory, 1, runHistory.length - 1);
        runHistory[0] = currentRunLength;
    }

    // ---- Capacity & geometry helpers ----

    static int getNumRawDataModules(int ver) {
        int result = (16 * ver + 128) * ver + 64;
        if (ver >= 2) {
            int numAlign = ver / 7 + 2;
            result -= (25 * numAlign - 10) * numAlign - 55;
            if (ver >= 7) {
                result -= 36;
            }
        }
        return result;
    }

    static int getNumDataCodewords(int ver) {
        return getNumRawDataModules(ver) / 8
                - ECC_CODEWORDS_PER_BLOCK_M[ver] * NUM_ERROR_CORRECTION_BLOCKS_M[ver];
    }

    static int[] getAlignmentPatternPositions(int ver) {
        if (ver == 1) return new int[0];
        int numAlign = ver / 7 + 2;
        int step = (ver == 32) ? 26 : (ver * 4 + numAlign * 2 + 1) / (numAlign * 2 - 2) * 2;
        int[] result = new int[numAlign];
        result[0] = 6;
        for (int i = result.length - 1, pos = ver * 4 + 10; i >= 1; i--, pos -= step) {
            result[i] = pos;
        }
        return result;
    }

    private static boolean getBit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }

    private static final class BitBuffer {
        private int[] words = new int[16];
        int length;

        void appendBits(int val, int len) {
            for (int i = len - 1; i >= 0; i--) {
                int wordIdx = length >>> 5;
                if (wordIdx >= words.length) {
                    words = Arrays.copyOf(words, words.length * 2);
                }
                if (((val >>> i) & 1) != 0) {
                    words[wordIdx] |= 1 << (length & 31);
                }
                length++;
            }
        }

        boolean getBit(int index) {
            return ((words[index >>> 5] >>> (index & 31)) & 1) != 0;
        }
    }
}
