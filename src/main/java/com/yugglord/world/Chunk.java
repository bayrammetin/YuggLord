package com.yugglord.world;

import java.util.Arrays;

import static com.yugglord.world.TileConstants.*;

/**
 * 32x32 (1024 kare) boyutunda Veri Odaklı (Data-Oriented / SoA) Chunk sınıfı.
 * İçerisinde hiçbir "Tile" nesnesi barındırmaz; tüm veriler CPU L1 Cache dostu
 * tek boyutlu ilkel (primitive) dizilerde tutulur.
 *
 * Oyun Kuralı: Her Chunk yüzeyde temel madenler (Mermer, Bakır) barındırabilir
 * ve her Chunk'ta EN AZ 1, EN FAZLA 3 adet Mağara (Cave) bulunur.
 */
public final class Chunk {

    public final int chunkX;
    public final int chunkY;

    // --- 1024 KARELİK DÜZLEŞTİRİLMİŞ İLKEL (PRIMITIVE) DİZİLER ---
    public final byte[] terrainTypes;
    public final byte[] surfaceResourceTypes;
    public final short[] surfaceResourceAmounts;
    public final byte[] occupancyFlags;
    public final int[] buildingEntities;

    // --- MAĞARA (CAVE) VERİ YAPISI (Chunk başına 1 ila 3 adet) ---
    private int caveCount;
    private final short[] caveLocalIndices;   // Mağaranın Chunk içindeki (0..1023) indeksi
    private final byte[] caveTypes;           // Mağara türü / uzmanlığı (CAVE_UNEXPLORED vb.)
    private final byte[] caveUpgradeLevels;   // Oyuncunun mağaraya yaptığı geliştirme seviyesi

    public Chunk(int chunkX, int chunkY) {
        this.chunkX = chunkX;
        this.chunkY = chunkY;

        this.terrainTypes = new byte[TILES_PER_CHUNK];
        this.surfaceResourceTypes = new byte[TILES_PER_CHUNK];
        this.surfaceResourceAmounts = new short[TILES_PER_CHUNK];
        this.occupancyFlags = new byte[TILES_PER_CHUNK];
        this.buildingEntities = new int[TILES_PER_CHUNK];

        // Varsayılan olarak tüm kareler yürünebilir toprak ve bina yok (-1)
        Arrays.fill(this.terrainTypes, TERRAIN_DIRT);
        Arrays.fill(this.buildingEntities, NO_ENTITY);

        // Mağara dizileri (Maksimum 3 mağara)
        this.caveCount = 0;
        this.caveLocalIndices = new short[MAX_CAVES_PER_CHUNK];
        this.caveTypes = new byte[MAX_CAVES_PER_CHUNK];
        this.caveUpgradeLevels = new byte[MAX_CAVES_PER_CHUNK];
        Arrays.fill(this.caveLocalIndices, (short) -1);
    }

    /**
     * 2D lokal koordinatı (0..31, 0..31) 1D dizi indeksine (0..1023) dönüştürür.
     * Çarpma yerine Bitwise Shift kullanır: (localY << 5) | localX
     */
    public static int toIndex(int localX, int localY) {
        return (localY << CHUNK_SHIFT) | localX;
    }

    // --- ZEMİN VE YÜZEY MADENİ (MERMER / BAKIR) METOTLARI ---

    public byte getTerrain(int localX, int localY) {
        return terrainTypes[toIndex(localX, localY)];
    }

    public void setTerrain(int localX, int localY, byte terrainType) {
        terrainTypes[toIndex(localX, localY)] = terrainType;
    }

    public void setSurfaceResource(int localX, int localY, byte resourceType, short amount) {
        int idx = toIndex(localX, localY);
        if (amount <= 0 || resourceType == RESOURCE_NONE) {
            surfaceResourceTypes[idx] = RESOURCE_NONE;
            surfaceResourceAmounts[idx] = 0;
        } else {
            surfaceResourceTypes[idx] = resourceType;
            surfaceResourceAmounts[idx] = amount;
        }
    }

    public byte getSurfaceResourceType(int localX, int localY) {
        return surfaceResourceTypes[toIndex(localX, localY)];
    }

    public short getSurfaceResourceAmount(int localX, int localY) {
        return surfaceResourceAmounts[toIndex(localX, localY)];
    }

    /**
     * Yüzeydeki madenden (Mermer/Bakır) belirtilen miktarda kazım yapar.
     * Rezerv biterse maden tipini otomatik olarak RESOURCE_NONE yapar.
     *
     * @return Gerçekte kazılabilen miktar.
     */
    public short mineSurfaceResource(int localX, int localY, short requestedAmount) {
        int idx = toIndex(localX, localY);
        short current = surfaceResourceAmounts[idx];
        if (current <= 0) {
            return 0;
        }
        short mined = (requestedAmount >= current) ? current : requestedAmount;
        short remaining = (short) (current - mined);
        surfaceResourceAmounts[idx] = remaining;
        if (remaining == 0) {
            surfaceResourceTypes[idx] = RESOURCE_NONE;
        }
        return mined;
    }

    // --- BITMASK DOLULUK (OCCUPANCY) METOTLARI ---

    public void addFlag(int localX, int localY, byte flag) {
        occupancyFlags[toIndex(localX, localY)] |= flag;
    }

    public void removeFlag(int localX, int localY, byte flag) {
        occupancyFlags[toIndex(localX, localY)] &= ~flag;
    }

    public boolean hasFlag(int localX, int localY, byte flag) {
        return (occupancyFlags[toIndex(localX, localY)] & flag) != 0;
    }

    public byte getFlags(int localX, int localY) {
        return occupancyFlags[toIndex(localX, localY)];
    }

    // --- BİNA / ENTITY REFERANS METOTLARI ---

    public void setBuildingEntity(int localX, int localY, int entityId) {
        int idx = toIndex(localX, localY);
        buildingEntities[idx] = entityId;
        if (entityId != NO_ENTITY) {
            occupancyFlags[idx] |= FLAG_HAS_BUILDING;
        } else {
            occupancyFlags[idx] &= ~FLAG_HAS_BUILDING;
        }
    }

    public int getBuildingEntity(int localX, int localY) {
        return buildingEntities[toIndex(localX, localY)];
    }

    // --- MAĞARA (CAVE) YÖNETİM METOTLARI (1 - 3 Mağara Kuralı) ---

    /**
     * Chunk içerisine yeni bir mağara girişi ekler.
     * Bir Chunk'ta en fazla MAX_CAVES_PER_CHUNK (3) mağara olabilir.
     *
     * @return Eklenen mağaranın Chunk içi slot indeksi (0, 1 veya 2).
     */
    public int addCave(int localX, int localY, byte initialCaveType) {
        if (caveCount >= MAX_CAVES_PER_CHUNK) {
            throw new IllegalStateException(
                "Kural İhlali: Bir Chunk icinde en fazla " + MAX_CAVES_PER_CHUNK + " magara olabilir!"
            );
        }
        int tileIdx = toIndex(localX, localY);
        if ((occupancyFlags[tileIdx] & FLAG_CAVE_ENTRANCE) != 0) {
            throw new IllegalArgumentException("Bu karede zaten bir magara girisi bulunuyor!");
        }

        int caveSlot = caveCount++;
        caveLocalIndices[caveSlot] = (short) tileIdx;
        caveTypes[caveSlot] = initialCaveType;
        caveUpgradeLevels[caveSlot] = 0;

        // Kareyi mağara girişi olarak işaretle
        occupancyFlags[tileIdx] |= FLAG_CAVE_ENTRANCE;
        return caveSlot;
    }

    /**
     * Oyuncunun mağaraya uygun geliştirme yapmasını sağlar.
     */
    public void upgradeCave(int caveSlot, byte targetCaveType, byte newLevel) {
        if (caveSlot < 0 || caveSlot >= caveCount) {
            throw new IndexOutOfBoundsException("Gecersiz magara slotu: " + caveSlot);
        }
        caveTypes[caveSlot] = targetCaveType;
        caveUpgradeLevels[caveSlot] = newLevel;
    }

    /**
     * Chunk'ın oyun kurallarına (en az 1, en fazla 3 mağara) uygun olup olmadığını doğrular.
     */
    public boolean isValidCaveConfiguration() {
        return caveCount >= MIN_CAVES_PER_CHUNK && caveCount <= MAX_CAVES_PER_CHUNK;
    }

    public int getCaveCount() {
        return caveCount;
    }

    public short getCaveTileIndex(int caveSlot) {
        return caveLocalIndices[caveSlot];
    }

    public byte getCaveType(int caveSlot) {
        return caveTypes[caveSlot];
    }

    public byte getCaveUpgradeLevel(int caveSlot) {
        return caveUpgradeLevels[caveSlot];
    }
}
