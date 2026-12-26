import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Askeri görseller. Askerin yan yürüyüşü ve saldırısı Gemini sayfasından (soldier_*_raw.jpg) kesilir; önden ve arkadan
 * görünüşü Yugg karelerine donanım giydirilerek, yapılar var olan yapı görsellerinden, simgeler elle çizilerek üretilir.
 *
 * Proje kökünden çalıştır: java tools/WarArt.java
 */
class WarArt {
    static final int CELL = 96, BASE = 92, YUGG = 64, YUGG_BASE = 61, TALL = 46;
    static final int[] COPPER = {0x2e1510, 0x6e3420, 0xb35c34, 0xd98350, 0xf6bd86}, RED = {0x240d10, 0x561c1c, 0x8c2f28, 0xb24a38, 0xd4745a},
            STEEL = {0x1d222b, 0x434b59, 0x78828f, 0xaab3bd, 0xdde3e8}, WOOD = {0x24150e, 0x4c2e1c, 0x7a4c2c, 0x9c683e, 0xc08c58},
            BASALT = {0x14171e, 0x2c323d, 0x454d5b, 0x667081, 0x8d98aa};

    public static void main(String[] args) throws Exception {
        soldier("soldier_guard", true);
        soldier("soldier_cida", false);
        smithy();
        armory();
        barracks();
        tower();
        axe();
        javelins();
        vest();
        cuirass();
    }

    static BufferedImage read(String name) throws Exception {
        BufferedImage in = ImageIO.read(new File("assets/textures/" + name)), out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.createGraphics().drawImage(in, 0, 0, null);
        return out;
    }
    static void write(BufferedImage img, String name) throws Exception { ImageIO.write(img, "png", new File("assets/textures/" + name + ".png")); }

    // --- Askerler ---

    static void soldier(String name, boolean guard) throws Exception {
        BufferedImage raw = read(name + "_raw.jpg"), yugg = read("yugg_sheet.png"), out = new BufferedImage(4 * CELL, 4 * CELL, BufferedImage.TYPE_INT_ARGB);
        int cw = raw.getWidth() / 4, ch = raw.getHeight() / 2;
        // Ölçek yürüyüş karelerinin boyundan gelir; asker öteki Yugglarla aynı boyda olur
        double step = 0;
        for (int i = 0; i < 4; i++) {
            int[] b = box(raw, i * cw, 0, cw, ch);
            step = Math.max(step, (b[3] - b[1] + 1) / (double) TALL);
        }
        for (int n = 0; n < 8; n++) {
            int ox = n % 4 * cw, oy = n / 4 * ch;
            int[] b = box(raw, ox, oy, cw, ch);
            double sum = 0, count = 0;
            for (int y = b[3] - (int) (TALL * step / 4); y <= b[3]; y++) for (int x = b[0]; x <= b[2]; x++) if (KeyedSolid.of(raw.getRGB(ox + x, oy + y)) > .6f) {
                sum += x;
                count++;
            }
            double left = sum / count + .5 - CELL / 2.0 * step, top = b[3] + 1 - BASE * step;
            int dy = (n < 4 ? 0 : 3) * CELL, dx = n % 4 * CELL;
            for (int py = 0; py < CELL; py++) for (int px = 0; px < CELL; px++) {
                int c = sample(raw, ox, oy, cw, ch, left + px * step, top + py * step, step);
                if (c != 0) out.setRGB(dx + px, dy + py, c);
            }
        }
        for (int view = 1; view <= 2; view++) for (int i = 0; i < 4; i++) {
            BufferedImage cell = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
            BufferedImage body = yugg.getSubimage(i * YUGG, view * YUGG, YUGG, YUGG);
            int dx = (CELL - YUGG) / 2, dy = BASE - YUGG_BASE, head = headTop(body);
            boolean back = view == 2;
            if (back) weapon(cell, dx, dy + head, guard, true);
            for (int y = 0; y < YUGG; y++) for (int x = 0; x < YUGG; x++) {
                int c = body.getRGB(x, y);
                if (c >>> 24 == 0) continue;
                int side = Math.abs(x - 31), row = y - head;
                if (guard) {
                    boolean helmet = side < 10 && (back ? row < 11 : row < 5 || side > 6 && row < 13);
                    boolean plate = row >= 13 && row < 30 && side < 11, shoulder = row >= 7 && row < 15 && side >= 10 && side < 19;
                    if (helmet || plate || shoulder) c = ramp(COPPER, light(c) * .72f);
                } else if (side < 10 && row >= 4 && row < 7) c = ramp(WOOD, light(c));
                else if (back && row >= 11 && row < 30 && side < 10) c = ramp(WOOD, light(c) * .85f);
                cell.setRGB(dx + x, dy + y, c | 0xff000000);
            }
            if (!back) weapon(cell, dx, dy + head, guard, false);
            Graphics2D g = out.createGraphics();
            g.drawImage(cell, i * CELL, view * CELL, null);
            g.dispose();
        }
        write(out, name);
    }

    private static int headTop(BufferedImage cell) {
        for (int y = 0; y < YUGG; y++) for (int x = 24; x < 40; x++) if (cell.getRGB(x, y) >>> 24 != 0) return y;
        return 0;
    }

    private static void weapon(BufferedImage cell, int dx, int top, boolean guard, boolean back) {
        if (guard) {
            line(cell, dx + 15, top + 35, dx + 48, top + 13, 3, WOOD);
            blade(cell, dx + 47, top + 13, back ? -1 : 1, 8);
        } else {
            line(cell, dx + 49, top + 42, dx + 49, top + 3, 2, WOOD);
            tip(cell, dx + 49, top - 3, 5);
        }
    }

    // --- Yapılar ---

    static void smithy() throws Exception {
        BufferedImage img = read("workshop.png");
        for (int y = 0; y < 46; y++) for (int x = 0; x < 80; x++) { // Mavi arduvaz çatı kor kırmızısı olur
            int c = img.getRGB(x, y);
            if (c >>> 24 != 0 && (c & 255) > (c >> 16 & 255)) img.setRGB(x, y, ramp(RED, light(c) * 1.25f));
        }
        glow(img, 27, 55, 9, 0xff7a24);
        block(img, 22, 55, 11, 5, STEEL);
        block(img, 25, 60, 5, 4, STEEL);
        sign(img, 40, 30, 9);
        line(img, 36, 35, 43, 27, 2, WOOD);
        blade(img, 43, 27, 1, 5);
        write(img, "smithy");
    }

    static void armory() throws Exception {
        BufferedImage img = read("house.png");
        for (int y = 4; y < 50; y++) for (int x = 18; x < 80; x++) { // Çatının demir kuşakları bakıra döner
            int c = img.getRGB(x, y);
            if (c >>> 24 != 0 && (c & 255) >= (c >> 16 & 255) && light(c) > .2f && x > 29) img.setRGB(x, y, ramp(COPPER, light(c) * 1.5f));
        }
        shield(img, 56, 49, 8);
        shield(img, 13, 56, 5);
        write(img, "armory");
    }

    static void barracks() throws Exception {
        BufferedImage img = read("mason.png");
        for (int y = 0; y < 47; y++) for (int x = 0; x < 80; x++) {
            int c = img.getRGB(x, y);
            if (c >>> 24 != 0 && (y < 26 || x > 8 && x < 57 && y < 44 - Math.max(0, 40 - x) / 2) && light(c) > .1f) img.setRGB(x, y, ramp(RED, light(c) * 1.1f));
        }
        for (int k = 0; k < 3; k++) { // Mızraklık
            line(img, 18 + k * 6, 62 + k, 21 + k * 6, 41 + k, 2, WOOD);
            tip(img, 21 + k * 6, 37 + k, 4);
        }
        banner(img, 44, 34);
        banner(img, 73, 28);
        write(img, "barracks");
    }

    static void tower() throws Exception {
        BufferedImage img = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB), house = read("house.png"), roof = read("mason.png");
        Graphics2D g = img.createGraphics();
        g.setClip(new Polygon(new int[]{0, 40, 80, 80, 40, 0}, new int[]{55, 38, 55, 60, 80, 60}, 6));
        g.drawImage(house, 0, 0, null); // Taş kaide
        g.setClip(null);
        for (int x = 0; x < 34; x++) { // Yukarı doğru daralan bazalt gövde
            int edge = x < 17 ? x : 33 - x, foot = 60 + edge / 2;
            for (int y = 26 + edge / 2; y <= foot; y++) {
                int narrow = (66 - y) / 12;
                if (x < narrow || x > 33 - narrow) continue;
                int row = (y - edge / 2) / 5, joint = (x + row % 2 * 4) % 8;
                float l = (x < 17 ? .72f : .46f) + ((x / 4 * 31 + row * 17) % 5 - 2) * .035f;
                if (joint == 0 || (y - edge / 2) % 5 == 0) l -= .25f;
                if (x == narrow || x == 33 - narrow || y == foot) l = .02f;
                if (x == 16 || x == 17) l += .1f;
                img.setRGB(23 + x, y, ramp(BASALT, l));
            }
        }
        block(img, 31, 52, 6, 9, WOOD);
        block(img, 47, 41, 3, 6, BASALT);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        for (int k = 0; k < 5; k++) block(img, 17 + k, 29 + k / 2, 46 - 2 * k, 2, WOOD);
        for (int k = 0; k < 4; k++) {
            line(img, 27 + k * 7, 30, 29 + k * 7, 14, 1, WOOD);
            tip(img, 29 + k * 7, 12, 3);
        }
        BufferedImage top = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
        Graphics2D t = top.createGraphics();
        t.setClip(new Polygon(new int[]{0, 22, 80, 80, 72, 72, 44, 44, 12, 12, 0}, new int[]{18, 0, 20, 30, 30, 72, 72, 45, 30, 60, 60}, 11));
        t.drawImage(roof, 0, 0, null);
        AffineTransform at = AffineTransform.getTranslateInstance(16, -1);
        at.scale(.6, .5);
        g.drawImage(top, at, null);
        for (int y = 0; y < 80; y++) for (int x = 0; x < 80; x++) { // Yarı saydam kenarı temizle
            int c = img.getRGB(x, y);
            img.setRGB(x, y, c >>> 24 < 128 ? 0 : c | 0xff000000);
        }
        write(img, "tower");
    }

    // --- Ürün simgeleri ---

    static void axe() throws Exception {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        line(img, 7, 35, 27, 10, 4, WOOD);
        line(img, 11, 30, 14, 27, 5, COPPER);
        blade(img, 26, 11, 1, 11);
        blade(img, 26, 11, -1, 8);
        write(img, "waraxe_24");
    }

    static void javelins() throws Exception {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        for (int k = 0; k < 3; k++) {
            int x = 6 + k * 8;
            line(img, x, 36, x + 9, 12, 3, WOOD);
            tip(img, x + 11, 6, 8);
        }
        block(img, 8, 23, 24, 5, COPPER);
        write(img, "cida_24");
    }

    static void vest() throws Exception {
        write(torso(WOOD, true), "wovenarmor_24");
    }

    static void cuirass() throws Exception {
        write(torso(COPPER, false), "platearmor_24");
    }

    private static BufferedImage torso(int[] tones, boolean woven) {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        for (int y = 3; y < 37; y++) for (int x = 3; x < 37; x++) if (inTorso(x, y)) {
            boolean rim = !inTorso(x - 1, y) || !inTorso(x + 1, y) || !inTorso(x, y - 1) || !inTorso(x, y + 1);
            double dx = (x - 14) / 22.0, dy = (y - 12) / 26.0;
            float l = (float) (.86 - dx * dx * .7 - Math.max(0, dy) * .55);
            if (woven) l += (x / 2 + y / 2) % 2 == 0 ? -.2f : .02f;
            else if (Math.abs(x - 19.5) < 1) l -= .25f; // Göğüs ortası
            else if (y == 22 + Math.abs(x - 20) / 4 || y == 28 + Math.abs(x - 20) / 4) l -= .3f;
            else if (Math.hypot(x - 14, y - 14) < 3) l += .25f;
            if (woven && (y == 27 || y == 28)) l = .25f;
            img.setRGB(x, y, rim ? 0xff1a1016 : ramp(tones, l));
        }
        return img;
    }
    private static boolean inTorso(int x, int y) {
        double s = Math.abs(x - 19.5);
        if (y < 4 || y > 35) return false;
        if (y < 11) return s > 4 + (10 - y) * .1 && s < 11 + (y - 4) * .7 && (s > 6.5 || y > 8);
        if (y < 17) return s < 15.5 - (y - 11) * .6;
        return s < 11.5 + (y > 27 ? (y - 27) * .35 : 0);
    }

    // --- Çizim parçaları ---

    static int ramp(int[] tones, float l) {
        float p = Math.max(0, Math.min(.999f, l)) * (tones.length - 1);
        int a = tones[(int) p], b = tones[(int) p + 1];
        float f = p - (int) p;
        int r = (int) ((a >> 16 & 255) * (1 - f) + (b >> 16 & 255) * f), g = (int) ((a >> 8 & 255) * (1 - f) + (b >> 8 & 255) * f), u = (int) ((a & 255) * (1 - f) + (b & 255) * f);
        return 0xff000000 | r << 16 | g << 8 | u;
    }
    static float light(int c) { return ((c >> 16 & 255) * .3f + (c >> 8 & 255) * .59f + (c & 255) * .11f) / 215f; }

    private static void dot(BufferedImage img, int x, int y, int c) { if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, c); }

    /** Koyu çerçeveli, üst kenarı ışıklı çubuk. */
    static void line(BufferedImage img, int x0, int y0, int x1, int y1, int thick, int[] tones) {
        double len = Math.hypot(x1 - x0, y1 - y0), ux = (x1 - x0) / len, uy = (y1 - y0) / len, half = thick / 2.0;
        for (int pass = 0; pass < 2; pass++) for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
            double along = (x - x0) * ux + (y - y0) * uy, off = (x - x0) * -uy + (y - y0) * ux, grow = pass == 0 ? 1 : 0;
            if (along < -grow || along > len + grow || Math.abs(off) > half + grow - .2) continue;
            dot(img, x, y, pass == 0 ? 0xff1a1016 : ramp(tones, off * (ux >= 0 ? 1 : -1) < 0 ? .8f : .5f));
        }
    }

    /** Hilal balta ağzı. */
    static void blade(BufferedImage img, int cx, int cy, int dir, int r) {
        for (int y = -r - 1; y <= r + 1; y++) for (int x = 0; x <= r + 1; x++) {
            double d = Math.hypot(x, y), reach = 1.5 + x * .95;
            if (Math.abs(y) > reach + 1 || d > r + 1) continue;
            boolean rim = Math.abs(y) > reach || d > r;
            dot(img, cx + dir * x, cy + y, rim ? 0xff14161c : ramp(STEEL, d > r - 2 ? .95f : y < 0 ? .62f : .42f));
        }
    }

    /** Yukarı bakan cida ucu. */
    static void tip(BufferedImage img, int cx, int cy, int tall) {
        for (int y = -1; y <= tall; y++) {
            int wide = Math.max(0, y < tall * 2 / 3 ? (y + 1) / 2 : tall - y);
            for (int x = -wide - 1; x <= wide + 1; x++) dot(img, cx + x, cy + y, Math.abs(x) > wide || y < 0 ? 0xff14161c : ramp(STEEL, x < 0 ? .95f : .6f));
        }
    }

    static void block(BufferedImage img, int x, int y, int w, int h, int[] tones) {
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++)
            dot(img, x + i, y + j, i == 0 || j == h - 1 || i == w - 1 ? ramp(tones, .05f) : ramp(tones, j == 0 ? .85f : .5f));
    }

    static void sign(BufferedImage img, int cx, int cy, int r) {
        for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
            double d = Math.hypot(x, y);
            if (d <= r) dot(img, cx + x, cy + y, d > r - 1.2 ? 0xff1a1016 : d > r - 2.6 ? ramp(COPPER, .7f) : ramp(WOOD, x + y < 0 ? .55f : .35f));
        }
    }

    static void shield(BufferedImage img, int cx, int cy, int r) {
        for (int y = -r; y <= r + r / 2; y++) for (int x = -r; x <= r; x++) {
            double wide = y < 0 ? r : r * Math.sqrt(Math.max(0, 1 - y * y / (2.25 * r * r)));
            if (Math.abs(x) > wide) continue;
            boolean rim = Math.abs(x) > wide - 1.2 || y == -r || y >= r + r / 2 - 1;
            dot(img, cx + x, cy + y, rim ? 0xff1a1016 : Math.hypot(x, y) < r / 3.0 ? ramp(STEEL, .9f) : ramp(COPPER, .75f - (x + y) * .5f / r));
        }
    }

    static void banner(BufferedImage img, int x, int y) {
        for (int j = 0; j < 18; j++) for (int i = 0; i < 7; i++) {
            if (j > 14 && Math.abs(i - 3) < j - 14) continue;
            boolean rim = i == 0 || i == 6 || j == 0;
            dot(img, x + i, y + j, rim ? 0xff2a0c10 : i == 3 && j > 3 && j < 11 || j == 6 && i > 1 && i < 5 ? ramp(COPPER, .95f) : ramp(RED, i < 3 ? .8f : .6f));
        }
    }

    static void glow(BufferedImage img, int cx, int cy, int r, int color) {
        for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
            double a = .75 * (1 - Math.hypot(x, y) / r);
            if (a <= 0) continue;
            int c = img.getRGB(cx + x, cy + y);
            if (c >>> 24 == 0) continue;
            int o = 0xff000000;
            for (int s = 0; s <= 16; s += 8) o |= (int) Math.min(255, (c >> s & 255) * (1 - a) + (color >> s & 255) * a) << s;
            img.setRGB(cx + x, cy + y, o);
        }
    }

    // --- Eflatun zeminli sayfadan kesme ---

    static final class KeyedSolid {
        static float of(int p) {
            float key = (Math.min(p >> 16 & 255, p & 255) - (p >> 8 & 255)) / 255f;
            return Math.max(0f, Math.min(1f, (.62f - key) / .3f));
        }
    }

    private static int[] box(BufferedImage src, int ox, int oy, int w, int h) {
        int[] b = {w, h, 0, 0};
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (KeyedSolid.of(src.getRGB(ox + x, oy + y)) > .6f) {
            b[0] = Math.min(b[0], x);
            b[1] = Math.min(b[1], y);
            b[2] = Math.max(b[2], x);
            b[3] = Math.max(b[3], y);
        }
        return b;
    }

    private static int sample(BufferedImage src, int ox, int oy, int cw, int ch, double left, double top, double step) {
        double a = 0, r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = (int) Math.floor(top); y < top + step; y++) for (int x = (int) Math.floor(left); x < left + step; x++) {
            n++;
            if (x < 0 || y < 0 || x >= cw || y >= ch) continue;
            int p = src.getRGB(ox + x, oy + y);
            float s = KeyedSolid.of(p);
            a += s;
            r += (p >> 16 & 255) * s;
            g += (p >> 8 & 255) * s;
            b += (p & 255) * s;
        }
        if (a / n < .35) return 0;
        int red = (int) (r / a), green = (int) (g / a), blue = (int) (b / a), spill = Math.max(0, Math.min(red, blue) - green - 24);
        return 0xff000000 | red - spill << 16 | green << 8 | blue - spill;
    }
}
