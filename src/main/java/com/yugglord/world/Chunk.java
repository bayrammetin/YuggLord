package com.yugglord.world;

import java.util.Arrays;

import static com.yugglord.world.TileConstants.*;

/**
 * 64x64 (4096 kare) boyutunda Veri Odaklı (Data-Oriented / SoA) Chunk sınıfı.
 * İçerisinde hiçbir "Tile" nesnesi barındırmaz; tüm veriler CPU L1 Cache dostu
 * tek boyutlu ilkel (primitive) dizilerde tutulur.
 *
 * Oyun Kuralı:
 * - Her Chunk yüzeyde temel maden/dağ kaynakları (Mermer, Bakır, Bazalt, Yabani Mantar) barındırabilir.
 * - Her Chunk'ta EN AZ 1, EN FAZLA 3 adet doğal Mağara (Cave) bulunur.
 * - Mağara imar edilene kadar doğal "Mağara" olarak kalır; oyuncu kaynak harcayıp imar ettiğinde
 *   o kareye "Maden" (Mine) binası (buildingEntityId) bağlanır ve özel bir bina gibi davranır.
 */
public final class Chunk implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public final int chunkX;
    public final int chunkY;

    // --- 4096 KARELİK DÜZLEŞTİRİLMİŞ İLKEL (PRIMITIVE) DİZİLER ---
    public final byte[] terrainTypes;
    public final byte[] surfaceResourceTypes;
    public final short[] surfaceResourceAmounts;
    public final byte[] occupancyFlags;
    public final int[] buildingEntities;

    // --- DOĞAL MAĞARA (CAVE) VERİ YAPISI (Chunk başına 1 ila 3 adet) ---
    private int caveCount;
    private final short[] caveLocalIndices; // Mağaraların Chunk içindeki (0..1023) kare indeksleri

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

        // Mağara dizisi (Maksimum 3 mağara)
        this.caveCount = 0;
        this.caveLocalIndices = new short[MAX_CAVES_PER_CHUNK];
        Arrays.fill(this.caveLocalIndices, (short) -1);
    }

    /**
     * 2D lokal koordinatı (0..31, 0..31) 1D dizi indeksine (0..1023) dönüştürür.
     * Çarpma yerine Bitwise Shift kullanır: (localY << 5) | localX
     */
    public static int toIndex(int localX, int localY) {
        return (localY << CHUNK_SHIFT) | localX;
    }

    // --- ZEMİN VE YÜZEY/DAĞ KAYNAĞI METOTLARI ---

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
     * Yüzeydeki kaynaktan (Mermer, Bakır, Bazalt, Yabani Mantar) belirtilen miktarda toplama/kazım yapar.
     * Rezerv biterse kaynak tipini otomatik olarak RESOURCE_NONE yapar.
     *
     * @return Gerçekte çıkarılabilen miktar.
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

    // --- DOĞAL MAĞARA (CAVE) VE MADEN BİNASINA DÖNÜŞÜM METOTLARI ---

    /**
     * Chunk içerisine doğal bir mağara ekler.
     * Bir Chunk'ta en az 1, en fazla MAX_CAVES_PER_CHUNK (3) mağara olabilir.
     *
     * @return Eklenen mağaranın Chunk içi slot indeksi (0, 1 veya 2).
     */
    public int addCave(int localX, int localY) {
        if (caveCount >= MAX_CAVES_PER_CHUNK) {
            throw new IllegalStateException(
                "Kural Ihlali: Bir Chunk icinde en fazla " + MAX_CAVES_PER_CHUNK + " magara olabilir!"
            );
        }
        int tileIdx = toIndex(localX, localY);
        if ((occupancyFlags[tileIdx] & FLAG_CAVE_ENTRANCE) != 0) {
            throw new IllegalArgumentException("Bu karede zaten bir magara bulunuyor!");
        }

        int caveSlot = caveCount++;
        caveLocalIndices[caveSlot] = (short) tileIdx;

        // Kareyi doğal mağara olarak işaretle
        occupancyFlags[tileIdx] |= FLAG_CAVE_ENTRANCE;
        return caveSlot;
    }

    /**
     * Oyuncu kaynak harcayarak doğal bir mağarayı imar ettiğinde çağrılır.
     * Mağarayı "Maden" (Mine) adında özel bir binaya dönüştürür.
     *
     * @param caveSlot     Chunk içindeki mağara slotu (0..caveCount-1)
     * @param mineEntityId Oluşturulan Maden binasının ECS Entity ID'si
     */
    public void convertCaveToMineBuilding(int caveSlot, int mineEntityId) {
        if (caveSlot < 0 || caveSlot >= caveCount) {
            throw new IndexOutOfBoundsException("Gecersiz magara slotu: " + caveSlot);
        }
        if (mineEntityId == NO_ENTITY) {
            throw new IllegalArgumentException("Gecersiz Maden Binasi Entity ID!");
        }
        int tileIdx = caveLocalIndices[caveSlot];
        if (buildingEntities[tileIdx] != NO_ENTITY) {
            throw new IllegalStateException("Bu magara zaten imar edilip Maden binasina donusturulmus!");
        }
        buildingEntities[tileIdx] = mineEntityId;
        occupancyFlags[tileIdx] |= FLAG_HAS_BUILDING;
    }

    /**
     * İmar edilmiş bir Maden binası yıkıldığında mağara karesini tekrar doğal mağara haline döndürür.
     */
    public void revertMineToCave(int localX, int localY) {
        int tileIdx = toIndex(localX, localY);
        buildingEntities[tileIdx] = NO_ENTITY;
        occupancyFlags[tileIdx] &= ~FLAG_HAS_BUILDING;
    }

    /**
     * Belirtilen slottaki mağaranın imar edilip "Maden" binasına dönüşüp dönüşmediğini kontrol eder.
     *
     * @return İmar edilmişse true ("Maden" binası), henüz ham haldeyse false ("Mağara").
     */
    public boolean isCaveConvertedToMine(int caveSlot) {
        if (caveSlot < 0 || caveSlot >= caveCount) {
            throw new IndexOutOfBoundsException("Gecersiz magara slotu: " + caveSlot);
        }
        int tileIdx = caveLocalIndices[caveSlot];
        return buildingEntities[tileIdx] != NO_ENTITY;
    }

    /**
     * İmar edilmiş mağaranın (Maden binasının) Entity ID'sini döndürür (İmar edilmemişse NO_ENTITY).
     */
    public int getCaveMineEntityId(int caveSlot) {
        if (caveSlot < 0 || caveSlot >= caveCount) {
            throw new IndexOutOfBoundsException("Gecersiz magara slotu: " + caveSlot);
        }
        return buildingEntities[caveLocalIndices[caveSlot]];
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
}
