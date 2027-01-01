package com.yugglord.world;

import java.util.Random;

import static com.yugglord.world.TileConstants.*;

/**
 * Genişleyebilir Dünya Izgarası (WorldGrid).
 * Negatif ve pozitif yönde sonsuz genişleyebilen Chunk'ları, Auto-Boxing (Long nesnesi)
 * olmadan, doğrudan 64-bit ilkel (primitive) long anahtarlı açık adreslemeli (open-addressed)
 * hash tablosunda tutar. Sıfır Garbage Collector (GC) yükü üretir.
 *
 * Oyun Başlangıç ve Genişleme Kuralı (Faz 3):
 * - Oyun başlarken tüm Chunk'lar üretilmez; SADECE tek bir başlangıç Chunk'ı (0, 0) (64x64 kare, 0..63) açılır.
 * - Başlangıç Chunk'ının tam ortasında (32, 32) Merkezi Altın Sunak yer alır ve bu Chunk'ta SADECE 1 Mağara bulunur.
 * - Açılmamış diğer tüm Chunk'ların üzerinde "Kara Bulutlar" (Fog of War) vardır.
 * - Her İlahi Sunu (Divine Demand) tamamlandığında, açık Chunk'ların komşularından rastgele 1 tanesi seçilir,
 *   o anda prosedürel olarak üretilir (1 ila 3 doğal mağara ile) ve üzerindeki kara bulut kalkar.
 */
public final class WorldGrid implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private static final long EMPTY_KEY = Long.MIN_VALUE;
    private static final int[] DIR_X = {0, 1, 0, -1};
    private static final int[] DIR_Y = {-1, 0, 1, 0};

    /** Sunak çevresinde temel kaynakların arandığı uzaklık ve her birinden gereken en az kare. */
    static final int FAIR_START_RADIUS = 16, FAIR_START_MIN = 6;
    /** Sunağa bu kadar yakın karelerin en çok yüzde kaçı kayalık olabilir. */
    private static final int FAIR_CENTER_RADIUS = 8, FAIR_CENTER_MAX_STONE_PERCENT = 30;

    private int terrainShiftX, terrainShiftY;
    private long[] keys;
    private Chunk[] values;
    Chunk[] loadedSlots() { return values; }
    public int getLoadedChunkSlotCapacity() { return values.length; }
    public Chunk getLoadedChunkAtSlot(int slot) { return values[slot]; }
    public void getUnlockedChunkBounds(int[] outMinMax) {
        if (size == 0) {
            outMinMax[0] = 0;
            outMinMax[1] = 0;
            outMinMax[2] = 0;
            outMinMax[3] = 0;
            return;
        }
        boolean found = false;
        int minX = 0, minY = 0, maxX = 0, maxY = 0;
        for (int i = 0; i < values.length; i++) {
            Chunk c = values[i];
            if (c == null) continue;
            if (!found) {
                minX = maxX = c.chunkX;
                minY = maxY = c.chunkY;
                found = true;
            } else {
                if (c.chunkX < minX) minX = c.chunkX;
                if (c.chunkX > maxX) maxX = c.chunkX;
                if (c.chunkY < minY) minY = c.chunkY;
                if (c.chunkY > maxY) maxY = c.chunkY;
            }
        }
        outMinMax[0] = minX;
        outMinMax[1] = minY;
        outMinMax[2] = maxX;
        outMinMax[3] = maxY;
    }
    private int capacity;
    private int mask;
    private int size;
    private int resizeThreshold;

    private final CentralAltar centralAltar;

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
        this.centralAltar = new CentralAltar();
    }

    public WorldGrid() {
        this(64);
    }

    public CentralAltar getCentralAltar() {
        return centralAltar;
    }

    /**
     * Belirtilen Chunk koordinatının üzerindeki kara bulutların kalkıp kalkmadığını (açık olup olmadığını) döner.
     */
    public boolean isChunkUnlocked(int chunkX, int chunkY) {
        return getChunk(chunkX, chunkY) != null;
    }

    /** Toprak ve kayalık dağılımını kaydırır; ilk bölge oluşturulmadan önce çağrılır. */
    void shiftTerrain(Random rng) {
        terrainShiftX = rng.nextInt(4096);
        terrainShiftY = rng.nextInt(4096);
    }

    /**
     * Sunağın çevresinde dört temel kaynaktan yeterince var mı ve merkez çoğunlukla toprak mı?
     * Kayalıkta yürümek yavaş, mantar da azdır; kayalık merkezde koloni sunulara yetişemez.
     */
    boolean hasFairStart() {
        Chunk c = getChunk(STARTING_CHUNK_X, STARTING_CHUNK_Y);
        if (c == null || c.getCaveCount() == 0) return false;
        int stone = 0, side = 2 * FAIR_CENTER_RADIUS + 1;
        for (int y = ALTAR_CENTER_LOCAL_Y - FAIR_CENTER_RADIUS; y <= ALTAR_CENTER_LOCAL_Y + FAIR_CENTER_RADIUS; y++) {
            for (int x = ALTAR_CENTER_LOCAL_X - FAIR_CENTER_RADIUS; x <= ALTAR_CENTER_LOCAL_X + FAIR_CENTER_RADIUS; x++) {
                if (c.getTerrain(x, y) == TERRAIN_STONE) stone++;
            }
        }
        if (stone * 100 > side * side * FAIR_CENTER_MAX_STONE_PERCENT) return false;
        int[] near = new int[RESOURCE_WILD_MUSHROOM + 1];
        for (int y = ALTAR_CENTER_LOCAL_Y - FAIR_START_RADIUS; y <= ALTAR_CENTER_LOCAL_Y + FAIR_START_RADIUS; y++) {
            for (int x = ALTAR_CENTER_LOCAL_X - FAIR_START_RADIUS; x <= ALTAR_CENTER_LOCAL_X + FAIR_START_RADIUS; x++) {
                byte r = c.getSurfaceResourceType(x, y);
                if (r >= 0 && r < near.length) near[r]++;
            }
        }
        return near[RESOURCE_MARBLE] >= FAIR_START_MIN && near[RESOURCE_COPPER] >= FAIR_START_MIN
                && near[RESOURCE_BASALT] >= FAIR_START_MIN && near[RESOURCE_WILD_MUSHROOM] >= FAIR_START_MIN;
    }

    /**
     * Oyun başlangıcında SADECE tek bir başlangıç Chunk'ı (0, 0) (64x64 kare, 0..63) oluşturur.
     * Ortasına (32, 32) Merkezi Altın Sunağı yerleştirir ve kural gereği SADECE 1 adet doğal Mağara ekler.
     */
    public Chunk initializeStartingWorld(Random rng) {
        Chunk startChunk = getOrCreateChunk(STARTING_CHUNK_X, STARTING_CHUNK_Y);
        populateChunkTerrainAndResources(startChunk, rng, STARTING_CHUNK_CAVE_COUNT, true);
        centralAltar.placeOnChunk(startChunk);
        return startChunk;
    }

    /**
     * Her İlahi Sunu (Divine Demand) tamamlandığında çağrılır:
     * Halihazırda açık olan Chunk'ların 4 ana yöndeki (Kuzey, Doğu, Güney, Batı) kapalı (kara bulutlu)
     * komşularını tarar, başlangıç bölgesine (0, 0) en yakın halkadaki (minimum Öklid mesafeli) adaylar
     * arasından rastgele birini seçer ve o anda prosedürel olarak (1 ila 3 mağara ile) oluşturup açar.
     * Böylece harita tek bir yöne doğru uzamak yerine başlangıç çevresinde dengeli genişler.
     *
     * @return Yeni açılan ve üretilen komşu Chunk.
     */
    public Chunk unlockRandomAdjacentChunk(Random rng) {
        if (size == 0) {
            return initializeStartingWorld(rng);
        }

        // Açık Chunk'ların başlangıç merkezine en yakın kapalı komşu adaylarını düz long dizisinde topla (Zero-Boxing)
        long[] candidateKeys = new long[size * 4];
        int candidateCount = 0;
        int minDistSq = Integer.MAX_VALUE;

        for (int i = 0; i < capacity; i++) {
            long k = keys[i];
            if (k == EMPTY_KEY) {
                continue;
            }
            Chunk unlocked = values[i];
            for (int d = 0; d < 4; d++) {
                int nx = unlocked.chunkX + DIR_X[d];
                int ny = unlocked.chunkY + DIR_Y[d];
                if (!isChunkUnlocked(nx, ny)) {
                    int dx = nx - STARTING_CHUNK_X;
                    int dy = ny - STARTING_CHUNK_Y;
                    int distSq = dx * dx + dy * dy;
                    if (distSq > minDistSq) {
                        continue;
                    }
                    long neighborKey = getChunkKey(nx, ny);
                    if (distSq < minDistSq) {
                        minDistSq = distSq;
                        candidateCount = 0;
                        candidateKeys[candidateCount++] = neighborKey;
                        continue;
                    }
                    boolean alreadyAdded = false;
                    for (int c = 0; c < candidateCount; c++) {
                        if (candidateKeys[c] == neighborKey) {
                            alreadyAdded = true;
                            break;
                        }
                    }
                    if (!alreadyAdded) {
                        candidateKeys[candidateCount++] = neighborKey;
                    }
                }
            }
        }

        long chosenKey = candidateKeys[rng.nextInt(candidateCount)];
        int targetChunkX = (int) (chosenKey >> 32);
        int targetChunkY = (int) chosenKey;

        Chunk newChunk = getOrCreateChunk(targetChunkX, targetChunkY);
        int caveCount = MIN_CAVES_PER_CHUNK + rng.nextInt(MAX_CAVES_PER_CHUNK - MIN_CAVES_PER_CHUNK + 1); // 1..3
        populateChunkTerrainAndResources(newChunk, rng, caveCount, false);
        return newChunk;
    }

    /**
     * Bir Chunk açıldığı anda arazi yapısını, yüzey madenlerini (Mermer, Bakır, Bazalt, Yabani Mantar)
     * ve doğal mağaralarını (Başlangıç Chunk'ında 1, diğerlerinde 1-3 adet) prosedürel olarak üretir.
     */
    private void populateChunkTerrainAndResources(Chunk chunk, Random rng, int cavesToPlace, boolean isStartingChunk) {
        int cx = chunk.chunkX;
        int cy = chunk.chunkY;
        int style = Terrain.styleFor(Math.max(0, size - 2), Terrain.world(terrainShiftX, terrainShiftY));

        for (int ly = 0; ly < CHUNK_SIZE; ly++) {
            for (int lx = 0; lx < CHUNK_SIZE; lx++) {
                int wx = (cx << CHUNK_SHIFT) | lx;
                int wy = (cy << CHUNK_SHIFT) | ly;

                double wave = isStartingChunk ? Terrain.startWave(wx, wy, terrainShiftX, terrainShiftY)
                        : Terrain.height(style, cx, cy, lx, ly, terrainShiftX, terrainShiftY);
                if (wave > Terrain.STONE_LEVEL || (rng.nextInt(100) < 18 && wave > -0.1)) {
                    chunk.setTerrain(lx, ly, TERRAIN_STONE);
                    int roll = rng.nextInt(200); // mermer %3, bakır %3, bazalt %2,5
                    if (roll < 6) {
                        chunk.setSurfaceResource(lx, ly, RESOURCE_MARBLE, (short) (200 + rng.nextInt(300)));
                    } else if (roll < 12) {
                        chunk.setSurfaceResource(lx, ly, RESOURCE_COPPER, (short) (150 + rng.nextInt(250)));
                    } else if (roll < 17) {
                        chunk.setSurfaceResource(lx, ly, RESOURCE_BASALT, (short) (300 + rng.nextInt(300)));
                    }
                } else {
                    chunk.setTerrain(lx, ly, TERRAIN_DIRT);
                    if (rng.nextInt(100) < 2) {
                        chunk.setSurfaceResource(lx, ly, RESOURCE_WILD_MUSHROOM, (short) (40 + rng.nextInt(60)));
                    }
                }
            }
        }

        // Doğal mağaraları yerleştir (Sunak merkezi olan 32,32 çevresinden uzak tut)
        int placed = 0;
        int attempts = 0;
        while (placed < cavesToPlace && attempts < 100) {
            attempts++;
            int caveLx = 8 + rng.nextInt(CHUNK_SIZE - 16);
            int caveLy = 8 + rng.nextInt(CHUNK_SIZE - 16);

            if (isStartingChunk && Math.abs(caveLx - ALTAR_CENTER_LOCAL_X) <= 6
                    && Math.abs(caveLy - ALTAR_CENTER_LOCAL_Y) <= 6) {
                continue;
            }
            if (chunk.hasFlag(caveLx, caveLy, FLAG_CAVE_ENTRANCE)) {
                continue;
            }

            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = Math.max(0, Math.min(CHUNK_MASK, caveLx + dx));
                    int ny = Math.max(0, Math.min(CHUNK_MASK, caveLy + dy));
                    chunk.setTerrain(nx, ny, TERRAIN_STONE);
                    chunk.setSurfaceResource(nx, ny, RESOURCE_NONE, (short) 0);
                }
            }
            chunk.addCave(caveLx, caveLy);
            placed++;
        }

        if (!isStartingChunk) {
            populateDiscoveryFeatures(chunk, rng);
        }
    }

    private static boolean farFromCaves(Chunk chunk, int lx, int ly, int minDist) {
        int minD2 = minDist * minDist;
        for (int i = 0; i < chunk.getCaveCount(); i++) {
            int cell = chunk.getCaveTileIndex(i);
            int dx = (cell & CHUNK_MASK) - lx;
            int dy = (cell >> CHUNK_SHIFT) - ly;
            if (dx * dx + dy * dy < minD2) {
                return false;
            }
        }
        return true;
    }

    private static boolean farFromRuins(Chunk chunk, int lx, int ly, int minDist) {
        int minD2 = minDist * minDist;
        for (int i = 0; i < chunk.getRuinCount(); i++) {
            int cell = chunk.getRuinTileIndex(i);
            int dx = (cell & CHUNK_MASK) - lx;
            int dy = (cell >> CHUNK_SHIFT) - ly;
            if (dx * dx + dy * dy < minD2) {
                return false;
            }
        }
        return true;
    }

    private static boolean farFromRichVeins(Chunk chunk, int lx, int ly, int minDist) {
        int minD2 = minDist * minDist;
        for (int i = 0; i < chunk.getRichVeinCount(); i++) {
            int cell = chunk.getRichVeinTileIndex(i);
            int dx = (cell & CHUNK_MASK) - lx;
            int dy = (cell >> CHUNK_SHIFT) - ly;
            if (dx * dx + dy * dy < minD2) {
                return false;
            }
        }
        return true;
    }

    /**
     * Yeni açılan Chunk'lara keşif unsurları yerleştirir:
     * 1) 1 adet Kadim Harabe (tek seferlik nadir cevher ve Kadim Bilgi)
     * 2) 2-3 adet Zengin ama Tehlikeli Damar (yüksek rezerv + bonus nadir cevher + tehlike)
     * 3) 1 adet Mağara Faunası yuvası (koruyucu hayvanlar + bölge etkisi)
     */
    private void populateDiscoveryFeatures(Chunk chunk, Random rng) {
        int ring = Math.max(1, Math.max(Math.abs(chunk.chunkX - STARTING_CHUNK_X), Math.abs(chunk.chunkY - STARTING_CHUNK_Y)));

        // 1) Kadim Harabe
        int rx = -1, ry = -1;
        for (int attempt = 0; attempt < 80; attempt++) {
            int cx = 6 + rng.nextInt(CHUNK_SIZE - 12);
            int cy = 6 + rng.nextInt(CHUNK_SIZE - 12);
            if (!chunk.hasFlag(cx, cy, FLAG_CAVE_ENTRANCE) && farFromCaves(chunk, cx, cy, 6)) {
                rx = cx;
                ry = cy;
                break;
            }
        }
        if (rx < 0) {
            outer:
            for (int cy = 6; cy < CHUNK_SIZE - 6; cy += 3) {
                for (int cx = 6; cx < CHUNK_SIZE - 6; cx += 3) {
                    if (!chunk.hasFlag(cx, cy, FLAG_CAVE_ENTRANCE) && farFromCaves(chunk, cx, cy, 6)) {
                        rx = cx;
                        ry = cy;
                        break outer;
                    }
                }
            }
        }
        if (rx >= 0) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    chunk.setTerrain(rx + dx, ry + dy, TERRAIN_STONE);
                    chunk.setSurfaceResource(rx + dx, ry + dy, RESOURCE_NONE, (short) 0);
                }
            }
            byte kind = (byte) rng.nextInt(3);
            byte[] orePool = ring == 1
                    ? new byte[]{RESOURCE_COAL, RESOURCE_TIN, RESOURCE_IRON}
                    : (ring == 2
                        ? new byte[]{RESOURCE_TIN, RESOURCE_IRON, RESOURCE_BRAMIT}
                        : new byte[]{RESOURCE_IRON, RESOURCE_BRAMIT, RESOURCE_RAMTIN});
            byte rewardOre = orePool[rng.nextInt(orePool.length)];
            short rewardAmt = switch (kind) {
                case RUIN_VAULT -> (short) (18 + rng.nextInt(7));
                case RUIN_OBELISK -> (short) (10 + rng.nextInt(5));
                default -> (short) (14 + rng.nextInt(5));
            };
            chunk.addAncientRuin(rx, ry, kind, rewardOre, rewardAmt);
        }

        // 2) Zengin ama Tehlikeli Damarlar (2-3 adet)
        int veinsToPlace = 2 + rng.nextInt(2);
        byte[] primaryPool = {RESOURCE_COPPER, RESOURCE_BASALT, RESOURCE_MARBLE};
        byte[] bonusPool = ring == 1
                ? new byte[]{RESOURCE_COAL, RESOURCE_TIN}
                : (ring == 2
                    ? new byte[]{RESOURCE_TIN, RESOURCE_IRON}
                    : new byte[]{RESOURCE_IRON, RESOURCE_BRAMIT});
        int placedVeins = 0;
        for (int v = 0; v < veinsToPlace; v++) {
            int vx = -1, vy = -1;
            for (int attempt = 0; attempt < 80; attempt++) {
                int cx = 5 + rng.nextInt(CHUNK_SIZE - 10);
                int cy = 5 + rng.nextInt(CHUNK_SIZE - 10);
                if (!chunk.hasFlag(cx, cy, (byte) (FLAG_CAVE_ENTRANCE | FLAG_ANCIENT_RUIN))
                        && farFromCaves(chunk, cx, cy, 5)
                        && farFromRuins(chunk, cx, cy, 5)
                        && farFromRichVeins(chunk, cx, cy, 6)) {
                    vx = cx;
                    vy = cy;
                    break;
                }
            }
            if (vx < 0) {
                outer:
                for (int cy = 5; cy < CHUNK_SIZE - 5; cy += 3) {
                    for (int cx = 5; cx < CHUNK_SIZE - 5; cx += 3) {
                        if (!chunk.hasFlag(cx, cy, (byte) (FLAG_CAVE_ENTRANCE | FLAG_ANCIENT_RUIN))
                                && farFromCaves(chunk, cx, cy, 5)
                                && farFromRuins(chunk, cx, cy, 5)
                                && farFromRichVeins(chunk, cx, cy, 6)) {
                            vx = cx;
                            vy = cy;
                            break outer;
                        }
                    }
                }
            }
            if (vx >= 0) {
                chunk.setTerrain(vx, vy, TERRAIN_STONE);
                byte primary = primaryPool[rng.nextInt(primaryPool.length)];
                short amount = (short) (620 + rng.nextInt(280));
                chunk.setSurfaceResource(vx, vy, primary, amount);
                byte hazard = (byte) (1 + rng.nextInt(3));
                byte bonusOre = bonusPool[rng.nextInt(bonusPool.length)];
                chunk.addRichVein(vx, vy, hazard, bonusOre);
                placedVeins++;
            }
        }
        // Fallback safety in case random placement couldn't hit minimum
        if (placedVeins == 0) {
            int fx = 10, fy = 10;
            if (!chunk.hasFlag(fx, fy, (byte) (FLAG_CAVE_ENTRANCE | FLAG_ANCIENT_RUIN))) {
                chunk.setTerrain(fx, fy, TERRAIN_STONE);
                chunk.setSurfaceResource(fx, fy, RESOURCE_COPPER, (short) 650);
                chunk.addRichVein(fx, fy, VEIN_HAZARD_GAS, bonusPool[0]);
            }
        }

        // 3) Mağara Faunası Yuvası (1 adet)
        int lx = -1, ly = -1;
        for (int attempt = 0; attempt < 100; attempt++) {
            int cx = 7 + rng.nextInt(CHUNK_SIZE - 14);
            int cy = 7 + rng.nextInt(CHUNK_SIZE - 14);
            if (!chunk.hasFlag(cx, cy, (byte) (FLAG_CAVE_ENTRANCE | FLAG_ANCIENT_RUIN))
                    && farFromCaves(chunk, cx, cy, 8)
                    && farFromRuins(chunk, cx, cy, 6)
                    && farFromRichVeins(chunk, cx, cy, 4)) {
                lx = cx;
                ly = cy;
                break;
            }
        }
        if (lx < 0) {
            outer:
            for (int cy = 7; cy < CHUNK_SIZE - 7; cy += 3) {
                for (int cx = 7; cx < CHUNK_SIZE - 7; cx += 3) {
                    if (!chunk.hasFlag(cx, cy, (byte) (FLAG_CAVE_ENTRANCE | FLAG_ANCIENT_RUIN))
                            && farFromCaves(chunk, cx, cy, 8)
                            && farFromRuins(chunk, cx, cy, 6)
                            && farFromRichVeins(chunk, cx, cy, 4)) {
                        lx = cx;
                        ly = cy;
                        break outer;
                    }
                }
            }
        }
        if (lx >= 0) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (!chunk.isRichVein(lx + dx, ly + dy)) {
                        chunk.setSurfaceResource(lx + dx, ly + dy, RESOURCE_NONE, (short) 0);
                    }
                }
            }
            chunk.setTerrain(lx, ly, TERRAIN_STONE);
            byte kind = (byte) rng.nextInt(2); // Fauna.SPECIES_BEETLE (0) veya Fauna.SPECIES_LIZARD (1)
            chunk.addFaunaLair(lx, ly, kind);
        }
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

    /** Karedeki patika ve ray bitleri (Roads). */
    public byte getRoadAt(int wx, int wy) {
        Chunk c = getChunk(wx >> CHUNK_SHIFT, wy >> CHUNK_SHIFT);
        return c == null || c.roads == null ? 0 : c.roads[Chunk.toIndex(wx & CHUNK_MASK, wy & CHUNK_MASK)];
    }

    void setRoadAt(int wx, int wy, byte road) {
        Chunk c = getChunk(wx >> CHUNK_SHIFT, wy >> CHUNK_SHIFT);
        if (c == null) return;
        if (c.roads == null) c.roads = new byte[TILES_PER_CHUNK];
        c.roads[Chunk.toIndex(wx & CHUNK_MASK, wy & CHUNK_MASK)] = road;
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

    public int getRuinSlotAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return -1;
        }
        return chunk.getRuinSlot(toLocalCoord(worldX), toLocalCoord(worldY));
    }

    public boolean isRichVeinAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return false;
        }
        return chunk.isRichVein(toLocalCoord(worldX), toLocalCoord(worldY));
    }

    public byte getRichVeinHazardAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return VEIN_HAZARD_NONE;
        }
        int slot = chunk.getRichVeinSlot(toLocalCoord(worldX), toLocalCoord(worldY));
        return slot >= 0 ? chunk.getRichVeinHazard(slot) : VEIN_HAZARD_NONE;
    }

    public byte getRichVeinBonusOreAt(int worldX, int worldY) {
        Chunk chunk = getChunk(toChunkCoord(worldX), toChunkCoord(worldY));
        if (chunk == null) {
            return RESOURCE_NONE;
        }
        int slot = chunk.getRichVeinSlot(toLocalCoord(worldX), toLocalCoord(worldY));
        return slot >= 0 ? chunk.getRichVeinBonusOre(slot) : RESOURCE_NONE;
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
