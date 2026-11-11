package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Genişleyebilir Dünya Izgarası (WorldGrid).
 * Negatif ve pozitif yönde sonsuz genişleyebilen Chunk'ları, Auto-Boxing (Long nesnesi)
 * olmadan, doğrudan 64-bit ilkel (primitive) long anahtarlı açık adreslemeli (open-addressed)
 * hash tablosunda tutar. Sıfır Garbage Collector (GC) yükü üretir.
 */
public final class WorldGrid {

    private static final long EMPTY_KEY = Long.MIN_VALUE;

    private long[] keys;
    private Chunk[] values;
    private int capacity;
    private int mask;
    private int size;
    private int resizeThreshold;

    public WorldGrid(int initialCapacityPowerOfTwo) {
        int cap = 1;
        while (cap < initialCapacityPowerOfTwo) {
            cap <<= 1;
        }
        this.capacity = Math.max(16, cap);
        this.mask = this.capacity - 1;
        this.keys = new long[this.capacity];
        this.values = new Chunk[this.capacity];
        this.resizeThreshold = (int) (this.capacity * 0.65f);
        for (int i = 0; i < this.capacity; i++) {
            this.keys[i] = EMPTY_KEY;
        }
    }

    public WorldGrid() {
        this(64);
    }

    // --- KOORDİNAT DÖNÜŞÜM VE BIT-PACKING METOTLARI ---

    /**
     * İki adet 32-bit int (chunkX, chunkY) değerini tek bir 64-bit long anahtarda birleştirir.
     */
    public static long getChunkKey(int chunkX, int chunkY) {
        return ((long) chunkX << 32) | (chunkY & 0xFFFFFFFFL);
    }

    /**
     * Dünya koordinatını (negatifler dahil) Chunk koordinatına dönüştürür: worldCoord >> 5
     */
    public static int toChunkCoord(int worldCoord) {
        return worldCoord >> CHUNK_SHIFT;
    }

    /**
     * Dünya koordinatını (negatifler dahil) Chunk içi lokal koordinata (0..31) dönüştürür: worldCoord & 31
     */
    public static int toLocalCoord(int worldCoord) {
        return worldCoord & CHUNK_MASK;
    }

    // --- CHUNK YÖNETİMİ (O(1) ZERO-ALLOCATION HASH MAP) ---

    public Chunk getChunk(int chunkX, int chunkY) {
        long key = getChunkKey(chunkX, chunkY);
        int idx = hashIndex(key);
        while (true) {
            long currentKey = keys[idx];
            if (currentKey == key) {
                return values[idx];
            }
            if (currentKey == EMPTY_KEY) {
                return null;
            }
            idx = (idx + 1) & mask;
        }
    }

    public Chunk getOrCreateChunk(int chunkX, int chunkY) {
        Chunk existing = getChunk(chunkX, chunkY);
        if (existing != null) {
            return existing;
        }
        Chunk created = new Chunk(chunkX, chunkY);
        putChunk(chunkX, chunkY, created);
        return created;
    }

    public void putChunk(int chunkX, int chunkY, Chunk chunk) {
        if (size >= resizeThreshold) {
            resize(capacity << 1);
        }
        long key = getChunkKey(chunkX, chunkY);
        int idx = hashIndex(key);
        while (true) {
            long currentKey = keys[idx];
            if (currentKey == EMPTY_KEY) {
                keys[idx] = key;
                values[idx] = chunk;
                size++;
                return;
            }
            if (currentKey == key) {
                values[idx] = chunk;
                return;
            }
            idx = (idx + 1) & mask;
        }
    }

    public int getLoadedChunkCount() {
        return size;
    }

    // --- DÜNYA KOORDİNATLARI ÜZERİNDEN DOĞRUDAN ERİŞİM METOTLARI ---

    public byte getTerrainAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return TERRAIN_VOID;
        }
        return chunk.getTerrain(toLocalCoord(worldX), toLocalCoord(worldY));
    }

    public void setTerrainAt(int worldX, int worldY, byte terrainType) {
        Chunk chunk = getOrCreateChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        chunk.setTerrain(toLocalCoord(worldX), toLocalCoord(worldY), terrainType);
    }

    public void setSurfaceResourceAt(int worldX, int worldY, byte resourceType, short amount) {
        Chunk chunk = getOrCreateChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        chunk.setSurfaceResource(toLocalCoord(worldX), toLocalCoord(worldY), resourceType, amount);
    }

    public byte getSurfaceResourceTypeAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return RESOURCE_NONE;
        }
        return chunk.getSurfaceResourceType(toLocalCoord(worldX), toLocalCoord(worldY));
    }

    public short getSurfaceResourceAmountAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return 0;
        }
        return chunk.getSurfaceResourceAmount(toLocalCoord(worldX), toLocalCoord(worldY));
    }

    public boolean hasFlagAt(int worldX, int worldY, byte flag) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return false;
        }
        return chunk.hasFlag(toLocalCoord(worldX), toLocalCoord(worldY), flag);
    }

    public void addFlagAt(int worldX, int worldY, byte flag) {
        Chunk chunk = getOrCreateChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        chunk.addFlag(toLocalCoord(worldX), toLocalCoord(worldY), flag);
    }

    // --- DAHİLİ HASH TABLOSU YARDIMCILARI ---

    private int hashIndex(long key) {
        // Fibonacci / Murmur64 karıştırıcı (Bit-packed koordinatlarda çarpışmayı önler)
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (int) h & mask;
    }

    private void resize(int newCapacity) {
        long[] oldKeys = this.keys;
        Chunk[] oldValues = this.values;

        this.capacity = newCapacity;
        this.mask = newCapacity - 1;
        this.keys = new long[newCapacity];
        this.values = new Chunk[newCapacity];
        this.resizeThreshold = (int) (newCapacity * 0.65f);
        this.size = 0;

        for (int i = 0; i < newCapacity; i++) {
            this.keys[i] = EMPTY_KEY;
        }

        for (int i = 0; i < oldKeys.length; i++) {
            long k = oldKeys[i];
            if (k != EMPTY_KEY) {
                Chunk v = oldValues[i];
                int idx = hashIndex(k);
                while (keys[idx] != EMPTY_KEY) {
                    idx = (idx + 1) & mask;
                }
                keys[idx] = k;
                values[idx] = v;
                size++;
            }
        }
    }
}
