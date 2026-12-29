import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Eflatun zeminli ham görselleri oyunun okuduğu saydam karelere çevirir: zemini siler, çizimi kırpar,
 * hedef boya küçültür. Yapılar 80, ürünler 40, ekinler 48, iri hayvanlar 96 pikseldir.
 *
 * Proje kökünden çalıştır: java tools/KeyedSprites.java
 */
class KeyedSprites {
    public static void main(String[] args) throws Exception {
        convert("workshop_goods_raw", 3, 2, 40, 38, 20, "tools_24", "harness_24", "beam_24", "monument_24", "runecore_24", "extract_24");
        convert("goods_farm_raw", 4, 2, 40, 38, 20, "fibershroom_24", "calmshroom_24", "fiber_24", "pulp_24", "cloth_24", "chitin_24", "hide_24", "huntgear_24");
        sheet("crops_raw", 3, 3, 48, 46, 46, "crops");
        sheet("bull_raw", 4, 2, 96, 86, 92, "bull");
        sheet("bear_raw", 4, 2, 96, 84, 92, "bear");
        for (String monster : new String[]{"antalagon", "golem"}) figures(monster + "_raw", 160, 150, monster, 24);
        for (String monster : new String[]{"dentra", "sapling"}) figures(monster + "_raw", 160, 150, monster, 0); // Çizimde mor yok; ince sarmaşıkların kenarı tam temizlenir
        for (String soldier : new String[]{"soldier_guard", "soldier_cida"}) soldier(soldier);
        ropes();
        convert("war_goods_raw", 2, 2, 40, 38, 20, "waraxe_24", "cida_24", "wovenarmor_24", "platearmor_24");
        buildings("buildings_1_raw", 3, "house", "temple", "smelter");
        buildings("buildings_2_raw", 3, "mason", "dump", "still");
        buildings("buildings_3_raw", 3, "workshop", "weaver", "smithy");
        buildings("buildings_4_raw", 3, "armory", "barracks", "tower");
        buildings("buildings_5_raw", 3, "storage_lvl1", "storage_lvl2", "storage_lvl3");
        buildings("buildings_6_raw", 3, "barn_lvl1", "barn_lvl2", "barn_lvl3");
        buildings("buildings_8_raw", 3, "tavern", "market");
        buildings("buildings_7_raw", 1, "mine_lvl1", "mine_lvl2", "mine_lvl3", "mine_lvl4", "mine_lvl5", "mine_lvl6");
    }

    /** Yapı karesi: 4 karelik taban 192 pikseldir; tabanın sol alt köşesi PLOT_X, PLOT_Y noktasına oturur (Art.java ile aynı). */
    static final int PLOT_W = 232, PLOT_H = 304, PLOT = 192, PLOT_X = 14, PLOT_Y = 298;

    /**
     * 3 sütunlu yapı sayfası. views 3 ise her satır bir yapının önü, kapısı sağa bakan yanı ve arkasıdır; 1 ise her hücre ayrı yapıdır.
     * Ölçek önden görünen tabanın genişliğinden hesaplanır.
     */
    static void buildings(String raw, int views, String... names) throws Exception {
        File file = new File("assets/textures/" + raw + ".jpg");
        if (!file.exists()) return;
        BufferedImage src = ImageIO.read(file);
        int rows = names.length * views / 3, cw = src.getWidth() / 3;
        for (int n = 0; n < names.length; n++) {
            BufferedImage out = new BufferedImage(PLOT_W * views, PLOT_H, BufferedImage.TYPE_INT_ARGB);
            double front = 0;
            for (int v = 0; v < views; v++) {
                int cell = n * views + v, ox = cell % 3 * cw, oy = gap(src, ox, cw, cell / 3, rows), ch = gap(src, ox, cw, cell / 3 + 1, rows) - oy, x0 = cw, x1 = 0, y0 = ch, y1 = 0;
                for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) if (solid(src.getRGB(ox + x, oy + y)) > .8f) {
                    x0 = Math.min(x0, x);
                    x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y);
                    y1 = Math.max(y1, y);
                }
                int b0 = cw, b1 = 0; // Tabanın kenarları: çatı saçağı sayılmaz
                for (int y = y1 - (y1 - y0) / 10; y <= y1; y++) for (int x = x0; x <= x1; x++) if (solid(src.getRGB(ox + x, oy + y)) > .8f) {
                    b0 = Math.min(b0, x);
                    b1 = Math.max(b1, x);
                }
                if (v == 0) front = (b1 - b0 + 1) / (double) PLOT;
                double step = Math.max(front, (y1 - y0 + 1) / (PLOT_Y - 2.0));
                if (v == 1) step = Math.max(step, (x1 + 1 - b0) / (PLOT * 1.09)); // Basamak kapının önündeki kareye az taşar
                double left = v == 1 ? b0 - PLOT_X * step : (b0 + b1 + 1) / 2.0 - (PLOT_X + PLOT / 2.0) * step, top = y1 + 1 - PLOT_Y * step;
                for (int py = 0; py < PLOT_H; py++) for (int px = 0; px < PLOT_W; px++) {
                    int c = average(src, ox, oy, cw, ch, left + px * step, top + py * step, left + (px + 1) * step, top + (py + 1) * step);
                    if (c != 0) out.setRGB(v * PLOT_W + px, py, despill(c, 24));
                }
            }
            dropSpecks(out);
            ImageIO.write(out, "png", new File("assets/textures/" + names[n] + ".png"));
        }
    }

    /** @param fit çizimin en uzun kenarı; bottom çizimin alt kenarı (fit/2 + orta ise ortalanır) */
    static void convert(String raw, int cols, int rows, int size, int fit, int bottom, String... names) throws Exception {
        File file = new File("assets/textures/" + raw + ".jpg");
        if (!file.exists()) return;
        BufferedImage src = ImageIO.read(file);
        int cw = src.getWidth() / cols, ch = src.getHeight() / rows;
        for (int n = 0; n < names.length; n++) {
            int ox = n % cols * cw, oy = n / cols * ch, x0 = cw, y0 = ch, x1 = 0, y1 = 0;
            for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) if (solid(src.getRGB(ox + x, oy + y)) > .6f) {
                x0 = Math.min(x0, x);
                y0 = Math.min(y0, y);
                x1 = Math.max(x1, x);
                y1 = Math.max(y1, y);
            }
            double step = Math.max(x1 - x0 + 1, y1 - y0 + 1) / (double) fit;
            double left = (x0 + x1 + 1) / 2.0 - size / 2.0 * step;
            double top = size == 80 ? y1 + 1 - bottom * step : (y0 + y1 + 1) / 2.0 - size / 2.0 * step;
            BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            shrink(src, ox, oy, cw, ch, left, top, step, out, 0, 0, size, false);
            ImageIO.write(out, "png", new File("assets/textures/" + names[n] + ".png"));
        }
    }

    /** Halat, sarmaşık kırbaç, cida ve tasma; oyunda uzayıp kıvrılan ince parçalar tek dosyadadır (Art.java yerlerini bilir). */
    static void ropes() throws Exception {
        BufferedImage src = ImageIO.read(new File("assets/textures/ropes_raw.jpg")), out = new BufferedImage(256, 64, BufferedImage.TYPE_INT_ARGB);
        // Halattan dört tam burgu alınır ki uç uca eklenince ek yeri görünmesin
        band(src, 341, 84, 477, 136, out, 0, 0, 24, 9, .45);
        band(src, 105, 204, 1240, 362, out, 0, 10, 240, 33, 0);
        band(src, 105, 414, 1240, 498, out, 0, 44, 72, 8, .15);
        band(src, 546, 550, 799, 714, out, 80, 44, 20, 13, .3);
        ImageIO.write(out, "png", new File("assets/textures/ropes.png"));
    }

    /** Dikdörtgeni en boy oranına bakmadan w × h piksele indirir; mute rengi griye yaklaştırıp oyunun loş tonuna uydurur. */
    private static void band(BufferedImage src, int x0, int y0, int x1, int y1, BufferedImage out, int dx, int dy, int w, int h, double mute) {
        double sx = (x1 - x0) / (double) w, sy = (y1 - y0) / (double) h;
        for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) {
            int c = despill(average(src, x0, y0, x1 - x0, y1 - y0, px * sx, py * sy, (px + 1) * sx, (py + 1) * sy), 0);
            if (c == 0) continue;
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            double gray = r * .35 + g * .5 + b * .15, dim = 1 - mute * .2;
            out.setRGB(dx + px, dy + py, 255 << 24 | (int) ((r + (gray - r) * mute) * dim) << 16 | (int) ((g + (gray - g) * mute) * dim) << 8 | (int) ((b + (gray - b) * mute) * dim));
        }
    }

    /** Satırın üst sınırı: sütunda eşit bölünmüş çizgiye en yakın boş şeridin ortası; uzun bacalar komşu satıra taşabiliyor. */
    private static int gap(BufferedImage src, int ox, int cw, int row, int rows) {
        int h = src.getHeight(), at = h * row / rows;
        if (row == 0 || row == rows) return at;
        for (int d = 0; d < h / rows / 3; d++) for (int y : new int[]{at - d, at + d}) {
            if (!empty(src, ox, cw, y)) continue;
            int a = y, b = y;
            while (a > 0 && empty(src, ox, cw, a - 1)) a--;
            while (b < h - 1 && empty(src, ox, cw, b + 1)) b++;
            return (a + b) / 2;
        }
        return at;
    }

    private static boolean empty(BufferedImage src, int ox, int cw, int y) {
        for (int x = ox; x < ox + cw; x++) if (solid(src.getRGB(x, y)) > .6f) return false;
        return true;
    }

    /** Izgarayı tek dosyada tutar. Bütün kareler aynı ölçekle küçülür; çizimler yatayda ortalanır, alt kenarları base satırına oturur. */
    static void sheet(String raw, int cols, int rows, int size, int fit, int base, String name) throws Exception {
        File file = new File("assets/textures/" + raw + ".jpg");
        if (!file.exists()) return;
        BufferedImage src = ImageIO.read(file), out = new BufferedImage(cols * size, rows * size, BufferedImage.TYPE_INT_ARGB);
        int cw = src.getWidth() / cols, ch = src.getHeight() / rows, longest = 0;
        int[][] box = new int[cols * rows][];
        for (int n = 0; n < box.length; n++) {
            int[] b = {cw, ch, 0, 0};
            for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) if (solid(src.getRGB(n % cols * cw + x, n / cols * ch + y)) > .6f) {
                b = new int[]{Math.min(b[0], x), Math.min(b[1], y), Math.max(b[2], x), Math.max(b[3], y)};
            }
            longest = Math.max(longest, Math.max(b[2] - b[0], b[3] - b[1]) + 1);
            box[n] = b;
        }
        double step = longest / (double) fit;
        for (int n = 0; n < box.length; n++) {
            double left = (box[n][0] + box[n][2] + 1) / 2.0 - size / 2.0 * step, top = box[n][3] + 1 - base * step;
            shrink(src, n % cols * cw, n / cols * ch, cw, ch, left, top, step, out, n % cols * size, n / cols * size, size, name.equals("crops"));
        }
        ImageIO.write(out, "png", new File("assets/textures/" + name + ".png"));
    }

    /**
     * 4 × 2 canavar veya asker sayfası: üstte yürüyüş, altta saldırı. Uzanan kol ya da silah gövdeyi kaydırmasın diye
     * kareler ayakların ortasından hizalanır.
     */
    static BufferedImage figures(String raw, int size, int base, String name, int spare) throws Exception {
        File file = new File("assets/textures/" + raw + ".jpg");
        if (!file.exists()) return null;
        BufferedImage src = ImageIO.read(file), out = new BufferedImage(4 * size, 2 * size, BufferedImage.TYPE_INT_ARGB);
        int cw = src.getWidth() / 4, ch = src.getHeight() / 2;
        double[] middle = new double[8], floor = new double[8];
        double side = 0, tall = 0;
        for (int n = 0; n < 8; n++) {
            int x0 = cw, x1 = 0, y0 = ch, y1 = 0;
            for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) if (solid(src.getRGB(n % 4 * cw + x, n / 4 * ch + y)) > .6f) {
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                y0 = Math.min(y0, y);
                y1 = Math.max(y1, y);
            }
            double sum = 0, count = 0;
            for (int y = y1 - (y1 - y0) / 4; y <= y1; y++) for (int x = x0; x <= x1; x++) if (solid(src.getRGB(n % 4 * cw + x, n / 4 * ch + y)) > .6f) {
                sum += x;
                count++;
            }
            middle[n] = sum / count + .5;
            floor[n] = y1 + 1;
            side = Math.max(side, Math.max(middle[n] - x0, x1 + 1 - middle[n]));
            tall = Math.max(tall, y1 + 1 - y0);
        }
        double step = Math.max(side / (size / 2.0 - 1), tall / (base - 1.0));
        for (int n = 0; n < 8; n++)
            shrink(src, n % 4 * cw, n / 4 * ch, cw, ch, middle[n] - size / 2.0 * step, floor[n] - base * step, step, out, n % 4 * size, n / 4 * size, size, false, spare);
        dropSpecks(out);
        if (name != null) ImageIO.write(out, "png", new File("assets/textures/" + name + ".png"));
        return out;
    }

    /**
     * Asker sayfası: yan, ön, arka yürüyüş ve saldırı. Yan ile saldırı _raw, ön ile arka _turn_raw dosyasından gelir;
     * ölçek yürüyüş karelerinin boyundan hesaplanır, asker öteki Yugglar gibi 46 piksel olur.
     */
    static void soldier(String name) throws Exception {
        int size = 96, base = 92, tall = 46;
        BufferedImage out = new BufferedImage(4 * size, 4 * size, BufferedImage.TYPE_INT_ARGB);
        String[] files = {name + "_raw", name + "_turn_raw"};
        int[][] rows = {{0, 3}, {1, 2}};
        for (int f = 0; f < 2; f++) {
            BufferedImage src = ImageIO.read(new File("assets/textures/" + files[f] + ".jpg"));
            int cw = src.getWidth() / 4, ch = src.getHeight() / 2;
            double[] step = new double[2], middle = new double[8], floor = new double[8];
            for (int n = 0; n < 8; n++) {
                int y0 = ch, y1 = 0;
                double sum = 0, count = 0;
                for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) if (solid(src.getRGB(n % 4 * cw + x, n / 4 * ch + y)) > .6f) {
                    // Yukarı uzanan silah boyu büyütmesin: ön ve arkada yalnızca gövdenin orta şeridi ölçülür
                    if (f == 0 || Math.abs(x - cw / 2) < cw / 8) y0 = Math.min(y0, y);
                    y1 = Math.max(y1, y);
                }
                // Yanda ayaklardan, ön ve arkada kalkan ayak kaydırmasın diye baştan hizalanır
                int from = f == 0 ? y1 - (y1 - y0) / 4 : y0, to = f == 0 ? y1 : y0 + (y1 - y0) / 5, reach = f == 0 ? cw / 2 : cw / 8;
                for (int y = from; y <= to; y++) for (int x = cw / 2 - reach; x < cw / 2 + reach; x++) if (solid(src.getRGB(n % 4 * cw + x, n / 4 * ch + y)) > .6f) {
                    sum += x;
                    count++;
                }
                middle[n] = sum / count + .5;
                floor[n] = y1 + 1;
                step[n / 4] = Math.max(step[n / 4], (y1 + 1 - y0) / (double) tall);
            }
            if (f == 0) step[1] = step[0]; // Kalkan balta saldırı karesini küçültmesin
            for (int n = 0; n < 8; n++) {
                double s = step[n / 4];
                shrink(src, n % 4 * cw, n / 4 * ch, cw, ch, middle[n] - size / 2.0 * s, floor[n] - base * s, s, out, n % 4 * size, rows[f][n / 4] * size, size, false);
            }
        }
        dropSpecks(out);
        ImageIO.write(out, "png", new File("assets/textures/" + name + ".png"));
    }

    /** Komşu kareden taşan birkaç piksellik kırıntıları siler. */
    private static void dropSpecks(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        boolean[] seen = new boolean[w * h];
        int[] stack = new int[w * h];
        for (int s = 0; s < seen.length; s++) {
            if (seen[s] || img.getRGB(s % w, s / w) >>> 24 == 0) continue;
            int from = 0, to = 0;
            seen[s] = true;
            stack[to++] = s;
            while (from < to) {
                int p = stack[from++], x = p % w, y = p / w;
                for (int k = 0; k < 9; k++) {
                    int nx = x + k % 3 - 1, ny = y + k / 3 - 1;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h || seen[ny * w + nx] || img.getRGB(nx, ny) >>> 24 == 0) continue;
                    seen[ny * w + nx] = true;
                    stack[to++] = ny * w + nx;
                }
            }
            if (to < 16) for (int k = 0; k < to; k++) img.setRGB(stack[k] % w, stack[k] / w, 0);
        }
    }

    private static void shrink(BufferedImage src, int ox, int oy, int cw, int ch, double left, double top, double step,
                               BufferedImage out, int dx, int dy, int size, boolean violet) {
        shrink(src, ox, oy, cw, ch, left, top, step, out, dx, dy, size, violet, 24);
    }

    private static void shrink(BufferedImage src, int ox, int oy, int cw, int ch, double left, double top, double step,
                               BufferedImage out, int dx, int dy, int size, boolean violet, int spare) {
        for (int py = 0; py < size; py++) for (int px = 0; px < size; px++) {
            int c = average(src, ox, oy, cw, ch, left + px * step, top + py * step, left + (px + 1) * step, top + (py + 1) * step);
            if (c == 0) continue;
            int red = c >> 16 & 255, green = c >> 8 & 255;
            if (violet && dy == 0 && red * 4 > 7 * green && red > 90) { // Yemeklik mantarın şapkası, yabani mantarın moruyla aynı
                out.setRGB(dx + px, dy + py, 255 << 24 | red * 62 / 100 << 16 | (green * 3 + red) / 5 << 8 | Math.min(255, red * 82 / 100));
                continue;
            }
            out.setRGB(dx + px, dy + py, despill(c, spare));
        }
    }

    /** Kaynaktaki dikdörtgenin ortalama rengi; çoğu zeminse 0 (saydam). */
    private static int average(BufferedImage src, int ox, int oy, int cw, int ch, double left, double top, double right, double bottom) {
        double a = 0, r = 0, g = 0, b = 0;
        int count = 0;
        for (int y = (int) Math.floor(top); y < bottom; y++)
            for (int x = (int) Math.floor(left); x < right; x++) {
                count++;
                if (x < 0 || y < 0 || x >= cw || y >= ch) continue;
                int p = src.getRGB(ox + x, oy + y);
                float s = solid(p);
                a += s;
                r += (p >> 16 & 255) * s;
                g += (p >> 8 & 255) * s;
                b += (p & 255) * s;
            }
        if (a / count < .35) return 0;
        return 255 << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
    }

    /** Kenara bulaşan eflatunu temizler; ince parçalarda kenar baskın olduğu için spare 0 verilir. */
    private static int despill(int c, int spare) {
        int red = c >> 16 & 255, green = c >> 8 & 255, blue = c & 255, spill = Math.max(0, Math.min(red, blue) - green - spare);
        return c - (spill << 16) - spill;
    }

    /** 0 zemin, 1 çizim. */
    static float solid(int p) {
        int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
        float key = (Math.min(r, b) - g) / 255f;
        return Math.max(0f, Math.min(1f, (.62f - key) / .3f));
    }
}
