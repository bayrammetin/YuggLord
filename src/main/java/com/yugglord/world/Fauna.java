package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import com.yugglord.core.Lang;
import static com.yugglord.world.TileConstants.*;

public final class Fauna implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int LIMIT = 256;
    public static final int MAX_MOUNTS = 128;
    private static final int MOUNT_PATH_STRIDE = 16;

    public static final byte ORDER_NONE = 0, ORDER_HUNT = 1, ORDER_TAME = 2;
    public static final byte SPECIES_BEETLE = 0, SPECIES_LIZARD = 1;
    public static final byte POLICY_AUTO = 0, POLICY_HAUL = 1, POLICY_GATHER = 2, POLICY_PEN = 3;
    public static final String[] POLICY_NAMES = Lang.list("fauna.oto", "fauna.lojistik", "fauna.toplayici", "fauna.dinlen");
    /** Kaya kertenkelesi binicisizdir; aynı alan onun görevini tutar. Eski kayıttaki Oto ve Toplayıcı maden görevine döner. */
    public static final byte TASK_MINE = POLICY_AUTO, TASK_DEPOTS = POLICY_HAUL;
    private static final String[] TASK_NAMES = Lang.list("fauna.maden", "fauna.depolarArasi", "fauna.maden", "fauna.dinlen");
    public static final int BEETLE_LOAD = 40, LIZARD_LOAD = 25, HARNESS_LOAD = 15;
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
    public int size, mounts, beetles;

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
    public final byte[] mountPolicy = new byte[MAX_MOUNTS];
    public final int[] mountRider = new int[MAX_MOUNTS];
    public final boolean[] mountBoarded = new boolean[MAX_MOUNTS];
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
    public static String speciesName(byte species) { return species == SPECIES_BEETLE ? t("fauna.tasBocegi") : t("fauna.kayaKertenkelesi"); }
    public static String speciesTrait(byte species) { return species == SPECIES_BEETLE ? t("fauna.4Yuk40") : t("fauna.25Yuk25"); }
    public static String lairName(byte kind) { return kind == SPECIES_BEETLE ? t("fauna.tasBocegiYuvasi") : t("fauna.kayaKertenkelesiIni"); }

    /** Kertenkele kendi başına yük taşır, böceğe binilir. */
    public boolean isPackAnimal(int m) { return mountSpecies[m] == SPECIES_LIZARD; }
    public byte getCargoType(int m) { return cargoAmount[m] > 0 ? cargoType[m] : RESOURCE_NONE; }
    public int getCargoAmount(int m) { return cargoAmount[m]; }
    public String policyName(int m) { return (isPackAnimal(m) ? TASK_NAMES : POLICY_NAMES)[mountPolicy[m]]; }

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

    public byte animalSpecies(int i) {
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
     * Harita üzerinde şu an binilmemiş (serbest yürüyen / dinlenen) evcil bineği koordinata göre bulur.
     */
    public int tamedAt(int tx, int ty) {
        for (int m = 0; m < mounts; m++) {
            if (mountBoarded[m]) continue;
            if ((int) Math.floor(mountX[m]) == tx && (int) Math.floor(mountY[m]) == ty) {
                return m;
            }
        }
        return -1;
    }

    public int getActiveMountedCount() {
        int n = 0;
        for (int m = 0; m < mounts; m++) {
            if (mountBoarded[m]) n++;
        }
        return n;
    }

    /**
     * Hayvan için fiziksel avlama veya evcilleştirme emri verir (uzaktan anında et/binek ışınlamaz;
     * Avcı/Bakıcı veya boştaki Yugg hayvanın yanına yürüyerek işlemi fiziksel olarak gerçekleştirir).
     */
    public boolean interact(Game g, int i, boolean tame) {
        if (i < 0 || i >= size || respawn[i] != 0 || order[i] != ORDER_NONE) return false;
        if (tame) {
            if (mounts >= MAX_MOUNTS || !g.store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, 6)) return false;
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

    void completeHunt(int i) {
        if (i < 0 || i >= size) return;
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
     * Haritada belirtilen dünya konumuna gerçek bir evcil binek/yük hayvanı varlığı ekler.
     */
    public int spawnTamedMount(byte species, float wx, float wy) {
        if (mounts >= MAX_MOUNTS) return -1;
        int m = mounts++;
        mountX[m] = wx;
        mountY[m] = wy;
        mountSpecies[m] = species;
        mountPolicy[m] = POLICY_AUTO;
        mountRider[m] = -1;
        mountBoarded[m] = false;
        cargoType[m] = RESOURCE_NONE;
        cargoAmount[m] = 0;
        harnessed[m] = false;
        mountWpLen[m] = 0;
        mountWpIdx[m] = 0;
        mountGoalX[m] = (int) wx;
        mountGoalY[m] = (int) wy;
        if (species == SPECIES_BEETLE) beetles++;
        return m;
    }

    public static boolean matchesPolicy(byte policy, byte jobRole) {
        return switch (policy) {
            case POLICY_HAUL -> jobRole == JOB_MINE_HAULER || jobRole == JOB_HAUL_TO_ALTAR || jobRole == JOB_CRAFTER;
            case POLICY_GATHER -> jobRole >= JOB_GATHER_COPPER && jobRole <= JOB_GATHER_MUSHROOM;
            case POLICY_AUTO -> jobRole == JOB_MINE_HAULER
                    || (jobRole >= JOB_GATHER_COPPER && jobRole <= JOB_GATHER_MUSHROOM)
                    || jobRole == JOB_HAUL_TO_ALTAR;
            default -> false; // POLICY_PEN
        };
    }

    public void cycleMountPolicy(Game g, int m) {
        if (m < 0 || m >= mounts) return;
        byte next = (byte) ((mountPolicy[m] + 1) % POLICY_NAMES.length);
        if (isPackAnimal(m) && next == POLICY_GATHER) next = POLICY_PEN;
        setMountPolicy(g, m, next);
    }

    public void setMountPolicy(Game g, int m, byte newPolicy) {
        if (m < 0 || m >= mounts || newPolicy < 0 || newPolicy >= POLICY_NAMES.length) return;
        mountPolicy[m] = newPolicy;
        int r = mountRider[m];
        if (r >= 0 && (r >= g.people.getYuggCount() || !matchesPolicy(newPolicy, g.people.getJobRole(r)))) {
            dismount(g, m);
        }
    }

    public boolean assignMountToYugg(Game g, int m, int yuggIdx) {
        if (m < 0 || m >= mounts || isPackAnimal(m) || yuggIdx < 0 || yuggIdx >= g.people.getYuggCount()) return false;
        if (g.people.isYuggInsideMine(yuggIdx) || g.people.sleeping[yuggIdx]) return false;
        int prevMount = g.people.getAssignedMount(yuggIdx);
        if (prevMount >= 0 && prevMount != m) {
            dismount(g, prevMount);
        }
        if (mountRider[m] >= 0 && mountRider[m] != yuggIdx) {
            dismount(g, m);
        }
        mountRider[m] = yuggIdx;
        g.people.setAssignedMount(yuggIdx, m);
        float dx = mountX[m] - g.people.getTilePosX(yuggIdx);
        float dy = mountY[m] - g.people.getTilePosY(yuggIdx);
        mountBoarded[m] = (dx * dx + dy * dy) <= 0.7f * 0.7f;
        mountWpLen[m] = 0;
        return true;
    }

    public void dismount(Game g, int m) {
        if (m < 0 || m >= mounts) return;
        int r = mountRider[m];
        if (r >= 0 && r < g.people.getYuggCount()) {
            if (mountBoarded[m]) {
                mountX[m] = g.people.getTilePosX(r);
                mountY[m] = g.people.getTilePosY(r);
            }
            g.people.onMountReleased(r);
        }
        mountRider[m] = -1;
        mountBoarded[m] = false;
        mountWpLen[m] = 0;
    }

    void tick(Game g) {
        for (int i = 0; i < size; i++) {
            if (respawn[i] < 0) continue;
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
            int range = animalLair[i] >= 0 ? 4 : 3;
            int a = x[i] + g.rng.nextInt(3)-1, b = y[i] + g.rng.nextInt(3)-1;
            if (Math.abs(a-homeX[i]) <= range && Math.abs(b-homeY[i]) <= range
                    && !g.world.hasFlagAt(a,b,FLAG_HAS_BUILDING) && !g.world.hasFlagAt(a,b,FLAG_CAVE_ENTRANCE)
                    && at(a,b) < 0) { x[i] = a; y[i] = b; }
        }

        updatePhysicalMounts(g);
    }

    private void updatePhysicalMounts(Game g) {
        YuggColonyManager p = g.people;
        for (int m = 0; m < mounts; m++) {
            int r = mountRider[m];
            if (isPackAnimal(m)) {
                if (r >= 0) dismount(g, m); // Eski kayıtta üstünde binici kalmış olabilir
                if (!updatePackAnimal(g, m)) moveToPasture(g, m);
                continue;
            }
            // 1) Mevcut binici uygunluğunu doğrula (Madene girdiyse, uyuyorsa veya rolü değiştiyse binekten iner)
            if (r >= 0) {
                if (r >= p.getYuggCount() || p.getAssignedMount(r) != m
                        || p.isYuggInsideMine(r) || p.sleeping[r]
                        || !matchesPolicy(mountPolicy[m], p.getJobRole(r))) {
                    dismount(g, m);
                    r = -1;
                }
            }

            // 2) Boşta ve politikası Dinlen (POLICY_PEN) olmayan binek için en uygun biniciyi bul
            if (r < 0 && mountPolicy[m] != POLICY_PEN) {
                int bestYugg = -1;
                float bestScore = Float.MAX_VALUE;
                for (int yIdx = 0; yIdx < p.getYuggCount(); yIdx++) {
                    if (p.getAssignedMount(yIdx) >= 0 || p.isYuggInsideMine(yIdx) || p.sleeping[yIdx]) continue;
                    byte role = p.getJobRole(yIdx);
                    if (!matchesPolicy(mountPolicy[m], role)) continue;
                    float dx = p.getTilePosX(yIdx) - mountX[m];
                    float dy = p.getTilePosY(yIdx) - mountY[m];
                    float score = dx * dx + dy * dy;
                    // Ağır yük taşıyan maden taşıyıcıları öncelikli
                    if (role == JOB_MINE_HAULER) score *= 0.45f;
                    if (score < bestScore) {
                        bestScore = score;
                        bestYugg = yIdx;
                    }
                }
                if (bestYugg >= 0) {
                    assignMountToYugg(g, m, bestYugg);
                    r = bestYugg;
                }
            }

            // 3) Binek hareketini fiziksel olarak ilerlet (Işınlanma yok; A* ile engellerin etrafından binicisine yürür!)
            if (r >= 0) {
                if (mountBoarded[m]) {
                    mountX[m] = p.getTilePosX(r);
                    mountY[m] = p.getTilePosY(r);
                } else {
                    float rx = p.getTilePosX(r);
                    float ry = p.getTilePosY(r);
                    float dx = rx - mountX[m];
                    float dy = ry - mountY[m];
                    if (dx * dx + dy * dy <= 0.7f * 0.7f) {
                        mountBoarded[m] = true;
                        mountX[m] = rx;
                        mountY[m] = ry;
                    } else {
                        moveMountAlongPath(g.world, p.pathfinder(), m, (int) Math.floor(rx), (int) Math.floor(ry), 0.19f);
                    }
                }
            } else {
                moveToPasture(g, m);
            }
        }
    }

    /** Yükü varsa bırakır, yoksa görevine göre yeni yük alır. Yapacak iş yoksa false döner. */
    private boolean updatePackAnimal(Game g, int m) {
        StorageManager s = g.store;
        int wx = (int) Math.floor(mountX[m]), wy = (int) Math.floor(mountY[m]);
        if (cargoAmount[m] > 0) {
            int slot = mountPolicy[m] == TASK_DEPOTS ? s.findEmptiestStorageFor(cargoType[m]) : -1;
            if (slot < 0) slot = s.findDropSlot(wx, wy, cargoType[m]);
            if (slot < 0) return false;
            if (packWalk(g, m, s.getStorageWorldX(slot), s.getStorageWorldY(slot))) {
                cargoAmount[m] -= (short) s.deposit(slot, cargoType[m], cargoAmount[m]);
                if (cargoAmount[m] <= 0) cargoType[m] = RESOURCE_NONE;
            }
            return true;
        }
        if (mountPolicy[m] == POLICY_PEN) return false;
        if (!harnessed[m]) { // Koşum bir kez takılır, eskimez
            int slot = s.findNearestStorageWithItem(wx, wy, ITEM_HARNESS);
            if (slot >= 0) {
                if (packWalk(g, m, s.getStorageWorldX(slot), s.getStorageWorldY(slot))) harnessed[m] = s.withdraw(slot, ITEM_HARNESS, 1) > 0;
                return true;
            }
        }
        if (mountPolicy[m] != TASK_DEPOTS) {
            int mine = g.mines.findNearestMineWithReserve(wx, wy, g);
            if (mine >= 0) {
                if (packWalk(g, m, g.mines.getMineWorldX(mine), g.mines.getMineWorldY(mine))) {
                    byte ore = g.nextOre(mine);
                    load(m, ore, g.mines.withdrawReserve(mine, ore, Math.min(packCapacity(g, m), s.getRemainingSpaceFor(ore))));
                }
                return true;
            }
        }
        int from = s.findMisplacedSlot(wx, wy);
        boolean misplaced = from >= 0;
        if (!misplaced && mountPolicy[m] == TASK_DEPOTS) from = s.findCrowdedSlot(wx, wy);
        if (from < 0) return false;
        if (packWalk(g, m, s.getStorageWorldX(from), s.getStorageWorldY(from))) {
            byte item = misplaced ? s.misplacedItem(from) : s.surplusItem(from);
            load(m, item, s.withdraw(from, item, Math.min(packCapacity(g, m), s.getRemainingSpaceFor(item))));
        }
        return true;
    }

    private void load(int m, byte item, int amount) {
        if (amount <= 0) return;
        cargoType[m] = item;
        cargoAmount[m] = (short) amount;
    }

    private boolean packWalk(Game g, int m, int gx, int gy) {
        float speed = LIZARD_SPEED * (g.demand.hasBlessing(Blessings.SWIFT_MOUNTS) ? 1.35f : 1f);
        moveMountAlongPath(g.world, g.people.pathfinder(), m, gx, gy, speed);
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
            int bx = g.store.getStorageWorldX(sSlot);
            int by = g.store.getStorageWorldY(sSlot);
            for (int dy = 1; dy <= 3; dy++) {
                int candX = bx + ((m % 3) - 1);
                int candY = by + dy;
                if (!Pathfinder.isHardObstacle(g.world, candX, candY)) {
                    pastureX = candX;
                    pastureY = candY;
                    break;
                }
            }
        }
        moveMountAlongPath(g.world, g.people.pathfinder(), m, pastureX, pastureY, 0.12f);
    }

    private void moveMountAlongPath(WorldGrid world, Pathfinder pf, int m, int gx, int gy, float speed) {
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
            int len = pf.findPath(world, sx, sy, gx, gy, mountWpX, mountWpY, base, MOUNT_PATH_STRIDE);
            mountGoalX[m] = gx;
            mountGoalY[m] = gy;
            mountWpIdx[m] = 0;
            mountWpLen[m] = (byte) Math.max(0, len);
            if (len <= 0) return;
        }
        int wx = mountWpX[base + mountWpIdx[m]];
        int wy = mountWpY[base + mountWpIdx[m]];
        int nextStepX = sx + Integer.compare(wx, sx);
        int nextStepY = sy + Integer.compare(wy, sy);
        if ((nextStepX != gx || nextStepY != gy) && Pathfinder.isHardObstacle(world, nextStepX, nextStepY)) {
            mountWpLen[m] = 0;
            return;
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

