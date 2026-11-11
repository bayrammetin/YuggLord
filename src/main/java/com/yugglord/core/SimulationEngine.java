package com.yugglord.core;

import java.util.Arrays;

/**
 * Simülasyon Motoru (SimulationEngine).
 * Kayıtlı tüm veri odaklı sistemleri (TickSystem) düz bir dizi (TickSystem[]) içinde tutar
 * ve SimulationClock'tan gelen tick sayısı kadar sırasıyla çalıştırır.
 *
 * Çizim (Render) döngüsünden tamamen bağımsızdır.
 */
public final class SimulationEngine {

    private final SimulationClock clock;
    private TickSystem[] systems;
    private int systemCount;
    private long totalRenderedFrames;

    public SimulationEngine() {
        this(new SimulationClock(SimulationClock.DEFAULT_TARGET_TPS));
    }

    public SimulationEngine(SimulationClock clock) {
        this.clock = clock;
        this.systems = new TickSystem[8]; // Başlangıç kapasitesi (GC dostu düz dizi)
        this.systemCount = 0;
        this.totalRenderedFrames = 0L;
    }

    /**
     * Motora yeni bir simülasyon sistemi (örn. Madencilik, Lojistik, Yugg İtaat sistemi) ekler.
     */
    public void registerSystem(TickSystem system) {
        if (system == null) {
            throw new IllegalArgumentException("TickSystem null olamaz!");
        }
        if (systemCount == systems.length) {
            systems = Arrays.copyOf(systems, systems.length << 1);
        }
        systems[systemCount++] = system;
    }

    /**
     * LibGDX render(delta) metodundan her karede çağrılacak ana güncelleme metodu.
     * Ekran 60 FPS veya 144 FPS çizilse bile, içerideki sistemler tam olarak 20 TPS hızında çalışır.
     *
     * @param deltaSeconds Son kareden bu yana geçen süre (saniye)
     * @return Bu karede çalıştırılan simülasyon tick sayısı
     */
    public int update(float deltaSeconds) {
        totalRenderedFrames++;
        int ticksToRun = clock.consumeFrameDelta(deltaSeconds);

        for (int t = 0; t < ticksToRun; t++) {
            long tickNumber = clock.advanceTick();
            for (int i = 0; i < systemCount; i++) {
                systems[i].onTick(tickNumber);
            }
        }
        return ticksToRun;
    }

    public SimulationClock getClock() {
        return clock;
    }

    public int getSystemCount() {
        return systemCount;
    }

    public long getTotalRenderedFrames() {
        return totalRenderedFrames;
    }
}
