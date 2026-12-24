package com.yugglord.preview;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.*;
import java.nio.file.*;

/** Oyunla gelen yazı tipleri. Bilgisayarda kurulu yazı tipleri kullanılmaz; oyun her sistemde aynı görünür. */
final class Fonts {
    /** FiraSans: arayüz metinleri. PT Serif: başlıklar. İkisi de SIL OFL 1.1; lisansları yanlarındadır. */
    static final String TEXT = "FiraSans-Bold.ttf", HEADING = "PT_Serif-Web-Bold.ttf";
    /** ASCII dışında kullanılabilen harfler; LangTest çevirileri buna göre denetler. */
    static final String EXTRA_GLYPHS = "ÇĞİÖŞÜçğıöşüâîû•×→–";

    private Fonts() {
    }

    static Font load(String name) throws IOException {
        String path = "assets/fonts/" + name;
        // Paketlenmiş oyunda jar içinde, kaynaktan çalışırken proje klasöründedir
        try (InputStream packed = Fonts.class.getResourceAsStream("/" + path);
             InputStream in = new BufferedInputStream(packed != null ? packed : Files.newInputStream(Path.of(path)))) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (FontFormatException e) {
            throw new IOException("Yazı tipi okunamadı: " + path, e);
        }
    }

    /** Oyunun çizdiği bütün harfler. */
    static String glyphs() {
        StringBuilder all = new StringBuilder(EXTRA_GLYPHS);
        for (char c = 32; c < 127; c++) all.append(c);
        return all.toString();
    }
}
