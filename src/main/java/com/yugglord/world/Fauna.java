package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import static com.yugglord.world.TileConstants.*;

public final class Fauna implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int LIMIT = 256;
    public static final int MAX_MOUNTS = 128;
    private static final int MOUNT_PATH_STRIDE = 16;

    public static final byte ORDER_NONE = 0, ORDER_HUNT = 1, ORDER_TAME = 2;
    public static final byte SPECIES_BEETLE = 0, SPECIES_LIZARD = 1;
    /** İri yabani hayvanlar: evcilleşmez, yalnızca avlanır. */
    public static final byte SPECIES_BULL = 2, SPECIES_BEAR = 3;
    public static final int BEAST_RESPAWN = 7200;
    private static final int BEAST_RANGE = 5, BEAST_ALTAR_DISTANCE = 14;
    /** Büyüme, bir öğün yemin yettiği süre ve bir çiftin yavrulama süresi (adım). Kesimde KEEP damızlık kalır. */
    public static final int GROWN = 2400, MEAL_TICKS = 600, BREED_TICKS = 3600, KEEP = 2;
    public static final int SLAUGHTER_MEAT = 10, SLAUGHTER_CHITIN = 4;
    /** Ahırın çit içindeki halkası, kapıdan başlayarak; sol üst köşeye göre. */
    static final int BULL_MEAT = 45, BEAR_MEAT = 35, BULL_HIDE = 8, BEAR_HIDE = 6;
    public static final int LIZARD_LOAD = 25, HARNESS_LOAD = 15;
    private static final float LIZARD_SPEED = 0.24f;

    // --- MAĞARA FAUNASI YUVALARI (Aşama 5.1) ---
    public static final int MAX_LAIRS = 64;
    public static final int LAIR_RADIUS = 8;
    public static final int LAIR_BUILD_BLOCK_RADIUS = 4;
    public static final int LAIR_PACIFY_MUSHROOM_COST = 10;
    public static final int LAIR_CLEAR_MEAT_REWARD = 20;
    public static final byte LAIR_ACTIVE = 0, LAIR_CLEARED = 1, LAIR_PACIFIED = 2;
    public static final byte LAIR_ORDER_NONE = 0, LAIR_ORDER_CLEAR = 1, LAIR_ORDER_PACIFY = 2;

    public final int[] x = new int[LIMIT], y = new int[LIMIT], respawn = new int[LIMIT];
    public final byte[] order = new byte[LIMIT];
    public final boolean[] engaged = new boolean[LIMIT];
    private final int[] homeX = new int[LIMIT], homeY = new int[LIMIT];
    public short[] animalLair = new short[LIMIT];
    /** İri hayvanın türü, küçük hayvanlarda 0. Avlanınca leşi olduğu yerde kalır; avcılar parça parça taşır. */
    private byte[] beast = new byte[LIMIT];
    private short[] carcassMeat = new short[LIMIT], carcassHide = new short[LIMIT];
    private boolean beastsPlaced = true;
    public int size, mounts;

    public int lairCount;
    public int[] lairX = new int[MAX_LAIRS], lairY = new int[MAX_LAIRS];
    public byte[] lairKind = new byte[MAX_LAIRS], lairState = new byte[MAX_LAIRS], lairOrder = new byte[MAX_LAIRS];

    public Fauna() {
        java.util.Arrays.fill(animalLair, (short) -1);
    }

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (animalLair == null || animalLair.length != LIMIT) {
            animalLair = new short[LIMIT];
            java.util.Arrays.fill(animalLair, (short) -1);
        }
        if (beast == null || beast.length != LIMIT) beast = new byte[LIMIT];
        if (carcassMeat == null || carcassMeat.length != LIMIT || carcassHide == null || carcassHide.length != LIMIT) {
            carcassMeat = new short[LIMIT];
            carcassHide = new short[LIMIT];
        }
        if (barn == null || barn.length != MAX_MOUNTS) { // v0.6 kaydı: böceklere artık binilmez, hepsi yetişkindir
            barn = new int[MAX_MOUNTS];
            java.util.Arrays.fill(barn, -1);
            penned = new boolean[MAX_MOUNTS];
            hungry = new boolean[MAX_MOUNTS];
            growth = new short[MAX_MOUNTS];
            java.util.Arrays.fill(growth, (short) GROWN);
            tag = new int[MAX_MOUNTS];
            for (int m = 0; m < mounts; m++) tag[m] = ++lastTag;
        }
        if (leader == null || leader.length != MAX_MOUNTS) {
            leader = new int[MAX_MOUNTS];
            java.util.Arrays.fill(leader, -1);
            roped = new boolean[MAX_MOUNTS];
        }
        if (harnessed == null || harnessed.length != MAX_MOUNTS) harnessed = new boolean[MAX_MOUNTS];
        if (cargoType == null || cargoType.length != MAX_MOUNTS || cargoAmount == null || cargoAmount.length != MAX_MOUNTS) {
            cargoType = new byte[MAX_MOUNTS];
            cargoAmount = new short[MAX_MOUNTS];
        }
        if (lairX == null || lairX.length != MAX_LAIRS
                || lairY == null || lairY.length != MAX_LAIRS
                || lairKind == null || lairKind.length != MAX_LAIRS
                || lairState == null || lairState.length != MAX_LAIRS
                || lairOrder == null || lairOrder.length != MAX_LAIRS) {
            lairCount = 0;
            lairX = new int[MAX_LAIRS];
            lairY = new int[MAX_LAIRS];
            lairKind = new byte[MAX_LAIRS];
            lairState = new byte[MAX_LAIRS];
            lairOrder = new byte[MAX_LAIRS];
        } else {
            lairCount = Math.max(0, Math.min(MAX_LAIRS, lairCount));
        }
    }

    // --- FİZİKSEL EVCİL BİNEK / YÜK HAYVANI SoA DİZİLERİ ---
    public final float[] mountX = new float[MAX_MOUNTS], mountY = new float[MAX_MOUNTS];
    public final byte[] mountSpecies = new byte[MAX_MOUNTS];
    /** Hayvanın ahırı (yapı numarası), yoksa -1. penned: çitin içinde; değilse yolda veya işte. */
    private int[] barn = new int[MAX_MOUNTS];
    private boolean[] penned = new boolean[MAX_MOUNTS], hungry = new boolean[MAX_MOUNTS];
    private short[] growth = new short[MAX_MOUNTS];
    /** Hayvanı götüren kervancı, yoksa -1. roped: ip bağlandı, hayvan kervancının ardından yürür. */
    private int[] leader = new int[MAX_MOUNTS];
    private boolean[] roped = new boolean[MAX_MOUNTS];
    /** Hayvanın değişmeyen kimliği; dizideki yeri kesimde değişebilir. */
    private int[] tag = new int[MAX_MOUNTS];
    private int lastTag;
    /** Yük hayvanının sırtındaki ürün. Eski kayıtlarda yoktur. */
    private byte[] cargoType = new byte[MAX_MOUNTS];
    private short[] cargoAmount = new short[MAX_MOUNTS];
    private boolean[] harnessed = new boolean[MAX_MOUNTS];
    private final short[] mountWpX = new short[MAX_MOUNTS * MOUNT_PATH_STRIDE];
    private final short[] mountWpY = new short[MAX_MOUNTS * MOUNT_PATH_STRIDE];
    private final byte[] mountWpLen = new byte[MAX_MOUNTS];
    private final byte[] mountWpIdx = new byte[MAX_MOUNTS];
    private final int[] mountGoalX = new int[MAX_MOUNTS];
    private final int[] mountGoalY = new int[MAX_MOUNTS];

    public static String name(int i) { return i % 2 == 0 ? t("fauna.tasBocegi") : t("fauna.kayaKertenkelesi"); }
    public static String speciesName(byte species) {
        if (species == SPECIES_BULL) return t("fauna.kayaBogasi");
        if (species == SPECIES_BEAR) return t("fauna.magaraAyisi");
        return species == SPECIES_BEETLE ? t("fauna.tasBocegi") : t("fauna.kayaKertenkelesi");
    }
    public static String speciesTrait(byte species) { return species == SPECIES_BEETLE ? t("fauna.4Yuk40") : t("fauna.25Yuk25"); }
    public static String lairName(byte kind) { return kind == SPECIES_BEETLE ? t("fauna.tasBocegiYuvasi") : t("fauna.kayaKertenkelesiIni"); }

    public int barnOf(int m) { return barn[m]; }
    public boolean isPenned(int m) { return penned[m]; }
    public boolean isHungry(int m) { return hungry[m]; }
    public boolean isAdult(int m) { return growth[m] >= GROWN; }
    public float grown(int m) { return Math.min(1f, growth[m] / (float) GROWN); }
    public int tagOf(int m) { return tag[m]; }

    /** Ahıra kayıtlı hayvan sayısı; yolda ve işte olanlar dahil. */
    public int herd(int site) {
        int n = 0;
        for (int m = 0; m < mounts; m++) if (barn[m] == site) n++;
        return n;
    }

    /** Ahırın içindeki yetişkinler. */
    public int adults(int site) {
        int n = 0;
        for (int m = 0; m < mounts; m++) if (barn[m] == site && penned[m] && isAdult(m)) n++;
        return n;
    }

    public int homeless() {
        int n = 0;
        for (int m = 0; m < mounts; m++) if (barn[m] < 0) n++;
        return n;
    }

    /** Kaya kertenkelesi yük taşır, taş böceği besi hayvanıdır. */
    public boolean isPackAnimal(int m) { return mountSpecies[m] == SPECIES_LIZARD; }
    public byte getCargoType(int m) { return cargoAmount[m] > 0 ? cargoType[m] : RESOURCE_NONE; }
    public int getCargoAmount(int m) { return cargoAmount[m]; }

    public int getPackAnimalCount() {
        int n = 0;
        for (int m = 0; m < mounts; m++) if (isPackAnimal(m)) n++;
        return n;
    }

    public boolean isHarnessed(int m) { return harnessed[m]; }

    public int packCapacity(Game g, int m) {
        int load = LIZARD_LOAD + (harnessed[m] ? HARNESS_LOAD : 0) + (g.demand.hasBlessing(Blessings.SWIFT_MOUNTS) ? 10 : 0);
        return g.demand.hasBlessing(Blessings.STRONG_HAULERS) ? load * 8 / 5 : load;
    }

    public boolean isBeast(int i) { return beast[i] != 0; }
    public int beastMeat(Game g, int i) {
        int meat = beast[i] == SPECIES_BULL ? BULL_MEAT : BEAR_MEAT;
        return g.demand.hasBlessing(Blessings.BOUNTIFUL_SPORES) ? meat * 3 / 2 : meat;
    }
    public int beastHide(int i) { return beast[i] == SPECIES_BULL ? BULL_HIDE : BEAR_HIDE; }
    public boolean hasCarcass(int i) { return carcassMeat[i] + carcassHide[i] > 0; }
    public int getCarcassMeat(int i) { return carcassMeat[i]; }
    public int getCarcassHide(int i) { return carcassHide[i]; }

    /** Leşten taşınabilecek ürün: önce et; deposunda yer olmayan atlanır. */
    byte carcassItem(Game g, int i) {
        if (carcassMeat[i] > 0 && g.store.getRemainingSpaceFor(ITEM_MEAT) > 0) return ITEM_MEAT;
        return carcassHide[i] > 0 && g.store.getRemainingSpaceFor(ITEM_HIDE) > 0 ? ITEM_HIDE : RESOURCE_NONE;
    }

    int takeCarcass(int i, byte item, int amount) {
        short[] left = item == ITEM_MEAT ? carcassMeat : carcassHide;
        int taken = Math.min(left[i], amount);
        left[i] -= (short) taken;
        return taken;
    }

    /** Her bölgeye bir boğa ve bir ayı; yerleri bölgeden hesaplanır, oyunun rastgele sırasını değiştirmez. */
    private void placeBeasts(Chunk c) {
        for (byte sp = SPECIES_BULL; sp <= SPECIES_BEAR && size < LIMIT; sp++) {
            int seed = (c.chunkX * 73856093 ^ c.chunkY * 19349663 ^ sp * 83492791) & 0x7fffffff;
            for (int n = 0; n < 4096; n++) {
                int cell = (int) ((seed + n * 1237L) & 4095), lx = cell & CHUNK_MASK, ly = cell >> CHUNK_SHIFT;
                int wx = (c.chunkX << CHUNK_SHIFT) | lx, wy = (c.chunkY << CHUNK_SHIFT) | ly;
                byte ground = c.getTerrain(lx, ly);
                if (lx < 4 || ly < 4 || lx > 59 || ly > 59 || ground == TERRAIN_VOID || ground == TERRAIN_WATER || c.occupancyFlags[cell] != 0
                        || Math.abs(wx - 32) < BEAST_ALTAR_DISTANCE && Math.abs(wy - 32) < BEAST_ALTAR_DISTANCE || at(wx, wy) >= 0) continue;
                x[size] = homeX[size] = wx;
                y[size] = homeY[size] = wy;
                order[size] = ORDER_NONE;
                engaged[size] = false;
                respawn[size] = 0;
                animalLair[size] = -1;
                beast[size++] = sp;
                break;
            }
        }
    }

    public byte animalSpecies(int i) {
        if (beast[i] != 0) return beast[i];
        if (animalLair != null && i >= 0 && i < size) {
            int l = animalLair[i];
            if (l >= 0 && l < lairCount) return lairKind[l];
        }
        return (byte) (i % 2);
    }

    public String displayName(int i) {
        return speciesName(animalSpecies(i));
    }

    void populate(Chunk c) {
        for (int k = 0; k < c.getCaveCount() && size <= LIMIT-4; k++) {
            int cell = c.getCaveTileIndex(k);
            for (int j = 0; j < 4; j++) {
                x[size] = homeX[size] = c.chunkX * 64 + (cell & 63) + (j % 2 == 0 ? -2 : 2);
                y[size] = homeY[size] = c.chunkY * 64 + (cell >> 6) + (j < 2 ? -2 : 2);
                order[size] = ORDER_NONE;
                engaged[size] = false;
                respawn[size] = 0;
                animalLair[size] = -1;
                size++;
            }
        }
        int[] ox = {-2, 2, 0};
        int[] oy = {-1, -1, 2};
        for (int k = 0; k < c.getLairCount() && lairCount < MAX_LAIRS; k++) {
            int cell = c.getLairTileIndex(k);
            int wx = (c.chunkX << CHUNK_SHIFT) | (cell & CHUNK_MASK);
            int wy = (c.chunkY << CHUNK_SHIFT) | (cell >> CHUNK_SHIFT);
            int lIdx = lairCount++;
            lairX[lIdx] = wx;
            lairY[lIdx] = wy;
            lairKind[lIdx] = c.getLairKind(k);
            lairState[lIdx] = LAIR_ACTIVE;
            lairOrder[lIdx] = LAIR_ORDER_NONE;
            for (int j = 0; j < 3 && size < LIMIT; j++) {
                x[size] = homeX[size] = wx + ox[j];
                y[size] = homeY[size] = wy + oy[j];
                order[size] = ORDER_NONE;
                engaged[size] = false;
                respawn[size] = 0;
                animalLair[size] = (short) lIdx;
                size++;
            }
        }
        placeBeasts(c);
    }

    public int lairAt(int wx, int wy) {
        for (int l = 0; l < lairCount; l++) {
            if (lairState[l] != LAIR_CLEARED && lairX[l] == wx && lairY[l] == wy) {
                return l;
            }
        }
        return -1;
    }

    public boolean isBuildingBlockedByLair(int wx, int wy) {
        for (int l = 0; l < lairCount; l++) {
            if (lairState[l] != LAIR_ACTIVE) continue;
            if (Math.abs(wx - lairX[l]) <= LAIR_BUILD_BLOCK_RADIUS
                    && Math.abs(wy - lairY[l]) <= LAIR_BUILD_BLOCK_RADIUS) {
                return true;
            }
        }
        return false;
    }

    public boolean isInActiveLairTerritory(float wx, float wy) {
        float r2 = LAIR_RADIUS * LAIR_RADIUS;
        for (int l = 0; l < lairCount; l++) {
            if (lairState[l] != LAIR_ACTIVE) continue;
            float dx = wx - (lairX[l] + 0.5f);
            float dy = wy - (lairY[l] + 0.5f);
            if (dx * dx + dy * dy <= r2) return true;
        }
        return false;
    }

    /**
     * -1: aktif yuva etki alanı (korku/yorgunluk), +1: yatıştırılmış yuva etki alanı (sakinleştirme), 0: etkisiz.
     */
    public int getLairAuraAt(float wx, float wy) {
        float r2 = LAIR_RADIUS * LAIR_RADIUS;
        boolean pacified = false;
        for (int l = 0; l < lairCount; l++) {
            if (lairState[l] == LAIR_CLEARED) continue;
            float dx = wx - (lairX[l] + 0.5f);
            float dy = wy - (lairY[l] + 0.5f);
            if (dx * dx + dy * dy <= r2) {
                if (lairState[l] == LAIR_ACTIVE) return -1;
                pacified = true;
            }
        }
        return pacified ? 1 : 0;
    }

    public boolean orderLair(Game g, int lairIdx, boolean pacify) {
        if (lairIdx < 0 || lairIdx >= lairCount || lairState[lairIdx] != LAIR_ACTIVE
                || lairOrder[lairIdx] != LAIR_ORDER_NONE) {
            return false;
        }
        if (pacify) {
            if (mounts >= MAX_MOUNTS || !g.store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, LAIR_PACIFY_MUSHROOM_COST)) {
                return false;
            }
            lairOrder[lairIdx] = LAIR_ORDER_PACIFY;
        } else {
            if (g.store.getTotalRemainingSpaceAcrossAll() < LAIR_CLEAR_MEAT_REWARD) {
                return false;
            }
            lairOrder[lairIdx] = LAIR_ORDER_CLEAR;
        }
        return true;
    }

    public boolean cancelLairOrder(Game g, int lairIdx) {
        if (lairIdx < 0 || lairIdx >= lairCount || lairOrder[lairIdx] == LAIR_ORDER_NONE) {
            return false;
        }
        lairOrder[lairIdx] = LAIR_ORDER_NONE;
        g.people.onLairOrderCancelled(lairIdx);
        return true;
    }

    void completeLairClear(Game g, int lairIdx) {
        if (lairIdx < 0 || lairIdx >= lairCount || lairState[lairIdx] != LAIR_ACTIVE) return;
        lairState[lairIdx] = LAIR_CLEARED;
        lairOrder[lairIdx] = LAIR_ORDER_NONE;
        int wx = lairX[lairIdx], wy = lairY[lairIdx];
        Chunk c = g.world.getChunk(WorldGrid.toChunkCoord(wx), WorldGrid.toChunkCoord(wy));
        if (c != null) {
            c.clearFaunaLair(WorldGrid.toLocalCoord(wx), WorldGrid.toLocalCoord(wy));
        }
        for (int a = 0; a < size; a++) {
            if (animalLair[a] == lairIdx) {
                respawn[a] = -1;
                order[a] = ORDER_NONE;
                engaged[a] = false;
                g.people.onFaunaOrderCancelled(a);
            }
        }
        int stored = g.store.depositNearest(wx, wy, ITEM_MEAT, LAIR_CLEAR_MEAT_REWARD);
        g.announce(t("fauna.temizlendiEt", lairName(lairKind[lairIdx]), stored));
        g.emit(WorldEvents.EVT_LAIR_RESOLVED, wx + 0.5f, wy + 0.5f, ITEM_MEAT, stored, 0);
    }

    void completeLairPacify(Game g, int lairIdx) {
        if (lairIdx < 0 || lairIdx >= lairCount || lairState[lairIdx] != LAIR_ACTIVE) return;
        lairState[lairIdx] = LAIR_PACIFIED;
        lairOrder[lairIdx] = LAIR_ORDER_NONE;
        int wx = lairX[lairIdx], wy = lairY[lairIdx];
        byte sp = lairKind[lairIdx];
        spawnTamedMount(sp, wx + 0.5f, wy + 0.5f);
        g.announce(t("fauna.yatistirildi1Evcil", lairName(sp), speciesName(sp)));
        g.emit(WorldEvents.EVT_LAIR_RESOLVED, wx + 0.5f, wy + 0.5f, RESOURCE_WILD_MUSHROOM, LAIR_PACIFY_MUSHROOM_COST, 1);
    }

    public int at(int a, int b) {
        for (int i = 0; i < size; i++) if (respawn[i] == 0 && x[i] == a && y[i] == b) return i;
        return -1;
    }

    /**
     * Evcil hayvanı koordinata göre bulur.
     */
    public int tamedAt(int tx, int ty) {
        for (int m = 0; m < mounts; m++) {
            if ((int) Math.floor(mountX[m]) == tx && (int) Math.floor(mountY[m]) == ty) {
                return m;
            }
        }
        return -1;
    }

    /**
     * Hayvan için fiziksel avlama veya evcilleştirme emri verir (uzaktan anında et/binek ışınlamaz;
     * Avcı/Bakıcı veya boştaki Yugg hayvanın yanına yürüyerek işlemi fiziksel olarak gerçekleştirir).
     */
    public boolean interact(Game g, int i, boolean tame) {
        if (i < 0 || i >= size || respawn[i] != 0 || order[i] != ORDER_NONE) return false;
        if (tame) {
            if (isBeast(i) || mounts >= MAX_MOUNTS || !g.store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, 6)) return false;
            order[i] = ORDER_TAME;
        } else {
            if (g.store.getRemainingSpaceFor(ITEM_MEAT) < 12) return false;
            order[i] = ORDER_HUNT;
        }
        return true;
    }

    public boolean cancelOrder(Game g, int i) {
        if (i < 0 || i >= size || order[i] == ORDER_NONE) return false;
        order[i] = ORDER_NONE;
        engaged[i] = false;
        g.people.onFaunaOrderCancelled(i);
        return true;
    }

    void completeHunt(Game g, int i) {
        if (i < 0 || i >= size) return;
        if (isBeast(i)) {
            order[i] = ORDER_NONE;
            engaged[i] = false;
            carcassMeat[i] = (short) g.moreFood(beastMeat(g, i));
            carcassHide[i] = (short) beastHide(i);
            respawn[i] = BEAST_RESPAWN;
            g.announce(t("fauna.iriAv", displayName(i), carcassMeat[i], carcassHide[i]));
            return;
        }
        order[i] = ORDER_NONE;
        engaged[i] = false;
        int l = animalLair[i];
        respawn[i] = (l >= 0 && l < lairCount && lairState[l] == LAIR_ACTIVE) ? 900 : 1800;
    }

    void completeTame(int i) {
        if (i < 0 || i >= size) return;
        order[i] = ORDER_NONE;
        engaged[i] = false;
        int l = animalLair[i];
        respawn[i] = (l >= 0 && l < lairCount && lairState[l] == LAIR_ACTIVE) ? 900 : 1800;
        spawnTamedMount(animalSpecies(i), x[i] + 0.5f, y[i] + 0.5f);
    }

    /**
     * Haritada belirtilen dünya konumuna evcil bir hayvan ekler.
     */
    public int spawnTamedMount(byte species, float wx, float wy) {
        if (mounts >= MAX_MOUNTS) return -1;
        int m = mounts++;
        mountX[m] = wx;
        mountY[m] = wy;
        mountSpecies[m] = species;
        leader[m] = -1;
        roped[m] = false;
        barn[m] = -1;
        penned[m] = false;
        hungry[m] = false;
        growth[m] = GROWN;
        tag[m] = ++lastTag;
        cargoType[m] = RESOURCE_NONE;
        cargoAmount[m] = 0;
        harnessed[m] = false;
        mountWpLen[m] = 0;
        mountWpIdx[m] = 0;
        mountGoalX[m] = (int) wx;
        mountGoalY[m] = (int) wy;
        return m;
    }

    void tick(Game g) {
        if (!beastsPlaced) { // v0.6 kaydı: açık bölgelere iri hayvanlar sonradan gelir
            beastsPlaced = true;
            for (Chunk c : g.world.loadedSlots()) if (c != null) placeBeasts(c);
        }
        for (int i = 0; i < size; i++) {
            if (respawn[i] < 0 || hasCarcass(i)) continue; // Leş toplanmadan yenisi gelmez
            if (respawn[i] > 0) {
                respawn[i]--;
                if (respawn[i] == 0) {
                    int l = animalLair[i];
                    if (l >= 0 && l < lairCount && lairState[l] == LAIR_CLEARED) {
                        respawn[i] = -1;
                        continue;
                    }
                    x[i] = homeX[i];
                    y[i] = homeY[i];
                    order[i] = ORDER_NONE;
                    engaged[i] = false;
                }
                continue;
            }
            if (engaged[i]) {
                if (g.people.isAnimalBeingHandled(i)) continue;
                engaged[i] = false; // Avcı görevden alındı; hayvan yerinde donup kalmasın
            }
            if ((g.time + i * 11) % 65 != 0) continue;
            if (g.world.hasFlagAt(x[i], y[i], FLAG_HAS_BUILDING)) { // Üstüne maden kurulan hayvan dışarı çıkar
                long open = nearestOpen(g.world, x[i], y[i]);
                x[i] = (int) (open >> 32);
                y[i] = (int) open;
                continue;
            }
            int range = isBeast(i) ? BEAST_RANGE : animalLair[i] >= 0 ? 4 : 3;
            int a, b;
            if (isBeast(i)) {
                long h = (g.time * 0x9E3779B97F4A7C15L) ^ (i * 0xC2B2AE3D27D4EB4FL);
                h ^= h >>> 31;
                a = x[i] + (int) ((h >>> 8 & 255) % 3) - 1;
                b = y[i] + (int) ((h >>> 20 & 255) % 3) - 1;
                if (Pathfinder.isHardObstacle(g.world, a, b)) continue;
            } else {
                a = x[i] + g.rng.nextInt(3)-1;
                b = y[i] + g.rng.nextInt(3)-1;
            }
            if (Math.abs(a-homeX[i]) <= range && Math.abs(b-homeY[i]) <= range
                    && !g.world.hasFlagAt(a,b,FLAG_HAS_BUILDING) && !g.world.hasFlagAt(a,b,FLAG_CAVE_ENTRANCE)
                    && at(a,b) < 0) { x[i] = a; y[i] = b; }
        }

        updateHerd(g);
    }

    // --- KERVAN ---

    public int leaderOf(int m) { return leader[m]; }
    public boolean isRoped(int m) { return roped[m]; }

    /** Kervancının götürdüğü hayvan, yoksa -1. */
    int ledBy(int yugg) {
        for (int m = 0; m < mounts; m++) if (leader[m] == yugg) return m;
        return -1;
    }

    /** Kervancıya en yakın boştaki yetişkin kertenkele; yükü olan önce kendi yükünü boşaltır. */
    int nearestFreePack(float wx, float wy) {
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int m = 0; m < mounts; m++) {
            if (!isPackAnimal(m) || !isAdult(m) || leader[m] >= 0 || cargoAmount[m] > 0) continue;
            float dx = mountX[m] - wx, dy = mountY[m] - wy, d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = m;
            }
        }
        return best;
    }

    void claim(int m, int yugg) {
        leader[m] = yugg;
        roped[m] = false;
    }

    /** Kervancı hayvanın yanındaysa (ahırdaysa ikisi de kapıdaysa) ipi bağlar. */
    boolean rope(Game g, int m) {
        if (penned[m] && (Math.abs(mountX[m] - g.sites.x[barn[m]] - .5f) > .1f || Math.abs(mountY[m] - g.sites.y[barn[m]] - .5f) > .1f)) return false;
        if (distanceToLeader(g, m) > 1.3f) return false;
        penned[m] = false;
        mountWpLen[m] = 0;
        return roped[m] = true;
    }

    float distanceToLeader(Game g, int m) {
        return (float) Math.hypot(g.people.getTilePosX(leader[m]) - mountX[m], g.people.getTilePosY(leader[m]) - mountY[m]);
    }

    void release(int m) {
        leader[m] = -1;
        roped[m] = false;
    }

    void onYuggRemoved(int removed, int last) {
        for (int m = 0; m < mounts; m++) {
            if (leader[m] == removed) release(m);
            else if (leader[m] == last) leader[m] = removed;
        }
    }

    void fitHarness(int m) { harnessed[m] = true; }

    void load(int m, byte item, int amount) {
        if (amount <= 0) return;
        cargoType[m] = item;
        cargoAmount[m] = (short) amount;
    }

    void unload(int m, int amount) {
        cargoAmount[m] -= (short) amount;
        if (cargoAmount[m] <= 0) cargoType[m] = RESOURCE_NONE;
    }

    /** İpin ucunda, kervancının bir adım ardında yürür. */
    private void follow(Game g, int m) {
        if (distanceToLeader(g, m) <= .95f) return;
        packWalk(g, m, (int) Math.floor(g.people.getTilePosX(leader[m])), (int) Math.floor(g.people.getTilePosY(leader[m])));
    }

    /** Yolda bırakılan yüklü hayvan yükünü en yakın depoya kendisi götürür. */
    private boolean unloadAlone(Game g, int m) {
        int slot = g.store.findDropSlot((int) Math.floor(mountX[m]), (int) Math.floor(mountY[m]), cargoType[m]);
        if (slot < 0) return false;
        if (packWalk(g, m, g.store.getStorageWorldX(slot), g.store.getStorageWorldY(slot))) unload(m, g.store.deposit(slot, cargoType[m], cargoAmount[m]));
        return true;
    }

    // --- AHIR ---

    private void updateHerd(Game g) {
        for (int m = 0; m < mounts; m++) {
            if (barn[m] < 0) {
                if ((g.time + m) % 20 == 0) barn[m] = chooseBarn(g, m);
            } else {
                if ((g.time + m * 37L) % MEAL_TICKS == 0) {
                    hungry[m] = g.sites.inA[barn[m]] <= 0;
                    if (!hungry[m]) g.sites.inA[barn[m]]--;
                }
                if (!hungry[m] && growth[m] < GROWN) growth[m]++;
            }
            if (leader[m] >= 0 && !g.people.isDriving(leader[m])) release(m); // Kervancı acıktı, uyudu veya görevden alındı
            if (leader[m] >= 0) {
                if (roped[m]) follow(g, m);
                else if (penned[m]) ringWalk(g, m, 0, LIZARD_SPEED);
            } else if (cargoAmount[m] > 0 && unloadAlone(g, m)) {
                continue;
            } else if (penned[m]) {
                roam(g, m);
            } else if (barn[m] >= 0) {
                if (packWalk(g, m, g.sites.x[barn[m]], g.sites.y[barn[m]])) {
                    penned[m] = true;
                    mountGoalX[m] = 0;
                }
            } else {
                moveToPasture(g, m);
            }
        }
        for (int b = 0; b < g.sites.size; b++) if (g.sites.type[b] == Sites.BARN && g.sites.built[b]) breed(g, b);
    }

    /** Aynı türün boş yeri olan en yakın ahırı. */
    private int chooseBarn(Game g, int m) {
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int b = 0; b < g.sites.size; b++) {
            if (g.sites.type[b] != Sites.BARN || !g.sites.built[b] || g.sites.barnSpecies(b) != mountSpecies[m]
                    || herd(b) >= Sites.herdCapacity(g.sites.level[b])) continue;
            float dx = g.sites.x[b] - mountX[m], dy = g.sites.y[b] - mountY[m], d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = b;
            }
        }
        return best;
    }

    /** Karnı tok her çift doğum sayacını ilerletir. Sürü eşiğe varınca kesim başlar, damızlık kalınca biter. */
    private void breed(Game g, int b) {
        int pairs = 0;
        for (int m = 0; m < mounts; m++) if (barn[m] == b && penned[m] && isAdult(m) && !hungry[m]) pairs++;
        pairs /= 2;
        Sites s = g.sites;
        if (pairs > 0 && herd(b) < Sites.herdCapacity(s.level[b]) && mounts < MAX_MOUNTS) {
            s.breed[b] += (short) Math.min(3, pairs);
            if (s.breed[b] >= BREED_TICKS) {
                s.breed[b] = 0;
                int m = spawnTamedMount(s.barnSpecies(b), s.centerX(b), s.centerY(b));
                barn[m] = b;
                penned[m] = true;
                growth[m] = 0;
                mountGoalX[m] = 6;
            }
        }
        int adults = adults(b);
        if (s.product[b] != ITEM_MEAT || adults <= KEEP) s.culling[b] = false;
        else if (s.getTarget(b) > 0 && adults >= s.getTarget(b)) s.culling[b] = true;
    }

    /** Ahırdan bir yetişkin böceği eksiltir; et ve kitin ahırda taşınmayı bekler. */
    boolean slaughter(Game g, int b) {
        if (adults(b) <= KEEP) return false;
        for (int m = 0; m < mounts; m++) {
            if (barn[m] != b || !penned[m] || !isAdult(m)) continue;
            removeTamed(m);
            g.sites.outBuf[b] += (short) g.moreFood(g.demand.hasBlessing(Blessings.BOUNTIFUL_SPORES) ? SLAUGHTER_MEAT * 3 / 2 : SLAUGHTER_MEAT);
            g.sites.inB[b] += SLAUGHTER_CHITIN;
            g.emit(WorldEvents.EVT_HARVEST, g.sites.x[b] + .5f, g.sites.y[b] + .5f, ITEM_MEAT, SLAUGHTER_MEAT, 1);
            return true;
        }
        return false;
    }

    private void removeTamed(int m) {
        int last = --mounts;
        if (m == last) return;
        mountX[m] = mountX[last];
        mountY[m] = mountY[last];
        mountSpecies[m] = mountSpecies[last];
        leader[m] = leader[last];
        roped[m] = roped[last];
        barn[m] = barn[last];
        penned[m] = penned[last];
        hungry[m] = hungry[last];
        growth[m] = growth[last];
        tag[m] = tag[last];
        cargoType[m] = cargoType[last];
        cargoAmount[m] = cargoAmount[last];
        harnessed[m] = harnessed[last];
        mountGoalX[m] = mountGoalX[last];
        mountGoalY[m] = mountGoalY[last];
        mountWpLen[m] = 0;
    }

    void onSiteDemolished(int removed, int last) {
        for (int m = 0; m < mounts; m++) {
            if (barn[m] == removed) {
                barn[m] = -1;
                penned[m] = hungry[m] = false;
                mountWpLen[m] = 0;
            } else if (barn[m] == last) {
                barn[m] = removed;
            }
        }
    }

    /** Yeni yapının yerinde duran hayvanları kapının önüne çıkarır. */
    void clearFootprint(Sites s, int b) {
        for (int i = 0; i < size; i++) if (s.covers(b, x[i], y[i])) {
            x[i] = s.frontX(b);
            y[i] = s.frontY(b);
        }
        for (int m = 0; m < mounts; m++) if (!penned[m] && s.covers(b, (int) Math.floor(mountX[m]), (int) Math.floor(mountY[m]))) {
            mountX[m] = s.frontX(b) + .5f;
            mountY[m] = s.frontY(b) + .5f;
            mountWpLen[m] = 0;
        }
    }

    /** Çitin içinde aheste dolaşır; hedef halkadaki sıra numarasıdır. */
    private void roam(Game g, int m) {
        long beat = g.time + tag[m] * 53L;
        int n = 4 * (g.sites.side[barn[m]] - 1);
        if (beat % 170 == 0) mountGoalX[m] = (int) ((beat / 170 * 7 + tag[m] * 5L) % n);
        ringWalk(g, m, mountGoalX[m] % n, .035f);
    }

    /** Çitin iç halkasındaki k. karenin sıra ve sütunu: x + side * y. Kapı karesi 0'dır, saat yönünde ilerler. */
    private static int ringCell(Sites s, int b, int k) {
        int last = s.side[b] - 1, dx = s.x[b] - s.left(b), dy = s.y[b] - s.top(b);
        int door = switch (s.dir[b]) {
            case Plot.NORTH -> dx;
            case Plot.EAST -> last + dy;
            case Plot.SOUTH -> 3 * last - dx;
            default -> 4 * last - dy;
        };
        int p = (door + k) % (4 * last), along = p % last;
        return switch (p / last) {
            case 0 -> along;
            case 1 -> last + (last + 1) * along;
            case 2 -> last - along + (last + 1) * last;
            default -> (last + 1) * (last - along);
        };
    }

    /** Ortadaki ahırın çevresindeki halkada kısa yönden yürür; hedef karenin ortasına varınca true. */
    private boolean ringWalk(Game g, int m, int goal, float speed) {
        Sites s = g.sites;
        int b = barn[m], side = s.side[b], left = s.left(b), top = s.top(b), at = -1, n = 4 * (side - 1);
        int tx = (int) Math.floor(mountX[m]) - left, ty = (int) Math.floor(mountY[m]) - top;
        for (int k = 0; k < n; k++) if (ringCell(s, b, k) == tx + side * ty && tx >= 0 && tx < side) at = k;
        int next = at < 0 ? goal : at == goal ? goal : (goal - at + n) % n <= n / 2 ? (at + 1) % n : (at + n - 1) % n;
        int cell = ringCell(s, b, next);
        float dx = left + cell % side + .5f - mountX[m], dy = top + cell / side + .5f - mountY[m], d = (float) Math.hypot(dx, dy);
        if (d <= speed) {
            mountX[m] += dx;
            mountY[m] += dy;
            return next == goal;
        }
        mountX[m] += dx / d * speed;
        mountY[m] += dy / d * speed;
        return false;
    }

    /** Çevredeki en yakın yürünebilir kare (üst 32 bit x, alt 32 bit y); yoksa kendisi. */
    private static long nearestOpen(WorldGrid world, int wx, int wy) {
        int best = Integer.MAX_VALUE, bx = wx, by = wy;
        for (int dy = -Plot.SIDE; dy <= Plot.SIDE; dy++) for (int dx = -Plot.SIDE; dx <= Plot.SIDE; dx++) {
            int d = dx * dx + dy * dy;
            if (d >= best || Pathfinder.isHardObstacle(world, wx + dx, wy + dy)) continue;
            best = d;
            bx = wx + dx;
            by = wy + dy;
        }
        return (long) bx << 32 | by & 0xffffffffL;
    }

    private boolean packWalk(Game g, int m, int gx, int gy) {
        float speed = LIZARD_SPEED * (g.demand.hasBlessing(Blessings.SWIFT_MOUNTS) ? 1.35f : 1f);
        if (Roads.has(g.world, (int) Math.floor(mountX[m]), (int) Math.floor(mountY[m]), Roads.PATH)) speed *= Roads.PATH_SPEED;
        moveMountAlongPath(g.world, g.roads, g.people.pathfinder(), m, gx, gy, speed);
        float dx = gx + 0.5f - mountX[m], dy = gy + 0.5f - mountY[m];
        return dx * dx + dy * dy <= 0.5f * 0.5f;
    }

    private void moveToPasture(Game g, int m) {
        // Boşta/dinlenen hayvan en yakın deponun yanındaki açık otlak alanına döner
        int pastureX = 34 + (m % 3);
        int pastureY = 34 + ((m / 3) % 2);
        if (g.store.getBuiltStorageCount() > 0) {
            int sSlot = g.store.findNearestStorageWithSpace((int) mountX[m], (int) mountY[m]);
            if (sSlot < 0) sSlot = 0;
            int bx = g.store.getStorageWorldX(sSlot), ox = Plot.dx(g.store.getDir(sSlot));
            int by = g.store.getStorageWorldY(sSlot), oy = Plot.dy(g.store.getDir(sSlot));
            for (int step = 1; step <= 3; step++) { // Kapının önünde yan yana
                int candX = bx + ox * step + oy * (m % 3 - 1);
                int candY = by + oy * step + ox * (m % 3 - 1);
                if (!Pathfinder.isHardObstacle(g.world, candX, candY)) {
                    pastureX = candX;
                    pastureY = candY;
                    break;
                }
            }
        }
        moveMountAlongPath(g.world, null, g.people.pathfinder(), m, pastureX, pastureY, 0.12f);
    }

    private void moveMountAlongPath(WorldGrid world, Roads roads, Pathfinder pf, int m, int gx, int gy, float speed) {
        int sx = (int) Math.floor(mountX[m]);
        int sy = (int) Math.floor(mountY[m]);
        if (sx == gx && sy == gy) {
            float destX = gx + 0.5f, destY = gy + 0.5f;
            float dx = destX - mountX[m], dy = destY - mountY[m];
            float d2 = dx * dx + dy * dy;
            if (d2 <= speed * speed) {
                mountX[m] = destX;
                mountY[m] = destY;
            } else {
                float d = (float) Math.sqrt(d2);
                mountX[m] += (dx / d) * speed;
                mountY[m] += (dy / d) * speed;
            }
            mountWpLen[m] = 0;
            return;
        }
        int base = m * MOUNT_PATH_STRIDE;
        if (mountGoalX[m] != gx || mountGoalY[m] != gy || mountWpLen[m] <= 0 || mountWpIdx[m] >= mountWpLen[m]) {
            int len = pf.findPath(world, roads, sx, sy, gx, gy, mountWpX, mountWpY, base, MOUNT_PATH_STRIDE);
            mountGoalX[m] = gx;
            mountGoalY[m] = gy;
            mountWpIdx[m] = 0;
            mountWpLen[m] = (byte) Math.max(0, len);
            if (len <= 0) {
                if (world.hasFlagAt(sx, sy, FLAG_HAS_BUILDING)) { // Yapının içinde kalmış
                    long open = nearestOpen(world, sx, sy);
                    mountX[m] = (int) (open >> 32) + .5f;
                    mountY[m] = (int) open + .5f;
                }
                return;
            }
        }
        int wx = mountWpX[base + mountWpIdx[m]];
        int wy = mountWpY[base + mountWpIdx[m]];
        int nextStepX = sx + Integer.compare(wx, sx);
        int nextStepY = sy + Integer.compare(wy, sy);
        if ((nextStepX != gx || nextStepY != gy) && Pathfinder.isHardObstacle(world, nextStepX, nextStepY)) {
            // Köşeye değen düz hatta adım engelli görünebilir; yeni yol da aynı hattı verirse Yugg gibi yürümeyi sürdürür, yoksa sonsuza dek takılırdı
            int len = pf.findPath(world, roads, sx, sy, gx, gy, mountWpX, mountWpY, base, MOUNT_PATH_STRIDE);
            mountWpIdx[m] = 0;
            mountWpLen[m] = (byte) Math.max(0, len);
            if (len <= 0) return;
            wx = mountWpX[base];
            wy = mountWpY[base];
        }
        float destX = wx + 0.5f, destY = wy + 0.5f;
        float dx = destX - mountX[m], dy = destY - mountY[m];
        float d2 = dx * dx + dy * dy;
        if (d2 <= speed * speed) {
            mountX[m] = destX;
            mountY[m] = destY;
            mountWpIdx[m]++;
        } else {
            float d = (float) Math.sqrt(d2);
            mountX[m] += (dx / d) * speed;
            mountY[m] += (dy / d) * speed;
        }
    }
}

