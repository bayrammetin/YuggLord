package com.yugglord.world;

import java.io.*;
import java.nio.file.*;
import java.util.Random;

/** Kayıt yuvaları, eski biçimler ve bozuk dosyalar. */
public class SaveSlotsTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static byte[] payload(Game g) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(g); }
        return bytes.toByteArray();
    }

    private static byte[] v2(byte[] payload) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(new byte[]{'Y', 'U', 'G', 'G'});
        out.writeInt(2);
        out.write(payload);
        return bytes.toByteArray();
    }

    private static void slotsAreIndependent(Path dir) throws IOException {
        SaveSlots slots = new SaveSlots(dir.resolve("yeni/colony.dat"));
        check(!slots.hasAny(), "Klasör yokken kayıt görünmemeli");
        for (int i = 0; i < SaveSlots.COUNT; i++) {
            check(slots.inspect(i).state() == SaveSlots.State.EMPTY, "Yeni yuva boş olmalı");
        }
        for (int i = 0; i < SaveSlots.COUNT; i++) {
            Game g = new Game(i % 3);
            for (int t = 0; t < 10 * (i + 1); t++) g.tick();
            slots.save(g, i);
        }
        check(slots.hasAny(), "Kayıt bulunmalı");
        for (int i = 0; i < SaveSlots.COUNT; i++) {
            SaveSlots.Info info = slots.inspect(i);
            check(info.state() == SaveSlots.State.READY && info.lord() == i % 3 && info.ticks() == 10L * (i + 1)
                    && info.population() == 12 && info.offerings() == 0 && info.savedAtMillis() > 0, "Yuva özeti doğru olmalı: " + i);
            check(slots.load(i).time == 10L * (i + 1), "Yuva kendi kolonisini açmalı: " + i);
        }
        check(slots.file(0).getFileName().toString().equals("colony.dat"), "1. yuva eski dosya adını kullanmalı");
    }

    private static void oldFormatsOpenAsFirstSlot(Path dir) throws IOException {
        SaveSlots slots = new SaveSlots(dir.resolve("colony.dat"));
        Game g = new Game(2);
        for (int t = 0; t < 50; t++) g.tick();
        byte[] body = payload(g);
        Files.write(slots.file(0), body);
        check(GameSave.readFormatVersion(slots.file(0)) == 1 && slots.inspect(0).ticks() == 50, "v1 kaydı 1. yuvada açılmalı");
        Files.write(slots.file(0), v2(body));
        check(GameSave.readFormatVersion(slots.file(0)) == 2 && slots.inspect(0).ticks() == 50, "v2 kaydı 1. yuvada açılmalı");
        check(slots.load(0).getLoadedSaveVersion() == 2, "Eski sürüm numarası korunmalı");
    }

    private static void corruptFilesNeverCrash(Path dir) throws IOException {
        SaveSlots slots = new SaveSlots(dir.resolve("bozuk.dat"));
        slots.save(new Game(1), 0);
        byte[] good = Files.readAllBytes(slots.file(0));
        Random rng = new Random(7);
        for (int i = 0; i < 300; i++) {
            byte[] bad = good.clone();
            bad[rng.nextInt(bad.length)] ^= (byte) (1 << rng.nextInt(8));
            Files.write(slots.file(0), bad);
            check(slots.inspect(0).state() == SaveSlots.State.CORRUPT, "Tek bitlik bozulma yakalanmalı");
        }
        for (int len : new int[]{0, 1, 3, 4, 7, 8, 15, 16, 17, good.length / 2, good.length - 1}) {
            Files.write(slots.file(0), java.util.Arrays.copyOf(good, len));
            check(slots.inspect(0).state() == SaveSlots.State.CORRUPT, "Yarım dosya yakalanmalı: " + len);
        }
        // Sağlama toplamı olmayan eski biçimde de yalnızca IOException çıkmalı
        byte[] old = v2(payload(new Game(1)));
        for (int i = 0; i < 300; i++) {
            byte[] bad = old.clone();
            for (int k = 0; k < 4; k++) bad[8 + rng.nextInt(2000)] = (byte) rng.nextInt(256);
            Files.write(slots.file(0), bad);
            slots.inspect(0);
        }
        tests++;
        slots.save(new Game(0), 0);
        check(slots.inspect(0).state() == SaveSlots.State.READY, "Bozuk yuvanın üzerine yazılabilmeli");
    }

    private static void autosaveTiming() {
        SaveSlots slots = new SaveSlots(Path.of("yok.dat"));
        int saves = 0;
        for (int i = 0; i < 60 * 540; i++) if (slots.autosaveDue(1 / 60f, false)) saves++;
        check(saves == 2 || saves == 3, "9 dakikada yaklaşık 3 otomatik kayıt olmalı: " + saves);
        slots.resetAutosaveTimer();
        check(slots.autosaveDue(1f, true), "Sunu bitince beklemeden kaydetmeli");
        check(!slots.autosaveDue(179f, false) && slots.autosaveDue(1f, false), "Sunu kaydı süreyi baştan başlatmalı");
    }

    public static void main(String[] args) throws IOException {
        Path dir = Files.createTempDirectory("yugg-slots");
        try {
            slotsAreIndependent(dir);
            oldFormatsOpenAsFirstSlot(dir);
            corruptFilesNeverCrash(dir);
            autosaveTiming();
        } finally {
            try (var files = Files.walk(dir)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        System.out.println("SaveSlotsTest: " + tests + " checks passed");
    }
}
