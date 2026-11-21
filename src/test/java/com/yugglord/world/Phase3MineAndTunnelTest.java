package com.yugglord.world;

import java.util.Random;

import static com.yugglord.world.TileConstants.*;

/**
 * Faz 3 (Adım 3.3): 6 Seviyeli, Tünelli ve İç Rezervli Maden Binası Sistemi (MineManager) Birim Testi:
 * 1. Doğal Mağaranın Seviye 1 Maden Binasına dönüştürülmesi ve Seviye 1..6 cevher açılımları:
 *    - S1: Bakır, Bazalt, Mermer
 *    - S2: + Kömür
 *    - S3: + Kalay
 *    - S4: + Demir
 *    - S5: + Bramit (Evrene özgü element)
 *    - S6: + Ramtin (Evrene özgü element)
 * 2. Tünel Sayısı ve Tünel Başına Yugg Sınırı Formülleri:
 *    - İlk seviye (S1 = 1 tünel) hariç, Maksimum Tünel = Seviye + 2 (S2=4, S3=5, S4=6, S5=7, S6=8 tünel).
 *    - Tünel başına maksimum Yugg = 5 * Seviye (S1=5, S2=10, S3=15, S4=20, S5=25, S6=30 -> S6'da 8*30 = 240 Yugg).
 * 3. Madene Yugg Atama, Yürüyerek Madene Girip Haritadan Kaybolma ve İçeride Yugg Yoksa Üretim Olmaması.
 * 4. Çoklu Tünelden Aynı veya Farklı Cevher Çıkarma, Maden İç Rezervinde Birikme ve Maden Taşıyıcısı (Maden -> Depo).
 */
public final class Phase3MineAndTunnelTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=======================================================================");
        System.out.println(" YUGG LORD - FAZ 3.3: 6 SEVIYELI TUNELLI MADEN VE LOJISTIK TESTI ");
        System.out.println("=======================================================================");

        testLevelOreProgressionAndTunnelFormulas();
        testNoProductionWithoutWorkersInsideAndWalkToEnter();
        testMultiTunnelExtractionAndMineHaulerToStorage();

        System.out.println("-----------------------------------------------------------------------");
        System.out.printf("TEST SONUCU: %d Basarili, %d Basarisiz%n", passed, failed);
        System.out.println("=======================================================================");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testLevelOreProgressionAndTunnelFormulas() {
        System.out.println("\n[TEST 1] Seviye 1..6 Cevher Acilimlari, Tunel Sayisi (Seviye+2) ve Yugg Kapasitesi (5*Seviye)...");

        // Seviye 1: 1 tünel, tünel başı 5 Yugg, 3 kaynak (Bakır, Bazalt, Mermer)
        assertEquals(1, MineManager.getMaxTunnelsForLevel((byte) 1), "Seviye 1 maks tunel sayisi 1 olmali");
        assertEquals(5, MineManager.getMaxWorkersPerTunnelForLevel((byte) 1), "Seviye 1 tunel basi Yugg siniri 5 olmali");
        assertEquals(3, MineManager.getAvailableResourceCountForLevel((byte) 1), "Seviye 1'de 3 kaynak (Bakir, Bazalt, Mermer) acik olmali");
        assertTrue(!MineManager.isResourceUnlockedAtLevel((byte) 1, RESOURCE_COAL), "Seviye 1'de Komur kilitli olmali");

        // Seviye 2: 2+2 = 4 tünel, tünel başı 10 Yugg, +Kömür
        assertEquals(4, MineManager.getMaxTunnelsForLevel((byte) 2), "Seviye 2 maks tunel sayisi (2+2=4) olmali");
        assertEquals(10, MineManager.getMaxWorkersPerTunnelForLevel((byte) 2), "Seviye 2 tunel basi Yugg siniri 10 olmali");
        assertTrue(MineManager.isResourceUnlockedAtLevel((byte) 2, RESOURCE_COAL), "Seviye 2'de Komur acilmis olmali");

        // Seviye 3: 3+2 = 5 tünel, tünel başı 15 Yugg, +Kalay
        assertEquals(5, MineManager.getMaxTunnelsForLevel((byte) 3), "Seviye 3 maks tunel sayisi (3+2=5) olmali");
        assertEquals(15, MineManager.getMaxWorkersPerTunnelForLevel((byte) 3), "Seviye 3 tunel basi Yugg siniri 15 olmali");
        assertTrue(MineManager.isResourceUnlockedAtLevel((byte) 3, RESOURCE_TIN), "Seviye 3'te Kalay acilmis olmali");

        // Seviye 4: 4+2 = 6 tünel, tünel başı 20 Yugg, +Demir
        assertEquals(6, MineManager.getMaxTunnelsForLevel((byte) 4), "Seviye 4 maks tunel sayisi (4+2=6) olmali");
        assertEquals(20, MineManager.getMaxWorkersPerTunnelForLevel((byte) 4), "Seviye 4 tunel basi Yugg siniri 20 olmali");
        assertTrue(MineManager.isResourceUnlockedAtLevel((byte) 4, RESOURCE_IRON), "Seviye 4'te Demir acilmis olmali");

        // Seviye 5: 5+2 = 7 tünel, tünel başı 25 Yugg, +Bramit
        assertEquals(7, MineManager.getMaxTunnelsForLevel((byte) 5), "Seviye 5 maks tunel sayisi (5+2=7) olmali");
        assertEquals(25, MineManager.getMaxWorkersPerTunnelForLevel((byte) 5), "Seviye 5 tunel basi Yugg siniri 25 olmali");
        assertTrue(MineManager.isResourceUnlockedAtLevel((byte) 5, RESOURCE_BRAMIT), "Seviye 5'te Bramit acilmis olmali");

        // Seviye 6: 6+2 = 8 tünel, tünel başı 30 Yugg (Toplam 8 * 30 = 240 Yugg), +Ramtin
        int s6Tunnels = MineManager.getMaxTunnelsForLevel((byte) 6);
        int s6WorkersPerTunnel = MineManager.getMaxWorkersPerTunnelForLevel((byte) 6);
        assertEquals(8, s6Tunnels, "Seviye 6 maks tunel sayisi (6+2=8) olmali");
        assertEquals(30, s6WorkersPerTunnel, "Seviye 6 tunel basi Yugg siniri 30 olmali");
        assertEquals(240, s6Tunnels * s6WorkersPerTunnel, "Seviye 6 madende toplam maksimum Yugg kapasitesi 240 olmali");
        assertTrue(MineManager.isResourceUnlockedAtLevel((byte) 6, RESOURCE_RAMTIN), "Seviye 6'da Ramtin acilmis olmali");
    }

    private static void testNoProductionWithoutWorkersInsideAndWalkToEnter() {
        System.out.println("\n[TEST 2] Yugg Madene Girmeden Uretim Olmamasi ve Iceri Girince Haritadan Kaybolmasi...");
        WorldGrid world = new WorldGrid();
        Chunk startChunk = world.initializeStartingWorld(new Random(101L));
        MineManager mineMgr = new MineManager();
        StorageManager storageMgr = new StorageManager();
        YuggColonyManager colony = new YuggColonyManager();

        short caveTileIdx = startChunk.getCaveTileIndex(0);
        int caveX = caveTileIdx & CHUNK_MASK;
        int caveY = caveTileIdx >> CHUNK_SHIFT;

        int mineSlot = mineMgr.constructMineOnCave(world, caveX, caveY, null);
        assertEquals(0, mineSlot, "Dogal magara Seviye 1 Maden Binasina donusturulmeli");

        // 1) İçeride hiç Yugg yokken 200 tick çalıştır -> Üretim 0 olmalı!
        for (int t = 0; t < 200; t++) {
            mineMgr.updateTick();
        }
        assertEquals(0, mineMgr.getTotalReserveInMine(mineSlot), "Maden icinde Yugg yokken hicbir uretim olmamali");

        // 2) Madenden 6 kare uzakta bir Yugg oluştur ve Tünel #0'a ata
        int yuggId = colony.spawnYugg(caveX + 6.0f, caveY + 0.5f, JOB_IDLE);
        assertTrue(colony.assignIdleWorkerToMineTunnel(mineMgr, mineSlot, 0), "Bosta Yugg Tunel 0'a atanabilmeli");
        assertEquals(1, mineMgr.getTunnelAssignedWorkers(mineSlot, 0), "Tunel 0 atanan Yugg sayisi 1 olmali");
        assertEquals(0, mineMgr.getTunnelInsideWorkers(mineSlot, 0), "Yugg henuz yolda oldugu icin icerideki Yugg sayisi 0 olmali");
        assertTrue(!colony.isYuggInsideMine(yuggId), "Yolda yuruyen Yugg henuz madenin icinde (gorunmez) olmamali");

        // 3) Yugg maden kapısına yürürken (ilk 10 tick) hala içeride değil ve üretim 0 olmalı
        for (int t = 1; t <= 10; t++) {
            mineMgr.updateTick();
            colony.updateTick(world, storageMgr, mineMgr, t);
        }
        assertEquals(0, mineMgr.getTunnelInsideWorkers(mineSlot, 0), "10 tick sonra Yugg hala yolda olmali");
        assertEquals(0, mineMgr.getTotalReserveInMine(mineSlot), "Yugg kapidan iceri girene kadar uretim 0 kalmali");

        // 4) Yugg kapıya ulaşana kadar yürüt (50 tick daha) -> İçeri girmeli, haritadan kaybolmalı ve cevher üretmeli
        for (int t = 11; t <= 100; t++) {
            mineMgr.updateTick();
            colony.updateTick(world, storageMgr, mineMgr, t);
        }
        assertTrue(colony.isYuggInsideMine(yuggId), "Kapiya ulasan Yugg madenin icine girmis ve haritada gorunmez olmus olmali");
        assertEquals(1, mineMgr.getTunnelInsideWorkers(mineSlot, 0), "Tunel 0 icindeki aktif Yugg sayisi 1 olmali");
        assertTrue(mineMgr.getReserveAmount(mineSlot, RESOURCE_COPPER) >= 1, "Iceri giren Yugg Bakir uretip maden ic rezervine eklemis olmali");

        // 5) Yugg'u tünelden çıkar (-) -> Haritaya geri dönmeli ve içerideki işçi sayısı 0 olmalı
        assertTrue(colony.unassignWorkerFromMineTunnel(mineMgr, mineSlot, 0), "Yugg tunelden cikarilabilmeli");
        assertTrue(!colony.isYuggInsideMine(yuggId), "Tunelden cikarilan Yugg tekrar haritada gorunur olmali");
        assertEquals(0, mineMgr.getTunnelInsideWorkers(mineSlot, 0), "Tunel icindeki Yugg sayisi 0'a dusmeli");
    }

    private static void testMultiTunnelExtractionAndMineHaulerToStorage() {
        System.out.println("\n[TEST 3] Coklu Tunelden Farkli/Ayni Cevher Cikarma ve Maden Tasiyicisi (Maden -> Depo)...");
        WorldGrid world = new WorldGrid();
        Chunk startChunk = world.initializeStartingWorld(new Random(202L));
        StorageManager storageMgr = new StorageManager();
        MineManager mineMgr = new MineManager();
        YuggColonyManager colony = new YuggColonyManager();

        storageMgr.addStorageBuilding(world, 35, 32);

        short caveTileIdx = startChunk.getCaveTileIndex(0);
        int caveX = caveTileIdx & CHUNK_MASK;
        int caveY = caveTileIdx >> CHUNK_SHIFT;

        int mineSlot = mineMgr.constructMineOnCave(world, caveX, caveY, null);

        // Seviye 1'de 2. tünel açılamamalı
        assertTrue(!mineMgr.unlockNewTunnel(mineSlot, null), "Seviye 1 madende 2. tunel acilamamali");

        // Madeni Seviye 6'ya kadar yükselt ve 3 tünel aç
        for (int lvl = 1; lvl < 6; lvl++) {
            assertTrue(mineMgr.upgradeMineLevel(mineSlot, null), "Maden Seviye " + (lvl + 1) + "'e yukseltilmeli");
        }
        assertTrue(mineMgr.unlockNewTunnel(mineSlot, null), "2. Tunel acilmali");
        assertTrue(mineMgr.unlockNewTunnel(mineSlot, null), "3. Tunel acilmali");
        assertEquals(3, mineMgr.getUnlockedTunnelCount(mineSlot), "Acik tunel sayisi 3 olmali");

        // Tünel #0 -> Bramit, Tünel #1 -> Ramtin, Tünel #2 -> Bramit (2 tünel aynı, 1 tünel farklı kaynak)
        assertTrue(mineMgr.setTunnelResource(mineSlot, 0, RESOURCE_BRAMIT), "Tunel 0 Bramit'e ayarlanmali");
        assertTrue(mineMgr.setTunnelResource(mineSlot, 1, RESOURCE_RAMTIN), "Tunel 1 Ramtin'e ayarlanmali");
        assertTrue(mineMgr.setTunnelResource(mineSlot, 2, RESOURCE_BRAMIT), "Tunel 2 de Bramit'e ayarlanabilmeli");

        // Madenin hemen kapısında 6 Yugg oluştur: 2'si Tünel 0, 2'si Tünel 1, 2'si Tünel 2
        for (int t = 0; t < 3; t++) {
            colony.spawnYugg(caveX + 0.5f, caveY + 0.5f, JOB_IDLE);
            colony.spawnYugg(caveX + 0.5f, caveY + 0.5f, JOB_IDLE);
            colony.assignIdleWorkerToMineTunnel(mineMgr, mineSlot, t);
            colony.assignIdleWorkerToMineTunnel(mineMgr, mineSlot, t);
        }

        // 80 tick çalıştır -> 6 Yugg hemen içeri girip Bramit ve Ramtin üretmeli
        for (int tick = 1; tick <= 80; tick++) {
            mineMgr.updateTick();
            colony.updateTick(world, storageMgr, mineMgr, tick);
        }

        int bramitInMine = mineMgr.getReserveAmount(mineSlot, RESOURCE_BRAMIT);
        int ramtinInMine = mineMgr.getReserveAmount(mineSlot, RESOURCE_RAMTIN);
        assertTrue(bramitInMine >= 6, "2 tunelden Bramit cikarilip maden rezervinde birikmeli (Bramit: " + bramitInMine + ")");
        assertTrue(ramtinInMine >= 3, "1 tunelden Ramtin cikarilip maden rezervinde birikmeli (Ramtin: " + ramtinInMine + ")");

        // Şimdi 1 adet Maden Taşıyıcısı (JOB_MINE_HAULER) Yugg ata -> Madendeki cevheri Depoya taşımalı
        colony.spawnYugg(caveX + 0.5f, caveY + 0.5f, JOB_IDLE);
        assertTrue(colony.assignIdleWorkerToJob(JOB_MINE_HAULER), "Bosta Yugg Maden Tasiyicisi (JOB_MINE_HAULER) yapilmali");

        for (int tick = 81; tick <= 260; tick++) {
            mineMgr.updateTick();
            colony.updateTick(world, storageMgr, mineMgr, tick);
        }

        int bramitInStorage = storageMgr.getTotalStoredAcrossAll(RESOURCE_BRAMIT);
        assertTrue(bramitInStorage > 0, "Maden Tasiyicisi madende biriken Bramit cevherini Depoya tasimis olmali (Depodaki Bramit: " + bramitInStorage + ")");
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
