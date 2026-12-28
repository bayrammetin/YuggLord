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
        testTelemetryAndTargetTps();
        testResponsiveHudLayoutAndMinimap();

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

    private static void testTelemetryAndTargetTps() {
        System.out.println("\n[TEST 5] Telemetri (FPS/TPS/Tik Suresi) ve Hedef TPS Testi...");
        SimulationEngine engine = new SimulationEngine();
        SimulationClock clock = engine.getClock();
        assertTrue(Math.abs(clock.getEffectiveTargetTps() - 20.0f) < 0.01f, "Normal hedef TPS 20 olmali");
        clock.setSpeedMultiplier(2.0f);
        assertTrue(Math.abs(clock.getEffectiveTargetTps() - 40.0f) < 0.01f, "2x hedef TPS 40 olmali");
        clock.setPaused(true);
        assertTrue(clock.getEffectiveTargetTps() == 0.0f, "Duraklatilmis hedef TPS 0 olmali");
        clock.setPaused(false);
        clock.setSpeedMultiplier(1.0f);

        engine.registerSystem(tick -> {
            long x = tick;
            for (int i = 0; i < 100; i++) x = x * 31 + i;
            if (x == -1) System.out.print("");
        });
        for (int i = 0; i < 61; i++) {
            engine.update(1.0f / 60.0f);
        }
        assertTrue(engine.getMeasuredFps() >= 58.0f && engine.getMeasuredFps() <= 62.0f,
                "Olculen FPS ~60 olmali: " + engine.getMeasuredFps());
        assertTrue(engine.getMeasuredTps() >= 18.0f && engine.getMeasuredTps() <= 22.0f,
                "Olculen TPS ~20 olmali: " + engine.getMeasuredTps());
        assertTrue(engine.getAvgTickMillis() >= 0.0f && engine.getMaxTickMillis() >= engine.getAvgTickMillis(),
                "Ortalama ve maksimum tik suresi gecerli olmali");
        engine.resetTelemetry();
        assertTrue(engine.getMeasuredFps() == 0.0f && engine.getMeasuredTps() == 0.0f,
                "resetTelemetry() sayaclari sifirlamali");
    }

    private static void testResponsiveHudLayoutAndMinimap() {
        System.out.println("\n[TEST 6] Cozunurluk Olcekleme, Panel Yerlesimi ve Kucuk Harita Donusum Testi...");
        int[][] resolutions = {
            {880, 560}, {1024, 600}, {1120, 720}, {1280, 760},
            {1366, 768}, {1920, 1080}, {2560, 1440}, {880, 900}
        };
        int[] panelHeights = {442, 492, 496, 498, 516, 522};
        for (int[] res : resolutions) {
            int w = HudLayout.virtualWidth(res[0], res[1]);
            int h = HudLayout.virtualHeight(res[0], res[1]);
            String tag = res[0] + "x" + res[1] + " (sanal " + w + "x" + h + ")";

            int resRight = HudLayout.TOP_RES_X + HudLayout.topResBoxWidth(w, 4);
            assertTrue(resRight < HudLayout.topCrestX(w), tag + " ust kaynak bolmesi bolge armasi ile cakismamali");

            int minimapRight = HudLayout.MINIMAP_X + HudLayout.MINIMAP_W;
            int dockLeftWing = HudLayout.dockX(w) - 28;
            assertTrue(minimapRight < dockLeftWing, tag + " kucuk harita alt dock ile cakismamali");

            int logBottom = HudLayout.LOG_Y + HudLayout.logHeight(true);
            int minimapTop = HudLayout.minimapY(h, false);
            assertTrue(logBottom < minimapTop, tag + " olay gunlugu kucuk harita ile cakismamali");

            boolean compact = HudLayout.useCompactDemand(h, 4, true, true, true, true, 8);
            int dH = compact
                    ? HudLayout.demandCompactHeight(4, true, true, true, true)
                    : HudLayout.demandNormalHeight(4, true, true, true, true);
            int bH = HudLayout.blessingsCardHeight(8, compact);
            assertTrue(HudLayout.DEMAND_Y + dH + 10 + bH <= h - 62,
                    tag + " en kotu durum Sunu + 8 Lutuf karti sigmali (compact=" + compact + ")");

            // İkinci sunuda iki ürün satırı, Morya'nın düğmesi ve dört satırlık bir ipucu.
            int hintHeight = 52 + 4 * 19;
            boolean compactHint = HudLayout.useCompactDemand(h, 2, true, true, false, true, 1, hintHeight);
            int demandWithHint = (compactHint
                    ? HudLayout.demandCompactHeight(2, true, true, false, true)
                    : HudLayout.demandNormalHeight(2, true, true, false, true)) + hintHeight;
            assertTrue(HudLayout.DEMAND_Y + demandWithHint + 10 + HudLayout.blessingsCardHeight(1, compactHint) <= h - 62,
                    tag + " ikinci sunu ipucu ve lütuf kartı ekrana sığmalı");

            for (int pH : panelHeights) {
                int pW = pH == 516 ? 416 : 392;
                int px = HudLayout.clampPanelX(HudLayout.defaultPanelX(w, pW, true), w, pW);
                int py = HudLayout.clampPanelY(68, h, pH);
                assertTrue(px >= 6 && px + pW <= HudLayout.demandX(w) - 6,
                        tag + " panel (" + pW + "x" + pH + ") Demand paneli ile cakismamali");
                assertTrue(py >= 64 && py + pH <= h - 62,
                        tag + " panel (" + pW + "x" + pH + ") alt dock icinde kalmali");
            }
        }

        // Kucuk harita cift yonlu koordinat donusumu (tek chunk ve coklu chunk)
        int[][] chunkSets = {{0, 0, 0, 0}, {-1, 2, -2, 1}};
        for (int[] b : chunkSets) {
            int minCx = b[0], maxCx = b[1], minCy = b[2], maxCy = b[3];
            float wx = (minCx + maxCx + 1) * 32.0f + 11.25f;
            float wy = (minCy + maxCy + 1) * 32.0f - 7.75f;
            int mapX = HudLayout.minimapMapX();
            int mapY = HudLayout.minimapMapY(760);
            float sx = HudLayout.worldToMinimapX(wx, minCx, maxCx, minCy, maxCy, mapX, HudLayout.MINIMAP_MAP_W, HudLayout.MINIMAP_MAP_H);
            float sy = HudLayout.worldToMinimapY(wy, minCx, maxCx, minCy, maxCy, mapY, HudLayout.MINIMAP_MAP_W, HudLayout.MINIMAP_MAP_H);
            float rx = HudLayout.minimapToWorldX(sx, minCx, maxCx, minCy, maxCy, mapX, HudLayout.MINIMAP_MAP_W, HudLayout.MINIMAP_MAP_H);
            float ry = HudLayout.minimapToWorldY(sy, minCx, maxCx, minCy, maxCy, mapY, HudLayout.MINIMAP_MAP_W, HudLayout.MINIMAP_MAP_H);
            assertTrue(Math.abs(wx - rx) < 0.5f && Math.abs(wy - ry) < 0.5f,
                    "Kucuk harita donusum hatasi < 0.5 kare olmali");
        }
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
