package com.nuvio.tv.islamic;

import android.graphics.Bitmap;

import java.nio.charset.StandardCharsets;

/**
 * Pure-Java ISO-18004 QR Code encoder (Byte mode, Error Correction Level L, Versions 1..6).
 * Requires zero external dependencies (no ZXing JAR needed) so the APK stays tiny and offline-buildable.
 */
public final class QrMatrix {
    // Version capacity (bytes) and EC codewords for EC level L (single block for V1..V5, 2 blocks for V6)
    // V1: 19 data, 7 ecc (21x21)
    // V2: 34 data, 10 ecc (25x25)
    // V3: 55 data, 15 ecc (29x29)
    // V4: 80 data, 20 ecc (33x33)
    // V5: 108 data, 26 ecc (37x37)
    // Capacity in Byte mode (accounting for 4-bit mode + 8-bit length = 12 bits):
    private static final int[] DATA_CODEWORDS = {0, 19, 34, 55, 80, 108};
    private static final int[] ECC_CODEWORDS = {0, 7, 10, 15, 20, 26};
    private static final int[][] ALIGN_CENTERS = {
            {},
            {},
            {6, 18},
            {6, 22},
            {6, 26},
            {6, 30}
    };
    private static final int[] GF_EXP = new int[512];
    private static final int[] GF_LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            GF_EXP[i] = x;
            GF_LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) x ^= 0x11d;
        }
        for (int i = 255; i < 512; i++) GF_EXP[i] = GF_EXP[i - 255];
    }

    public final int size;
    public final boolean[][] modules;

    private QrMatrix(int size, boolean[][] modules) {
        this.size = size;
        this.modules = modules;
    }

    public static QrMatrix encode(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        int version = 1;
        while (version <= 5 && raw.length + 2 > DATA_CODEWORDS[version]) version++;
        if (version > 5) throw new IllegalArgumentException("QR text too long: " + raw.length + " bytes");

        int dataCap = DATA_CODEWORDS[version];
        int eccCap = ECC_CODEWORDS[version];
        byte[] data = encodeDataBytes(raw, dataCap);
        byte[] ecc = computeEcc(data, eccCap);

        byte[] all = new byte[data.length + ecc.length];
        System.arraycopy(data, 0, all, 0, data.length);
        System.arraycopy(ecc, 0, all, data.length, ecc.length);

        int size = 17 + 4 * version;
        boolean[][] isFn = new boolean[size][size];
        boolean[][] base = new boolean[size][size];

        drawFunctionPatterns(version, size, base, isFn);
        placeDataBits(size, base, isFn, all);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] best = null;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] cand = applyMask(size, base, isFn, mask);
            drawFormatInfo(size, cand, mask);
            int p = penaltyScore(size, cand);
            if (p < bestPenalty) {
                bestPenalty = p;
                bestMask = mask;
                best = cand;
            }
        }
        if (best == null) {
            best = applyMask(size, base, isFn, bestMask);
            drawFormatInfo(size, best, bestMask);
        }
        return new QrMatrix(size, best);
    }

    public Bitmap toBitmap(int pixelSize, int darkColor, int lightColor) {
        int quiet = 4;
        int totalModules = size + quiet * 2;
        int scale = Math.max(1, pixelSize / totalModules);
        int dim = totalModules * scale;
        int[] pixels = new int[dim * dim];
        java.util.Arrays.fill(pixels, lightColor);
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (!modules[r][c]) continue;
                int y0 = (r + quiet) * scale;
                int x0 = (c + quiet) * scale;
                for (int dy = 0; dy < scale; dy++) {
                    int rowOff = (y0 + dy) * dim + x0;
                    for (int dx = 0; dx < scale; dx++) pixels[rowOff + dx] = darkColor;
                }
            }
        }
        Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
        bmp.setPixels(pixels, 0, dim, 0, 0, dim, dim);
        return bmp;
    }

    private static byte[] encodeDataBytes(byte[] raw, int cap) {
        int[] bits = new int[cap * 8];
        int bitPos = 0;
        // Mode: 0100 (Byte)
        bitPos = pushBits(bits, bitPos, 0b0100, 4);
        // Length: 8 bits (V1..V9)
        bitPos = pushBits(bits, bitPos, raw.length, 8);
        for (byte b : raw) bitPos = pushBits(bits, bitPos, b & 0xff, 8);
        // Terminator up to 4 bits
        int term = Math.min(4, cap * 8 - bitPos);
        bitPos = pushBits(bits, bitPos, 0, term);
        while (bitPos % 8 != 0) bits[bitPos++] = 0;

        byte[] out = new byte[cap];
        int byteCount = bitPos / 8;
        for (int i = 0; i < byteCount; i++) {
            int val = 0;
            for (int b = 0; b < 8; b++) val = (val << 1) | bits[i * 8 + b];
            out[i] = (byte) val;
        }
        int padIdx = 0;
        for (int i = byteCount; i < cap; i++) {
            out[i] = (byte) ((padIdx++ % 2 == 0) ? 0xEC : 0x11);
        }
        return out;
    }

    private static int pushBits(int[] bits, int pos, int val, int len) {
        for (int i = len - 1; i >= 0; i--) {
            bits[pos++] = (val >>> i) & 1;
        }
        return pos;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return GF_EXP[GF_LOG[a] + GF_LOG[b]];
    }

    private static byte[] computeEcc(byte[] data, int eccLen) {
        int[] g = new int[eccLen + 1];
        g[0] = 1;
        for (int i = 0; i < eccLen; i++) {
            int r = GF_EXP[i];
            for (int j = i + 1; j >= 1; j--) {
                g[j] = g[j] ^ gfMul(g[j - 1], r);
            }
        }
        int[] rem = new int[eccLen];
        for (byte b : data) {
            int factor = (b & 0xff) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, eccLen - 1);
            rem[eccLen - 1] = 0;
            for (int j = 0; j < eccLen; j++) {
                rem[j] ^= gfMul(g[j + 1], factor);
            }
        }
        byte[] out = new byte[eccLen];
        for (int i = 0; i < eccLen; i++) out[i] = (byte) rem[i];
        return out;
    }

    private static void drawFunctionPatterns(int version, int size, boolean[][] m, boolean[][] fn) {
        // Timing patterns
        for (int i = 0; i < size; i++) {
            boolean dark = (i % 2 == 0);
            m[6][i] = dark; fn[6][i] = true;
            m[i][6] = dark; fn[i][6] = true;
        }
        // Finders + separators
        drawFinder(0, 0, size, m, fn);
        drawFinder(size - 7, 0, size, m, fn);
        drawFinder(0, size - 7, size, m, fn);

        // Alignment patterns (V2+)
        int[] centers = ALIGN_CENTERS[version];
        for (int r : centers) {
            for (int c : centers) {
                if ((r == 6 && c == 6) || (r == 6 && c == size - 7) || (r == size - 7 && c == 6)) continue;
                for (int dr = -2; dr <= 2; dr++) {
                    for (int dc = -2; dc <= 2; dc++) {
                        int d = Math.max(Math.abs(dr), Math.abs(dc));
                        m[r + dr][c + dc] = (d != 1);
                        fn[r + dr][c + dc] = true;
                    }
                }
            }
        }
        // Dark module + reserve format info
        m[size - 8][8] = true;
        fn[size - 8][8] = true;
        for (int i = 0; i < 9; i++) {
            if (i != 6) {
                fn[8][i] = true;
                fn[i][8] = true;
            }
        }
        for (int i = 0; i < 8; i++) {
            fn[8][size - 1 - i] = true;
            fn[size - 1 - i][8] = true;
        }
    }

    private static void drawFinder(int r0, int c0, int size, boolean[][] m, boolean[][] fn) {
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = r0 + dr, c = c0 + dc;
                if (r < 0 || r >= size || c < 0 || c >= size) continue;
                boolean dark = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6
                        && (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
                m[r][c] = dark;
                fn[r][c] = true;
            }
        }
    }

    private static void placeDataBits(int size, boolean[][] m, boolean[][] fn, byte[] all) {
        int bitIdx = 0;
        int totalBits = all.length * 8;
        int dir = -1;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int step = 0; step < size; step++) {
                int r = dir < 0 ? (size - 1 - step) : step;
                for (int dx = 0; dx < 2; dx++) {
                    int c = right - dx;
                    if (fn[r][c]) continue;
                    boolean dark = false;
                    if (bitIdx < totalBits) {
                        dark = ((all[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1) != 0;
                        bitIdx++;
                    }
                    m[r][c] = dark;
                }
            }
            dir = -dir;
        }
    }

    private static boolean[][] applyMask(int size, boolean[][] base, boolean[][] fn, int mask) {
        boolean[][] out = new boolean[size][size];
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                boolean flip = false;
                if (!fn[r][c]) {
                    switch (mask) {
                        case 0: flip = ((r + c) % 2) == 0; break;
                        case 1: flip = (r % 2) == 0; break;
                        case 2: flip = (c % 3) == 0; break;
                        case 3: flip = ((r + c) % 3) == 0; break;
                        case 4: flip = (((r / 2) + (c / 3)) % 2) == 0; break;
                        case 5: flip = (((r * c) % 2) + ((r * c) % 3)) == 0; break;
                        case 6: flip = ((((r * c) % 2) + ((r * c) % 3)) % 2) == 0; break;
                        case 7: flip = ((((r + c) % 2) + ((r * c) % 3)) % 2) == 0; break;
                    }
                }
                out[r][c] = base[r][c] ^ flip;
            }
        }
        return out;
    }

    private static void drawFormatInfo(int size, boolean[][] m, int mask) {
        // EC Level L = 01, 5-bit data = (01 << 3) | mask
        int data = (0b01 << 3) | mask;
        int rem = data << 10;
        for (int i = 14; i >= 10; i--) {
            if (((rem >>> i) & 1) != 0) rem ^= (0x537 << (i - 10));
        }
        int bits = ((data << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) m[8][i] = ((bits >>> (14 - i)) & 1) != 0;
        m[8][7] = ((bits >>> 8) & 1) != 0;
        m[8][8] = ((bits >>> 7) & 1) != 0;
        m[7][8] = ((bits >>> 6) & 1) != 0;
        for (int i = 9; i <= 14; i++) m[14 - i][8] = ((bits >>> (14 - i)) & 1) != 0;

        for (int i = 0; i <= 6; i++) m[size - 1 - i][8] = ((bits >>> (14 - i)) & 1) != 0;
        m[size - 8][8] = true;
        for (int i = 7; i <= 14; i++) m[8][size - 15 + i] = ((bits >>> (14 - i)) & 1) != 0;
    }

    private static int penaltyScore(int size, boolean[][] m) {
        int score = 0;
        for (int r = 0; r < size; r++) {
            int run = 1;
            for (int c = 1; c < size; c++) {
                if (m[r][c] == m[r][c - 1]) run++;
                else {
                    if (run >= 5) score += 3 + (run - 5);
                    run = 1;
                }
            }
            if (run >= 5) score += 3 + (run - 5);
        }
        for (int c = 0; c < size; c++) {
            int run = 1;
            for (int r = 1; r < size; r++) {
                if (m[r][c] == m[r - 1][c]) run++;
                else {
                    if (run >= 5) score += 3 + (run - 5);
                    run = 1;
                }
            }
            if (run >= 5) score += 3 + (run - 5);
        }
        for (int r = 0; r < size - 1; r++) {
            for (int c = 0; c < size - 1; c++) {
                boolean b = m[r][c];
                if (m[r][c + 1] == b && m[r + 1][c] == b && m[r + 1][c + 1] == b) score += 3;
            }
        }
        return score;
    }
}
