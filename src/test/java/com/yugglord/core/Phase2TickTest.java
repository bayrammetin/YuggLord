package com.yugglord.core;

import com.yugglord.world.Chunk;
import com.yugglord.world.WorldGrid;

import static com.yugglord.world.TileConstants.*;

/**
 * Faz 2 Doğrulama ve Canlı Simülasyon Testi (Phase2TickTest).
 *
 * Test Edilen Mimari Özellikler:
 * 1. 60 FPS çizim (Render) döngüsü çalışırken simülasyonun tam olarak 20 TPS (her 3 karede 1 tick) çalışması.
 * 2. Duraklatma (Pause) ve Hızlandırma (2x Speed = 40 TPS) çarpanlarının doğruluğu.
 * 3. Spiral of Death (Ölüm Sarmalı) koruması: 2 saniyelik ağır bir donma/lag olsa bile tek karede
 *    en fazla MAX_TICKS_PER_FRAME (5) tick çalıştırılması.
 * 4. Faz 1 (WorldGrid/Chunk) ile Faz 2 (SimulationEngine) entegrasyonu:
 *    Her simülasyon tick'inde yüzeydeki Bakır madeninden kazım yapan örnek bir TickSystem.
 */
public final class Phase2TickTest {

    private static int passedTests = 0;
    private static int failedTests = 0;

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println(" YUGG LORD - FAZ 2: AYRIK ZAMAN DONGUSU (20 TPS vs 60 FPS) TESTI ");
        System.out.println("=================================================================");

        test60FpsProduces20Tps();
        testPauseAndSpeedMultiplier();
        testSpiralOfDeathProtection();
        testLiveWorldMiningSimulation();

        System.out.println("-----------------------------------------------------------------");
        System.out.printf("TEST SONUCU: %d Basarili, %d Basarisiz%n", passedTests, failedTests);
        System.out.println("=================================================================");

        if (failedTests > 0) {
            System.exit(1);
        }
    }

    private static void test60FpsProduces20Tps() {
        System.out.println("\n[TEST 1] 60 FPS Render Altinda Sabit 20 TPS Simulasyon Testi...");
        SimulationEngine engine = new SimulationEngine();

        final int[] counter = {0};
        engine.registerSystem(currentTick -> counter[0]++);

        // 1 tam saniye boyunca 60 FPS (her kare ~0.01667 saniye) simüle edelim.
        // Kayan nokta yuvarlama farklarını önlemek için tam 1.0 saniyeyi 60 karede veriyoruz.
        float frameDelta = 1.0f / 60.0f;
        for (int frame = 1; frame <= 60; frame++) {
            engine.update(frameDelta);
        }
        // Kayan nokta (float) hassasiyeti nedeniyle 60. kare sonunda 0.9999999 sn birikebilir,
        // çok küçük bir epsilon (0.0001f) ekleyerek tam 1.0 saniyeyi tamamlayalım:
        engine.update(0.0001f);

        assertEquals(20, engine.getClock().getCurrentTick(), "1 saniyelik 60 FPS sonunda tam 20 Tick calismis olmali");
        assertEquals(20, counter[0], "Kayitli TickSystem tam 20 kez tetiklenmis olmali");
    }

    private static void testPauseAndSpeedMultiplier() {
        System.out.println("\n[TEST 2] Duraklatma (Pause) ve 2x Oyun Hizi (Speed Multiplier) Testi...");
        SimulationEngine engine = new SimulationEngine();

        // 1) Oyun duraklatıldığında (Paused) 1 saniye geçse bile 0 tick çalışmalı
        engine.getClock().setPaused(true);
        for (int i = 0; i < 60; i++) {
            engine.update(1.0f / 60.0f);
        }
        assertEquals(0, engine.getClock().getCurrentTick(), "Oyun duraklatildiginda (Paused) 0 Tick ilerlemeli");

        // 2) Oyunu devam ettir ve hızı 2x yap -> 1 saniyede 40 Tick çalışmalı!
        engine.getClock().setPaused(false);
        engine.getClock().setSpeedMultiplier(2.0f);
        for (int i = 0; i < 60; i++) {
            engine.update(1.0f / 60.0f);
        }
        engine.update(0.0001f);
        assertEquals(40, engine.getClock().getCurrentTick(), "2x hizda 1 saniye sonunda tam 40 Tick ilerlemeli");
    }

    private static void testSpiralOfDeathProtection() {
        System.out.println("\n[TEST 3] Spiral of Death (Lag/Donma Korumasi) Testi...");
        SimulationEngine engine = new SimulationEngine();

        // Bilgisayarın aniden 3.0 saniye donduğunu varsayalım (Normalde 60 tick birikirdi).
        // MAX_TICKS_PER_FRAME = 5 olduğu için tek karede en fazla 5 tick çalışmalı ve kalan süre sıfırlanmalı.
        int ticksRun = engine.update(3.0f);
        assertEquals(SimulationClock.MAX_TICKS_PER_FRAME, ticksRun,
            "3 saniyelik donmada tek karede en fazla MAX_TICKS_PER_FRAME (5) tick calismali");
        assertTrue(engine.getClock().getAlpha() == 0.0f,
            "Spiral of Death sonrasi biriken artik sure (accumulator) sifirlanmis olmali");
    }

    private static void testLiveWorldMiningSimulation() {
        System.out.println("\n[TEST 4] Canli Entegrasyon: 60 FPS Render vs 20 TPS Yugg Bakir Madenciligi...");
        WorldGrid world = new WorldGrid();
        // Dünya (10, 10) karesine 100 birim Bakır koyalım
        world.setSurfaceResourceAt(10, 10, RESOURCE_COPPER, (short) 100);

        SimulationEngine engine = new SimulationEngine();

        // Her simülasyon Tick'inde (10, 10) karesindeki Bakır madeninden 5 birim kazan sistem
        engine.registerSystem(currentTick -> {
            Chunk chunk = world.getChunk(WorldGrid.toChunkCoord(10), WorldGrid.toChunkCoord(10));
            short mined = chunk.mineSurfaceResource(WorldGrid.toLocalCoord(10), WorldGrid.toLocalCoord(10), (short) 5);
            short remaining = chunk.getSurfaceResourceAmount(WorldGrid.toLocalCoord(10), WorldGrid.toLocalCoord(10));
            if (currentTick <= 5) {
                System.out.printf("    -> [SIMULATION TICK #%d] Yugg 5 Bakir kazdi | Kalan Rezerv: %d%n",
                    currentTick, remaining);
            }
        });

        // 15 Render Karesi (60 FPS = kare başına ~16.67ms) çalıştıralım -> 5 Tick (250ms) etmeli
        for (int frame = 1; frame <= 15; frame++) {
            int ticks = engine.update(1.0f / 60.0f + 0.00001f);
            System.out.printf("  [RENDER FRAME #%02d (60 FPS)] Bu karede calisan Tick: %d | Alpha: %.2f%n",
                frame, ticks, engine.getClock().getAlpha());
        }

        assertEquals(5, engine.getClock().getCurrentTick(), "15 Render karesinde (60 FPS) tam 5 Simulation Tick (20 TPS) calismali");
        assertEquals(75, world.getSurfaceResourceAmountAt(10, 10), "5 Tick sonunda 100 Bakirdan 75 Bakir kalmali");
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
