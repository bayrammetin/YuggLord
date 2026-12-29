package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * 3 Seviyeli Depolama Binaları Yöneticisi (StorageManager - SoA / Zero-GC).
 *
 * Mimari Kurallar:
 * - Her Depo binası Seviye 1 olarak inşa edilir ve Seviye 2 -> Seviye 3 olarak yükseltilebilir.
 * - Kapasiteler (Test Değerleri - Daimi Değildir):
 *   - Seviye 1: 500 birim
 *   - Seviye 2: 1.500 birim
 *   - Seviye 3: 5.000 birim
 * - Toplayıcı Yugg'lar yüzey kaynaklarını (Bakır, Mermer, Bazalt, Yabani Mantar) toplayıp en yakın
 *   boş yeri olan Depoya bırakır.
 * - Sunak Taşıyıcısı Yugg'lar ise Yönetim Panelinden seçilen kaynağı Depodan alıp Merkezi Sunağa taşır.
 */
public final class StorageManager implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public static final int MAX_STORAGE_BUILDINGS = 64;
    public static final int BUILD_STORAGE_COST = 15; // 15 Mermer + 15 Bazalt
    public static final int BUILD_STORAGE_WORK_TICKS = 18;
    public static final int FLOW_BUCKETS = 12;
    public static final int FLOW_BUCKET_TICKS = 100; // 5 sn @ 20 TPS
    public static final int FLOW_WINDOW_TICKS = FLOW_BUCKETS * FLOW_BUCKET_TICKS; // 1200 tik = 60 sn

    private int storageCount = 0;
    private final int[] worldX = new int[MAX_STORAGE_BUILDINGS];
    private final int[] worldY = new int[MAX_STORAGE_BUILDINGS];
    private final byte[] levels = new byte[MAX_STORAGE_BUILDINGS];
    private final int[] totalStored = new int[MAX_STORAGE_BUILDINGS];
    private final boolean[] built = new boolean[MAX_STORAGE_BUILDINGS];
    final short[] marbleNeed = new short[MAX_STORAGE_BUILDINGS];
    final short[] basaltNeed = new short[MAX_STORAGE_BUILDINGS];
    final short[] workNeed = new short[MAX_STORAGE_BUILDINGS];
    /** Şantiye açılırken geçerli olan birim bedel; sonradan seçilen lütuf iadeyi değiştirmesin diye saklanır (0: eski kayıt). */
    private short[] paidCost = new short[MAX_STORAGE_BUILDINGS];

    /** worldX, worldY kapı karesidir (Plot). Eski kayıttaki tek karelik depoda side 1 kalabilir. */
    private byte[] side = new byte[MAX_STORAGE_BUILDINGS], dir = new byte[MAX_STORAGE_BUILDINGS];

    // Düzleştirilmiş 1D stok dizisi: [slot * MAX_ITEM_TYPES + itemType]
    private int[] inventory = new int[MAX_STORAGE_BUILDINGS * MAX_ITEM_TYPES];
    private int[] tempTransfer = new int[MAX_ITEM_TYPES];
    /** Deponun kabul etmediği ürünler (bit = ürün türü). Eski kayıtta yoktur; sıfır her şeyi kabul eder. */
    private long[] closedItems = new long[MAX_STORAGE_BUILDINGS];
    private int[] flowIn = new int[FLOW_BUCKETS * MAX_ITEM_TYPES];
    private int[] flowOut = new int[FLOW_BUCKETS * MAX_ITEM_TYPES];
    private int flowBucketIndex;
    private int flowBucketTicks;
    private int flowTotalTicks;
    private transient boolean suppressFlowTracking;
    private int capacityBonusPct;
    private int upgradeDiscountPct;
    private int buildDiscountPct;

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        ensureMigrated();
    }

    void ensureMigrated() {
        if (inventory == null) {
            inventory = new int[MAX_STORAGE_BUILDINGS * MAX_ITEM_TYPES];
        } else if (inventory.length != MAX_STORAGE_BUILDINGS * MAX_ITEM_TYPES) {
            int oldStride = inventory.length / MAX_STORAGE_BUILDINGS;
            int[] migrated = new int[MAX_STORAGE_BUILDINGS * MAX_ITEM_TYPES];
            int copyLen = Math.min(oldStride, MAX_ITEM_TYPES);
            for (int s = 0; s < MAX_STORAGE_BUILDINGS; s++) {
                System.arraycopy(inventory, s * oldStride, migrated, s * MAX_ITEM_TYPES, copyLen);
            }
            inventory = migrated;
        }
        if (tempTransfer == null || tempTransfer.length != MAX_ITEM_TYPES) {
            tempTransfer = new int[MAX_ITEM_TYPES];
        }
        if (flowIn == null || flowIn.length != FLOW_BUCKETS * MAX_ITEM_TYPES
                || flowOut == null || flowOut.length != FLOW_BUCKETS * MAX_ITEM_TYPES) {
            flowIn = new int[FLOW_BUCKETS * MAX_ITEM_TYPES];
            flowOut = new int[FLOW_BUCKETS * MAX_ITEM_TYPES];
            flowBucketIndex = 0;
            flowBucketTicks = 0;
            flowTotalTicks = 0;
        } else {
            flowBucketIndex = Math.max(0, Math.min(FLOW_BUCKETS - 1, flowBucketIndex));
            flowBucketTicks = Math.max(0, Math.min(FLOW_BUCKET_TICKS - 1, flowBucketTicks));
            flowTotalTicks = Math.max(0, Math.min(FLOW_WINDOW_TICKS, flowTotalTicks));
        }
        if (paidCost == null || paidCost.length != MAX_STORAGE_BUILDINGS) paidCost = new short[MAX_STORAGE_BUILDINGS];
        if (side == null || dir == null) { // v0.8 kaydı: depolar tek kare
            side = new byte[MAX_STORAGE_BUILDINGS];
            dir = new byte[MAX_STORAGE_BUILDINGS];
            java.util.Arrays.fill(side, (byte) 1);
        }
        if (caravanOff == null || caravanOff.length != MAX_STORAGE_BUILDINGS) caravanOff = new boolean[MAX_STORAGE_BUILDINGS];
        if (closedItems == null || closedItems.length != MAX_STORAGE_BUILDINGS) closedItems = new long[MAX_STORAGE_BUILDINGS];
        suppressFlowTracking = false;
        capacityBonusPct = Math.max(0, Math.min(200, capacityBonusPct));
        upgradeDiscountPct = Math.max(0, Math.min(75, upgradeDiscountPct));
        buildDiscountPct = Math.max(0, Math.min(75, buildDiscountPct));
    }

    // --- DEPO FİLTRESİ (Aşama 7.1) ---
    public static final int PRESET_ALL = 0, PRESET_ORE = 1, PRESET_FOOD = 2, PRESET_GOODS = 3, PRESET_COUNT = 4;

    /** Depolarda tutulabilen ürünler; cüruf yalnızca atık sahasına gider. */
    public static boolean isStorable(byte item) {
        return item > RESOURCE_NONE && item != ITEM_SLAG && item <= LAST_ITEM;
    }

    static int presetOf(byte item) {
        return switch (item) {
            case RESOURCE_WILD_MUSHROOM, ITEM_MEAT, ITEM_FIBER_MUSHROOM, ITEM_CALM_MUSHROOM, ITEM_PULP -> PRESET_FOOD;
            case RESOURCE_MARBLE, RESOURCE_COPPER, RESOURCE_BASALT, RESOURCE_COAL, RESOURCE_TIN,
                    RESOURCE_IRON, RESOURCE_BRAMIT, RESOURCE_RAMTIN -> PRESET_ORE;
            default -> PRESET_GOODS;
        };
    }

    public boolean accepts(int slot, byte item) {
        checkSlot(slot);
        return (closedItems[slot] >>> item & 1L) == 0;
    }

    private boolean acceptedElsewhere(int slot, byte item) {
        for (int s = 0; s < storageCount; s++) {
            if (s != slot && built[s] && accepts(s, item)) return true;
        }
        return false;
    }

    /** Ürünü bu depoda açar veya kapatır. Kabul eden son tamamlanmış depo kapatılamaz; o zaman false döner. */
    public boolean setAccepts(int slot, byte item, boolean open) {
        checkSlot(slot);
        if (!isStorable(item)) return false;
        if (!open && built[slot] && accepts(slot, item) && !acceptedElsewhere(slot, item)) return false;
        if (open) closedItems[slot] &= ~(1L << item);
        else closedItems[slot] |= 1L << item;
        return true;
    }

    /** Hazır seçimi uygular; başka deposu olmayan ürünler açık kalır. Açık kalan bu ürünlerin sayısını döner. */
    public int applyPreset(int slot, int preset) {
        checkSlot(slot);
        int kept = 0;
        for (byte k = 1; k <= LAST_ITEM; k++) {
            if (!isStorable(k)) continue;
            if (!setAccepts(slot, k, preset == PRESET_ALL || presetOf(k) == preset)) kept++;
        }
        return kept;
    }

    /** Deponun kabul listesi bu hazır seçimle birebir aynı mı? */
    public boolean matchesPreset(int slot, int preset) {
        for (byte k = 1; k <= LAST_ITEM; k++) {
            if (isStorable(k) && accepts(slot, k) != (preset == PRESET_ALL || presetOf(k) == preset)) return false;
        }
        return true;
    }

    /** Ürünü kabul eden depolardaki toplam boş yer. */
    public int getRemainingSpaceFor(byte item) {
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            if (accepts(s, item)) sum += getRemainingSpace(s);
        }
        return sum;
    }

    /** Ürünü kabul eden, boş yeri olan en yakın depo (yoksa -1). */
    public int findNearestStorageFor(int fromWx, int fromWy, byte item) {
        return nearestWithSpace(fromWx, fromWy, item);
    }

    /**
     * Eldeki yükün bırakılacağı depo: önce ürünü kabul edenler. Hepsi doluysa yer bulunan en yakın depo;
     * işçi yükle beklemez, malzeme kaybolmaz. Yanlış yerdeki stok sonradan taşınır.
     */
    public int findDropSlot(int fromWx, int fromWy, byte item) {
        int slot = nearestWithSpace(fromWx, fromWy, item);
        return slot >= 0 ? slot : nearestWithSpace(fromWx, fromWy, RESOURCE_NONE);
    }

    /** İçinde artık kabul etmediği ve başka depoya taşınabilecek ürün bulunan en yakın depo (yoksa -1). */
    public int findMisplacedSlot(int fromWx, int fromWy) {
        int best = -1, bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (closedItems[s] == 0 || misplacedItem(s) == RESOURCE_NONE) continue;
            int dx = worldX[s] - fromWx, dy = worldY[s] - fromWy, d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                best = s;
            }
        }
        return best;
    }

    public byte misplacedItem(int slot) {
        checkSlot(slot);
        if (closedItems[slot] == 0 || !built[slot]) return RESOURCE_NONE;
        for (byte k = 1; k <= LAST_ITEM; k++) {
            if (!accepts(slot, k) && getStoredAmount(slot, k) > 0 && getRemainingSpaceFor(k) > 0) return k;
        }
        return RESOURCE_NONE;
    }

    /** Kervanın uğramayacağı depolar. */
    private boolean[] caravanOff = new boolean[MAX_STORAGE_BUILDINGS];

    public boolean allowsCaravan(int slot) { return !caravanOff[slot]; }
    public void toggleCaravan(int slot) { if (slot >= 0 && slot < storageCount) caravanOff[slot] = !caravanOff[slot]; }

    /** Kervanın yük bırakacağı depo: madenden gelen en yakına, depodan alınan en boş olana gider. from ise yükün alındığı depodur. */
    int caravanDrop(byte item, int from, int fromWx, int fromWy) {
        int best = -1;
        long bestScore = Long.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (s == from || !built[s] || caravanOff[s] || !accepts(s, item) || getRemainingSpace(s) <= 0) continue;
            long dx = worldX[s] - fromWx, dy = worldY[s] - fromWy;
            long score = from >= 0 ? totalStored[s] * 10_000L / getCapacity(s) : dx * dx + dy * dy;
            if (score < bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best;
    }

    /** Kervanın bu depodan taşıyacağı ürün: önce filtreye uymayan, sonra dolu depodan taşan. */
    byte caravanItem(int slot) {
        if (caravanOff[slot] || !built[slot]) return RESOURCE_NONE;
        byte item = misplacedItem(slot);
        if (item != RESOURCE_NONE && caravanDrop(item, slot, worldX[slot], worldY[slot]) >= 0) return item;
        item = surplusItem(slot);
        int to = item == RESOURCE_NONE ? -1 : caravanDrop(item, slot, worldX[slot], worldY[slot]);
        return to >= 0 && totalStored[to] * 2 <= getCapacity(to) ? item : RESOURCE_NONE;
    }

    /** Ürünü kabul eden, doluluk oranı en düşük depo (yer yoksa -1). */
    public int findEmptiestStorageFor(byte item) {
        int best = -1;
        for (int s = 0; s < storageCount; s++) {
            if (!built[s] || !accepts(s, item) || getRemainingSpace(s) <= 0) continue;
            if (best < 0 || totalStored[s] * getCapacity(best) < totalStored[best] * getCapacity(s)) best = s;
        }
        return best;
    }

    /** En az %75 dolu olup yarısı boş başka bir depoya aktarılabilecek ürünü bulunan en yakın depo (yoksa -1). */
    public int findCrowdedSlot(int fromWx, int fromWy) {
        int best = -1, bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (surplusItem(s) == RESOURCE_NONE) continue;
            int dx = worldX[s] - fromWx, dy = worldY[s] - fromWy, d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                best = s;
            }
        }
        return best;
    }

    /** Kalabalık depodan boş depoya taşınabilecek en bol ürün. */
    public byte surplusItem(int slot) {
        checkSlot(slot);
        if (!built[slot] || totalStored[slot] * 4 < getCapacity(slot) * 3) return RESOURCE_NONE;
        byte best = RESOURCE_NONE;
        int bestAmount = 0;
        for (byte k = 1; k <= LAST_ITEM; k++) {
            int amount = getStoredAmount(slot, k);
            if (amount <= bestAmount) continue;
            int to = findEmptiestStorageFor(k);
            if (to < 0 || to == slot || totalStored[to] * 2 > getCapacity(to)) continue;
            bestAmount = amount;
            best = k;
        }
        return best;
    }

    public void resetFlow() {
        if (flowIn == null || flowIn.length != FLOW_BUCKETS * MAX_ITEM_TYPES) {
            flowIn = new int[FLOW_BUCKETS * MAX_ITEM_TYPES];
        } else {
            java.util.Arrays.fill(flowIn, 0);
        }
        if (flowOut == null || flowOut.length != FLOW_BUCKETS * MAX_ITEM_TYPES) {
            flowOut = new int[FLOW_BUCKETS * MAX_ITEM_TYPES];
        } else {
            java.util.Arrays.fill(flowOut, 0);
        }
        flowBucketIndex = 0;
        flowBucketTicks = 0;
        flowTotalTicks = 0;
    }

    public void tickFlow() {
        if (flowTotalTicks < FLOW_WINDOW_TICKS) {
            flowTotalTicks++;
        }
        if (++flowBucketTicks >= FLOW_BUCKET_TICKS) {
            flowBucketTicks = 0;
            flowBucketIndex = (flowBucketIndex + 1) % FLOW_BUCKETS;
            int base = flowBucketIndex * MAX_ITEM_TYPES;
            for (int k = 0; k < MAX_ITEM_TYPES; k++) {
                flowIn[base + k] = 0;
                flowOut[base + k] = 0;
            }
        }
    }

    public int getProducedPerMinute(byte itemType) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || flowTotalTicks <= 0 || flowIn == null) {
            return 0;
        }
        int sum = 0;
        for (int b = 0; b < FLOW_BUCKETS; b++) {
            sum += flowIn[b * MAX_ITEM_TYPES + itemType];
        }
        if (sum == 0) {
            return 0;
        }
        int denom = Math.max(200, flowTotalTicks);
        return (int) (((long) sum * FLOW_WINDOW_TICKS + denom / 2) / denom);
    }

    public int getConsumedPerMinute(byte itemType) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || flowTotalTicks <= 0 || flowOut == null) {
            return 0;
        }
        int sum = 0;
        for (int b = 0; b < FLOW_BUCKETS; b++) {
            sum += flowOut[b * MAX_ITEM_TYPES + itemType];
        }
        if (sum == 0) {
            return 0;
        }
        int denom = Math.max(200, flowTotalTicks);
        return (int) (((long) sum * FLOW_WINDOW_TICKS + denom / 2) / denom);
    }

    public int getNetPerMinute(byte itemType) {
        return getProducedPerMinute(itemType) - getConsumedPerMinute(itemType);
    }

    void setBlessingModifiers(int capBonusPct, int upDiscPct, int buildDiscPct) {
        this.capacityBonusPct = Math.max(0, Math.min(200, capBonusPct));
        this.upgradeDiscountPct = Math.max(0, Math.min(75, upDiscPct));
        this.buildDiscountPct = Math.max(0, Math.min(75, buildDiscPct));
    }

    public int getEffectiveBuildCost() {
        return buildDiscountPct <= 0 ? BUILD_STORAGE_COST
                : Math.max(4, BUILD_STORAGE_COST * (100 - buildDiscountPct) / 100);
    }

    public int getEffectiveUpgradeCost(byte currentLevel) {
        int base = getUpgradeMarbleCost(currentLevel);
        return upgradeDiscountPct <= 0 ? base
                : Math.max(4, base * (100 - upgradeDiscountPct) / 100);
    }

    public static int getBuildMarbleCost() {
        return BUILD_STORAGE_COST;
    }

    public static int getBuildBasaltCost() {
        return BUILD_STORAGE_COST;
    }

    public static int getUpgradeMarbleCost(byte currentLevel) {
        return currentLevel * 20;
    }

    public static int getUpgradeBasaltCost(byte currentLevel) {
        return currentLevel * 20;
    }

    public boolean canBuildStorage(Game g, int wx, int wy) { return canBuildStorage(g, wx, wy, Plot.SOUTH); }

    /** Kapısı wx, wy karesinde olup facing yönüne bakan depo kurulabilir mi? */
    public boolean canBuildStorage(Game g, int wx, int wy, int facing) {
        return storageCount < MAX_STORAGE_BUILDINGS && Plot.fits(g, wx, wy, Plot.SIDE, facing);
    }

    public int buildStorage(Game g, int wx, int wy) { return buildStorage(g, wx, wy, Plot.SOUTH); }

    public int buildStorage(Game g, int wx, int wy, int facing) {
        if (!canBuildStorage(g, wx, wy, facing)) {
            return -1;
        }
        int cost = getEffectiveBuildCost();
        if (!g.canAffordBlueprint(cost, cost)) {
            return -1;
        }
        int slot = addStorageBuilding(g.world, wx, wy, facing);
        settle(g, slot);
        built[slot] = false;
        marbleNeed[slot] = (short) cost;
        basaltNeed[slot] = (short) cost;
        workNeed[slot] = BUILD_STORAGE_WORK_TICKS;
        paidCost[slot] = (short) cost;
        return slot;
    }

    private int paidCost(int slot) {
        if (paidCost[slot] > 0) return paidCost[slot];
        return Math.max(getEffectiveBuildCost(), Math.max(marbleNeed[slot], basaltNeed[slot]));
    }

    void completeBuild(int slot) {
        checkSlot(slot);
        built[slot] = true;
        marbleNeed[slot] = 0;
        basaltNeed[slot] = 0;
        workNeed[slot] = 0;
    }

    public boolean isStorageBuilt(int slot) {
        checkSlot(slot);
        return built[slot];
    }

    public int getBuiltStorageCount() {
        int n = 0;
        for (int s = 0; s < storageCount; s++) {
            if (built[s]) n++;
        }
        return n;
    }

    public int buildProgressPercent(int slot) {
        checkSlot(slot);
        if (built[slot]) return 100;
        int total = paidCost(slot) * 2 + BUILD_STORAGE_WORK_TICKS;
        int left = marbleNeed[slot] + basaltNeed[slot] + workNeed[slot];
        return Math.max(0, Math.min(99, 100 * (total - left) / Math.max(1, total)));
    }

    /**
     * Haritada belirtilen dünya koordinatına Seviye 1 Depo Binası inşa eder.
     *
     * @return Oluşturulan deponun slot indeksi (0..storageCount-1)
     */
    public int addStorageBuilding(WorldGrid world, int wx, int wy) { return addStorageBuilding(world, wx, wy, Plot.SOUTH); }

    public int addStorageBuilding(WorldGrid world, int wx, int wy, int facing) {
        if (storageCount >= MAX_STORAGE_BUILDINGS) {
            throw new IllegalStateException("Maksimum depo binasi sinirina ulasildi: " + MAX_STORAGE_BUILDINGS);
        }
        int left = Plot.left(wx, Plot.SIDE, facing), top = Plot.top(wy, Plot.SIDE, facing);
        for (int y = top; y < top + Plot.SIDE; y++) for (int x = left; x < left + Plot.SIDE; x++) {
            if (world.getChunk(WorldGrid.toChunkCoord(x), WorldGrid.toChunkCoord(y)) == null) {
                throw new IllegalArgumentException("Kara bulutlu (kilitli) Chunk uzerine Depo insa edilemez!");
            }
            if (world.hasFlagAt(x, y, (byte) (FLAG_HAS_BUILDING | FLAG_CENTRAL_ALTAR | FLAG_CAVE_ENTRANCE))) {
                throw new IllegalArgumentException("Bu karede zaten baska bir yapi veya magara bulunuyor!");
            }
        }

        int slot = storageCount++;
        worldX[slot] = wx;
        worldY[slot] = wy;
        side[slot] = Plot.SIDE;
        dir[slot] = (byte) facing;
        levels[slot] = STORAGE_MIN_LEVEL;
        totalStored[slot] = 0;
        built[slot] = true;
        marbleNeed[slot] = 0;
        basaltNeed[slot] = 0;
        workNeed[slot] = 0;
        closedItems[slot] = 0;
        caravanOff[slot] = false;

        for (int y = top; y < top + Plot.SIDE; y++) for (int x = left; x < left + Plot.SIDE; x++) {
            world.getChunk(WorldGrid.toChunkCoord(x), WorldGrid.toChunkCoord(y))
                    .setSurfaceResource(WorldGrid.toLocalCoord(x), WorldGrid.toLocalCoord(y), RESOURCE_NONE, (short) 0);
        }
        mark(world, slot, STORAGE_ENTITY_ID_BASE + slot);
        return slot;
    }

    private void mark(WorldGrid world, int slot, int entity) {
        Plot.mark(world, worldX[slot], worldY[slot], side[slot], dir[slot], entity, FLAG_STORAGE_BUILDING);
    }

    private void settle(Game g, int s) {
        int left = getLeft(s), top = getTop(s);
        for (int y = top; y < top + side[s]; y++) for (int x = left; x < left + side[s]; x++) g.siege.clearRubble(x, y);
        g.army.clearPosts(g, left, top, side[s], getFrontX(s), getFrontY(s));
    }

    /** Eski kayıttaki tek karelik depoları çevresi boşsa büyütür (Sites.growOld gibi). */
    int growOld(Game g) {
        int grown = 0;
        for (int s = 0; s < storageCount; s++) {
            if (side[s] >= Plot.SIDE) continue;
            mark(g.world, s, NO_ENTITY);
            int facing = Plot.growDirection(g, worldX[s], worldY[s], Plot.SIDE);
            if (facing >= 0) {
                side[s] = Plot.SIDE;
                dir[s] = (byte) facing;
            }
            mark(g.world, s, STORAGE_ENTITY_ID_BASE + s);
            if (facing < 0) continue;
            settle(g, s);
            grown++;
        }
        return grown;
    }

    public int getSide(int slot) { return side[slot]; }
    public byte getDir(int slot) { return dir[slot]; }
    public int getFrontX(int slot) { return worldX[slot] + Plot.dx(dir[slot]); }
    public int getFrontY(int slot) { return worldY[slot] + Plot.dy(dir[slot]); }
    public int getLeft(int slot) { return Plot.left(worldX[slot], side[slot], dir[slot]); }
    public int getTop(int slot) { return Plot.top(worldY[slot], side[slot], dir[slot]); }

    boolean isFront(int wx, int wy) {
        for (int s = 0; s < storageCount; s++) if (side[s] > 1 && getFrontX(s) == wx && getFrontY(s) == wy) return true;
        return false;
    }

    /**
     * Belirtilen slottaki Depo binasının seviyesini 1 artırır (Seviye 1 -> 2 -> Maksimum 3).
     * Yükseltme bedelini tüm depolardaki toplam mermer ve bazalt stokundan düşer.
     *
     * @return Kaynaklar yeterli olup yükseltme yapıldıysa true, yetersizse veya Seviye 3 ise false.
     */
    public boolean upgradeStorage(int slot) {
        checkSlot(slot);
        if (!built[slot]) {
            return false;
        }
        byte currentLvl = levels[slot];
        if (currentLvl >= STORAGE_MAX_LEVEL) {
            return false;
        }
        int beams = getUpgradeBeamCost(currentLvl);
        if (beams > 0 && !hasEnoughAcrossAll(ITEM_STEEL_BEAM, beams)) return false;
        int marbleCost = getEffectiveUpgradeCost(currentLvl);
        int basaltCost = getEffectiveUpgradeCost(currentLvl);
        if (!consumeResourcesAcrossAll(RESOURCE_MARBLE, marbleCost, RESOURCE_BASALT, basaltCost)) {
            return false;
        }
        if (beams > 0) withdrawAcrossAll(ITEM_STEEL_BEAM, beams);
        levels[slot] = (byte) (currentLvl + 1);
        return true;
    }

    /** Son kat depo çelik kiriş ister. */
    public static int getUpgradeBeamCost(byte currentLevel) {
        return currentLevel == 2 ? 3 : 0;
    }

    /**
     * Belirtilen slottaki Depo binasını veya depo şantiyesini yıkar (Kolonideki son tamamlanmış depo yıkılamaz).
     * İçindeki ürünleri kalan en yakın depolara aktarır; tamamlanmışsa bedelin %50'sini, şantiyeyse teslim edilenin %100'ünü iade eder.
     * Stok ve iade kalan depolara sığmıyorsa hiçbir şey yapmadan false döner.
     */
    public boolean demolishStorage(Game g, int slot) {
        return demolishStorage(g, slot, false);
    }

    /** Canavar yıktı: stokun yarısı yok olur, kalanı sığdığı kadar öteki depolara gider. Son depo yıkılmaz, dörtte biri yağmalanır (false). */
    boolean collapse(Game g, int slot) {
        boolean last = built[slot] && getBuiltStorageCount() <= 1;
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            int n = inventory[slot * MAX_ITEM_TYPES + k];
            if (n > 0) withdraw(slot, k, last ? n / 4 : (n + 1) / 2);
        }
        return !last && demolishStorage(g, slot, true);
    }

    private boolean demolishStorage(Game g, int slot, boolean lost) {
        if (slot < 0 || slot >= storageCount) {
            return false;
        }
        boolean wasBuilt = built[slot];
        if (wasBuilt && getBuiltStorageCount() <= 1) {
            return false;
        }
        if (!lost && demolishSpaceAvailable(slot) < demolishSpaceNeeded(slot)) {
            return false;
        }
        int wx = worldX[slot];
        int wy = worldY[slot];
        int refundMarble = lost ? 0 : demolishRefund(slot, marbleNeed[slot]);
        int refundBasalt = lost ? 0 : demolishRefund(slot, basaltNeed[slot]);

        int baseIdx = slot * MAX_ITEM_TYPES;
        for (int k = 0; k < MAX_ITEM_TYPES; k++) {
            tempTransfer[k] = inventory[baseIdx + k];
            inventory[baseIdx + k] = 0;
        }

        mark(g.world, slot, NO_ENTITY);

        int last = --storageCount;
        if (slot < last) {
            worldX[slot] = worldX[last];
            worldY[slot] = worldY[last];
            side[slot] = side[last];
            dir[slot] = dir[last];
            levels[slot] = levels[last];
            totalStored[slot] = totalStored[last];
            built[slot] = built[last];
            marbleNeed[slot] = marbleNeed[last];
            basaltNeed[slot] = basaltNeed[last];
            workNeed[slot] = workNeed[last];
            paidCost[slot] = paidCost[last];
            closedItems[slot] = closedItems[last];
            caravanOff[slot] = caravanOff[last];
            int lastBase = last * MAX_ITEM_TYPES;
            for (int k = 0; k < MAX_ITEM_TYPES; k++) {
                inventory[baseIdx + k] = inventory[lastBase + k];
                inventory[lastBase + k] = 0;
            }
            mark(g.world, slot, STORAGE_ENTITY_ID_BASE + slot);
        }
        totalStored[last] = 0;
        built[last] = false;
        marbleNeed[last] = 0;
        basaltNeed[last] = 0;
        workNeed[last] = 0;
        paidCost[last] = 0;
        closedItems[last] = 0;
        caravanOff[last] = false;
        // Yıkılan depo bir ürünün son deposuysa en yakın depo onu kabul etmeye başlar
        for (byte k = 1; k <= LAST_ITEM; k++) {
            if (!isStorable(k) || acceptedElsewhere(-1, k)) continue;
            int near = nearestBuilt(wx, wy);
            if (near >= 0) closedItems[near] &= ~(1L << k);
        }

        // Yıkılan deponun içindeki stokları kalan en yakın depolara aktar (iç aktarım üretim akışına sayılmaz)
        suppressFlowTracking = true;
        try {
            for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
                if (tempTransfer[k] > 0) {
                    depositNearest(wx, wy, k, tempTransfer[k]);
                    tempTransfer[k] = 0;
                }
            }
        } finally {
            suppressFlowTracking = false;
        }

        if (refundMarble > 0) {
            depositNearest(wx, wy, RESOURCE_MARBLE, refundMarble);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_MARBLE, refundMarble, 0);
        }
        if (refundBasalt > 0) {
            depositNearest(wx, wy, RESOURCE_BASALT, refundBasalt);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_BASALT, refundBasalt, 0);
        }

        g.people.onStorageDemolished(slot, last);
        return true;
    }

    private int demolishRefund(int slot, int stillNeeded) {
        int invested = paidCost(slot);
        if (!built[slot]) return Math.max(0, invested - stillNeeded);
        for (byte l = 1; l < levels[slot]; l++) invested += getEffectiveUpgradeCost(l);
        return invested / 2;
    }

    /** Depo yıkılınca diğer depolara gidecek toplam miktar: içindeki stok ve iade. */
    public int demolishSpaceNeeded(int slot) {
        checkSlot(slot);
        return totalStored[slot] + demolishRefund(slot, marbleNeed[slot]) + demolishRefund(slot, basaltNeed[slot]);
    }

    /** Bu depo dışındaki depolarda kalan yer. */
    public int demolishSpaceAvailable(int slot) {
        return getTotalRemainingSpaceAcrossAll() - getRemainingSpace(slot);
    }

    public static int getCapacityForLevel(byte level) {
        return switch (level) {
            case 1 -> STORAGE_CAPACITY_LVL1;
            case 2 -> STORAGE_CAPACITY_LVL2;
            case 3 -> STORAGE_CAPACITY_LVL3;
            default -> STORAGE_CAPACITY_LVL1;
        };
    }

    public int getCapacity(int slot) {
        checkSlot(slot);
        if (!built[slot]) {
            return 0;
        }
        return getCapacityForLevel(levels[slot]) * (100 + capacityBonusPct) / 100;
    }

    public int getRemainingSpace(int slot) {
        checkSlot(slot);
        return Math.max(0, getCapacity(slot) - totalStored[slot]);
    }

    /**
     * Depoya belirtilen materyalden ekler (Kapasite sınırına kadar).
     *
     * @return Gerçekte depoya eklenebilen miktar.
     */
    public int deposit(int slot, byte itemType, int amount) {
        checkSlot(slot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || amount <= 0) {
            return 0;
        }
        int space = getRemainingSpace(slot);
        int toStore = Math.min(space, amount);
        if (toStore <= 0) {
            return 0;
        }
        inventory[slot * MAX_ITEM_TYPES + itemType] += toStore;
        totalStored[slot] += toStore;
        if (!suppressFlowTracking) {
            flowIn[flowBucketIndex * MAX_ITEM_TYPES + itemType] += toStore;
        }
        return toStore;
    }

    /**
     * Depodan belirtilen materyalden çeker (Mevcut stok sınırına kadar).
     *
     * @return Gerçekte depodan çekilebilen miktar.
     */
    public int withdraw(int slot, byte itemType, int amount) {
        checkSlot(slot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || amount <= 0) {
            return 0;
        }
        int idx = slot * MAX_ITEM_TYPES + itemType;
        int current = inventory[idx];
        int taken = Math.min(current, amount);
        if (taken <= 0) {
            return 0;
        }
        inventory[idx] -= taken;
        totalStored[slot] -= taken;
        if (!suppressFlowTracking) {
            flowOut[flowBucketIndex * MAX_ITEM_TYPES + itemType] += taken;
        }
        return taken;
    }

    public int getStoredAmount(int slot, byte itemType) {
        checkSlot(slot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0;
        }
        return inventory[slot * MAX_ITEM_TYPES + itemType];
    }

    public int getTotalStoredInSlot(int slot) {
        checkSlot(slot);
        return totalStored[slot];
    }

    public int getTotalStoredAcrossAll(byte itemType) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0;
        }
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += inventory[s * MAX_ITEM_TYPES + itemType];
        }
        return sum;
    }

    public int getTotalCapacityAcrossAll() {
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += getCapacity(s);
        }
        return sum;
    }

    public int getTotalStoredAcrossAll() {
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += totalStored[s];
        }
        return sum;
    }

    public int getTotalRemainingSpaceAcrossAll() {
        int sum = 0;
        for (int s = 0; s < storageCount; s++) {
            sum += getRemainingSpace(s);
        }
        return sum;
    }

    /**
     * Verilen koordinata en yakın boş yeri olan depolara sırayla ürün yerleştirir; önce ürünü kabul edenleri doldurur.
     *
     * @return Gerçekte depolara eklenebilen toplam miktar.
     */
    public int depositNearest(int fromWx, int fromWy, byte itemType, int amount) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        while (remaining > 0) {
            int slot = findDropSlot(fromWx, fromWy, itemType);
            if (slot < 0) {
                break;
            }
            int added = deposit(slot, itemType, remaining);
            if (added <= 0) {
                break;
            }
            remaining -= added;
        }
        return amount - remaining;
    }

    /**
     * Verilen koordinata en yakın ve istenen ürüne sahip depolardan sırayla çekim yapar.
     *
     * @return Gerçekte çekilebilen toplam miktar.
     */
    public int withdrawNearest(int fromWx, int fromWy, byte itemType, int amount) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        while (remaining > 0) {
            int slot = findNearestStorageWithItem(fromWx, fromWy, itemType);
            if (slot < 0) {
                break;
            }
            int taken = withdraw(slot, itemType, remaining);
            if (taken <= 0) {
                break;
            }
            remaining -= taken;
        }
        return amount - remaining;
    }

    public int getStorageSlotAt(int wx, int wy) {
        for (int s = 0; s < storageCount; s++) {
            if (Plot.covers(worldX[s], worldY[s], side[s], dir[s], wx, wy)) {
                return s;
            }
        }
        return -1;
    }

    /**
     * Verilen dünya koordinatına en yakın ve boş kapasitesi bulunan Depo slotunu döner (Yoksa -1).
     */
    public int findNearestStorageWithSpace(int fromWx, int fromWy) {
        return nearestWithSpace(fromWx, fromWy, RESOURCE_NONE);
    }

    /** Testler için. */
    void setLevel(int slot, byte level) { levels[slot] = level; }

    int nearestBuilt(int fromWx, int fromWy) {
        int best = -1, bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (!built[s]) continue;
            int dx = worldX[s] - fromWx, dy = worldY[s] - fromWy, d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                best = s;
            }
        }
        return best;
    }

    /** @param item RESOURCE_NONE ise filtreye bakılmaz */
    private int nearestWithSpace(int fromWx, int fromWy, byte item) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (getRemainingSpace(s) <= 0 || !accepts(s, item)) {
                continue;
            }
            int dx = worldX[s] - fromWx;
            int dy = worldY[s] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = s;
            }
        }
        return bestSlot;
    }

    /**
     * Verilen dünya koordinatına en yakın ve içinde yemek (önce Et, yoksa Mantar) bulunan tamamlanmış Depo slotunu döner (Yoksa -1).
     */
    public int findNearestStorageWithFood(int fromWx, int fromWy) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (!built[s]) continue;
            if (getStoredAmount(s, ITEM_MEAT) <= 0 && getStoredAmount(s, RESOURCE_WILD_MUSHROOM) <= 0) {
                continue;
            }
            int dx = worldX[s] - fromWx;
            int dy = worldY[s] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = s;
            }
        }
        return bestSlot;
    }

    /**
     * Verilen dünya koordinatına en yakın ve içinde istenen kaynak bulunan Depo slotunu döner (Yoksa -1).
     */
    public int findNearestStorageWithItem(int fromWx, int fromWy, byte itemType) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (!built[s] || getStoredAmount(s, itemType) <= 0) {
                continue;
            }
            int dx = worldX[s] - fromWx;
            int dy = worldY[s] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = s;
            }
        }
        return bestSlot;
    }

    /**
     * Verilen dünya koordinatına en yakın ve içinde yakıt (Kömür veya Biyoyakıt) bulunan tamamlanmış Depo slotunu döner (Yoksa -1).
     */
    public int findNearestStorageWithFuel(int fromWx, int fromWy) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int s = 0; s < storageCount; s++) {
            if (!built[s]) continue;
            if (getStoredAmount(s, RESOURCE_COAL) <= 0 && getStoredAmount(s, ITEM_FUEL) <= 0) {
                continue;
            }
            int dx = worldX[s] - fromWx;
            int dy = worldY[s] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = s;
            }
        }
        return bestSlot;
    }

    /**
     * Tüm depolarda en az 1 birim Kömür veya Biyoyakıt bulunuyor mu kontrol eder.
     */
    public boolean hasAnyFuelAcrossAll() {
        return getTotalStoredAcrossAll(RESOURCE_COAL) > 0 || getTotalStoredAcrossAll(ITEM_FUEL) > 0;
    }

    /**
     * Tüm depolardaki toplam stok miktarı istenen miktarı karşılıyor mu kontrol eder.
     */
    public boolean hasEnoughAcrossAll(byte itemType, int requiredAmount) {
        if (requiredAmount <= 0) {
            return true;
        }
        return getTotalStoredAcrossAll(itemType) >= requiredAmount;
    }

    /**
     * İki farklı kaynak türünden tüm depolardaki toplam stok yeterli mi kontrol eder,
     * yeterliyse sırayla depolardan düşer (İnşa, Seviye Yükseltme, Tünel Açma maliyetleri için).
     *
     * @return Kaynaklar yeterli olup harcandıysa true, yetersizse hiçbir şey harcamadan false.
     */
    public boolean consumeResourcesAcrossAll(byte resA, int amountA, byte resB, int amountB) {
        if (!hasEnoughAcrossAll(resA, amountA) || !hasEnoughAcrossAll(resB, amountB)) {
            return false;
        }
        withdrawAcrossAll(resA, amountA);
        withdrawAcrossAll(resB, amountB);
        return true;
    }

    /**
     * Belirtilen miktarda kaynağı tüm depolardan sırayla çeker.
     */
    public int withdrawAcrossAll(byte itemType, int totalToWithdraw) {
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || totalToWithdraw <= 0) {
            return 0;
        }
        int remaining = totalToWithdraw;
        for (int s = 0; s < storageCount && remaining > 0; s++) {
            int taken = withdraw(s, itemType, remaining);
            remaining -= taken;
        }
        return totalToWithdraw - remaining;
    }

    public int getStorageCount() {
        return storageCount;
    }

    public int getStorageWorldX(int slot) {
        checkSlot(slot);
        return worldX[slot];
    }

    public int getStorageWorldY(int slot) {
        checkSlot(slot);
        return worldY[slot];
    }

    public byte getStorageLevel(int slot) {
        checkSlot(slot);
        return levels[slot];
    }

    private void checkSlot(int slot) {
        if (slot < 0 || slot >= storageCount) {
            throw new IndexOutOfBoundsException("Gecersiz Depo slotu: " + slot);
        }
    }
}
