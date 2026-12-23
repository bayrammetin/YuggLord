package com.yugglord.core;

/**
 * Ayrık Zaman Döngüsü (Decoupled Simulation Tick & Render Loop) Saati.
 *
 * Mimari Kural:
 * - Ekran çizimi (Render) 60, 144 veya değişken FPS ile çalışırken,
 *   oyunun mantıksal simülasyonu (Lojistik, Yugg hareketleri, Madencilik)
 *   sabit olarak saniyede 20 Tick (20 TPS = her 0.05 saniyede 1 tick) hızında çalışır.
 * - Sıfır nesne yükü (Zero-Object Overhead): Sadece ilkel (primitive) değişkenler kullanır.
 */
public final class SimulationClock {

    public static final int DEFAULT_TARGET_TPS = 20;
    public static final int MAX_TICKS_PER_FRAME = 5; // "Spiral of Death" (takılma anında kilitlenme) koruması

    private final int targetTps;
    private final float secondsPerTick;

    private float accumulator;
    private long currentTick;
    private float alpha;
    private float speedMultiplier;
    private boolean paused;

    public SimulationClock() {
        this(DEFAULT_TARGET_TPS);
    }

    public SimulationClock(int targetTps) {
        if (targetTps <= 0) {
            throw new IllegalArgumentException("Hedef TPS 0'dan buyuk olmalidir!");
        }
        this.targetTps = targetTps;
        this.secondsPerTick = 1.0f / targetTps;
        this.accumulator = 0.0f;
        this.currentTick = 0L;
        this.alpha = 0.0f;
        this.speedMultiplier = 1.0f;
        this.paused = false;
    }

    /**
     * Her Render karesinde (frame) geçen süreyi (deltaTime) alır ve bu karede
     * kaç adet simülasyon tick'i çalıştırılması gerektiğini hesaplar.
     *
     * @param deltaSeconds Son render karesinden bu yana geçen gerçek süre (saniye)
     * @return Bu kare içinde çalıştırılması gereken simülasyon tick sayısı (0..MAX_TICKS_PER_FRAME)
     */
    public int consumeFrameDelta(float deltaSeconds) {
        if (paused || speedMultiplier <= 0.0f || deltaSeconds <= 0.0f) {
            return 0;
        }

        accumulator += deltaSeconds * speedMultiplier;

        int ticksToRun = 0;
        while (accumulator >= secondsPerTick && ticksToRun < MAX_TICKS_PER_FRAME) {
            accumulator -= secondsPerTick;
            ticksToRun++;
        }

        // Eğer sistem çok uzun süre takıldıysa (MAX_TICKS_PER_FRAME aşıldıysa),
        // birikmiş artık süreyi sıfırla ki oyun sonsuz döngüye ("Spiral of Death") girmesin.
        if (accumulator >= secondsPerTick) {
            accumulator = 0.0f;
        }

        // Render interpolasyon oranı (0.0f .. 1.0f arası)
        alpha = accumulator / secondsPerTick;
        return ticksToRun;
    }

    /**
     * Simülasyon adım sayacını 1 artırır ve yeni tick numarasını döndürür.
     */
    public long advanceTick() {
        return ++currentTick;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isPaused() {
        return paused;
    }

    /**
     * Oyun hızını ayarlar (örn: 1.0f = Normal 20 TPS, 2.0f = 2x Hızlı 40 TPS, 0.5f = Yavaş).
     */
    public void setSpeedMultiplier(float speedMultiplier) {
        if (speedMultiplier < 0.0f) {
            throw new IllegalArgumentException("Hiz carpani negatif olamaz!");
        }
        this.speedMultiplier = speedMultiplier;
    }

    public float getSpeedMultiplier() {
        return speedMultiplier;
    }

    public float getEffectiveTargetTps() {
        return paused ? 0.0f : targetTps * speedMultiplier;
    }

    public long getCurrentTick() {
        return currentTick;
    }

    /**
     * 20 TPS simülasyon ile 60+ FPS çizim arasında akıcı görsel geçiş (interpolasyon)
     * yapmak için kullanılan [0.0f, 1.0f) arası kesirli oran.
     */
    public float getAlpha() {
        return alpha;
    }

    public int getTargetTps() {
        return targetTps;
    }

    public float getSecondsPerTick() {
        return secondsPerTick;
    }
}
