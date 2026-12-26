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

    public static void main(String[] args) throws Exception {
        int last = 0;
        for (int p = 0; p <= 100; p++) {
            int s = BuildingArt.stage(p);
            check(s >= last && s < BuildingArt.STAGES, "Aşama geri gitmemeli: %" + p);
            last = s;
        }
        check(BuildingArt.stage(0) == 0 && BuildingArt.stage(50) == 1 && BuildingArt.stage(99) == 2, "Üç aşama da görülmeli");

        String[] names = {"house", "temple", "smelter", "mason", "dump", null, "still", "workshop", "weaver", null, "smithy", "armory", "barracks", null, "tower", "storage_lvl1", "mine_lvl1"};
        for (String name : names) {
            if (name == null) continue; // Eski mantar bağı
            BufferedImage full = load(name);
            int before = 0;
            for (int s = 0; s < BuildingArt.STAGES; s++) {
                BufferedImage image = BuildingArt.construction(full, s, new int[0][]);
                check(image.getWidth() == full.getWidth() && image.getHeight() == full.getHeight(), name + " boyutu değişmemeli");
                int n = solid(image);
                check(n > before * 1.1, name + " her aşamada büyümeli: " + before + " -> " + n);
                before = n;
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

        for (int t = 0; t < Sites.NAMES.length; t++) {
            if (names[t] == null) continue;
            BufferedImage sprite = load(names[t]);
            check(sprite.getWidth() == BuildingArt.SPRITE, names[t] + " konumları 80 piksele göre");
            for (float[] fire : BuildingArt.FIRES[t]) {
                int warm = 0;
                for (int y = (int) fire[1] - 8; y < fire[1]; y++) for (int x = (int) (fire[0] - 3); x <= fire[0] + 3; x++) {
                    int c = sprite.getRGB(x, y);
                    if ((c >> 16 & 255) > 180 && (c >> 16 & 255) > (c & 255) + 70) warm++;
                }
                check(warm >= 12, names[t] + " alevi görseldeki ateşin üstünde olmalı: " + warm);
            }
            for (float[] fire : BuildingArt.FIRES[t]) {
                BufferedImage unfinished = BuildingArt.construction(sprite, 2, BuildingArt.EMBERS[t]);
                int hot = 0;
                for (int y = (int) fire[1] - 8; y < fire[1]; y++) for (int x = (int) (fire[0] - 3); x <= fire[0] + 3; x++) {
                    if ((unfinished.getRGB(x, y) >> 16 & 255) > 200) hot++;
                }
                check(hot <= 8, names[t] + " bitmeden ocağı yanmamalı: " + hot);
            }
            float[] vent = BuildingArt.VENTS[t];
            if (vent != null) check(sprite.getRGB((int) vent[0], (int) vent[1] + 2) >>> 24 > 127, names[t] + " bacası yapının üstünde olmalı");
        }
        System.out.println("BuildingArtTest: " + tests + " checks passed");
    }
}
