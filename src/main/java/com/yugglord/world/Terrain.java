package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import java.util.Random;

/**
 * Kayalık ve toprağın bölgelere dağılımı. Başlangıçtan sonra açılan her bölgenin kendi yeryüzü biçimi vardır;
 * yedi biçim dünyaya göre karışık sırayla gelir, hepsi kullanılmadan hiçbiri yinelenmez. Bölgelerin kenarları
 * bütün dünyada ortak bir alana yumuşar, böylece komşu bölgeler birbirine kesintisiz bağlanır.
 */
final class Terrain {
    /** Çayır, yayla, sırtlar, krater, adacıklar, ırmak vadisi, kaya damarları. */
    static final int STYLES = 7;
    /** Yükseklik bunu aşarsa kare kayalıktır. */
    static final double STONE_LEVEL = .35;
    private static final int EDGE_BLEND = 9, START_BLEND = 12;

    private Terrain() {}

    /** @param opened başlangıçtan sonra açılan kaçıncı bölge olduğu; ilki 0 */
    static int styleFor(int opened, long world) {
        int[] order = new int[STYLES];
        Random rng = new Random(world * 31 + opened / STYLES);
        for (int i = 0; i < STYLES; i++) {
            int j = rng.nextInt(i + 1);
            order[i] = order[j];
            order[j] = i;
        }
        return order[opened % STYLES];
    }

    /** Başlangıç bölgesinin dalgası; başlangıç kaynaklarının dengesi buna göre ayarlıdır. */
    static double startWave(int wx, int wy, int shiftX, int shiftY) {
        return Math.sin((wx + shiftX) * 0.17) + Math.cos((wy + shiftY) * 0.15) + Math.sin((wx + shiftX + wy + shiftY) * 0.09);
    }

    static double height(int style, int cx, int cy, int lx, int ly, int shiftX, int shiftY) {
        int wx = (cx << CHUNK_SHIFT) | lx, wy = (cy << CHUNK_SHIFT) | ly;
        long world = world(shiftX, shiftY), own = mix(world ^ mix(WorldGrid.getChunkKey(cx, cy)));
        int edge = Math.min(Math.min(lx, CHUNK_MASK - lx), Math.min(ly, CHUNK_MASK - ly));
        double inside = smooth(Math.min(1, edge / (double) EDGE_BLEND));
        double shared = 1.4 * noise(wx, wy, 12, world) + .32;
        // Başlangıç bölgesine yaklaştıkça onun dalgasına bağlanır
        int away = Math.max(Math.max(-wx, wx - CHUNK_MASK), Math.max(-wy, wy - CHUNK_MASK));
        if (away < START_BLEND) shared = lerp(startWave(wx, wy, shiftX, shiftY), shared, smooth(Math.max(0, away) / (double) START_BLEND));
        return lerp(shared, shape(style, lx, ly, own), inside);
    }

    static long world(int shiftX, int shiftY) { return mix(shiftX * 4099L + shiftY + 1); }

    private static double shape(int style, int x, int y, long seed) {
        double detail = .35 * noise(x, y, 4, seed + 1), mid = CHUNK_SIZE / 2.0;
        double angle = unit(seed + 2) * Math.PI, c = Math.cos(angle), s = Math.sin(angle);
        double u = (x - mid) * c + (y - mid) * s, v = (y - mid) * c - (x - mid) * s;
        switch (style) {
            case 0: // Çayır: geniş toprak, birkaç iri kaya öbeği
                return 1.7 * noise(x, y, 13, seed) - .45 + detail;
            case 1: // Yayla: kayalık düzlük, içinde toprak çanaklar
                return 1.6 * noise(x, y, 11, seed) + .8 + detail;
            case 2: // Sırtlar: yan yana uzanan kıvrımlı kaya şeritleri
                return 1.4 * Math.sin((u + 5 * noise(x, y, 17, seed)) * .42) + detail;
            case 3: { // Krater: toprak çanağı saran kaya halkası
                double far = Math.hypot(x - mid - 6 * (unit(seed + 3) - .5), y - mid - 6 * (unit(seed + 4) - .5)) + 5 * noise(x, y, 9, seed);
                return Math.max(1.6 - Math.abs(far - 17) * .28, 1.5 * noise(x, y, 7, seed + 5) - .55) + detail;
            }
            case 4: // Adacıklar: çok sayıda küçük kaya
                return 1.9 * noise(x, y, 5.5, seed) - .1 + detail * .5;
            case 5: { // Irmak vadisi: iki yanı kaya duvarlı kıvrılan toprak yatak
                double off = Math.abs(v + 9 * Math.sin(u * .13 + 6 * unit(seed + 3)) + 4 * noise(x, y, 10, seed));
                return Math.min((off - 5.5) * .3, (21 - off) * .3) + detail;
            }
            default: // Kaya damarları: toprağı ağ gibi bölen ince kayalar
                return 1.25 - 4.2 * Math.abs(noise(x, y, 14, seed)) + detail;
        }
    }

    /** Yumuşak değer gürültüsü, -1 ile 1 arası. */
    private static double noise(double x, double y, double scale, long seed) {
        x /= scale;
        y /= scale;
        long x0 = (long) Math.floor(x), y0 = (long) Math.floor(y);
        double fx = smooth(x - x0), fy = smooth(y - y0);
        return 2 * lerp(lerp(corner(x0, y0, seed), corner(x0 + 1, y0, seed), fx),
                lerp(corner(x0, y0 + 1, seed), corner(x0 + 1, y0 + 1, seed), fx), fy) - 1;
    }

    private static double corner(long x, long y, long seed) { return unit(seed ^ mix(x * 0x9E3779B97F4A7C15L + y)); }
    private static double unit(long seed) { return (mix(seed) >>> 11) / (double) (1L << 53); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }

    private static long mix(long z) {
        z = (z ^ z >>> 30) * 0xbf58476d1ce4e5b9L;
        z = (z ^ z >>> 27) * 0x94d049bb133111ebL;
        return z ^ z >>> 31;
    }
}
