import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/**
 * Atölye yapısını ve beş atölye ürününü çizer. Yapı, taş atölyesinin iskeletinden türetilir:
 * aynalanır, çatısı arduvaza boyanır, içine alet panosu ve örs konur.
 *
 * Proje kökünden çalıştır: java tools/WorkshopArt.java
 */
class WorkshopArt {
    static final int K = 10;
    static final Color INK = new Color(0x1c1620);

    public static void main(String[] args) throws Exception {
        save("tools_24", goods(WorkshopArt::tools));
        save("harness_24", goods(WorkshopArt::harness));
        save("beam_24", goods(WorkshopArt::beam));
        save("monument_24", goods(WorkshopArt::monument));
        save("runecore_24", goods(WorkshopArt::runeCore));
        save("workshop", workshop());
    }

    static void save(String name, BufferedImage im) throws Exception {
        ImageIO.write(im, "png", new File("assets/textures/" + name + ".png"));
    }

    // --- Ortak ---

    static BufferedImage draw(int size, Consumer<Graphics2D> art) {
        BufferedImage big = new BufferedImage(size * K, size * K, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(K, K);
        art.accept(g);
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Random grain = new Random(7);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            long a = 0, r = 0, gr = 0, b = 0;
            for (int j = 0; j < K; j++) for (int i = 0; i < K; i++) {
                int p = big.getRGB(x * K + i, y * K + j), al = p >>> 24;
                a += al;
                r += (p >> 16 & 255) * al;
                gr += (p >> 8 & 255) * al;
                b += (p & 255) * al;
            }
            if (a < 40 * K * K) continue;
            float n = 1f + (grain.nextFloat() - .5f) * .13f;
            out.setRGB(x, y, (int) (a / (K * K)) << 24 | clamp(r / (float) a * n) << 16 | clamp(gr / (float) a * n) << 8 | clamp(b / (float) a * n));
        }
        return out;
    }

    static BufferedImage goods(Consumer<Graphics2D> art) {
        BufferedImage im = draw(40, art), out = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 40; y++) for (int x = 0; x < 40; x++) {
            int p = im.getRGB(x, y);
            if (p >>> 24 > 150) {
                out.setRGB(x, y, p | 0xff000000);
                continue;
            }
            boolean edge = false;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int a = x + d[0], b = y + d[1];
                if (a >= 0 && b >= 0 && a < 40 && b < 40 && im.getRGB(a, b) >>> 24 > 150) edge = true;
            }
            if (edge) out.setRGB(x, y, 0xe61c1620);
        }
        return out;
    }

    static int clamp(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    static Path2D poly(double... p) {
        Path2D s = new Path2D.Double();
        s.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) s.lineTo(p[i], p[i + 1]);
        s.closePath();
        return s;
    }

    /** Yüzeyi yukarıdan aşağı koyulaşan renkle doldurur, kenarına ince koyu çizgi çeker. */
    static void face(Graphics2D g, Shape s, int light, int dark) {
        Rectangle2D b = s.getBounds2D();
        g.setPaint(new GradientPaint((float) b.getX(), (float) b.getY(), new Color(light), (float) b.getMaxX(), (float) b.getMaxY(), new Color(dark)));
        g.fill(s);
        g.setColor(INK);
        g.setStroke(new BasicStroke(.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
    }

    static void line(Graphics2D g, int color, double width, double... p) {
        Path2D s = new Path2D.Double();
        s.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) s.lineTo(p[i], p[i + 1]);
        g.setColor(new Color(color, true).getAlpha() == 0 ? new Color(color) : new Color(color, true));
        g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
    }

    static void dot(Graphics2D g, int color, double x, double y, double r) {
        g.setColor(new Color(color));
        g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    }

    static void glow(Graphics2D g, int color, double x, double y, double r, int alpha) {
        Color c = new Color(color);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[]{0f, 1f},
                new Color[]{new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha), new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
        g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    }

    // --- Ürünler ---

    static void tools(Graphics2D g) {
        AffineTransform base = g.getTransform();
        // Keski
        g.rotate(Math.toRadians(42), 20, 21);
        face(g, new RoundRectangle2D.Double(17.6, 21, 4.8, 16, 2, 2), 0xb07a44, 0x5e3a20);
        face(g, new Rectangle2D.Double(17, 18.4, 6, 3), 0xe8b060, 0x8a5a28);
        face(g, poly(17.6, 18.4, 18.2, 5, 21.8, 5, 22.4, 18.4), 0xd4dae4, 0x6a7280);
        face(g, poly(18.2, 5, 16.6, 2.4, 23.4, 2.4, 21.8, 5), 0xf0f4fa, 0x98a2b0);
        g.setTransform(base);
        // Çekiç
        g.rotate(Math.toRadians(-42), 20, 21);
        face(g, new RoundRectangle2D.Double(17.9, 10, 4.2, 27, 2, 2), 0xc08a50, 0x6a4224);
        line(g, 0xffd9a872, .8, 19, 14, 19, 35);
        face(g, new RoundRectangle2D.Double(9.5, 3.6, 21, 9.4, 2.4, 2.4), 0xf0935a, 0x9a4420);
        face(g, new Rectangle2D.Double(8, 2.8, 4.6, 11), 0xffb27c, 0xb4562a);
        face(g, new Rectangle2D.Double(27.4, 2.8, 4.6, 11), 0xe88a50, 0x8a3a1a);
        line(g, 0xffffd8b0, .9, 13.6, 5, 26.4, 5);
        g.setTransform(base);
        // Bağ
        face(g, new RoundRectangle2D.Double(14.6, 18.4, 10.8, 5.6, 3, 3), 0xd8b070, 0x8a6434);
        line(g, 0xff6a4824, .7, 15.4, 20.3, 24.8, 20.3);
        line(g, 0xff6a4824, .7, 15.4, 22.2, 24.8, 22.2);
    }

    static void harness(Graphics2D g) {
        // Kayışlar
        for (int side = -1; side <= 1; side += 2) {
            double c = 20;
            line(g, 0xff1c1620, 5.2, c + side * 10, 13, c + side * 15.5, 24, c + side * 12, 36);
            line(g, 0xff8a5230, 3.8, c + side * 10, 13, c + side * 15.5, 24, c + side * 12, 36);
            line(g, 0xffb87a48, 1, c + side * 10.4 - .8, 14, c + side * 15.2 - .8, 24);
        }
        // Hamut
        Area ring = new Area(new Ellipse2D.Double(6.5, 2.5, 27, 32));
        ring.subtract(new Area(new Ellipse2D.Double(13, 9.5, 14, 19)));
        face(g, ring, 0xb06c3c, 0x4e2a18);
        g.setColor(new Color(0xd8a068));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{1.6f, 1.6f}, 0f));
        g.draw(new Ellipse2D.Double(9.6, 5.8, 20.8, 25.6));
        // Bronz parçalar
        face(g, new RoundRectangle2D.Double(16, .8, 8, 7.6, 2, 2), 0xffd884, 0xa06a24);
        dot(g, 0x6a4214, 20, 4.6, 1.5);
        for (double[] p : new double[][]{{9.6, 21}, {30.4, 21}}) {
            face(g, new Ellipse2D.Double(p[0] - 3.4, p[1] - 3.4, 6.8, 6.8), 0xffdc90, 0x94601e);
            dot(g, 0x5a3614, p[0], p[1], 1.3);
        }
        face(g, new RoundRectangle2D.Double(15.4, 29.6, 9.2, 7.6, 1.6, 1.6), 0xf4c468, 0x8a5a1e);
        face(g, new Rectangle2D.Double(17.8, 31.7, 4.4, 3.4), 0x6a4020, 0x3a2012);
    }

    static void beam(Graphics2D g) {
        // Eşkenar bakışta I kiriş; uç yüzü solda
        double dx = 24, dy = -12;
        face(g, poly(2.5, 34, 12.5, 39, 12.5 + dx, 39 + dy, 2.5 + dx, 34 + dy), 0x8f9db0, 0x55606f);
        face(g, poly(12.5, 39, 12.5, 36, 12.5 + dx, 36 + dy, 12.5 + dx, 39 + dy), 0x7c8a9c, 0x414b58);
        face(g, poly(9, 34.2, 9, 20.2, 9 + dx, 20.2 + dy, 9 + dx, 34.2 + dy), 0x707d8e, 0x343c48);
        face(g, poly(2.5, 16, 12.5, 21, 12.5 + dx, 21 + dy, 2.5 + dx, 16 + dy), 0xe4ecf6, 0x8e9bac);
        face(g, poly(12.5, 24, 12.5, 21, 12.5 + dx, 21 + dy, 12.5 + dx, 24 + dy), 0xa8b4c4, 0x515c6a);
        face(g, poly(2.5, 16, 12.5, 21, 12.5, 24, 9, 22.3, 9, 34.2, 12.5, 36, 12.5, 39, 2.5, 34, 2.5, 31, 6, 32.7, 6, 20.7, 2.5, 19), 0xc2cedc, 0x66727f);
        for (int i = 0; i < 4; i++) {
            double x = 13 + i * 5.6, y = 27.4 - i * 2.8;
            dot(g, 0x262c36, x + .4, y + .5, 1.5);
            dot(g, 0xc8d2de, x, y, 1.1);
        }
        line(g, 0xffffffff, .8, 5.4, 16.2, 26, 5.9);
    }

    static void monument(Graphics2D g) {
        face(g, poly(3, 33, 20, 38.6, 37, 33, 20, 27.4), 0x8c8a90, 0x55535c);
        face(g, poly(7, 10, 20, 14.6, 20, 36, 7, 31.6), 0xf0ece2, 0xb2aca2);
        face(g, poly(33, 10, 20, 14.6, 20, 36, 33, 31.6), 0xa8a29a, 0x6c6862);
        face(g, poly(7, 10, 20, 1.6, 33, 10, 20, 14.6), 0xffffff, 0xc8c2b8);
        // Oyma: göz ve rünler
        int cut = 0xff4e4a56, gold = 0xffe0a83c;
        line(g, cut, 1.7, 9.6, 19, 13.4, 17.6, 17.4, 21.4, 13.6, 22.8, 9.6, 19);
        dot(g, 0xe0a83c, 13.5, 20.2, 1.4);
        line(g, cut, 1.4, 10, 25.4, 13, 29.6, 13, 25.4);
        line(g, cut, 1.4, 15.4, 27.2, 17.6, 28, 15.4, 31.4, 17.6, 32.2);
        line(g, 0xff3e3a44, 1.4, 23, 18.6, 30, 16.2);
        line(g, 0xff3e3a44, 1.4, 26.6, 17.4, 26.6, 24.8, 23.4, 28.4);
        line(g, 0xff3e3a44, 1.4, 26.6, 24.8, 30, 26);
        line(g, gold, 1, 8.4, 13.4, 20, 17.4, 31.6, 13.4);
        line(g, 0xffffffff, .8, 9, 10, 19.6, 3.2);
    }

    static void runeCore(Graphics2D g) {
        Path2D outer = new Path2D.Double(), inner = new Path2D.Double();
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(22.5 + i * 45), x = Math.cos(a), y = Math.sin(a);
            if (i == 0) {
                outer.moveTo(20 + 18.4 * x, 20 + 18.4 * y);
                inner.moveTo(20 + 13 * x, 20 + 13 * y);
            } else {
                outer.lineTo(20 + 18.4 * x, 20 + 18.4 * y);
                inner.lineTo(20 + 13 * x, 20 + 13 * y);
            }
        }
        outer.closePath();
        inner.closePath();
        face(g, outer, 0x8a7c9c, 0x2e2638);
        face(g, inner, 0x1a1228, 0x120c1c);
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90), x = Math.cos(a), y = Math.sin(a);
            face(g, new Ellipse2D.Double(20 + 15.8 * x - 2.6, 20 + 15.8 * y - 2.6, 5.2, 5.2), 0xffd884, 0x8a5a1e);
            double b = a + Math.PI / 4;
            line(g, 0xff70f0ff, 1.3, 20 + 14.6 * Math.cos(b - .1), 20 + 14.6 * Math.sin(b - .1), 20 + 16 * Math.cos(b + .1), 20 + 16 * Math.sin(b + .1));
        }
        g.setPaint(new RadialGradientPaint(new Point2D.Double(17, 16.5), 13f, new float[]{0f, .35f, .75f, 1f},
                new Color[]{new Color(0xf4ffff), new Color(0x6ceeff), new Color(0x4a6ce8), new Color(0x4a1e96)}));
        g.fill(new Ellipse2D.Double(10, 10, 20, 20));
        line(g, 0xffffffff, 1.6, 20, 13.6, 20, 26.4);
        line(g, 0xffffffff, 1.6, 15.6, 17.4, 20, 21.4, 24.4, 17.4);
        glow(g, 0x9ff6ff, 20, 20, 13, 70);
    }

    // --- Yapı ---

    static BufferedImage workshop() throws Exception {
        BufferedImage mason = ImageIO.read(new File("assets/textures/mason.png"));
        BufferedImage out = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
        Shape roof = poly(61.5, 3, 4, 26, 4, 31, 34.5, 47, 77, 26, 77, 21);
        for (int y = 0; y < 80; y++) for (int x = 0; x < 80; x++) {
            int p = mason.getRGB(79 - x, y);
            if (roof.contains(x + .5, y + .5) && (p >>> 24) > 0) p = slate(p, x, y);
            out.setRGB(x, y, p);
        }
        BufferedImage props = draw(80, WorkshopArt::props);
        // Ön direk eşyaların önünde kalır
        for (int y = 0; y < 80; y++) for (int x = 0; x < 80; x++) {
            int p = props.getRGB(x, y);
            boolean post = x >= 32 && x <= 37 && y >= 40 && y <= 70 || roof.contains(x + .5, y + .5) || x <= 7;
            if (p >>> 24 > 120 && !post) out.setRGB(x, y, p | 0xff000000);
        }
        return out;
    }

    /** Ahşap çatıyı ışığını koruyarak mavi gri arduvaza çevirir. */
    static int slate(int p, int x, int y) {
        float r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
        if (r < b * 1.12f) return p;
        float l = (.4f * r + .45f * g + .15f * b);
        return p & 0xff000000 | clamp(l * .74f) << 16 | clamp(l * .96f) << 8 | clamp(l * 1.18f + 4);
    }

    static void props(Graphics2D g) {
        // Alet panosu
        face(g, poly(9.5, 43, 29, 52.5, 29, 66.5, 9.5, 57), 0x9a6a3c, 0x553420);
        for (int i = 1; i < 4; i++) line(g, 0xff4a2c1a, .6, 9.5, 43 + i * 3.5, 29, 52.5 + i * 3.5);
        line(g, 0xffd4dae4, 1.7, 13.4, 47.4, 13.4, 54);
        line(g, 0xffe08a50, 2.4, 11.8, 46.4, 15.4, 48.2);
        line(g, 0xffc08a50, 1.4, 19, 50.4, 19, 57.6);
        line(g, 0xffb8c2d0, 2.6, 17.4, 49.8, 20.8, 51.4);
        line(g, 0xffc8d2de, 1.2, 23.6, 53, 24.8, 57, 23.6, 60.4);
        line(g, 0xffc8d2de, 1.2, 26, 54, 24.8, 57, 26, 61.4);
        // Örs ve kütük
        face(g, poly(41, 62, 50, 62, 49.4, 71, 41.6, 71), 0x8a5c34, 0x4a2e1c);
        line(g, 0xff3a2416, .8, 41.4, 66, 49.8, 66);
        face(g, poly(38, 54.6, 53.4, 54.6, 52, 57.6, 48.6, 58.6, 49.6, 62.4, 41.4, 62.4, 42.4, 58.6, 39.6, 57.6), 0xb0bccc, 0x4c5664);
        line(g, 0xffeaf2fc, .9, 39.4, 55.3, 52.2, 55.3);
        glow(g, 0xff9a3a, 46, 54, 5, 120);
        line(g, 0xffffb050, 1.7, 43.6, 54, 48.6, 54);
        // Tezgâhtaki rünlü çekirdek
        glow(g, 0x62e6ff, 56, 45, 6, 190);
        face(g, new Ellipse2D.Double(53.4, 42.6, 5.2, 5.2), 0xc8fbff, 0x3a56c8);
    }
}
