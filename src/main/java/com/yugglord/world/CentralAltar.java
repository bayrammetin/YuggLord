package com.yugglord.world;

import java.util.Arrays;

import static com.yugglord.world.TileConstants.*;

/**
 * Faz 3 (Adım 3.1): Merkezi Altın İlahi Sunu Sunağı (CentralAltar).
 *
 * Mimari Kurallar:
 * 1. Konum: Başlangıç Chunk'ının (0, 0) tam ortasında (32, 32) yer alır.
 * 2. Boyut & Y-Sorting: Görsel olarak 128x128 piksel (4x4 kare) çizilir ancak harita ızgarasında
 *    yalnızca TEK BİR ZEMİN KARESİ (1x1 Y-Sort Pivot) kaplar (FLAG_CENTRAL_ALTAR, CENTRAL_ALTAR_ENTITY_ID).
 * 3. Depolama Ayrımı: Sunak genel bir koloni deposu DEĞİLDİR. Üretilen hammaddeler ve işlenmiş ürünler
 *    Depolama Binalarına (Storage) veya diğer üretim binalarına taşınır; sadece Kadim Lord'un isteğine
 *    göre Depodan -> Sunağa taşınan materyaller ve kurban edilen Yugg'lar burada İlahi Sunu olarak kaydedilir.
 * 4. Sıfır-GC (Zero-Object Overhead): Tüm sunu sayaçları düz ilkel (primitive) dizilerde tutulur.
 */
public final class CentralAltar implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public final int chunkX;
    public final int chunkY;
    public final int localX;
    public final int localY;
    public final int worldX;
    public final int worldY;

    // Aktif İlahi İstek döngüsü için sunulan materyaller (Depodan Sunağa taşınanlar)
    private int[] currentCycleOfferings = new int[MAX_ITEM_TYPES];

    // Oyun başından beri Lord'a sunulan toplam materyal istatistikleri (Makro UI için)
    private long[] lifetimeOfferings = new long[MAX_ITEM_TYPES];

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (currentCycleOfferings == null) {
            currentCycleOfferings = new int[MAX_ITEM_TYPES];
        } else if (currentCycleOfferings.length != MAX_ITEM_TYPES) {
            currentCycleOfferings = java.util.Arrays.copyOf(currentCycleOfferings, MAX_ITEM_TYPES);
        }
        if (lifetimeOfferings == null) {
            lifetimeOfferings = new long[MAX_ITEM_TYPES];
        } else if (lifetimeOfferings.length != MAX_ITEM_TYPES) {
            lifetimeOfferings = java.util.Arrays.copyOf(lifetimeOfferings, MAX_ITEM_TYPES);
        }
    }

    // Aktif döngüde ve toplamda kurban edilen Yugg sayısı
    private int currentCycleSacrifices = 0;
    private long lifetimeSacrifices = 0;

    // Tamamlanan toplam İlahi Sunu döngüsü sayısı (Her tamamlanışta 1 komşu Chunk'ın kara bulutu kalkar)
    private int completedDemandCycles = 0;

    public CentralAltar() {
        this(STARTING_CHUNK_X, STARTING_CHUNK_Y, ALTAR_CENTER_LOCAL_X, ALTAR_CENTER_LOCAL_Y);
    }

    public CentralAltar(int chunkX, int chunkY, int localX, int localY) {
        this.chunkX = chunkX;
        this.chunkY = chunkY;
        this.localX = localX;
        this.localY = localY;
        this.worldX = (chunkX << CHUNK_SHIFT) | localX;
        this.worldY = (chunkY << CHUNK_SHIFT) | localY;
    }

    /**
     * Sunağı ilgili Chunk üzerindeki 1x1 Y-Sorting Pivot karesine yerleştirir.
     * Zemin taş (TERRAIN_STONE) yapılır, yüzey kaynağı temizlenir ve FLAG_CENTRAL_ALTAR bayrağı atanır.
     */
    public void placeOnChunk(Chunk startChunk) {
        if (startChunk.chunkX != this.chunkX || startChunk.chunkY != this.chunkY) {
            throw new IllegalArgumentException("Sunak sadece kendi baslangic Chunk'ina yerlestirilebilir!");
        }
        startChunk.setTerrain(localX, localY, TERRAIN_STONE);
        startChunk.setSurfaceResource(localX, localY, RESOURCE_NONE, (short) 0);
        startChunk.setBuildingEntity(localX, localY, CENTRAL_ALTAR_ENTITY_ID);
        startChunk.addFlag(localX, localY, FLAG_CENTRAL_ALTAR);
    }

    /**
     * Depolama binasından (veya taşıyıcı Yugg/vagon ile) Sunağa ulaştırılan materyali İlahi Sunu olarak kaydeder.
     * Sunulan materyaller Lord'a adanmıştır, geri çekilemez.
     *
     * @param itemType Materyal/Eşya sabiti (örn. RESOURCE_BASALT, ITEM_REFINED_COPPER vb.)
     * @param amount   Sunulan miktar (> 0)
     */
    public void offerMaterial(byte itemType, int amount) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            throw new IllegalArgumentException("Gecersiz materyal turu: " + itemType);
        }
        if (amount <= 0) {
            return;
        }
        currentCycleOfferings[itemType] += amount;
        lifetimeOfferings[itemType] += amount;
    }

    /**
     * Sunağa gelen Yugg'ları Kadim Lord için kurban eder.
     *
     * @param count Kurban edilen Yugg sayısı (> 0)
     */
    public void sacrificeYuggs(int count) {
        if (count <= 0) {
            return;
        }
        currentCycleSacrifices += count;
        lifetimeSacrifices += count;
    }

    /**
     * Aktif İlahi İstek tamamlandığında çağrılır:
     * Aktif döngü sayaçlarını sıfırlar ve tamamlanan sunu döngüsü sayısını 1 artırır.
     */
    public void completeCurrentCycle() {
        Arrays.fill(currentCycleOfferings, 0);
        currentCycleSacrifices = 0;
        completedDemandCycles++;
    }

    public int getCurrentOfferedAmount(byte itemType) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0;
        }
        return currentCycleOfferings[itemType];
    }

    public long getLifetimeOfferedAmount(byte itemType) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0L;
        }
        return lifetimeOfferings[itemType];
    }

    public int getCurrentCycleSacrifices() {
        return currentCycleSacrifices;
    }

    public long getLifetimeSacrifices() {
        return lifetimeSacrifices;
    }

    public int getCompletedDemandCycles() {
        return completedDemandCycles;
    }
}
