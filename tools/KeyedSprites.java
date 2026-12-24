import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Eflatun zeminli ham görselleri oyunun okuduğu saydam karelere çevirir: zemini siler, çizimi kırpar,
 * hedef boya küçültür. Atölye yapısı 80, atölye ürünleri 40 pikseldir.
 *
 * Proje kökünden çalıştır: java tools/KeyedSprites.java
 */
class KeyedSprites {
    public static void main(String[] args) throws Exception {
        convert("workshop_raw", 1, 1, 80, 78, 78, "workshop");
        convert("workshop_goods_raw", 3, 2, 40, 38, 20, "tools_24", "harness_24", "beam_24", "monument_24", "runecore_24", "extract_24");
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
                out.setRGB(px, py, 255 << 24 | red - spill << 16 | green << 8 | blue - spill);
            }
            ImageIO.write(out, "png", new File("assets/textures/" + names[n] + ".png"));
        }
    }

    /** 0 zemin, 1 çizim. */
    static float solid(int p) {
        int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
        float key = (Math.min(r, b) - g) / 255f;
        return Math.max(0f, Math.min(1f, (.62f - key) / .3f));
    }
}
