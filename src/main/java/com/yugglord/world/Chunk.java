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

    /** Patika ve ray bitleri (Roads); bölgede hiç yol yoksa null. */
    byte[] roads;

    // --- DOĞAL MAĞARA (CAVE) VERİ YAPISI (Chunk başına 1 ila 3 adet) ---
    private int caveCount;
    private final short[] caveLocalIndices; // Mağaraların Chunk içindeki (0..1023) kare indeksleri

    // --- KEŞİF UNSURLARI (Aşama 5.1: Kadim Harabeler, Zengin/Tehlikeli Damarlar, Fauna Yuvaları) ---
    private int ruinCount;
    private short[] ruinLocalIndices;
    private byte[] ruinKinds;
    private boolean[] ruinInspected;
    private byte[] ruinRewardOre;
    private short[] ruinRewardAmount;

    private int richVeinCount;
    private short[] richVeinLocalIndices;
    private byte[] richVeinHazards;
    private byte[] richVeinBonusOres;

    private int lairCount;
    private short[] lairLocalIndices;
    private byte[] lairKinds;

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

        initDiscoveryArrays();
    }

    private void initDiscoveryArrays() {
        this.ruinCount = 0;
        this.ruinLocalIndices = new short[MAX_RUINS_PER_CHUNK];
        Arrays.fill(this.ruinLocalIndices, (short) -1);
        this.ruinKinds = new byte[MAX_RUINS_PER_CHUNK];
        this.ruinInspected = new boolean[MAX_RUINS_PER_CHUNK];
        this.ruinRewardOre = new byte[MAX_RUINS_PER_CHUNK];
        this.ruinRewardAmount = new short[MAX_RUINS_PER_CHUNK];

        this.richVeinCount = 0;
        this.richVeinLocalIndices = new short[MAX_RICH_VEINS_PER_CHUNK];
        Arrays.fill(this.richVeinLocalIndices, (short) -1);
        this.richVeinHazards = new byte[MAX_RICH_VEINS_PER_CHUNK];
        this.richVeinBonusOres = new byte[MAX_RICH_VEINS_PER_CHUNK];

        this.lairCount = 0;
        this.lairLocalIndices = new short[MAX_LAIRS_PER_CHUNK];
        Arrays.fill(this.lairLocalIndices, (short) -1);
        this.lairKinds = new byte[MAX_LAIRS_PER_CHUNK];
    }

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (ruinLocalIndices == null || ruinLocalIndices.length != MAX_RUINS_PER_CHUNK
                || ruinKinds == null || ruinKinds.length != MAX_RUINS_PER_CHUNK
                || ruinInspected == null || ruinInspected.length != MAX_RUINS_PER_CHUNK
                || ruinRewardOre == null || ruinRewardOre.length != MAX_RUINS_PER_CHUNK
                || ruinRewardAmount == null || ruinRewardAmount.length != MAX_RUINS_PER_CHUNK) {
            ruinCount = 0;
            ruinLocalIndices = new short[MAX_RUINS_PER_CHUNK];
            Arrays.fill(ruinLocalIndices, (short) -1);
            ruinKinds = new byte[MAX_RUINS_PER_CHUNK];
            ruinInspected = new boolean[MAX_RUINS_PER_CHUNK];
            ruinRewardOre = new byte[MAX_RUINS_PER_CHUNK];
            ruinRewardAmount = new short[MAX_RUINS_PER_CHUNK];
        } else {
            ruinCount = Math.max(0, Math.min(MAX_RUINS_PER_CHUNK, ruinCount));
        }

        if (richVeinLocalIndices == null || richVeinLocalIndices.length != MAX_RICH_VEINS_PER_CHUNK
                || richVeinHazards == null || richVeinHazards.length != MAX_RICH_VEINS_PER_CHUNK
                || richVeinBonusOres == null || richVeinBonusOres.length != MAX_RICH_VEINS_PER_CHUNK) {
            richVeinCount = 0;
            richVeinLocalIndices = new short[MAX_RICH_VEINS_PER_CHUNK];
            Arrays.fill(richVeinLocalIndices, (short) -1);
            richVeinHazards = new byte[MAX_RICH_VEINS_PER_CHUNK];
            richVeinBonusOres = new byte[MAX_RICH_VEINS_PER_CHUNK];
        } else {
            richVeinCount = Math.max(0, Math.min(MAX_RICH_VEINS_PER_CHUNK, richVeinCount));
        }

        if (lairLocalIndices == null || lairLocalIndices.length != MAX_LAIRS_PER_CHUNK
                || lairKinds == null || lairKinds.length != MAX_LAIRS_PER_CHUNK) {
            lairCount = 0;
            lairLocalIndices = new short[MAX_LAIRS_PER_CHUNK];
            Arrays.fill(lairLocalIndices, (short) -1);
            lairKinds = new byte[MAX_LAIRS_PER_CHUNK];
        } else {
            lairCount = Math.max(0, Math.min(MAX_LAIRS_PER_CHUNK, lairCount));
        }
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

    /** Madenin altında kalan damar kazılamaz ve görünmez; yapı kalkınca olduğu gibi geri gelir. */
    public boolean isSurfaceBuried(int tileIdx) {
        return (occupancyFlags[tileIdx] & FLAG_HAS_BUILDING) != 0;
    }

    public byte getSurfaceResourceType(int localX, int localY) {
        int idx = toIndex(localX, localY);
        return isSurfaceBuried(idx) ? RESOURCE_NONE : surfaceResourceTypes[idx];
    }

    public short getSurfaceResourceAmount(int localX, int localY) {
        int idx = toIndex(localX, localY);
        return isSurfaceBuried(idx) ? 0 : surfaceResourceAmounts[idx];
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
        if (current <= 0 || isSurfaceBuried(idx)) {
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

    // --- KADİM HARABELER (ANCIENT RUINS) ---

    public int addAncientRuin(int localX, int localY, byte kind, byte rewardOre, short rewardAmount) {
        if (ruinCount >= MAX_RUINS_PER_CHUNK) {
            return -1;
        }
        int tileIdx = toIndex(localX, localY);
        int slot = ruinCount++;
        ruinLocalIndices[slot] = (short) tileIdx;
        ruinKinds[slot] = kind;
        ruinInspected[slot] = false;
        ruinRewardOre[slot] = rewardOre;
        ruinRewardAmount[slot] = rewardAmount;
        surfaceResourceTypes[tileIdx] = RESOURCE_NONE;
        surfaceResourceAmounts[tileIdx] = 0;
        occupancyFlags[tileIdx] |= FLAG_ANCIENT_RUIN;
        return slot;
    }

    public int getRuinCount() {
        return ruinCount;
    }

    public short getRuinTileIndex(int slot) {
        return ruinLocalIndices[slot];
    }

    public byte getRuinKind(int slot) {
        return ruinKinds[slot];
    }

    public boolean isRuinInspected(int slot) {
        return ruinInspected[slot];
    }

    public byte getRuinRewardOre(int slot) {
        return ruinRewardOre[slot];
    }

    public short getRuinRewardAmount(int slot) {
        return ruinRewardAmount[slot];
    }

    public int getRuinSlot(int localX, int localY) {
        int tileIdx = toIndex(localX, localY);
        for (int i = 0; i < ruinCount; i++) {
            if (ruinLocalIndices[i] == tileIdx) {
                return i;
            }
        }
        return -1;
    }

    public void markRuinInspected(int slot) {
        if (slot >= 0 && slot < ruinCount) {
            ruinInspected[slot] = true;
        }
    }

    // --- ZENGİN AMA TEHLİKELİ DAMARLAR (RICH HAZARDOUS VEINS) ---

    public int addRichVein(int localX, int localY, byte hazardType, byte bonusOre) {
        if (richVeinCount >= MAX_RICH_VEINS_PER_CHUNK) {
            return -1;
        }
        int tileIdx = toIndex(localX, localY);
        if (surfaceResourceTypes[tileIdx] == RESOURCE_NONE || surfaceResourceAmounts[tileIdx] <= 0) {
            return -1;
        }
        int slot = richVeinCount++;
        richVeinLocalIndices[slot] = (short) tileIdx;
        richVeinHazards[slot] = hazardType;
        richVeinBonusOres[slot] = bonusOre;
        return slot;
    }

    public int getRichVeinCount() {
        return richVeinCount;
    }

    public short getRichVeinTileIndex(int slot) {
        return richVeinLocalIndices[slot];
    }

    public byte getRichVeinHazard(int slot) {
        return richVeinHazards[slot];
    }

    public byte getRichVeinBonusOre(int slot) {
        return richVeinBonusOres[slot];
    }

    public int getRichVeinSlot(int localX, int localY) {
        int tileIdx = toIndex(localX, localY);
        if (surfaceResourceAmounts[tileIdx] <= 0 || isSurfaceBuried(tileIdx)) {
            return -1;
        }
        for (int i = 0; i < richVeinCount; i++) {
            if (richVeinLocalIndices[i] == tileIdx) {
                return i;
            }
        }
        return -1;
    }

    public boolean isRichVein(int localX, int localY) {
        return getRichVeinSlot(localX, localY) >= 0;
    }

    // --- MAĞARA FAUNASI YUVALARI (CAVE FAUNA LAIRS) ---

    public int addFaunaLair(int localX, int localY, byte kind) {
        if (lairCount >= MAX_LAIRS_PER_CHUNK) {
            return -1;
        }
        int tileIdx = toIndex(localX, localY);
        int slot = lairCount++;
        lairLocalIndices[slot] = (short) tileIdx;
        lairKinds[slot] = kind;
        surfaceResourceTypes[tileIdx] = RESOURCE_NONE;
        surfaceResourceAmounts[tileIdx] = 0;
        occupancyFlags[tileIdx] |= FLAG_FAUNA_LAIR;
        return slot;
    }

    public int getLairCount() {
        return lairCount;
    }

    public short getLairTileIndex(int slot) {
        return lairLocalIndices[slot];
    }

    public byte getLairKind(int slot) {
        return lairKinds[slot];
    }

    public void clearFaunaLair(int localX, int localY) {
        int tileIdx = toIndex(localX, localY);
        occupancyFlags[tileIdx] &= ~FLAG_FAUNA_LAIR;
    }
}
