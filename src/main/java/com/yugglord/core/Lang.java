package com.yugglord.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Oyun metinleri. Her dil assets/lang altında bir dosyadır; anahtar bulunamazsa Türkçesi gösterilir. */
public final class Lang {
    public static final String[] CODES = {"tr", "en"};
    /** Dillerin kendi dilindeki adları; çevrilmez. */
    public static final String[] LABELS = {"Türkçe", "English"};

    private static final Map<String, Map<String, String>> LOADED = new HashMap<>();
    /** Sabit dizi olarak kullanılan metinler: dil değişince yerinde yenilenir. */
    private static final List<String[][]> LISTS = new ArrayList<>();
    private static String code = CODES[0];
    private static Map<String, String> texts = texts(code);

    private Lang() {
    }

    public static String code() {
        return code;
    }

    public static Locale locale() {
        return Locale.forLanguageTag(code);
    }

    public static boolean supported(String language) {
        return Arrays.asList(CODES).contains(language);
    }

    public static void use(String language) {
        code = supported(language) ? language : CODES[0];
        texts = texts(code);
        for (String[][] list : LISTS) fill(list);
    }

    public static String next(String language) {
        return CODES[(Arrays.asList(CODES).indexOf(language) + 1) % CODES.length];
    }

    /** Metni seçili dilde verir; {0}, {1}... yerlerine sırayla args yazılır. */
    public static String t(String key, Object... args) {
        String text = texts.get(key);
        if (text == null) text = texts(CODES[0]).getOrDefault(key, key);
        if (args.length == 0) return text;
        StringBuilder out = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{' && i + 2 < text.length() && text.charAt(i + 2) == '}' && Character.isDigit(text.charAt(i + 1))
                    && text.charAt(i + 1) - '0' < args.length) {
                out.append(args[text.charAt(i + 1) - '0']);
                i += 2;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Anahtarlardan metin dizisi kurar; boş anahtar boş metindir. Dizinin kendisi hiç değişmez, içi dile göre yenilenir. */
    public static String[] list(String... keys) {
        String[][] list = {keys, new String[keys.length]};
        fill(list);
        LISTS.add(list);
        return list[1];
    }

    private static void fill(String[][] list) {
        for (int i = 0; i < list[0].length; i++) list[1][i] = list[0][i].isEmpty() ? "" : t(list[0][i]);
    }

    /** Bir dilin bütün metinleri. */
    public static Map<String, String> texts(String language) {
        return LOADED.computeIfAbsent(language, Lang::read);
    }

    private static Map<String, String> read(String language) {
        String path = "assets/lang/" + language + ".properties";
        Properties p = new Properties();
        // Paketlenmiş oyunda jar içinde, kaynaktan çalışırken proje klasöründedir
        try (InputStream packed = Lang.class.getResourceAsStream("/" + path);
             Reader in = new InputStreamReader(packed != null ? packed : Files.newInputStream(Path.of(path)), StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Dil dosyası okunamadı: " + path, e);
        }
        Map<String, String> out = new HashMap<>();
        for (String key : p.stringPropertyNames()) out.put(key, p.getProperty(key));
        return Collections.unmodifiableMap(out);
    }
}
