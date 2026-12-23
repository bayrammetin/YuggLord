import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import javax.imageio.ImageIO;

/**
 * Düz renk zeminli 4 × 4 ham poz sayfalarını oyunun okuduğu saydam, hizalı kare sayfalarına çevirir.
 * Her karede ayaklar aynı tabana, gövde aynı eksene oturur; yürürken karakter titremez.
 *
 * Proje kökünden çalıştır: java tools/SpriteSheet.java
 */
class SpriteSheet {
    static final int CELL = 64, GRID = 4, BASELINE = 61;

    public static void main(String[] args) throws Exception {
        // Yugg: yan, ön, arka yürüyüş ve kazma sallama. Hedef boy: ilk satırdaki en uzun poz 46 piksel.
        double yugg = convert("yugg_sheet_raw.jpg", "yugg_sheet.png", 46, false, 0);
        // Meslekler: çekiç, mantar toplama, mızrak, tokmak ve maşa. Ölçek yürüyüş sayfasıyla aynıdır, topuklar hizalanır.
        convert("yugg_jobs_raw.jpg", "yugg_jobs.png", 0, false, yugg);
        // Fauna: kertenkele yan, böcek yan, kertenkele ön/arka, böcek ön/arka. Hedef en: 62 piksel.
        convert("fauna_sheet_raw.jpg", "fauna_sheet.png", 62, true, 0);
    }

    /** @param fixedStep 0 ise ölçek hedef boydan hesaplanır; değilse bir oyun pikselinin ham sayfadaki boyu. Kullanılan ölçek döner. */
    static double convert(String in, String out, int target, boolean byWidth, double fixedStep) throws Exception {
        BufferedImage src = ImageIO.read(new File("assets/textures/" + in));
        int w = src.getWidth(), h = src.getHeight();
        int key = src.getRGB(4, 4);
        float[] alpha = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) alpha[y * w + x] = 1f - keyAmount(src.getRGB(x, y), key);
        int[] owner = assignToCells(alpha, w, h);

        int[][] box = new int[GRID * GRID][];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = owner[y * w + x];
            if (c < 0) continue;
            if (box[c] == null) box[c] = new int[]{x, y, x, y};
            box[c][0] = Math.min(box[c][0], x);
            box[c][1] = Math.min(box[c][1], y);
            box[c][2] = Math.max(box[c][2], x);
            box[c][3] = Math.max(box[c][3], y);
        }
        int largest = 0;
        for (int c = 0; c < (byWidth ? GRID * GRID : GRID); c++) {
            largest = Math.max(largest, byWidth ? box[c][2] - box[c][0] + 1 : box[c][3] - box[c][1] + 1);
        }
        boolean jobs = fixedStep > 0;
        double step = jobs ? fixedStep : largest / (double) target;

        BufferedImage sheet = new BufferedImage(CELL * GRID, CELL * GRID, BufferedImage.TYPE_INT_ARGB);
        for (int c = 0; c < GRID * GRID; c++) {
            double axis = bodyAxis(owner, box[c], w, c, !byWidth && c >= 12);
            if (jobs) {
                int first = c - c % GRID;
                axis = heel(owner, box[c], w, c) + bodyAxis(owner, box[first], w, first, true) - heel(owner, box[first], w, first);
                if (c / GRID == 2) axis += 5 * step; // Mızrağın ucu hücreye sığsın
            }
            for (int py = 0; py < CELL; py++) for (int px = 0; px < CELL; px++) {
                double x0 = axis + (px - CELL / 2.0) * step, y0 = box[c][3] + 1 - (BASELINE - py) * step;
                int argb = sample(src, alpha, owner, w, h, c, x0, y0, step, key);
                if (argb != 0) sheet.setRGB((c % GRID) * CELL + px, (c / GRID) * CELL + py, argb);
            }
        }
        if (!byWidth && !jobs) orderYuggWalk(sheet);
        ImageIO.write(sheet, "png", new File("assets/textures/" + out));
        System.out.println(out + ": " + sheet.getWidth() + " x " + sheet.getHeight());
        return step;
    }

    /** Arka ayağın topuğu: yere değen en soldaki piksel. Eğilirken yere uzanan eller hizayı bozmaz. */
    static int heel(int[] owner, int[] box, int w, int cell) {
        int left = box[2];
        for (int y = box[3] - (box[3] - box[1]) / 16; y <= box[3]; y++) for (int x = box[0]; x <= box[2]; x++) {
            if (owner[y * w + x] == cell) left = Math.min(left, x);
        }
        return left;
    }

    /**
     * Ham sayfada ön görünümün iki adımı da aynı ayağı kaldırıyor; ikinci adım, yalnızca bacakları aynalayarak
     * üretilir. Arka görünümün duruş karesi en sondadır. Sonuç her satırda: adım, duruş, karşı adım, duruş.
     */
    static void orderYuggWalk(BufferedImage sheet) {
        BufferedImage[] front = row(sheet, 1), back = row(sheet, 2);
        BufferedImage other = copy(front[2]);
        for (int y = 51; y < CELL; y++) for (int x = 23; x <= 43; x++) other.setRGB(66 - x, y, front[2].getRGB(x, y));
        putRow(sheet, 1, front[2], front[1], other, front[1]);
        putRow(sheet, 2, back[0], back[3], back[1], back[3]);
    }

    static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) out.setRGB(x, y, src.getRGB(x, y));
        return out;
    }

    static BufferedImage[] row(BufferedImage sheet, int r) {
        BufferedImage[] out = new BufferedImage[GRID];
        for (int i = 0; i < GRID; i++) out[i] = copy(sheet.getSubimage(i * CELL, r * CELL, CELL, CELL));
        return out;
    }

    static void putRow(BufferedImage sheet, int r, BufferedImage... frames) {
        for (int i = 0; i < GRID; i++) for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) {
            sheet.setRGB(i * CELL + x, r * CELL + y, frames[i].getRGB(x, y));
        }
    }

    /** 1 = tamamen zemin rengi, 0 = karakter. Yeşil veya macenta baskınlığına bakar. */
    static float keyAmount(int rgb, int key) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        boolean green = (key >> 8 & 255) > 128;
        int excess = green ? g - Math.max(r, b) : Math.min(r, b) - g;
        return Math.max(0f, Math.min(1f, (excess - 30) / 90f));
    }

    /** Bağlantılı parçaları, ağırlık merkezinin düştüğü hücreye verir; sınırı aşan kuyruk veya kazma kesilmez. */
    static int[] assignToCells(float[] alpha, int w, int h) {
        int[] owner = new int[w * h];
        java.util.Arrays.fill(owner, -1);
        boolean[] seen = new boolean[w * h];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int s = 0; s < w * h; s++) {
            if (seen[s] || alpha[s] < .5f) continue;
            java.util.ArrayList<Integer> blob = new java.util.ArrayList<>();
            seen[s] = true;
            queue.add(s);
            long sx = 0, sy = 0;
            while (!queue.isEmpty()) {
                int p = queue.poll(), x = p % w, y = p / w;
                blob.add(p);
                sx += x;
                sy += y;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx, ny = y + dy;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                    int n = ny * w + nx;
                    if (!seen[n] && alpha[n] >= .5f) { seen[n] = true; queue.add(n); }
                }
            }
            if (blob.size() < w * h / 3000) continue; // Kareden kareye değişen saç telleri ve sıkıştırma lekeleri
            int cx = (int) (sx / blob.size()) * GRID / w, cy = (int) (sy / blob.size()) * GRID / h;
            for (int p : blob) owner[p] = cy * GRID + cx;
        }
        return owner;
    }

    /** Gövde ekseni: kütle merkezi. Alet sallarken yalnızca ayaklara bakılır, kazma ekseni kaydırmaz. */
    static double bodyAxis(int[] owner, int[] box, int w, int cell, boolean feetOnly) {
        int from = feetOnly ? box[3] - (box[3] - box[1]) / 7 : box[1];
        long sum = 0, count = 0;
        for (int y = from; y <= box[3]; y++) for (int x = box[0]; x <= box[2]; x++) {
            if (owner[y * w + x] == cell) { sum += x; count++; }
        }
        return sum / (double) count;
    }

    static int sample(BufferedImage src, float[] alpha, int[] owner, int w, int h, int cell,
                      double x0, double y0, double step, int key) {
        double r = 0, g = 0, b = 0, a = 0;
        int n = 0;
        for (int y = (int) Math.floor(y0); y < y0 + step; y++) for (int x = (int) Math.floor(x0); x < x0 + step; x++) {
            n++;
            if (x < 0 || y < 0 || x >= w || y >= h || owner[y * w + x] != cell) continue;
            float al = alpha[y * w + x];
            int rgb = src.getRGB(x, y);
            r += (rgb >> 16 & 255) * al;
            g += (rgb >> 8 & 255) * al;
            b += (rgb & 255) * al;
            a += al;
        }
        if (a / n < .5) return 0; // Sert piksel kenarı
        int ri = (int) (r / a), gi = (int) (g / a), bi = (int) (b / a);
        // Zeminden sızan rengi temizle
        if ((key >> 8 & 255) > 128) gi = Math.min(gi, Math.max(ri, bi));
        else if (Math.min(ri, bi) - gi > 12) { ri = Math.min(ri, gi + 9); bi = Math.min(bi, gi + 17); }
        return 0xff000000 | ri << 16 | gi << 8 | bi;
    }
}
