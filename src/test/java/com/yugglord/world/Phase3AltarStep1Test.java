package com.yugglord.world;

import java.util.Random;

import static com.yugglord.world.TileConstants.*;

/**
 * Faz 3 - Adım 3.1 Birim Testi (Phase3AltarStep1Test):
 * 1. Oyun başlangıcında sadece TEK CHUNK (0,0) (64x64 kare, 0..63) açılması.
 * 2. Sunağın Chunk(0,0) tam ortasında (32, 32) 1x1 Y-Sort Pivot karesinde yer alması.
 * 3. Başlangıç Chunk'ında SADECE 1 doğal mağara bulunması; diğer komşu Chunk'ların kapalı (Kara Bulutlu) olması.
 * 4. İlahi Sunu tamamlandıkça komşu Chunk'lardan rastgele 1 tanesinin o sırada prosedürel olarak (1-3 mağara ile) üretilip açılması.
 * 5. Depodan Sunağa taşınan materyal ve Yugg kurban sayaçlarının sıfır-GC ilkel dizilerle çalışması.
 */
public final class Phase3AltarStep1Test {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=========================================================");
        System.out.println(" YUGG LORD - FAZ 3.1: MERKEZI SUNAK & TEK CHUNK BASLANGIC");
        System.out.println("=========================================================");

        testSingleStartingChunkAndCenterAltar();
        testDynamicNeighborChunkUnlocking();
        testAltarOfferingsAndSacrifices();

        System.out.println("---------------------------------------------------------");
        System.out.printf("TEST SONUCU: %d Basarili, %d Basarisiz%n", passed, failed);
        System.out.println("=========================================================");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testSingleStartingChunkAndCenterAltar() {
        System.out.println("\n[TEST 1] Tek Chunk (64x64 -> 0..63) Baslangic, 1 Magara ve Ortada (32,32) Sunak...");
        WorldGrid world = new WorldGrid();
        Random rng = new Random(1337L);

        Chunk startChunk = world.initializeStartingWorld(rng);

        assertEquals(1, world.getLoadedChunkCount(), "Oyun baslarken SADECE 1 adet Chunk acik olmali");
        assertTrue(world.isChunkUnlocked(0, 0), "Baslangic Chunk(0,0) acik olmali");
        assertTrue(!world.isChunkUnlocked(1, 0), "Komsu Chunk(1,0) baslangicta kapali (Kara Bulutlu) olmali");
        assertTrue(!world.isChunkUnlocked(-1, 0), "Komsu Chunk(-1,0) baslangicta kapali (Kara Bulutlu) olmali");
        assertTrue(!world.isChunkUnlocked(0, 1), "Komsu Chunk(0,1) baslangicta kapali (Kara Bulutlu) olmali");
        assertTrue(!world.isChunkUnlocked(0, -1), "Komsu Chunk(0,-1) baslangicta kapali (Kara Bulutlu) olmali");

        // Başlangıç Chunk'ında sadece 1 mağara kuralı
        assertEquals(1, startChunk.getCaveCount(), "Baslangic Chunk'inda SADECE 1 adet dogal magara olmali");

        // Sunak Chunk'ın tam ortasında (32, 32) olmalı
        CentralAltar altar = world.getCentralAltar();
        assertEquals(32, altar.localX, "Sunak localX = 32 (Chunk ortasi) olmali");
        assertEquals(32, altar.localY, "Sunak localY = 32 (Chunk ortasi) olmali");
        assertTrue(startChunk.hasFlag(32, 32, FLAG_CENTRAL_ALTAR), "(32,32) karesinde FLAG_CENTRAL_ALTAR bayragi olmali");
        assertEquals(CENTRAL_ALTAR_ENTITY_ID, startChunk.getBuildingEntity(32, 32), "(32,32) karesinde CENTRAL_ALTAR_ENTITY_ID olmali");
    }

    private static void testDynamicNeighborChunkUnlocking() {
        System.out.println("\n[TEST 2] Ilahi Sunu Bittikce Komsu Chunk'larin Rastgele Acilmasi ve O Sira Olusmasi (1-3 Magara)...");
        WorldGrid world = new WorldGrid();
        Random rng = new Random(9999L);
        world.initializeStartingWorld(rng);

        // 4 kez arka arkaya İlahi Sunu tamamlandığını ve her seferinde başlangıç çevresinde dengeli açıldığını simüle et
        for (int step = 1; step <= 4; step++) {
            Chunk newlyUnlocked = world.unlockRandomAdjacentChunk(rng);
            assertEquals(1 + step, world.getLoadedChunkCount(), step + ". sunu sonrasi acik Chunk sayisi " + (1 + step) + " olmali");
            int caves = newlyUnlocked.getCaveCount();
            assertTrue(caves >= MIN_CAVES_PER_CHUNK && caves <= MAX_CAVES_PER_CHUNK,
                "Yeni acilan Chunk(" + newlyUnlocked.chunkX + "," + newlyUnlocked.chunkY + ") icinde 1 ila 3 magara olmali (Bulunan: " + caves + ")");
        }
        assertTrue(world.isChunkUnlocked(0, -1) && world.isChunkUnlocked(1, 0)
                && world.isChunkUnlocked(0, 1) && world.isChunkUnlocked(-1, 0),
                "Ilk 4 sunu sonrasi (0,0) etrafindaki 4 ana yon komsusu tamamen acilmis olmali");

        // 5. ve 6. sunular capraz komsularda (en fazla 1 halka uzaklikta) acilmali
        for (int step = 5; step <= 6; step++) {
            Chunk newlyUnlocked = world.unlockRandomAdjacentChunk(rng);
            assertTrue(Math.abs(newlyUnlocked.chunkX) <= 1 && Math.abs(newlyUnlocked.chunkY) <= 1,
                step + ". sunuda acilan Chunk(" + newlyUnlocked.chunkX + "," + newlyUnlocked.chunkY + ") merkez etrafindaki 3x3 halkada olmali");
        }
    }

    private static void testAltarOfferingsAndSacrifices() {
        System.out.println("\n[TEST 3] Depodan Sunaga Tasinan Sunu Sayaclari ve Yugg Kurbani...");
        CentralAltar altar = new CentralAltar();

        altar.offerMaterial(RESOURCE_BASALT, 50);
        altar.offerMaterial(RESOURCE_BASALT, 30);
        altar.offerMaterial(ITEM_REFINED_COPPER, 20);
        altar.sacrificeYuggs(5);

        assertEquals(80, altar.getCurrentOfferedAmount(RESOURCE_BASALT), "Aktif dongude sunulan Bazalt 80 olmali");
        assertEquals(20, altar.getCurrentOfferedAmount(ITEM_REFINED_COPPER), "Aktif dongude sunulan Aritilmis Bakir 20 olmali");
        assertEquals(5, altar.getCurrentCycleSacrifices(), "Aktif dongude kurban edilen Yugg 5 olmali");

        // İlahi istek döngüsünü tamamla
        altar.completeCurrentCycle();

        assertEquals(0, altar.getCurrentOfferedAmount(RESOURCE_BASALT), "Yeni dongude aktif Bazalt sayaci sifirlanmali");
        assertEquals(80, altar.getLifetimeOfferedAmount(RESOURCE_BASALT), "Toplam (Lifetime) sunulan Bazalt 80 olarak korunmali");
        assertEquals(5, altar.getLifetimeSacrifices(), "Toplam kurban edilen Yugg 5 olarak korunmali");
        assertEquals(1, altar.getCompletedDemandCycles(), "Tamamlanan Ilahi Sunu dongusu 1 olmali");
    }

    private static void assertEquals(long expected, long actual, String msg) {
        if (expected == actual) {
            passed++;
            System.out.println("  [OK] " + msg + " -> (" + actual + ")");
        } else {
            failed++;
            System.err.println("  [HATA] " + msg + " | Beklenen: " + expected + ", Gerceklesen: " + actual);
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (cond) {
            passed++;
            System.out.println("  [OK] " + msg);
        } else {
            failed++;
            System.err.println("  [HATA] " + msg);
        }
    }
}
