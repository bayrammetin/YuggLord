package com.yugglord.world;

import java.util.Random;

import static com.yugglord.world.TileConstants.*;

/**
 * 3 Seviyeli Depo Sistemi (StorageManager) ve Yugg İşçi Toplama/Taşıma (YuggColonyManager) Birim Testi:
 * 1. Depo Binası inşası ve 3 Seviye yükseltme (Seviye 1: 500 -> Seviye 2: 1500 -> Seviye 3: 5000 kapasite).
 * 2. İşçi Yönetim Paneli mantığı: Boşta işçileri toplama (Kaynak -> Depo) ve taşıma (Depo -> Sunak) görevlerine atama/çıkarma.
 * 3. Canlı 20 TPS Simülasyon: Toplayıcı Yugg'un yüzeyden Bakır kazıp Depoya taşıması ve
 *    Sunak Taşıyıcısı Yugg'un Depodan Bakır alıp Merkezi Altın Sunağa teslim etmesi.
 */
public final class Phase3StorageAndWorkerTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println(" YUGG LORD - 3 SEVIYELI DEPO & YUGG TOPLAMA/TASIMA SISTEMI TESTI ");
        System.out.println("=================================================================");

        testThreeLevelStorageBuilding();
        testWorkerJobAssignmentPanelLogic();
        testEndToEndGatheringToStorageAndHaulingToAltar();

        System.out.println("-----------------------------------------------------------------");
        System.out.printf("TEST SONUCU: %d Basarili, %d Basarisiz%n", passed, failed);
        System.out.println("=================================================================");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testThreeLevelStorageBuilding() {
        System.out.println("\n[TEST 1] 3 Seviyeli Depo Binasi (Seviye 1 -> 2 -> 3) ve Kapasite Sinirlari...");
        WorldGrid world = new WorldGrid();
        world.initializeStartingWorld(new Random(42L));
        StorageManager storageMgr = new StorageManager();

        int slot = storageMgr.addStorageBuilding(world, 28, 32);
        assertEquals(0, slot, "Ilk depo slotu 0 olmali");
        assertEquals(1, storageMgr.getStorageLevel(slot), "Yeni insa edilen depo Seviye 1 olmali");
        assertEquals(STORAGE_CAPACITY_LVL1, storageMgr.getCapacity(slot), "Seviye 1 depo kapasitesi 500 olmali");
        assertTrue(world.hasFlagAt(28, 32, FLAG_STORAGE_BUILDING), "(28,32) karesinde FLAG_STORAGE_BUILDING olmali");

        // Seviye 1 depoya 600 Bakır koymaya çalış (Maks 500 almalı)
        int stored = storageMgr.deposit(slot, RESOURCE_COPPER, 600);
        assertEquals(500, stored, "Seviye 1 depo en fazla 500 birim almali");
        assertEquals(0, storageMgr.getRemainingSpace(slot), "Seviye 1 deponun kalan bos yeri 0 olmali");

        // Mermer ve Bazalt yokken bedelsiz yükseltme reddedilmeli
        assertTrue(!storageMgr.upgradeStorage(slot), "Mermer ve Bazalt yokken depo yukseltmesi basarisiz olmali");
        assertEquals(1, storageMgr.getStorageLevel(slot), "Kaynak yetersizken depo Seviye 1 kalmali");

        // Ikinci bir depo insa edip icine yukseltme malzemelerini (20+40=60 Mermer ve 60 Bazalt) koy
        int secondSlot = storageMgr.addStorageBuilding(world, 30, 32);
        assertEquals(1, secondSlot, "Ikinci depo slotu 1 olmali");
        storageMgr.deposit(secondSlot, RESOURCE_MARBLE, 60);
        storageMgr.deposit(secondSlot, RESOURCE_BASALT, 60);

        // Seviye 2'ye yükselt (20 Mermer + 20 Bazalt harcanmalı, Kapasite 1500 olmalı)
        assertTrue(storageMgr.upgradeStorage(slot), "Seviye 1 -> Seviye 2 yukseltmesi kaynak harcayarak basarili olmali");
        assertEquals(2, storageMgr.getStorageLevel(slot), "Depo Seviye 2 olmali");
        assertEquals(STORAGE_CAPACITY_LVL2, storageMgr.getCapacity(slot), "Seviye 2 depo kapasitesi 1500 olmali");
        assertEquals(40, storageMgr.getTotalStoredAcrossAll(RESOURCE_MARBLE), "S2 yukseltmesi sonrasi 40 Mermer kalmali");

        assertTrue(!storageMgr.upgradeStorage(slot), "Celik kiris yokken son kat yukseltilememeli");
        assertEquals(40, storageMgr.getTotalStoredAcrossAll(RESOURCE_MARBLE), "Reddedilen yukseltme malzeme harcamamali");
        storageMgr.deposit(secondSlot, ITEM_STEEL_BEAM, 3);
        // Seviye 3'e yükselt (40 Mermer + 40 Bazalt harcanmalı, Kapasite 5000 olmalı)
        assertTrue(storageMgr.upgradeStorage(slot), "Seviye 2 -> Seviye 3 yukseltmesi kaynak harcayarak basarili olmali");
        assertEquals(3, storageMgr.getStorageLevel(slot), "Depo Seviye 3 olmali");
        assertEquals(STORAGE_CAPACITY_LVL3, storageMgr.getCapacity(slot), "Seviye 3 depo kapasitesi 5000 olmali");
        assertEquals(0, storageMgr.getTotalStoredAcrossAll(RESOURCE_MARBLE), "S3 yukseltmesi sonrasi Mermer tamamen harcanmis olmali");

        // Seviye 3 üstüne yükseltme yapılamamalı
        storageMgr.deposit(secondSlot, RESOURCE_MARBLE, 100);
        storageMgr.deposit(secondSlot, RESOURCE_BASALT, 100);
        assertTrue(!storageMgr.upgradeStorage(slot), "Seviye 3 depo daha fazla yukseltilememeli");
    }

    private static void testWorkerJobAssignmentPanelLogic() {
        System.out.println("\n[TEST 2] Isci Yonetim Paneli: Goreve Atama (+) ve Gorevden Alma (-)...");
        YuggColonyManager colony = new YuggColonyManager();
        colony.spawnYugg(30, 32, JOB_IDLE);
        colony.spawnYugg(31, 32, JOB_IDLE);
        colony.spawnYugg(32, 32, JOB_IDLE);

        assertEquals(3, colony.getYuggCount(), "Toplam Yugg sayisi 3 olmali");
        assertEquals(3, colony.getJobCount(JOB_IDLE), "Baslangicta 3 Yugg da Bosta (JOB_IDLE) olmali");

        assertTrue(colony.assignIdleWorkerToJob(JOB_GATHER_COPPER), "1. Yugg Bakir Toplayici yapilmali");
        assertTrue(colony.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR), "2. Yugg Sunak Tasiyicisi yapilmali");
        assertEquals(1, colony.getJobCount(JOB_IDLE), "Bosta kalan Yugg 1 olmali");
        assertEquals(1, colony.getJobCount(JOB_GATHER_COPPER), "Bakir Toplayici 1 olmali");
        assertEquals(1, colony.getJobCount(JOB_HAUL_TO_ALTAR), "Sunak Tasiyicisi 1 olmali");

        assertTrue(colony.unassignWorkerFromJob(JOB_GATHER_COPPER), "Bakir Toplayici gorevden alinip Bosta yapilmali");
        assertEquals(2, colony.getJobCount(JOB_IDLE), "Bosta Yugg sayisi tekrar 2 olmali");
    }

    private static void testEndToEndGatheringToStorageAndHaulingToAltar() {
        System.out.println("\n[TEST 3] Canli 20 TPS Dongusu: Yuzeyden Toplama -> Depo -> Merkezi Sunak...");
        WorldGrid world = new WorldGrid();
        world.initializeStartingWorld(new Random(777L));
        StorageManager storageMgr = new StorageManager();
        YuggColonyManager colony = new YuggColonyManager();

        // (28, 32) karesine Depo inşa et ve hemen yakınına (25, 32) zengin bir Bakır kaynağı koy
        storageMgr.addStorageBuilding(world, 28, 32);
        world.setSurfaceResourceAt(25, 32, RESOURCE_COPPER, (short) 200);

        // 1 Yugg oluştur ve Bakır Toplama işine ata (Kaynak -> Depo)
        colony.spawnYugg(28.5f, 32.5f, JOB_IDLE);
        colony.assignIdleWorkerToJob(JOB_GATHER_COPPER);

        // 120 Tick (6 saniye oyun içi süre) çalıştır -> Yugg Bakır'ı kazıp Depoya bırakmalı
        for (int t = 1; t <= 120; t++) {
            colony.updateTick(world, storageMgr, t);
        }

        int copperInStorage = storageMgr.getTotalStoredAcrossAll(RESOURCE_COPPER);
        assertTrue(copperInStorage >= 10, "Toplayici Yugg yuzeyden Bakir kazip Depoya tasimis olmali (Depodaki Bakir: " + copperInStorage + ")");

        // Şimdi 2. bir Yugg'u Sunak Taşıyıcısı (Depo -> Sunak) yap ve taşınacak kaynağı Bakır seç
        colony.spawnYugg(28.5f, 32.5f, JOB_IDLE);
        colony.setSelectedAltarHaulResource(RESOURCE_COPPER);
        colony.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);

        // 100 Tick daha çalıştır -> Sunak Taşıyıcısı Depodan Bakır alıp (32, 32) Merkezi Sunağa teslim etmeli
        for (int t = 121; t <= 220; t++) {
            colony.updateTick(world, storageMgr, t);
        }

        int offeredToAltar = world.getCentralAltar().getCurrentOfferedAmount(RESOURCE_COPPER);
        assertTrue(offeredToAltar >= 10, "Sunak Tasiyicisi Depodan Bakir alip Merkezi Sunaga sunmus olmali (Sunaktaki Bakir: " + offeredToAltar + ")");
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
