import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Zemin dokularını Codex ile üretilen ground_*_raw.png sayfalarından hazırlar: 8 × 8 karelik dikişsiz
 * toprak ve kaya (384 × 384) ile kayanın toprağa indiği yamaç geçişleri (stone_edges.png).
 * Çalıştırma: java tools/Ground.java
 */
public class Ground {
    static final String DIR = "assets/textures/";
    static final int T = 48, SIDE = 8 * T, PAD = 8, CELL = T + 2 * PAD, CLIFF = 5;
    static BufferedImage rock, dirt;

    public static void main(String[] args) throws Exception {
        rock = prepare("ground_rock_raw", .66, .46, .80);
        dirt = prepare("ground_dirt_raw", 1.22, .55, .46);
        ImageIO.write(rock, "png", new File(DIR + "ground_rock.png"));
        ImageIO.write(dirt, "png", new File(DIR + "ground_dirt.png"));

        BufferedImage sheet = new BufferedImage(8 * CELL, 5 * CELL, BufferedImage.TYPE_INT_ARGB);
        for (int v = 0; v < 2; v++)
            for (int m = 1; m < 16; m++) edge(sheet, (m % 8) * CELL, (v * 2 + m / 8) * CELL, m, -1, v);
        for (int i = 0; i < 4; i++) edge(sheet, i * CELL, 4 * CELL, 0, i, 0);
        ImageIO.write(sheet, "png", new File(DIR + "stone_edges.png"));
    }

    /** Kaynağı küçültür; parlaklık, kontrast ve doygunluğu oyuna göre kısar. */
    static BufferedImage prepare(String name, double light, double contrast, double saturation) throws Exception {
        BufferedImage raw = ImageIO.read(new File(DIR + name + ".png"));
        BufferedImage out = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_ARGB);
        var pen = out.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        pen.drawImage(raw.getScaledInstance(SIDE, SIDE, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null);
        pen.dispose();
        double[] mean = new double[3];
        for (int y = 0; y < SIDE; y++)
            for (int x = 0; x < SIDE; x++)
                for (int c = 0; c < 3; c++) mean[c] += (out.getRGB(x, y) >> (16 - 8 * c) & 255) / (double) (SIDE * SIDE);
        double grey = (mean[0] + mean[1] + mean[2]) / 3;
        for (int y = 0; y < SIDE; y++)
            for (int x = 0; x < SIDE; x++) {
                int argb = 0xff000000;
                double[] p = new double[3];
                for (int c = 0; c < 3; c++) p[c] = mean[c] + ((out.getRGB(x, y) >> (16 - 8 * c) & 255) - mean[c]) * contrast;
                double own = (p[0] + p[1] + p[2]) / 3;
                for (int c = 0; c < 3; c++) {
                    double value = (own + (p[c] - own) * saturation) * light;
                    argb |= (int) Math.max(0, Math.min(255, value)) << (16 - 8 * c);
                }
                out.setRGB(x, y, argb);
            }
        return out;
    }

    /** Kenar boyunca kare genişliğinde tekrarlayan pürüz; komşu kareler birbirine oturur. */
    static double jag(int along, int seed) {
        double a = 2 * Math.PI * along / T;
        return 1.6 + 1.1 * Math.sin(2 * a + seed * 1.7) + .8 * Math.sin(5 * a + seed * 3.1);
    }

    /** (x, y) kayanın içinde mi? Koordinatlar karenin sol üst köşesine göredir. */
    static boolean solid(int x, int y, int mask, int inner, int seed) {
        boolean n = (mask & 1) != 0, e = (mask & 2) != 0, s = (mask & 4) != 0, w = (mask & 8) != 0;
        double top = n ? jag(x, seed) : -99, bottom = s ? T - jag(x, seed + 2) : T + 99;
        double left = w ? jag(y, seed + 4) : -99, right = e ? T - jag(y, seed + 6) : T + 99;
        if (x < left || x >= right || y < top || y >= bottom) return false;
        double r = 13;
        double dx = w && x < left + r ? left + r - x : e && x > right - r ? x - (right - r) : 0;
        double dy = n && y < top + r ? top + r - y : s && y > bottom - r ? y - (bottom - r) : 0;
        if (dx * dx + dy * dy > r * r) return false;
        if (inner >= 0) { // çapraz komşu toprak: köşede küçük bir çentik
            int cx = inner % 2 == 0 ? T : 0, cy = inner < 2 ? T : 0;
            if (Math.hypot(x - cx, y - cy) < 8) return false;
        }
        return true;
    }

    static void edge(BufferedImage sheet, int ox, int oy, int mask, int inner, int variant) {
        int seed = variant * 5 + 1;
        for (int j = 0; j < CELL; j++)
            for (int i = 0; i < CELL; i++) {
                int x = i - PAD, y = j - PAD, tx = Math.floorMod(x, T), ty = Math.floorMod(y, T);
                // Kaya komşusu olan yanda taşma yok; orayı komşu kare çizer.
                if ((x < 0 && (mask & 8) == 0) || (x >= T && (mask & 2) == 0)
                        || (y < 0 && (mask & 1) == 0) || (y >= T && (mask & 4) == 0)) continue;
                boolean inTile = x >= 0 && x < T && y >= 0 && y < T;
                int out = 0;
                if (solid(x, y, mask, inner, seed)) {
                    if (!solid(x, y + CLIFF, mask, inner, seed)) { // güneye bakan yamaç yüzü
                        int depth = 1;
                        while (solid(x, y + depth, mask, inner, seed)) depth++;
                        double shade = .42 + .24 * depth / CLIFF + (((tx + seed * 3) % 11) < 2 ? -.09 : 0) + ((tx / 5 + seed) % 3) * .04;
                        out = scale(rock.getRGB(tx * 2 % SIDE, (ty + seed * T) % SIDE), shade);
                        if (depth >= CLIFF) out = scale(rock.getRGB(tx, ty), 1.25); // üst dudak ışığı
                        if (depth <= 1) out = scale(rock.getRGB(tx, ty), .42);
                    } else if (!solid(x, y - 2, mask, inner, seed) || !solid(x - 2, y, mask, inner, seed)) {
                        out = scale(rock.getRGB(tx, ty), 1.22);
                    } else if (!solid(x + 4, y, mask, inner, seed)) {
                        out = scale(rock.getRGB(tx, ty), .74);
                    }
                } else {
                    boolean shadow = solid(x - 3, y - 4, mask, inner, seed);
                    boolean outline = solid(x + 1, y, mask, inner, seed) || solid(x - 1, y, mask, inner, seed)
                            || solid(x, y + 1, mask, inner, seed) || solid(x, y - 1, mask, inner, seed);
                    if (inTile) out = scale(dirt.getRGB(tx, ty), shadow ? .62 : 1);
                    else if (shadow) out = 0x60000000;
                    if (outline) out = scale(dirt.getRGB(tx, ty), .58);
                }
                sheet.setRGB(ox + i, oy + j, out);
            }
    }

    static int scale(int argb, double k) {
        int out = 0xff000000;
        for (int c = 0; c < 24; c += 8) out |= (int) Math.min(255, (argb >> c & 255) * k) << c;
        return out;
    }
}
