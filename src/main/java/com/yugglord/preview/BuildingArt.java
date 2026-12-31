package com.yugglord.preview;

import com.yugglord.world.Plot;
import com.yugglord.world.Sites;

import java.awt.image.BufferedImage;

/** Binaların hareketli parçaları ve inşaat aşamaları. Açılışta bir kez çizilir; pencere gerektirmez. */
final class BuildingArt {
    static final int STAGES = 3, FLAMES = 6, SAWS = 4;
    static final int FLAME_W = 9, FLAME_H = 13, SAW_W = 15, SAW_H = 8;
    /** Yapı karesi ve içindeki taban: 4 karelik taban PLOT pikseldir, sol alt köşesi PLOT_X, PLOT_Y noktasındadır. KeyedSprites ile aynıdır. */
    static final int CELL_W = 232, CELL_H = 304, PLOT = 192, PLOT_X = 14, PLOT_Y = 298;
    static final int VIEWS = 3;
    /** Alevler: tabanın ortası x, taban y, genişlik. [yapı türü][görünüm][alev] */
    static final float[][][][] FIRES = new float[Sites.NAMES.length][VIEWS][0][];
    /** İnşaat bitmeden sönük duracak ocak ve pota: x0, y0, x1, y1. [yapı türü][görünüm][alan] */
    static final int[][][][] EMBERS = new int[Sites.NAMES.length][VIEWS][0][];
    /** Bacalar ve buhar çıkışları: x, y. [yapı türü][görünüm] */
    static final float[][][] VENTS = new float[Sites.NAMES.length][][];
    /**
     * Dökümhanenin canlı parçaları [görünüm]: x0, y0, x1, y1. Görseldeki ateşin kendisi dalgalanır, üstüne ayrı alev binmez;
     * önden ocak, köz ve pota, yandan yalnızca pota görünür.
     */
    static final int HEARTH_FRAMES = 12;
    static final int[][] HEARTH = {{80, 196, 204, 272}, {138, 196, 200, 262}, null};

    /** Taş atölyesinin tezgâhındaki testerenin merkezi ve büyütmesi; yalnızca önden görünür. */
    static final float SAW_X = 90f, SAW_Y = 216f, SAW_ZOOM = 2.2f;

    static {
        FIRES[Sites.FOUNDRY][0] = new float[][]{{106f, 240f, 40f}};
        FIRES[Sites.STILL][0] = new float[][]{{105f, 240f, 24f}};
        FIRES[Sites.SMITHY][0] = new float[][]{{100f, 225f, 30f}};
        FIRES[Sites.SHRINE] = new float[][][]{{{44f, 181f, 26f}, {174f, 179f, 26f}}, {{40f, 186f, 24f}, {161f, 186f, 24f}}, {{44f, 182f, 26f}, {176f, 181f, 26f}}};
        EMBERS[Sites.FOUNDRY][0] = new int[][]{{65, 180, 145, 280}, {155, 190, 210, 268}};
        EMBERS[Sites.FOUNDRY][1] = new int[][]{{125, 190, 192, 268}};
        EMBERS[Sites.STILL][0] = new int[][]{{84, 200, 126, 246}};
        EMBERS[Sites.SMITHY][0] = new int[][]{{70, 180, 130, 230}};
        EMBERS[Sites.SHRINE] = new int[][][]{{{22, 135, 66, 183}, {150, 135, 197, 183}}, {{18, 145, 62, 188}, {138, 140, 186, 188}}, {{22, 140, 66, 185}, {153, 135, 199, 185}}};
        VENTS[Sites.FOUNDRY] = new float[][]{{105f, 60f}, {82f, 66f}, {108f, 66f}};
        VENTS[Sites.HOME] = new float[][]{{57f, 48f}, {50f, 76f}, {58f, 70f}};
        VENTS[Sites.STILL] = new float[][]{{100f, 141f}, {84f, 153f}, {122f, 153f}};
        VENTS[Sites.WORKSHOP] = new float[][]{{62f, 72f}, {36f, 74f}, {157f, 72f}};
        VENTS[Sites.SMITHY] = new float[][]{{57f, 78f}, {36f, 82f}, {162f, 78f}};
    }

    /** Kapının baktığı yöne göre kullanılacak görünüm; batı, yan görünümün aynasıdır. */
    static int view(int dir) { return dir == Plot.WEST ? 1 : dir; }

    private static final int WOOD = 0xff9a6a38, WOOD_LIGHT = 0xffc08c50, WOOD_DARK = 0xff5a3a22, INK = 0xff1c1620;
    private static final float[] REVEAL = {.34f, .66f, 1f};

    private BuildingArt() {
    }

    /** İnşaat ilerlemesine göre çizilecek aşama: 0 temel, 1 duvar, 2 çatı. */
    static int stage(int percent) {
        return Math.max(0, Math.min(STAGES - 1, percent * STAGES / 100));
    }

    /** Bitmiş yapının görselinden inşaat aşaması üretir: alttan yükselen duvar ve ahşap iskele. */
    static BufferedImage construction(BufferedImage full, int stage, int[][] embers) {
        int w = full.getWidth(), h = full.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int left = w, right = 0, top = h, bottom = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if ((full.getRGB(x, y) >>> 24) < 40) continue;
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
        }
        int unit = Math.max(1, Math.round(w / 80f));
        int cut = stage == STAGES - 1 ? top : Math.round(bottom - (bottom - top) * REVEAL[stage]);
        for (int x = left; x <= right; x++) {
            int course = x / (5 * unit);
            int edge = stage == STAGES - 1 ? top : cut + ((course * 7 + stage * 3) % 4 - 1) * 2 * unit; // Eksik taş sıraları
            for (int y = Math.max(top, edge); y <= bottom; y++) {
                int argb = full.getRGB(x, y);
                if (argb >>> 24 == 0) continue;
                out.setRGB(x, y, y < edge + unit && stage < STAGES - 1 ? INK : muted(cold(argb, x, y, embers)));
            }
        }
        int mid = (left + right) / 2, sideFoot = bottom - (bottom - top) / 4, frontFoot = bottom - 3 * unit;
        int[] poles = {left + 5 * unit, mid, right - 5 * unit};
        int reach = stage == 0 ? cut - 5 * unit : (stage == 1 ? cut - 8 * unit : top + (bottom - top) / 5);
        for (int i = 0; i < 3; i++) {
            int foot = i == 1 ? frontFoot : sideFoot;
            int head = stage == 0 ? foot - 15 * unit : reach + (i == 1 ? 4 * unit : 0);
            pole(out, poles[i], head, foot, unit);
        }
        if (stage == 0) {
            rope(out, poles[0], sideFoot - 12 * unit, poles[1], frontFoot - 12 * unit, unit);
            rope(out, poles[1], frontFoot - 12 * unit, poles[2], sideFoot - 12 * unit, unit);
        } else {
            int gap = Math.max(12 * unit, (sideFoot - reach) / 2);
            for (int y = reach + 5 * unit; y < sideFoot - 6 * unit; y += gap) {
                plank(out, poles[0], y, poles[1], y + 4 * unit, unit);
                plank(out, poles[1], y + 4 * unit, poles[2], y, unit);
            }
        }
        return out;
    }

    private static int cold(int argb, int x, int y, int[][] embers) {
        int r = argb >> 16 & 255, b = argb & 255;
        if (r < 120 || r < b + 60) return argb;
        for (int[] e : embers) {
            if (x >= e[0] && x <= e[2] && y >= e[1] && y <= e[3]) return argb & 0xff000000 | (r > 200 ? 0x3a2c2a : 0x4a3a34);
        }
        return argb;
    }

    /** Bitmemiş duvar biraz solgun ve tozlu durur. */
    private static int muted(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, grey = (r * 3 + g * 5 + b * 2) / 10;
        return argb & 0xff000000 | mix(r, grey, 8) << 16 | mix(g, grey, 4) << 8 | mix(b, grey, 0);
    }

    private static int mix(int c, int grey, int dust) {
        return Math.min(255, (c * 6 + grey * 4) / 10 + dust);
    }

    private static void pole(BufferedImage out, int x, int y0, int y1, int unit) {
        fill(out, x - unit, y0 - unit, 4 * unit, y1 - y0 + 2 * unit, INK);
        fill(out, x, y0, unit, y1 - y0, WOOD_LIGHT);
        fill(out, x + unit, y0, unit, y1 - y0, WOOD);
    }

    private static void plank(BufferedImage out, int x0, int y0, int x1, int y1, int unit) {
        for (int x = x0; x <= x1; x++) {
            int y = y0 + (y1 - y0) * (x - x0) / Math.max(1, x1 - x0);
            fill(out, x, y, 1, unit, WOOD_LIGHT);
            fill(out, x, y + unit, 1, unit, WOOD_DARK);
            fill(out, x, y + 2 * unit, 1, unit, INK);
        }
    }

    private static void rope(BufferedImage out, int x0, int y0, int x1, int y1, int unit) {
        for (int x = x0; x <= x1; x++) {
            float t = (x - x0) / (float) Math.max(1, x1 - x0);
            fill(out, x, Math.round(y0 + (y1 - y0) * t + 12 * unit * t * (1 - t)), 1, unit, 0xffd8bc84);
        }
    }

    private static void fill(BufferedImage out, int x, int y, int w, int h, int argb) {
        for (int j = Math.max(0, y); j < Math.min(out.getHeight(), y + h); j++) {
            for (int i = Math.max(0, x); i < Math.min(out.getWidth(), x + w); i++) out.setRGB(i, j, argb);
        }
    }

    /** Dökümhane ocağının döngüsel karesi, HEARTH alanı boyunda; değişmeyen pikseller saydamdır. */
    static BufferedImage hearth(BufferedImage cell, int view, int frame) {
        int[] box = HEARTH[view];
        BufferedImage out = new BufferedImage(box[2] - box[0], box[3] - box[1], BufferedImage.TYPE_INT_ARGB);
        double turn = Math.PI * 2 * frame / HEARTH_FRAMES;
        for (int y = box[1]; y < box[3]; y++) for (int x = box[0]; x < box[2]; x++) {
            int argb = cell.getRGB(x, y), r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, live = 0;
            double edge = view == 0 ? inArch(x, y) : -1;
            if (edge >= 0) {
                double up = Math.max(0, (238 - y) / 38.0), hold = Math.min(1, edge / 14); // kaynak piksel ocak ağzının dışına taşmasın
                double side = 4.5 * Math.sin(turn + up * 5.5 + x * .09) + 1.8 * Math.sin(turn * 2 + up * 9);
                double rise = 5.5 * Math.sin(turn + x * .33) + 3 * Math.sin(turn * 2 + x * .21 + 1);
                live = shine(sample(cell, x + side * up * hold, y + rise * up * hold), 1 + .07 * Math.sin(turn * 2 + x * .15));
                for (int k = 0; k < 4; k++) { // yükselip sönen kıvılcımlar
                    double t = (frame / (double) HEARTH_FRAMES + k * .29) % 1, px = 90 + k * 10 + 2.5 * Math.sin(t * 7 + k), py = 226 - 22 * t;
                    if (t < .85 && Math.abs(x - px) < 1 && Math.abs(y - py) < (t < .5 ? 1.5 : 1)) live = t < .4 ? 0xffffd860 : 0xffff9426;
                }
            } else if (view == 0 && x < 128 && y >= 258 && r > 110 && r > b + 60) {
                live = shine(argb, 1 + .20 * Math.sin(turn + x * .5) + .08 * Math.sin(turn * 2 + x * .9));
            } else if (x > (view == 0 ? 158 : 140) && r > 170 && r > b + 90 && g > 70) { // potadan akan metal
                live = shine(argb, 1 + .13 * Math.sin(y * .42 - turn * 2));
            }
            if (live != 0) out.setRGB(x - box[0], y - box[1], live);
        }
        return out;
    }

    /** Ocak ağzının içindeki pikselin kenara uzaklığı; dışarıdaysa eksi. */
    private static double inArch(int x, int y) {
        double off = Math.abs(x - 105.5), top = off <= 8 ? 199 : 199 + (off - 8) * .67;
        return Math.min(Math.min(23.5 - off, y - top), 242 - y);
    }

    private static int sample(BufferedImage cell, double x, double y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), out = 0xff;
        double fx = x - x0, fy = y - y0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            double a = (cell.getRGB(x0, y0) >> shift & 255) * (1 - fx) + (cell.getRGB(x0 + 1, y0) >> shift & 255) * fx;
            double b = (cell.getRGB(x0, y0 + 1) >> shift & 255) * (1 - fx) + (cell.getRGB(x0 + 1, y0 + 1) >> shift & 255) * fx;
            out = out << 8 | (int) Math.round(a * (1 - fy) + b * fy);
        }
        return out;
    }

    private static int shine(int argb, double k) {
        int out = 0xff;
        for (int shift = 16; shift >= 0; shift -= 8) out = out << 8 | (int) Math.min(255, (argb >> shift & 255) * k);
        return out;
    }

    static final int PUFF = 40, PUFFS = 3;

    /**
     * Sol üstten ışık alan bulut; oyunda renklendirilir. Duman yuvarlak ve topaktır, toz yayvan, taneli ve kenarları dağınıktır.
     */
    static BufferedImage puff(boolean dust, int kind) {
        BufferedImage out = new BufferedImage(PUFF, PUFF, BufferedImage.TYPE_INT_ARGB);
        java.util.Random random = new java.util.Random(kind * 31L + (dust ? 700 : 40));
        int n = dust ? 11 : 7;
        double[] cx = new double[n], cy = new double[n], cr = new double[n];
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2 * k / (n - 1) + random.nextDouble() * .7, far = k == 0 ? 0 : 1;
            cx[k] = 19.5 + Math.cos(a) * far * (dust ? 11.5 : 8);
            cy[k] = (dust ? 22 : 19.5) + Math.sin(a) * far * (dust ? 5 : 7.5);
            cr[k] = k == 0 ? (dust ? 8.5 : 10.5) : (dust ? 3.5 : 5.5) + random.nextDouble() * 3;
        }
        for (int y = 0; y < PUFF; y++) for (int x = 0; x < PUFF; x++) {
            double high = -1, light = 0;
            for (int k = 0; k < n; k++) {
                double dx = (x - cx[k]) / cr[k], dy = (y - cy[k]) / cr[k], d = dx * dx + dy * dy;
                if (d >= 1) continue;
                double z = Math.sqrt(1 - d) * cr[k];
                if (z > high) {
                    high = z;
                    light = -dx * .45 - dy * .65 + Math.sqrt(1 - d) * .55;
                }
            }
            if (high < 0) continue;
            double grain = random.nextDouble();
            if (dust && high < 3.2 && grain > high / 3.2) continue;
            int tone = dust ? (light > .35 ? 255 : light > -.1 ? 232 : 205) - (int) (grain * 18) : light > .62 ? 255 : light > .2 ? 216 : light > -.2 ? 176 : 138;
            int alpha = dust ? (int) Math.min(215, 70 + high * 28) : (int) Math.min(255, 150 + high * 40);
            out.setRGB(x, y, alpha << 24 | tone << 16 | tone << 8 | tone);
        }
        return out;
    }

    /** Döngüsel alev karesi; taban sabit kalır, uç salınır. */
    static BufferedImage flame(int frame) {
        BufferedImage out = new BufferedImage(FLAME_W, FLAME_H, BufferedImage.TYPE_INT_ARGB);
        double turn = Math.PI * 2 * frame / FLAMES;
        double height = FLAME_H - 1.6 + 1.5 * Math.sin(turn * 2 + .8);
        for (int y = 0; y < FLAME_H; y++) {
            double up = (FLAME_H - .5 - y) / height;
            if (up > 1) continue;
            double centre = (FLAME_W - 1) / 2.0 + Math.sin(turn + up * 4.2) * 1.7 * up;
            double half = 4.3 * Math.sqrt(Math.max(0, 1 - up)) * (.72 + .55 * Math.min(1, up * 3.2)) * .92;
            for (int x = 0; x < FLAME_W; x++) {
                double d = Math.abs(x - centre) / Math.max(.3, half);
                if (d > 1) continue;
                double heat = 1 - Math.max(d, up * .9);
                out.setRGB(x, y, heat > .52 ? 0xfffff0a8 : heat > .27 ? 0xffffb638 : heat > .1 ? 0xfff47a1e : 0xffc8431a);
            }
        }
        return out;
    }

    /** Tezgâhtan yarısı görünen daire testere. Dört kare bir diş aralığını döndürür. */
    static BufferedImage saw(int frame) {
        BufferedImage out = new BufferedImage(SAW_W, SAW_H, BufferedImage.TYPE_INT_ARGB);
        double turn = Math.PI / 4 * frame / SAWS;
        for (int y = 0; y < SAW_H; y++) for (int x = 0; x < SAW_W; x++) {
            double dx = x - 7, dy = y - 7, r = Math.hypot(dx, dy);
            double tooth = ((Math.atan2(dy, dx) - turn) / (Math.PI / 4) % 1 + 1) % 1;
            if (r > 5.6 + 1.7 * tooth) continue;
            int argb = r < 1.6 ? 0xff5a3a22 : r > 5.2 ? 0xffe2e8f0 : tooth < .22 ? 0xff6d7886 : 0xffa4afbc;
            out.setRGB(x, y, argb);
        }
        return out;
    }
}
