package com.yugglord.preview;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Açılışta GitHub'daki son sürümü bir kez sorar. Arka planda çalışır; internet yoksa oyun hiçbir şey göstermez.
 * İstek oyuncuyla ilgili bilgi taşımaz.
 */
final class UpdateCheck {
    /** Her sürümde artırılır; release.yml, etiket bu sayıyla uyuşmazsa derlemeyi durdurur. */
    static final String VERSION = "0.7.1";
    static final String LATEST = "https://github.com/bayrammetin/YuggLord/releases/latest";
    private static final int TIMEOUT_MS = 6000;
    private static final Pattern TAG = Pattern.compile("/releases/tag/v(\\d{1,4}(?:\\.\\d{1,4}){0,3})(?:-[A-Za-z0-9.]{1,20})?$");

    private volatile String newer;

    void start() {
        Thread thread = new Thread(() -> {
            try {
                newer = newerThan(VERSION, latestAddress());
            } catch (IOException | RuntimeException e) {
                newer = null; // Bağlantı yoksa oyuncuyu rahatsız etme
            }
        }, "update-check");
        thread.setDaemon(true);
        thread.start();
    }

    /** Daha yeni sürümün numarası; yoksa veya henüz bilinmiyorsa null. */
    String newer() {
        return newer;
    }

    /** "latest" sayfası son sürümün etiketine yönlendirir; sayfanın kendisi indirilmez. */
    static String latestAddress() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(LATEST).toURL().openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("HEAD");
            connection.setRequestProperty("User-Agent", "YuggLord");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            return connection.getHeaderField("Location");
        } finally {
            connection.disconnect();
        }
    }

    static String newerThan(String current, String address) {
        if (address == null) return null;
        Matcher m = TAG.matcher(address);
        return m.find() && compare(m.group(1), current) > 0 ? m.group(1) : null;
    }

    private static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int d = (i < x.length ? Integer.parseInt(x[i]) : 0) - (i < y.length ? Integer.parseInt(y[i]) : 0);
            if (d != 0) return d;
        }
        return 0;
    }
}
