package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Faz 1 Doğrulama ve Birim Testi (Phase1GridTest).
 *
 * Test Edilen Mimari Özellikler:
 * 1. Pozitif ve negatif dünya koordinatlarının bitwise (>> 5 ve & 31) ile Chunk ve Lokal koordinata dönüşümü.
 * 2. Yüzey madenleri (Mermer ve Bakır) yerleştirme, kazma ve tükenme mekaniği.
 * 3. Mağara (Cave) Kuralı: Her Chunk'ta en az 1, en fazla 3 mağara sınırı ve mağara geliştirme (upgrade) sistemi.
 * 4. Bitmask doluluk bayrakları (SOLID, HAS_BUILDING, RESERVED, CAVE_ENTRANCE) ve sıfır nesne yükü.
 */
public final class Phase1GridTest {

    private static int passedTests = 0;
    private static int failedTests = 0;

    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println(" YUGG LORD - FAZ 1: CHUNK & WORLDGRID BIRIM TESTI ");
        System.out.println("==================================================");

        testCoordinateConversions();
        testSurfaceResourcesMarbleAndCopper();
        testCaveRulesAndUpgrades();
        testOccupancyBitmasksAndBuildings();

        System.out.println("--------------------------------------------------");
        System.out.printf("TEST SONUCU: %d Basarili, %d Basarisiz%n", passedTests, failedTests);
        System.out.println("==================================================");

        if (failedTests > 0) {
            System.exit(1);
        }
    }

    private static void testCoordinateConversions() {
        System.out.println("\n[TEST 1] Bitwise Koordinat Donusumu (Pozitif & Negatif Dunya Koordinatlari)...");

        // Pozitif koordinat testi: (worldX = 65, worldY = 31) -> Chunk(2, 0), Local(1, 31)
        assertEquals(2, WorldGrid.toChunkCoord(65), "worldX=65 -> chunkX=2 olmali");
        assertEquals(1, WorldGrid.toLocalCoord(65), "worldX=65 -> localX=1 olmali");
        assertEquals(0, WorldGrid.toChunkCoord(31), "worldY=31 -> chunkY=0 olmali");
        assertEquals(31, WorldGrid.toLocalCoord(31), "worldY=31 -> localY=31 olmali");

        // Negatif koordinat testi: (worldX = -1, worldY = -32) -> Chunk(-1, -1), Local(31, 0)
        assertEquals(-1, WorldGrid.toChunkCoord(-1), "worldX=-1 -> chunkX=-1 olmali");
        assertEquals(31, WorldGrid.toLocalCoord(-1), "worldX=-1 -> localX=31 olmali");
        assertEquals(-1, WorldGrid.toChunkCoord(-32), "worldY=-32 -> chunkY=-1 olmali");
        assertEquals(0, WorldGrid.toLocalCoord(-32), "worldY=-32 -> localY=0 olmali");

        // Negatif sınır ötesi: worldX = -33 -> Chunk(-2), Local(31)
        assertEquals(-2, WorldGrid.toChunkCoord(-33), "worldX=-33 -> chunkX=-2 olmali");
        assertEquals(31, WorldGrid.toLocalCoord(-33), "worldX=-33 -> localX=31 olmali");
    }

    private static void testSurfaceResourcesMarbleAndCopper() {
        System.out.println("\n[TEST 2] Yuzey Madenleri (Mermer & Bakir) ve Kazma Mekanigi...");
        WorldGrid world = new WorldGrid();

        // Negatif bir dünya koordinatına (-10, -5) Mermer (500 rezerv) koyalım
        world.setSurfaceResourceAt(-10, -5, RESOURCE_MARBLE, (short) 500);
        // Pozitif bir dünya koordinatına (40, 70) Bakır (120 rezerv) koyalım
        world.setSurfaceResourceAt(40, 70, RESOURCE_COPPER, (short) 120);

        assertEquals(2, world.getLoadedChunkCount(), "Iki farkli bolgede toplam 2 Chunk yuklenmis olmali");
        assertEquals(RESOURCE_MARBLE, world.getSurfaceResourceTypeAt(-10, -5), "(-10,-5) karesinde Mermer olmali");
        assertEquals(500, world.getSurfaceResourceAmountAt(-10, -5), "Mermer rezervi 500 olmali");

        // Bakır madeninden kazım yapalım
        Chunk posChunk = world.getChunk(WorldGrid.toChunkCoord(40), WorldGrid.toChunkCoord(70));
        int lx = WorldGrid.toLocalCoord(40);
        int ly = WorldGrid.toLocalCoord(70);

        short mined1 = posChunk.mineSurfaceResource(lx, ly, (short) 50);
        assertEquals(50, mined1, "Ilk kazimda 50 Bakir cikmali");
        assertEquals(70, posChunk.getSurfaceResourceAmount(lx, ly), "Kalan Bakir 70 olmali");

        // Kalan 70 bakırdan 100 talep edelim -> Sadece 70 vermeli ve maden tükenmeli (RESOURCE_NONE)
        short mined2 = posChunk.mineSurfaceResource(lx, ly, (short) 100);
        assertEquals(70, mined2, "Son kazimda kalan 70 Bakir cikmali");
        assertEquals(0, posChunk.getSurfaceResourceAmount(lx, ly), "Bakir rezervi 0 olmali");
        assertEquals(RESOURCE_NONE, posChunk.getSurfaceResourceType(lx, ly), "Tukenmis maden RESOURCE_NONE olmali");
    }

    private static void testCaveRulesAndUpgrades() {
        System.out.println("\n[TEST 3] Magara (Cave) Kurallari (1-3 Siniri) ve Magara Gelistirme...");
        Chunk chunk = new Chunk(0, 0);

        // Henüz mağara eklenmediği için geçersiz olmalı (en az 1 mağara şart)
        assertTrue(!chunk.isValidCaveConfiguration(), "0 magarali Chunk gecersiz sayilmali (Min 1 sart)");

        // 1. Mağarayı ekle (Keşfedilmemiş ham mağara)
        int slot0 = chunk.addCave(5, 5, CAVE_UNEXPLORED);
        assertEquals(0, slot0, "Ilk magara slot 0 olmali");
        assertTrue(chunk.isValidCaveConfiguration(), "1 magarali Chunk gecerli olmali");
        assertTrue(chunk.hasFlag(5, 5, FLAG_CAVE_ENTRANCE), "(5,5) karesinde FLAG_CAVE_ENTRANCE bayragi olmali");

        // 2. ve 3. Mağaraları ekle
        int slot1 = chunk.addCave(15, 20, CAVE_UNEXPLORED);
        int slot2 = chunk.addCave(28, 3, CAVE_UNEXPLORED);
        assertEquals(3, chunk.getCaveCount(), "Toplam magara sayisi 3 olmali");
        assertTrue(chunk.isValidCaveConfiguration(), "3 magarali Chunk gecerli olmali");

        // 4. Mağarayı eklemeye çalışırsak kural ihlali (Exception) fırlatmalı
        boolean fourthCaveBlocked = false;
        try {
            chunk.addCave(10, 10, CAVE_UNEXPLORED);
        } catch (IllegalStateException e) {
            fourthCaveBlocked = true;
        }
        assertTrue(fourthCaveBlocked, "4. magara eklenmeye calisildiginda engellenmeli (Max 3 kurali)");

        // Oyuncu 1. mağarayı (slot 0) Derin Maden Ocağına (CAVE_DEEP_QUARRY) Seviye 2 olarak geliştirsin
        chunk.upgradeCave(slot0, CAVE_DEEP_QUARRY, (byte) 2);
        assertEquals(CAVE_DEEP_QUARRY, chunk.getCaveType(slot0), "Magara 0 tipi CAVE_DEEP_QUARRY olmali");
        assertEquals(2, chunk.getCaveUpgradeLevel(slot0), "Magara 0 seviyesi 2 olmali");
    }

    private static void testOccupancyBitmasksAndBuildings() {
        System.out.println("\n[TEST 4] Bitmask Bayraklari ve Bina Entity Referanslari...");
        Chunk chunk = new Chunk(1, -1);

        chunk.addFlag(10, 12, FLAG_SOLID);
        chunk.addFlag(10, 12, FLAG_RESERVED);
        assertTrue(chunk.hasFlag(10, 12, FLAG_SOLID), "FLAG_SOLID aktif olmali");
        assertTrue(chunk.hasFlag(10, 12, FLAG_RESERVED), "FLAG_RESERVED aktif olmali");

        chunk.removeFlag(10, 12, FLAG_RESERVED);
        assertTrue(!chunk.hasFlag(10, 12, FLAG_RESERVED), "FLAG_RESERVED kaldirilmis olmali");
        assertTrue(chunk.hasFlag(10, 12, FLAG_SOLID), "FLAG_SOLID hala durmali");

        // Bina yerleştirme ve kaldırma
        chunk.setBuildingEntity(3, 4, 4201);
        assertEquals(4201, chunk.getBuildingEntity(3, 4), "Bina Entity ID 4201 olmali");
        assertTrue(chunk.hasFlag(3, 4, FLAG_HAS_BUILDING), "Bina konuldugunda FLAG_HAS_BUILDING otomatik eklenmeli");

        chunk.setBuildingEntity(3, 4, NO_ENTITY);
        assertEquals(NO_ENTITY, chunk.getBuildingEntity(3, 4), "Bina kaldirildiginda NO_ENTITY (-1) olmali");
        assertTrue(!chunk.hasFlag(3, 4, FLAG_HAS_BUILDING), "Bina kaldirildiginda FLAG_HAS_BUILDING otomatik silinmeli");
    }

    private static void assertEquals(long expected, long actual, String message) {
        if (expected == actual) {
            passedTests++;
            System.out.println("  [OK] " + message + " -> (" + actual + ")");
        } else {
            failedTests++;
            System.err.println("  [HATA] " + message + " | Beklenen: " + expected + ", Gerceklesen: " + actual);
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (condition) {
            passedTests++;
            System.out.println("  [OK] " + message);
        } else {
            failedTests++;
            System.err.println("  [HATA] " + message);
        }
    }
}
