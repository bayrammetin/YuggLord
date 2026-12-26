package com.yugglord.preview;

import com.badlogic.gdx.Input.Keys;
import com.yugglord.core.HudLayout;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Ayarlar kaybolmamalı, bozuk dosya oyunu durdurmamalı. Pencere açmaz. */
public class SettingsTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static boolean distinct(Settings s) {
        for (int a = 0; a < Settings.ACTIONS; a++) for (int b = 0; b < a; b++) if (s.keys[a] == s.keys[b]) return false;
        return true;
    }

    private static void roundTrip(Path dir) throws Exception {
        Path file = dir.resolve("deep/settings.properties");
        Settings s = Settings.load(file);
        check(!s.changed() && !Files.exists(file), "Değişiklik yokken dosya yazılmaz");
        s.ambient = 25;
        s.sfx = 100;
        s.sfxMuted = s.fullscreen = s.grid = s.colorBlind = s.developer = true;
        s.textScale = 130;
        s.language = s.language.equals("tr") ? "en" : "tr";
        check(s.bind(Settings.BUILD, Keys.K), "K atanabilir");
        check(s.changed(), "Değişiklik fark edilir");
        s.save();
        check(!s.changed(), "Kayıttan sonra temiz");
        Settings r = Settings.load(file);
        check(r.ambient == 25 && r.sfx == 100 && !r.ambientMuted && r.sfxMuted && r.fullscreen && r.grid && r.colorBlind && r.developer
                && r.textScale == 130 && r.language.equals(s.language) && r.keys[Settings.BUILD] == Keys.K && !r.changed(), "Bütün ayarlar geri gelir");
        try (var list = Files.list(file.getParent())) {
            check(list.count() == 1, "Geçici dosya kalmaz");
        }
    }

    private static void damagedFiles(Path dir) throws Exception {
        Path file = dir.resolve("bad.properties");
        String[] contents = {"", "ambient=abc\nsfx=900\ntextScale=117\nkey.build=99999\nkey.save=" + Keys.ESCAPE,
                "\\u12", "key.build=" + Keys.C, "\u0000\u0001=\n==="};
        for (String c : contents) {
            Files.writeString(file, c, StandardCharsets.UTF_8);
            Settings s = Settings.load(file);
            check(s.ambient >= 0 && s.ambient <= 100 && s.sfx >= 0 && s.sfx <= 100, "Ses aralıkta kalır");
            check(s.textScale == 100 && s.keys[Settings.SAVE] == Keys.F5 && distinct(s), "Geçersiz değer varsayılana döner: " + c);
        }
        Files.write(file, new byte[]{(byte) 0xff, (byte) 0xfe, 0, 1});
        check(Settings.load(file).ambient == 50, "Metin olmayan dosya varsayılanla açılır");
    }

    private static void bindings(Path dir) {
        Settings s = new Settings(dir.resolve("none"));
        check(distinct(s), "Varsayılan tuşlar çakışmaz");
        int build = s.keys[Settings.BUILD], stock = s.keys[Settings.STOCK];
        s.bind(Settings.BUILD, stock);
        check(s.keys[Settings.BUILD] == stock && s.keys[Settings.STOCK] == build && distinct(s), "Dolu tuş yer değiştirir");
        for (int fixed : new int[]{Keys.ESCAPE, Keys.F11, Keys.UP, Keys.LEFT, Keys.SHIFT_LEFT, -1, 0, 4000}) {
            check(!s.bind(Settings.BUILD, fixed), "Sabit tuş atanamaz: " + fixed);
        }
        for (int a = 0; a < Settings.ACTIONS; a++) for (int k = 1; k < 256; k++) {
            s.bind(a, k);
            if (!distinct(s)) check(false, "Tuşlar çakıştı: " + a + ", " + k);
        }
        s.resetKeys();
        check(s.keys[Settings.BUILD] == build && s.keys[Settings.STOCK] == stock, "Varsayılana dönülür");
        for (int a = 0; a < Settings.ACTIONS; a++) check(!s.keyName(a).isBlank(), "Her işlevin tuş adı var");
    }

    private static void textScale() {
        Settings s = new Settings(Path.of("none"));
        for (int i = 0; i < Settings.TEXT_SCALES.length; i++) s.nextTextScale();
        check(s.textScale == 100, "Yazı boyutu başa döner");
        for (int percent : Settings.TEXT_SCALES) for (int[] size : new int[][]{{880, 560}, {1280, 760}, {1920, 1080}, {2560, 1440}, {3440, 1440}}) {
            float ui = HudLayout.computeUiScale(size[0], size[1], percent / 100f);
            check(ui <= percent / 100f + .001f, "Seçilenden büyük olmaz");
            check(size[0] / ui >= HudLayout.MIN_VIRTUAL_W - 1 && size[1] / ui >= HudLayout.MIN_VIRTUAL_H - 1, "Arayüz her boyutta sığar");
            check(ui >= HudLayout.computeUiScale(size[0], size[1]) - .001f, "Büyütme yazıyı küçültmez");
        }
        check(HudLayout.computeUiScale(1920, 1080, 1.5f) == 1.5f, "1080p ekranda %150 tam uygulanır");
    }

    /** Kırmızı-yeşil renk körlüğü benzetimi (Viénot 1999, doğrusal RGB); döteranopi ve protanopi. */
    private static double seen(int a, int b, boolean protan) {
        double[] x = simulate(a, protan), y = simulate(b, protan);
        return Math.sqrt(Math.pow(x[0] - y[0], 2) + Math.pow(x[1] - y[1], 2) + Math.pow(x[2] - y[2], 2));
    }

    private static double[] simulate(int c, boolean protan) {
        double r = Math.pow((c >> 16 & 255) / 255.0, 2.2), g = Math.pow((c >> 8 & 255) / 255.0, 2.2), b = Math.pow((c & 255) / 255.0, 2.2);
        double yellow = protan ? .11238 * r + .88762 * g : .29275 * r + .70725 * g;
        double blue = protan ? .00401 * r - .00401 * g + b : -.02234 * r + .02234 * g + b;
        return new double[]{Math.pow(yellow, 1 / 2.2), Math.pow(yellow, 1 / 2.2), Math.pow(Math.max(0, blue), 1 / 2.2)};
    }

    private static void palette() {
        double[] worst = new double[2];
        for (int p = 0; p < 2; p++) {
            Playfield.palette(p == 1);
            worst[p] = Math.min(seen(Playfield.MINT, Playfield.RED, false), seen(Playfield.MINT, Playfield.RED, true));
        }
        check(worst[1] > .45 && worst[1] > worst[0] * 1.5, "İyi ve kötü renk ayırt edilmeli: " + worst[0] + " -> " + worst[1]);
        check(Math.min(seen(Playfield.GOLD, Playfield.RED, false), seen(Playfield.GOLD, Playfield.RED, true)) > .15, "Altın ile uyarı karışmamalı");
        Playfield.palette(false);
        check(Playfield.MINT == 0x6fd4a8 && Playfield.RED == 0xe67260, "Varsayılan palet geri gelir");
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("yugg-settings");
        try {
            roundTrip(dir);
            damagedFiles(dir);
            bindings(dir);
            textScale();
            palette();
        } finally {
            try (var walk = Files.walk(dir)) {
                for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
        System.out.println("SettingsTest: " + tests + " checks passed");
    }
}
