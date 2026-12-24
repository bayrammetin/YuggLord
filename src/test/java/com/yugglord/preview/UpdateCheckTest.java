package com.yugglord.preview;

/** Güncelleme uyarısı yalnızca gerçekten yeni sürümde çıkmalı. İnternete bağlanmaz. */
public class UpdateCheckTest {
    private static int tests;

    private static void check(String current, String address, String expected) {
        tests++;
        String found = UpdateCheck.newerThan(current, address);
        if (!java.util.Objects.equals(found, expected)) throw new AssertionError(current + " / " + address + ": " + found);
    }

    public static void main(String[] args) {
        String tag = "https://github.com/bayrammetin/YuggLord/releases/tag/";
        check("0.6.1", tag + "v0.6.2", "0.6.2");
        check("0.6.1", tag + "v0.7", "0.7");
        check("0.6.9", tag + "v0.6.10", "0.6.10");
        check("0.6.1", tag + "v1.0-test", "1.0");
        check("0.6.1", tag + "v0.6.1", null);
        check("0.6", tag + "v0.6.0", null);
        check("0.6.1", tag + "v0.6", null);
        check("0.6.1", tag + "v0.5.6-test", null);
        check("0.6.1", null, null);
        check("0.6.1", "https://github.com/login", null);
        check("0.6.1", tag + "v99999999999", null);
        check("0.6.1", tag + "vson", null);
        check("0.0.1", tag + "v" + UpdateCheck.VERSION, UpdateCheck.VERSION);
        System.out.println("UpdateCheckTest: " + tests + " checks passed");
    }
}
