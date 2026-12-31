package com.yugglord.preview;

import com.yugglord.world.Sites;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/** İnşaat aşamaları büyüyerek ilerlemeli, hareketli parçalar yapının üstüne oturmalı. Pencere açmaz. */
public class BuildingArtTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static BufferedImage load(String name) throws Exception {
        return ImageIO.read(new File("assets/textures/" + name + ".png"));
    }

    private static int solid(BufferedImage image) {
        int n = 0;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            if (image.getRGB(x, y) >>> 24 > 127) n++;
        }
        return n;
    }

    private static boolean same(BufferedImage a, BufferedImage b) {
        for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
            if (a.getRGB(x, y) != b.getRGB(x, y)) return false;
        }
        return true;
    }

    private static BufferedImage view(BufferedImage strip, int v) {
        return strip.getSubimage(v * BuildingArt.CELL_W, 0, BuildingArt.CELL_W, BuildingArt.CELL_H);
    }

    /** Alt kenar taban çizgisinde olmalı, çizim yanlara tabandan çok taşmamalı. */
    private static boolean standsOnPlot(BufferedImage image) {
        int low = 0, left = image.getWidth(), right = 0;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) if (image.getRGB(x, y) >>> 24 > 127) {
            low = Math.max(low, y);
            left = Math.min(left, x);
            right = Math.max(right, x);
        }
        return Math.abs(low + 1 - BuildingArt.PLOT_Y) <= 2 && left < BuildingArt.PLOT_X + 30 && right > BuildingArt.PLOT_X + BuildingArt.PLOT * 3 / 4;
    }

    /** Alevin gövdesindeki sıcak piksel sayısı. */
    private static int glow(BufferedImage image, float[] fire, int red) {
        int n = 0;
        for (int y = (int) (fire[1] - fire[2] * .8f); y < fire[1]; y++) for (int x = (int) (fire[0] - fire[2] / 3); x <= fire[0] + fire[2] / 3; x++) {
            int c = image.getRGB(x, y);
            if ((c >> 16 & 255) > red && (c >> 16 & 255) > (c & 255) + 70) n++;
        }
        return n;
    }

    public static void main(String[] args) throws Exception {
        int last = 0;
        for (int p = 0; p <= 100; p++) {
            int s = BuildingArt.stage(p);
            check(s >= last && s < BuildingArt.STAGES, "Aşama geri gitmemeli: %" + p);
            last = s;
        }
        check(BuildingArt.stage(0) == 0 && BuildingArt.stage(50) == 1 && BuildingArt.stage(99) == 2, "Üç aşama da görülmeli");

        String[] names = {"house", "temple", "smelter", "mason", "dump", null, "still", "workshop", "weaver", null, "smithy", "armory", "barracks", null, "tower", "tavern", "market", "storage_lvl1", "mine_lvl1"};
        for (String name : names) {
            if (name == null) continue; // Eski mantar bağı
            BufferedImage strip = load(name);
            check(strip.getHeight() == BuildingArt.CELL_H && strip.getWidth() == BuildingArt.CELL_W * (name.startsWith("mine") ? 1 : BuildingArt.VIEWS), name + " karesi beklenen boyda olmalı");
            for (int v = 0; v < strip.getWidth() / BuildingArt.CELL_W; v++) {
                BufferedImage full = view(strip, v);
                check(standsOnPlot(full), name + " " + v + ". görünümü tabanına oturmalı");
                int before = 0;
                for (int s = 0; s < BuildingArt.STAGES; s++) {
                    BufferedImage image = BuildingArt.construction(full, s, new int[0][]);
                    check(image.getWidth() == full.getWidth() && image.getHeight() == full.getHeight(), name + " boyutu değişmemeli");
                    int n = solid(image);
                    check(n > before * 1.1, name + " her aşamada büyümeli: " + before + " -> " + n);
                    before = n;
                }
            }
        }

        for (int f = 0; f < BuildingArt.FLAMES; f++) {
            BufferedImage a = BuildingArt.flame(f);
            check(!same(a, BuildingArt.flame((f + 1) % BuildingArt.FLAMES)), "Alev kareleri farklı olmalı");
            check(a.getRGB(BuildingArt.FLAME_W / 2, BuildingArt.FLAME_H - 1) >>> 24 == 255, "Alevin tabanı yerinde kalmalı");
        }
        for (int f = 0; f < BuildingArt.SAWS; f++) {
            check(!same(BuildingArt.saw(f), BuildingArt.saw((f + 1) % BuildingArt.SAWS)), "Testere dönmeli");
        }

        BufferedImage smelter = load("smelter");
        for (int v = 0; v < 2; v++) for (int f = 0; f < BuildingArt.HEARTH_FRAMES; f++) {
            BufferedImage a = BuildingArt.hearth(view(smelter, v), v, f);
            check(!same(a, BuildingArt.hearth(view(smelter, v), v, (f + 1) % BuildingArt.HEARTH_FRAMES)), "Ocak kareleri farklı olmalı");
            int[] box = BuildingArt.HEARTH[v];
            for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++)
                if (a.getRGB(x, y) >>> 24 != 0 && view(smelter, v).getRGB(x + box[0], y + box[1]) >>> 24 < 255)
                    throw new AssertionError("Ocak yapının dışına taşmamalı");
        }
        for (int k = 0; k < BuildingArt.PUFFS; k++) check(!same(BuildingArt.puff(false, k), BuildingArt.puff(true, k)), "Duman ve toz aynı görünmemeli");

        for (int t = 0; t < Sites.NAMES.length; t++) {
            if (names[t] == null) continue;
            for (int v = 0; v < BuildingArt.VIEWS; v++) {
                BufferedImage sprite = view(load(names[t]), v);
                for (float[] fire : BuildingArt.FIRES[t][v]) {
                    int warm = glow(sprite, fire, 150);
                    check(warm >= 60, names[t] + " " + v + " alevi görseldeki ateşin üstünde olmalı: " + warm);
                    int hot = glow(BuildingArt.construction(sprite, 2, BuildingArt.EMBERS[t][v]), fire, 200);
                    check(hot <= 8, names[t] + " " + v + " bitmeden ocağı yanmamalı: " + hot);
                }
                if (BuildingArt.VENTS[t] == null) continue;
                float[] vent = BuildingArt.VENTS[t][v];
                check(sprite.getRGB((int) vent[0], (int) vent[1] + 4) >>> 24 > 127, names[t] + " " + v + " bacası yapının üstünde olmalı");
            }
        }
        System.out.println("BuildingArtTest: " + tests + " checks passed");
    }
}
