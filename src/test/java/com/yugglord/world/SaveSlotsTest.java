package com.yugglord.world;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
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
        slots.beginSession();
        check(slots.autosaveDue(1f, true), "Sunu bitince beklemeden kaydetmeli");
        check(!slots.autosaveDue(179f, false) && slots.autosaveDue(1f, false), "Sunu kaydı süreyi baştan başlatmalı");
    }

    private static void autosaveKeepsPreviousColony(Path dir) throws IOException {
        SaveSlots slots = new SaveSlots(dir.resolve("oto/colony.dat"));
        Game a = new Game(0, 11L), b = new Game(0, 22L);
        slots.beginSession();
        slots.autosave(a);
        a.tick();
        slots.autosave(a);
        check(slots.inspect(SaveSlots.PREVIOUS).state() == SaveSlots.State.EMPTY, "Aynı koloni önceki kaydı oluşturmamalı");
        slots.beginSession();
        slots.autosave(slots.load(SaveSlots.AUTO));
        check(slots.inspect(SaveSlots.PREVIOUS).state() == SaveSlots.State.EMPTY, "Yüklenen aynı koloni taşınmamalı");
        slots.beginSession();
        slots.autosave(b);
        check(slots.load(SaveSlots.AUTO).seed == 22L && slots.load(SaveSlots.PREVIOUS).seed == 11L
                && slots.load(SaveSlots.PREVIOUS).time == 1L, "Yeni koloni eskisinin otomatik kaydını silmemeli");
        b.tick();
        slots.autosave(b);
        check(slots.load(SaveSlots.PREVIOUS).seed == 11L, "Sonraki otomatik kayıtlar öncekini korumalı");
        Files.write(slots.file(SaveSlots.AUTO), new byte[]{1, 2, 3});
        slots.beginSession();
        slots.autosave(new Game(1, 33L));
        check(slots.load(SaveSlots.PREVIOUS).seed == 11L, "Bozuk otomatik kayıt sağlam önceki kaydı silmemeli");
    }

    private static void sameWorldCodeKeepsSeparateColonies(Path dir) throws IOException {
        SaveSlots slots = new SaveSlots(dir.resolve("same-map/colony.dat"));
        Game first = Game.withWorldCode(0, 0L, Game.NORMAL);
        first.tick();
        slots.autosave(first);
        slots.beginSession();
        Game second = Game.withWorldCode(0, 0L, Game.NORMAL);
        slots.autosave(second);
        check(slots.load(SaveSlots.PREVIOUS).time == 1 && slots.load(SaveSlots.AUTO).time == 0,
                "A new colony on the same map preserves the old autosave");

        slots.beginSession();
        Game resumed = slots.load(SaveSlots.AUTO);
        check("0".equals(resumed.worldCode()), "Code zero survives a save round trip");
        slots.autosave(resumed);
        check(slots.load(SaveSlots.PREVIOUS).time == 1, "Continuing the same colony leaves the previous autosave intact");
    }

    private static void oldFolderIsImported(Path dir) throws IOException {
        Path old = dir.resolve("eski/saves"), now = dir.resolve("yeni2/saves");
        SaveSlots.importFrom(old, now);
        check(!Files.exists(now), "Eski klasör yoksa bir şey oluşturulmamalı");
        SaveSlots before = new SaveSlots(old.resolve("colony.dat")), after = new SaveSlots(now.resolve("colony.dat"));
        before.save(new Game(0, 1L), 0);
        before.save(new Game(0, 2L), 1);
        after.save(new Game(0, 3L), 0);
        Files.writeString(old.resolve("settings.properties"), "sfx=25");
        SaveSlots.importFrom(old, now);
        SaveSlots.importFrom(now, now);
        check(after.load(0).seed == 3L, "Yeni klasördeki kaydın üzerine yazılmamalı");
        check(after.load(1).seed == 2L && Files.readString(now.resolve("settings.properties")).equals("sfx=25"), "Eksik kayıt ve ayarlar gelmeli");
        check(before.load(0).seed == 1L && before.load(1).seed == 2L, "Eski dosyalar yerinde kalmalı");
    }

    private static void newGamesDiffer() {
        java.util.Set<Integer> maps = new java.util.HashSet<>();
        for (int i = 0; i < 20; i++) {
            Game g = Game.random(i % 3);
            check(g.world.hasFairStart(), "Rastgele başlangıç oynanabilir olmalı");
            maps.add(java.util.Arrays.hashCode(g.world.getChunk(0, 0).terrainTypes));
        }
        check(maps.size() == 20, "Her yeni oyunun haritası farklı olmalı: " + maps.size());
    }

    private static void worldCodeReproducesStartingRegion() {
        check(Game.withWorldCode(0, 1L, Game.NORMAL) == null, "A code with too few starting resources is rejected");
        check(Game.withWorldCode(0, -1L, Game.NORMAL) == null, "Four nearby basalt tiles are insufficient");
        check(Game.withWorldCode(1, 10L, Game.NORMAL) == null, "Three nearby marble tiles are insufficient");
        for (long code : new long[]{Game.DEFAULT_SEED, 2L, -3L, 0L, Long.MIN_VALUE, Long.MAX_VALUE - 2}) {
            Game first = Game.withWorldCode(0, code, Game.NORMAL);
            check(first != null, "World code has a fair start: " + code);
            long sharedCode = Long.parseLong(first.worldCode());
            Game second = Game.withWorldCode(2, sharedCode, Game.HARD);
            check(sharedCode == code && second != null, "Shared world code reopens the starting region: " + code);
            Chunk a = first.world.getChunk(0, 0), b = second.world.getChunk(0, 0);
            check(Arrays.equals(a.terrainTypes, b.terrainTypes)
                    && Arrays.equals(a.surfaceResourceTypes, b.surfaceResourceTypes)
                    && Arrays.equals(a.surfaceResourceAmounts, b.surfaceResourceAmounts), "Same terrain and resources: " + code);
            check(a.getCaveCount() == 1 && b.getCaveCount() == 1 && a.getCaveTileIndex(0) == b.getCaveTileIndex(0),
                    "Same starting cave: " + code);
        }
    }

    public static void main(String[] args) throws IOException {
        Path dir = Files.createTempDirectory("yugg-slots");
        try {
            slotsAreIndependent(dir);
            oldFormatsOpenAsFirstSlot(dir);
            corruptFilesNeverCrash(dir);
            autosaveTiming();
            autosaveKeepsPreviousColony(dir);
            sameWorldCodeKeepsSeparateColonies(dir);
            oldFolderIsImported(dir);
            newGamesDiffer();
            worldCodeReproducesStartingRegion();
        } finally {
            try (var files = Files.walk(dir)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        System.out.println("SaveSlotsTest: " + tests + " checks passed");
    }
}
