package com.yugglord.preview;

import com.yugglord.core.Lang;
import com.yugglord.world.DivineDemand;
import com.yugglord.world.Sites;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Eksik çeviri, kullanılmayan anahtar veya dil dosyasına taşınmamış metin kalmamalı. Pencere açmaz. */
public class LangTest {
    private static final Path SOURCES = Path.of("src/main/java/com/yugglord"), FILES = Path.of("assets/lang");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\d}");
    private static final Pattern TURKISH = Pattern.compile("[çğıöşüÇĞİÖŞÜ]");
    private static final Pattern KEY = Pattern.compile("[a-z]+\\.[A-Za-z0-9]+");
    private static final Pattern COMMENT_OR_STRING = Pattern.compile("//[^\\n]*|/\\*.*?\\*/|\"(?:[^\"\\\\\\n]|\\\\.)*\"|'(?:[^'\\\\\\n]|\\\\.)+'", Pattern.DOTALL);
    /** İki dilde de aynı yazılan metinler. */
    private static final Set<String> SAME = Set.of("Normal", "Antalagon", "Dentra-mûn", "Korhan", "Taşata", "Morya", "Bramit", "Ramtin", "Fauna", "Net", "II", "z", "-1 Yugg", "{0}   v");
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) found.add(m.group());
        Collections.sort(found);
        return found;
    }

    private static boolean hasWord(String text) {
        return PLACEHOLDER.matcher(text).replaceAll("").codePoints().anyMatch(Character::isLetter);
    }

    private static void files() throws Exception {
        Map<String, String> tr = Lang.texts("tr");
        for (String code : Lang.CODES) {
            Map<String, String> texts = Lang.texts(code);
            Set<String> missing = new TreeSet<>(tr.keySet()), extra = new TreeSet<>(texts.keySet());
            missing.removeAll(texts.keySet());
            extra.removeAll(tr.keySet());
            check(missing.isEmpty() && extra.isEmpty(), code + " dosyasında eksik: " + missing + ", fazla: " + extra);
            Set<String> seen = new HashSet<>();
            for (String line : Files.readAllLines(FILES.resolve(code + ".properties"), StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                check(seen.add(line.substring(0, line.indexOf('='))), code + " dosyasında iki kez: " + line);
            }
            texts.forEach((key, text) -> {
                check(!text.isBlank(), code + " boş: " + key);
                check(placeholders(text).equals(placeholders(tr.get(key))), code + " yer tutucuları farklı: " + key);
                for (char c : text.toCharArray())
                    check(c >= 32 && c < 127 || Fonts.EXTRA_GLYPHS.indexOf(c) >= 0, code + " yazı tipinde olmayan harf '" + c + "': " + key);
            });
        }
        Lang.texts("en").forEach((key, text) -> {
            check(!TURKISH.matcher(text.replace("Taşata", "")).find(), "İngilizcesi çevrilmemiş: " + key + " = " + text);
            check(!text.equals(tr.get(key)) || SAME.contains(text) || !hasWord(text) || text.startsWith("Yugg "),
                    "İngilizcesi Türkçesiyle aynı: " + key + " = " + text);
        });
    }

    private static void sources() throws Exception {
        Set<String> keys = Lang.texts("tr").keySet(), used = new HashSet<>();
        List<Path> files;
        try (var walk = Files.walk(SOURCES)) {
            files = walk.filter(p -> p.toString().endsWith(".java")).toList();
        }
        Set<String> groups = new HashSet<>();
        for (String key : keys) groups.add(key.substring(0, key.indexOf('.')));
        for (Path file : files) {
            String name = file.getFileName().toString(), source = Files.readString(file, StandardCharsets.UTF_8);
            Matcher m = COMMENT_OR_STRING.matcher(source);
            while (m.find()) {
                if (m.group().charAt(0) != '"') continue;
                String text = m.group().substring(1, m.group().length() - 1);
                int start = source.lastIndexOf('\n', m.start()) + 1;
                String before = source.substring(start, m.start());
                if (KEY.matcher(text).matches() && groups.contains(text.substring(0, text.indexOf('.')))
                        && !before.contains("getProperty(")) {
                    check(keys.contains(text), name + " içinde dil dosyasında olmayan anahtar: " + text);
                    used.add(text);
                }
                if (name.equals("Lang.java") || name.equals("Fonts.java") || before.contains("throw new")) continue;
                check(!TURKISH.matcher(text).find(), name + " içinde dil dosyasına taşınmamış metin: " + text);
                check(!before.matches(".*\\b(label|center|button|menuButton|flash|announce|logEvent|tag)\\(") || text.length() < 3 || !hasWord(text),
                        name + " içinde dil dosyasına taşınmamış metin: " + text);
            }
        }
        Set<String> unused = new TreeSet<>(keys);
        unused.removeAll(used);
        check(unused.isEmpty(), "Kullanılmayan anahtarlar: " + unused);
    }

    private static void switching() {
        String[] names = Sites.NAMES;
        String house = names[0];
        Lang.use("en");
        check(names == Sites.NAMES && names[0].equals("House") && !house.equals(names[0]), "Dizi yerinde İngilizceye döner");
        check(DivineDemand.GIFTS[0].isEmpty(), "Boş kalması gereken metin boş kalır");
        check(Lang.t("hud.itaat", 40).equals("Obedience  40%"), "Değer İngilizce sıraya yazılır");
        check(Lang.t("yok.boyle").equals("yok.boyle"), "Bilinmeyen anahtar oyunu durdurmaz");
        check(Lang.t("map.magara", "{1}", "x").equals(Lang.t("map.magara")), "Yer tutucusuz metin değişmez");
        check(Lang.next("tr").equals("en") && Lang.next("en").equals("tr"), "Diller sırayla döner");
        Lang.use("xx");
        check(Lang.code().equals("tr") && names[0].equals(house), "Bilinmeyen dil Türkçeye döner");
    }

    public static void main(String[] args) throws Exception {
        files();
        sources();
        switching();
        System.out.println("LangTest: " + tests + " checks passed");
    }
}
