package com.yugglord.preview;

import com.badlogic.gdx.Input.Keys;
import com.yugglord.core.Lang;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;
import java.util.Properties;

/** Oyunlar arasında kalan ayarlar. Bozuk veya eksik dosyada okunamayan her değer varsayılana döner. */
final class Settings {
    /** Atanabilir işlevler; sıra ayar ekranındaki sıradır. */
    static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3, PAUSE = 4, SAVE = 5, WORKERS = 6, BUILD = 7, STOCK = 8, MOUNTS = 9,
            CAVE = 10, NEW_CAVE = 11, HOME = 12, MACRO = 13, LAYER = 14, GRID = 15, LOG = 16, MUTE = 17, HELP = 18, ARMY = 19, CODEX = 20, ACTIONS = 21;
    /** Dosyadaki adlar; değişirse eski ayar dosyaları okunamaz. */
    private static final String[] IDS = {"up", "down", "left", "right", "pause", "save", "workers", "build", "stock", "mounts",
            "cave", "newCave", "home", "macro", "layer", "grid", "log", "mute", "help", "army", "codex"};
    private static final int[] DEFAULT_KEYS = {Keys.W, Keys.S, Keys.A, Keys.D, Keys.SPACE, Keys.F5, Keys.TAB, Keys.B, Keys.I, Keys.P,
            Keys.C, Keys.N, Keys.HOME, Keys.M, Keys.H, Keys.G, Keys.L, Keys.V, Keys.F1, Keys.R, Keys.E};
    static final int[] TEXT_SCALES = {100, 115, 130, 150};

    int ambient = 50, sfx = 75, textScale = 100;
    boolean ambientMuted, sfxMuted, fullscreen, grid, colorBlind, developer;
    /** İlk açılışta bilgisayarın dili; Türkçe değilse İngilizce. */
    String language = Locale.getDefault().getLanguage().equals("tr") ? "tr" : "en";
    final int[] keys = DEFAULT_KEYS.clone();

    private final Path file;
    private String saved;

    Settings(Path file) {
        this.file = file;
        saved = text();
    }

    static Settings load(Path file) {
        Settings s = new Settings(file);
        Properties p = new Properties();
        try {
            if (Files.exists(file)) p.load(new StringReader(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException | IllegalArgumentException e) {
            return s; // Okunamayan dosya oyunu durdurmaz
        }
        s.ambient = percent(p, "ambient", s.ambient);
        s.sfx = percent(p, "sfx", s.sfx);
        s.ambientMuted = flag(p, "ambientMuted");
        s.sfxMuted = flag(p, "sfxMuted");
        s.fullscreen = flag(p, "fullscreen");
        s.grid = flag(p, "grid");
        s.colorBlind = flag(p, "colorBlind");
        s.developer = flag(p, "developer");
        String language = p.getProperty("language", "").trim();
        if (Lang.supported(language)) s.language = language;
        int scale = number(p, "textScale", 100);
        for (int t : TEXT_SCALES) if (t == scale) s.textScale = t;
        for (int a = 0; a < ACTIONS; a++) {
            int code = number(p, "key." + IDS[a], DEFAULT_KEYS[a]);
            if (assignable(code)) s.keys[a] = code;
        }
        // Elle bozulmuş dosyada iki işlev aynı tuşa düşerse hangisinin çalışacağı belirsiz kalmasın
        for (int a = 0; a < ACTIONS; a++) for (int b = 0; b < a; b++) {
            if (s.keys[a] == s.keys[b]) {
                s.resetKeys();
                a = ACTIONS;
                break;
            }
        }
        s.saved = s.text();
        return s;
    }

    private static int number(Properties p, String key, int fallback) {
        try {
            return Integer.parseInt(p.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int percent(Properties p, String key, int fallback) {
        return Math.max(0, Math.min(100, number(p, key, fallback)));
    }

    private static boolean flag(Properties p, String key) {
        return Boolean.parseBoolean(p.getProperty(key, "").trim());
    }

    private String text() {
        StringWriter out = new StringWriter();
        out.write("language=" + language + "\nambient=" + ambient + "\nambientMuted=" + ambientMuted + "\nsfx=" + sfx + "\nsfxMuted=" + sfxMuted
                + "\nfullscreen=" + fullscreen + "\ngrid=" + grid + "\ntextScale=" + textScale + "\ncolorBlind=" + colorBlind + "\ndeveloper=" + developer + "\n");
        for (int a = 0; a < ACTIONS; a++) out.write("key." + IDS[a] + "=" + keys[a] + "\n");
        return out.toString();
    }

    boolean changed() {
        return !text().equals(saved);
    }

    /** Yarım kalan yazma eski ayarları bozmasın diye önce geçici dosyaya yazar. */
    void save() throws IOException {
        String now = text();
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, now, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        saved = now;
    }

    /** Esc, yön tuşları, sol Shift ve F11 sabittir; başka işe atanamaz. */
    static boolean assignable(int code) {
        return code > 0 && code < 256 && code != Keys.ESCAPE && code != Keys.F11 && code != Keys.SHIFT_LEFT
                && code != Keys.UP && code != Keys.DOWN && code != Keys.LEFT && code != Keys.RIGHT && Keys.toString(code) != null;
    }

    /** Tuşu atar. Tuş başka bir işlevdeyse ikisi yer değiştirir; hiçbir işlev tuşsuz kalmaz. */
    boolean bind(int action, int code) {
        if (!assignable(code)) return false;
        for (int a = 0; a < ACTIONS; a++) if (keys[a] == code) keys[a] = keys[action];
        keys[action] = code;
        return true;
    }

    void resetKeys() {
        System.arraycopy(DEFAULT_KEYS, 0, keys, 0, ACTIONS);
    }

    String keyName(int action) {
        return keys[action] == Keys.SPACE ? Lang.t("key.space") : Keys.toString(keys[action]);
    }

    void nextTextScale() {
        int i = 0;
        while (i < TEXT_SCALES.length - 1 && TEXT_SCALES[i] != textScale) i++;
        textScale = TEXT_SCALES[(i + 1) % TEXT_SCALES.length];
    }
}
