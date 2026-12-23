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
    private float perfWindowSeconds;
    private int perfWindowFrames;
    private int perfWindowTicks;
    private float measuredFps;
    private float measuredTps;
    private long lastTickNanos;
    private float avgTickMillis;
    private float maxTickMillis;
    private double windowTickMsSum;
    private double windowTickMsMax;
    private int windowTickSamples;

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
            long start = System.nanoTime();
            long tickNumber = clock.advanceTick();
            for (int i = 0; i < systemCount; i++) {
                systems[i].onTick(tickNumber);
            }
            long elapsed = System.nanoTime() - start;
            lastTickNanos = elapsed;
            double ms = elapsed * 1e-6;
            windowTickMsSum += ms;
            if (ms > windowTickMsMax) {
                windowTickMsMax = ms;
            }
            windowTickSamples++;
            perfWindowTicks++;
        }

        if (deltaSeconds > 0.0f) {
            perfWindowSeconds += deltaSeconds;
            perfWindowFrames++;
            if (perfWindowSeconds >= 1.0f) {
                measuredFps = perfWindowFrames / perfWindowSeconds;
                measuredTps = perfWindowTicks / perfWindowSeconds;
                avgTickMillis = windowTickSamples > 0 ? (float) (windowTickMsSum / windowTickSamples) : 0.0f;
                maxTickMillis = (float) windowTickMsMax;
                perfWindowSeconds = 0.0f;
                perfWindowFrames = 0;
                perfWindowTicks = 0;
                windowTickMsSum = 0.0;
                windowTickMsMax = 0.0;
                windowTickSamples = 0;
            }
        }
        return ticksToRun;
    }

    public float getMeasuredTps() {
        if (measuredTps > 0.0f) {
            return measuredTps;
        }
        return perfWindowSeconds >= 0.25f ? perfWindowTicks / perfWindowSeconds : 0.0f;
    }

    public float getMeasuredFps() {
        if (measuredFps > 0.0f) {
            return measuredFps;
        }
        return perfWindowSeconds >= 0.25f ? perfWindowFrames / perfWindowSeconds : 0.0f;
    }

    public float getLastTickMillis() {
        return lastTickNanos * 1e-6f;
    }

    public float getAvgTickMillis() {
        if (avgTickMillis > 0.0f) {
            return avgTickMillis;
        }
        return windowTickSamples > 0 ? (float) (windowTickMsSum / windowTickSamples) : 0.0f;
    }

    public float getMaxTickMillis() {
        if (maxTickMillis > 0.0f) {
            return maxTickMillis;
        }
        return (float) windowTickMsMax;
    }

    public void resetTelemetry() {
        perfWindowSeconds = 0.0f;
        perfWindowFrames = 0;
        perfWindowTicks = 0;
        measuredFps = 0.0f;
        measuredTps = 0.0f;
        lastTickNanos = 0L;
        avgTickMillis = 0.0f;
        maxTickMillis = 0.0f;
        windowTickMsSum = 0.0;
        windowTickMsMax = 0.0;
        windowTickSamples = 0;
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
