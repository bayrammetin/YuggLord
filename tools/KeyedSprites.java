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
        convert("workshop_raw", 1, 1, 80, 78, 78, "workshop");
        convert("workshop_goods_raw", 3, 2, 40, 38, 20, "tools_24", "harness_24", "beam_24", "monument_24", "runecore_24", "extract_24");
        convert("goods_farm_raw", 4, 2, 40, 38, 20, "fibershroom_24", "calmshroom_24", "fiber_24", "pulp_24", "cloth_24", "chitin_24", "hide_24", "huntgear_24");
        convert("weaver_raw", 1, 1, 80, 78, 78, "weaver");
        sheet("crops_raw", 3, 3, 48, 46, 46, "crops");
        sheet("barn_raw", 3, 1, 144, 136, 140, "barn");
        sheet("bull_raw", 4, 2, 96, 86, 92, "bull");
        sheet("bear_raw", 4, 2, 96, 84, 92, "bear");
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

    private static void shrink(BufferedImage src, int ox, int oy, int cw, int ch, double left, double top, double step,
                               BufferedImage out, int dx, int dy, int size, boolean violet) {
        for (int py = 0; py < size; py++) for (int px = 0; px < size; px++) {
            double a = 0, r = 0, g = 0, b = 0;
            int count = 0;
            for (int y = (int) Math.floor(top + py * step); y < top + (py + 1) * step; y++)
                for (int x = (int) Math.floor(left + px * step); x < left + (px + 1) * step; x++) {
                    count++;
                    if (x < 0 || y < 0 || x >= cw || y >= ch) continue;
                    int p = src.getRGB(ox + x, oy + y);
                    float s = solid(p);
                    a += s;
                    r += (p >> 16 & 255) * s;
                    g += (p >> 8 & 255) * s;
                    b += (p & 255) * s;
                }
            if (a / count < .35) continue;
            int red = (int) (r / a), green = (int) (g / a), blue = (int) (b / a);
            int spill = Math.max(0, Math.min(red, blue) - green - 24); // Kenara bulaşan eflatun
            if (violet && dy == 0 && red * 4 > 7 * green && red > 90) { // Yemeklik mantarın şapkası, yabani mantarın moruyla aynı
                out.setRGB(dx + px, dy + py, 255 << 24 | red * 62 / 100 << 16 | (green * 3 + red) / 5 << 8 | Math.min(255, red * 82 / 100));
                continue;
            }
            out.setRGB(dx + px, dy + py, 255 << 24 | red - spill << 16 | green << 8 | blue - spill);
        }
    }

    /** 0 zemin, 1 çizim. */
    static float solid(int p) {
        int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
        float key = (Math.min(r, b) - g) / 255f;
        return Math.max(0f, Math.min(1f, (.62f - key) / .3f));
    }
}
