package com.yugglord.preview;

import java.awt.Font;
import java.nio.file.*;

/** Gömülü yazı tipleri okunmalı ve oyunun bütün harflerini içermeli. Pencere açmaz. */
public class FontsTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Font text = Fonts.load(Fonts.TEXT), heading = Fonts.load(Fonts.HEADING);
        for (char c : Fonts.glyphs().toCharArray()) {
            check(text.canDisplay(c), "Metin yazı tipinde olmayan harf: " + c);
            // PT Serif'te ok işareti yoktur; Art onu metin yazı tipiyle çizer
            check(heading.canDisplay(c) || c == '→', "Başlık yazı tipinde olmayan harf: " + c);
        }
        for (String license : new String[]{"FiraSans-OFL.txt", "PT_Serif-OFL.txt"})
            check(Files.readString(Path.of("assets/fonts", license)).contains("SIL OPEN FONT LICENSE"), "Lisans dosyası eksik: " + license);
        System.out.println("FontsTest: " + tests + " checks passed");
    }
}
