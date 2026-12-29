package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Faz 3 (Adım 3.3): 6 Seviyeli, Tünelli ve İç Rezervli Maden Binası Yöneticisi (MineManager - SoA / Zero-GC).
 *
 * Oyun Mekanikleri ve Kurallar:
 * 1. Doğal Mağara -> Maden Binası:
 *    - Haritadaki doğal mağaralar kaynak harcanarak (veya inşa edilerek) Seviye 1 Maden Binasına dönüştürülür.
 * 2. Seviyeye Göre Çıkarılabilen Cevherler:
 *    - 1. Seviye: Bakır, Bazalt, Mermer (3 kaynak)
 *    - 2. Seviye: Bakır, Bazalt, Mermer, Kömür (4 kaynak)
 *    - 3. Seviye: Bakır, Bazalt, Mermer, Kömür, Kalay (5 kaynak)
 *    - 4. Seviye: Bakır, Bazalt, Mermer, Kömür, Kalay, Demir (6 kaynak)
 *    - 5. Seviye: Bakır, Bazalt, Mermer, Kömür, Kalay, Demir, Bramit (7 kaynak - evrene özgü)
 *    - 6. Seviye: Bakır, Bazalt, Mermer, Kömür, Kalay, Demir, Bramit, Ramtin (8 kaynak - evrene özgü)
 * 3. Tünel Sistemi:
 *    - İlk seviyede (Seviye 1) madende sadece 1 tünel bulunur ve maksimum tünel sayısı 1'dir.
 *    - 2. seviyeden itibaren maksimum tünel sayısı = (Seviye + 2) olur:
 *      (Seviye 1: 1, Seviye 2: 4, Seviye 3: 5, Seviye 4: 6, Seviye 5: 7, Seviye 6: 8 tünel).
 *    - Yeni tüneller belirli kaynak karşılığında açılır. Her tünelde o seviyede açık olan kaynaklardan
 *      istenilen seçilebilir (farklı tüneller aynı kaynağı veya farklı kaynakları çıkarabilir).
 * 4. Tünel Başına Yugg Sınırı ve İçeride Çalışma:
 *    - Tünel başına maksimum Yugg sınırı = 5 * MadenSeviyesi (S1: 5, S2: 10, S3: 15, S4: 20, S5: 25, S6: 30).
 *    - Örneğin 6. seviye bir madende 8 tünel * 30 Yugg = maksimum 240 Yugg çalışabilir.
 *    - Tünele atanan Yugg yürüyerek madenin kapısına gider, içeri girer (haritada görünmez olur) ve sadece
 *      içerideki Yugg sayısına göre üretim yapılır. İçeride Yugg yoksa üretim olmaz.
 * 5. Maden İç Rezervi (Stok):
 *    - Çıkarılan cevherler madenin kendi iç rezervinde (limitsiz tampon stok) birikir ve
 *      Maden Taşıyıcısı (JOB_MINE_HAULER) Yugg gelip alana kadar madende bekler.
 */
public final class MineManager implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public static final int MAX_MINES = 64;
    public static final int BUILD_MINE_WORK_TICKS = 20;

    // Bir tüneldeki 1 Yugg'un 1 birim cevher üretmesi için gereken iş-tick eşiği
    // (20 TPS'de: 1 Yugg 40 tick = 2 saniyede 1 cevher; 5 Yugg 8 tick = 0.4 saniyede 1 cevher üretir)
    public static final int WORK_TICKS_PER_ORE_UNIT = 40;

    // Maden seviyesine göre açılan cevherlerin sıralı tablosu (İndeks 0..7)
    private static final byte[] MINE_ORE_PROGRESSION = {
        RESOURCE_COPPER,   // 0: Seviye 1+
        RESOURCE_BASALT,   // 1: Seviye 1+
        RESOURCE_MARBLE,   // 2: Seviye 1+
        RESOURCE_COAL,     // 3: Seviye 2+
        RESOURCE_TIN,      // 4: Seviye 3+
        RESOURCE_IRON,     // 5: Seviye 4+
        RESOURCE_BRAMIT,   // 6: Seviye 5+ (Evrene özgü element)
        RESOURCE_RAMTIN    // 7: Seviye 6  (Evrene özgü element)
    };

    private int mineCount = 0;

    // --- MADEN BİNASI SoA DİZİLERİ ---
    private final int[] worldX = new int[MAX_MINES];
    private final int[] worldY = new int[MAX_MINES];
    private final byte[] levels = new byte[MAX_MINES];
    private final byte[] unlockedTunnelCounts = new byte[MAX_MINES];
    private final int[] totalReserveStored = new int[MAX_MINES];
    private final boolean[] built = new boolean[MAX_MINES];
    final short[] marbleNeed = new short[MAX_MINES];
    final short[] basaltNeed = new short[MAX_MINES];
    final short[] workNeed = new short[MAX_MINES];
    /** Şantiye açılırken geçerli olan birim bedel; sonradan seçilen lütuf iadeyi değiştirmesin diye saklanır (0: eski kayıt). */
    private short[] paidCost = new short[MAX_MINES];

    // --- TÜNEL SoA DİZİLERİ (Düzleştirilmiş 1D: [mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx]) ---
    private final byte[] tunnelResourceTypes = new byte[MAX_MINES * MAX_TUNNELS_PER_MINE];
    private final short[] tunnelAssignedWorkers = new short[MAX_MINES * MAX_TUNNELS_PER_MINE]; // Atanan toplam (yolda + içeride)
    private final short[] tunnelInsideWorkers = new short[MAX_MINES * MAX_TUNNELS_PER_MINE];   // Madenin içine girmiş aktif çalışan
    private final int[] tunnelWorkProgress = new int[MAX_MINES * MAX_TUNNELS_PER_MINE];

    // --- MADEN İÇ REZERV (STOK) DİZİSİ (Düzleştirilmiş 1D: [mineSlot * MAX_ITEM_TYPES + itemType]) ---
    private int[] internalReserves = new int[MAX_MINES * MAX_ITEM_TYPES];
    private int buildDiscountPct;
    private int upgradeDiscountPct;

    /** Kervanın uğramayacağı madenler. */
    private boolean[] caravanOff = new boolean[MAX_MINES];

    public boolean allowsCaravan(int m) { return !caravanOff[m]; }
    public void toggleCaravan(int m) { if (m >= 0 && m < mineCount) caravanOff[m] = !caravanOff[m]; }

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (internalReserves == null) {
            internalReserves = new int[MAX_MINES * MAX_ITEM_TYPES];
        } else if (internalReserves.length != MAX_MINES * MAX_ITEM_TYPES) {
            int oldStride = internalReserves.length / MAX_MINES;
            int[] migrated = new int[MAX_MINES * MAX_ITEM_TYPES];
            int copyLen = Math.min(oldStride, MAX_ITEM_TYPES);
            for (int m = 0; m < MAX_MINES; m++) {
                System.arraycopy(internalReserves, m * oldStride, migrated, m * MAX_ITEM_TYPES, copyLen);
            }
            internalReserves = migrated;
        }
        if (caravanOff == null || caravanOff.length != MAX_MINES) caravanOff = new boolean[MAX_MINES];
        if (paidCost == null || paidCost.length != MAX_MINES) paidCost = new short[MAX_MINES];
        buildDiscountPct = Math.max(0, Math.min(75, buildDiscountPct));
        upgradeDiscountPct = Math.max(0, Math.min(75, upgradeDiscountPct));
    }

    void setBlessingModifiers(int buildDiscPct, int upDiscPct) {
        this.buildDiscountPct = Math.max(0, Math.min(75, buildDiscPct));
        this.upgradeDiscountPct = Math.max(0, Math.min(75, upDiscPct));
    }

    public int getEffectiveBuildCost() {
        int base = getBuildMineMarbleCost();
        return buildDiscountPct <= 0 ? base : Math.max(4, base * (100 - buildDiscountPct) / 100);
    }

    public int getEffectiveUpgradeBasaltCost(byte currentLevel) {
        int base = getUpgradeMineBasaltCost(currentLevel);
        return upgradeDiscountPct <= 0 ? base : Math.max(4, base * (100 - upgradeDiscountPct) / 100);
    }

    public int getEffectiveUpgradeCopperCost(byte currentLevel) {
        int base = getUpgradeMineCopperCost(currentLevel);
        return upgradeDiscountPct <= 0 ? base : Math.max(4, base * (100 - upgradeDiscountPct) / 100);
    }

    public int getEffectiveUnlockTunnelCost(int currentUnlockedTunnels) {
        int base = getUnlockTunnelCopperCost(currentUnlockedTunnels);
        return upgradeDiscountPct <= 0 ? base : Math.max(4, base * (100 - upgradeDiscountPct) / 100);
    }

    /**
     * Belirtilen Maden Seviyesinde (1..6) açılabilecek maksimum tünel sayısını döner.
     * Kural: İlk seviye (1) hariç, Seviye + 2 = Maksimum Tünel Sayısı.
     * (Seviye 1 -> 1 tünel, Seviye 2 -> 4 tünel, Seviye 3 -> 5 tünel, Seviye 4 -> 6 tünel, Seviye 5 -> 7 tünel, Seviye 6 -> 8 tünel)
     */
    public static int getMaxTunnelsForLevel(byte level) {
        if (level <= 1) {
            return 1;
        }
        return Math.min(MAX_TUNNELS_PER_MINE, level + 2);
    }

    /**
     * Belirtilen Maden Seviyesinde (1..6) tek bir tünelde çalışabilecek maksimum Yugg sınırını döner.
     * Kural: Başlangıçta 5, seviye sayısı çarpanı ile artar (5 * level).
     * (Seviye 1 -> 5, Seviye 2 -> 10, Seviye 3 -> 15, Seviye 4 -> 20, Seviye 5 -> 25, Seviye 6 -> 30)
     */
    public static int getMaxWorkersPerTunnelForLevel(byte level) {
        int lvl = Math.max(1, Math.min(MINE_MAX_LEVEL, level));
        return BASE_WORKERS_PER_TUNNEL * lvl;
    }

    /**
     * Belirtilen Maden Seviyesinde (1..6) çıkarılabilir kaynak türü sayısını döner.
     * (Seviye 1 -> 3 kaynak [Bakır, Bazalt, Mermer], Seviye 2 -> 4 [+Kömür], ..., Seviye 6 -> 8 [+Ramtin])
     */
    public static int getAvailableResourceCountForLevel(byte level) {
        int lvl = Math.max(1, Math.min(MINE_MAX_LEVEL, level));
        return Math.min(MINE_ORE_PROGRESSION.length, lvl + 2);
    }

    /**
     * Belirtilen Maden Seviyesinde (1..6) çıkarılabilir kaynakların listesini kopya olmadan indeksle okumak için döner.
     */
    public static byte getAvailableResourceAt(byte level, int index) {
        int count = getAvailableResourceCountForLevel(level);
        if (index < 0 || index >= count) {
            return RESOURCE_COPPER;
        }
        return MINE_ORE_PROGRESSION[index];
    }

    /**
     * Verilen kaynağın belirtilen Maden Seviyesinde çıkarılabilir olup olmadığını kontrol eder.
     */
    public static boolean isResourceUnlockedAtLevel(byte level, byte resourceType) {
        int count = getAvailableResourceCountForLevel(level);
        for (int i = 0; i < count; i++) {
            if (MINE_ORE_PROGRESSION[i] == resourceType) {
                return true;
            }
        }
        return false;
    }

    // --- GEÇİCİ TEST MALİYETLERİ (Daimi Değildir - Oynanış Testleri İçin) ---

    public static int getBuildMineMarbleCost() {
        return 15;
    }

    public static int getBuildMineBasaltCost() {
        return 15;
    }

    /** Derin katlar (S5 ve S6) çelik kirişle desteklenir. */
    public static int getUpgradeBeamCost(byte currentLevel) {
        return currentLevel == 5 ? 4 : currentLevel == 4 ? 2 : 0;
    }

    public static int getUpgradeMineBasaltCost(byte currentLevel) {
        return currentLevel * 25;
    }

    public static int getUpgradeMineCopperCost(byte currentLevel) {
        return currentLevel * 20;
    }

    public static int getUnlockTunnelCopperCost(int currentUnlockedTunnels) {
        return currentUnlockedTunnels * 15;
    }

    public static int getUnlockTunnelMarbleCost(int currentUnlockedTunnels) {
        return currentUnlockedTunnels * 15;
    }

    /**
     * Haritadaki doğal bir mağarayı Seviye 1 Maden Binasına dönüştürür.
     * Eğer storageManager != null ise inşa maliyetini (15 Mermer + 15 Bazalt) depodan harcar;
     * depoda yeterli kaynak yoksa -1 döner. (Testlerde doğrudan ücretsiz kurmak için storageManager = null verilebilir).
     *
     * @return Oluşturulan Maden slotu (0..mineCount-1), başarısızsa -1.
     */
    public int constructMineOnCave(WorldGrid world, int wx, int wy, StorageManager storageManager) {
        if (mineCount >= MAX_MINES) {
            throw new IllegalStateException("Maksimum maden binasi sinirina ulasildi: " + MAX_MINES);
        }
        int cx = WorldGrid.toChunkCoord(wx);
        int cy = WorldGrid.toChunkCoord(wy);
        int lx = WorldGrid.toLocalCoord(wx);
        int ly = WorldGrid.toLocalCoord(wy);

        Chunk chunk = world.getChunk(cx, cy);
        if (chunk == null || !chunk.hasFlag(lx, ly, FLAG_CAVE_ENTRANCE)) {
            return -1;
        }

        int targetTileIdx = Chunk.toIndex(lx, ly);
        int foundCaveSlot = -1;
        for (int s = 0; s < chunk.getCaveCount(); s++) {
            if (chunk.getCaveTileIndex(s) == targetTileIdx) {
                if (chunk.isCaveConvertedToMine(s)) {
                    return getMineSlotAt(wx, wy);
                }
                foundCaveSlot = s;
                break;
            }
        }
        if (foundCaveSlot < 0) {
            return -1;
        }

        int buildCost = getEffectiveBuildCost();
        if (storageManager != null) {
            if (!storageManager.hasEnoughAcrossAll(RESOURCE_MARBLE, buildCost)
                    || !storageManager.hasEnoughAcrossAll(RESOURCE_BASALT, buildCost)) {
                return -1;
            }
        }

        int mineSlot = mineCount++;
        worldX[mineSlot] = wx;
        worldY[mineSlot] = wy;
        levels[mineSlot] = MINE_MIN_LEVEL;
        unlockedTunnelCounts[mineSlot] = 1; // Seviye 1'de 1 tünel açık başlar
        totalReserveStored[mineSlot] = 0;
        if (storageManager == null) {
            built[mineSlot] = true;
            marbleNeed[mineSlot] = 0;
            basaltNeed[mineSlot] = 0;
            workNeed[mineSlot] = 0;
        } else {
            built[mineSlot] = false;
            marbleNeed[mineSlot] = (short) buildCost;
            basaltNeed[mineSlot] = (short) buildCost;
            workNeed[mineSlot] = BUILD_MINE_WORK_TICKS;
        }
        paidCost[mineSlot] = (short) buildCost;

        int baseTunnelIdx = mineSlot * MAX_TUNNELS_PER_MINE;
        for (int t = 0; t < MAX_TUNNELS_PER_MINE; t++) {
            tunnelResourceTypes[baseTunnelIdx + t] = RESOURCE_COPPER; // Varsayılan ilk tünel seçimi: Bakır
            tunnelAssignedWorkers[baseTunnelIdx + t] = 0;
            tunnelInsideWorkers[baseTunnelIdx + t] = 0;
            tunnelWorkProgress[baseTunnelIdx + t] = 0;
        }

        chunk.convertCaveToMineBuilding(foundCaveSlot, MINE_ENTITY_ID_BASE + mineSlot);
        spread(world, mineSlot);
        return mineSlot;
    }

    /**
     * Maden, kapısı mağara karesinde olup güneye bakan 4 × 4 yapıdır. Yeri seçilemediği için dolu kareleri atlar;
     * altında kalan yüzey damarı gömülür ve maden yıkılınca geri gelir (Chunk.isSurfaceBuried).
     */
    private void spread(WorldGrid world, int m) {
        int left = Plot.left(worldX[m], Plot.SIDE, Plot.SOUTH), top = Plot.top(worldY[m], Plot.SIDE, Plot.SOUTH);
        for (int y = top; y < top + Plot.SIDE; y++) for (int x = left; x < left + Plot.SIDE; x++) {
            byte terrain = world.getTerrainAt(x, y);
            if (terrain == TERRAIN_VOID || terrain == TERRAIN_WATER || world.hasFlagAt(x, y, Plot.TAKEN)) continue;
            Chunk c = world.getChunk(WorldGrid.toChunkCoord(x), WorldGrid.toChunkCoord(y));
            int lx = WorldGrid.toLocalCoord(x), ly = WorldGrid.toLocalCoord(y);
            c.setBuildingEntity(lx, ly, MINE_ENTITY_ID_BASE + m);
        }
    }

    /** Madenin karelerindeki numarayı değiştirir; NO_ENTITY kareleri boşaltır. */
    private void renumber(WorldGrid world, int x, int y, int from, int to) {
        int left = Plot.left(x, Plot.SIDE, Plot.SOUTH), top = Plot.top(y, Plot.SIDE, Plot.SOUTH);
        for (int wy = top; wy < top + Plot.SIDE; wy++) for (int wx = left; wx < left + Plot.SIDE; wx++) {
            Chunk c = world.getChunk(WorldGrid.toChunkCoord(wx), WorldGrid.toChunkCoord(wy));
            int lx = WorldGrid.toLocalCoord(wx), ly = WorldGrid.toLocalCoord(wy);
            if (c != null && c.getBuildingEntity(lx, ly) == from) c.setBuildingEntity(lx, ly, to);
        }
    }

    /** Eski kayıttaki tek karelik madenleri, başka bir yapının yolunu kapatmıyorsa büyütür. */
    void growOld(Game g) {
        for (int m = 0; m < mineCount; m++) {
            int before = Plot.reachableDoors(g), id = MINE_ENTITY_ID_BASE + m;
            spread(g.world, m);
            if (Plot.reachableDoors(g) >= before) continue;
            renumber(g.world, worldX[m], worldY[m], id, NO_ENTITY);
            g.world.getChunk(WorldGrid.toChunkCoord(worldX[m]), WorldGrid.toChunkCoord(worldY[m]))
                    .setBuildingEntity(WorldGrid.toLocalCoord(worldX[m]), WorldGrid.toLocalCoord(worldY[m]), id);
        }
    }

    /**
     * Belirtilen slottaki Maden binasını yıkar, mağarayı tekrar doğal mağara haline döndürür,
     * içindeki işçileri boşta durumuna çıkarır ve harcanan kaynakların %50'sini en yakın depoya iade eder.
     * Rezerv ve iade depolara sığmıyorsa hiçbir şey yapmadan false döner.
     */
    public boolean demolishMine(Game g, int mineSlot) {
        if (mineSlot < 0 || mineSlot >= mineCount) {
            return false;
        }
        if (g.store.getTotalRemainingSpaceAcrossAll() < demolishSpaceNeeded(mineSlot) + g.wagons.refundSpace(mineSlot)) {
            return false;
        }
        int wx = worldX[mineSlot];
        int wy = worldY[mineSlot];
        int[] refund = demolishRefunds(mineSlot);
        int refundMarble = refund[0], refundBasalt = refund[1], refundCopper = refund[2];

        // İçerideki veya yoldaki madencileri boşta durumuna çıkar ve diğer maden indekslerini kaydır
        int last = mineCount - 1;
        g.people.onMineDemolished(this, mineSlot, last);
        g.wagons.onMineRemoved(g, mineSlot, last);

        // Maden iç rezervindeki cevherleri en yakın depolara aktar
        int resBase = mineSlot * MAX_ITEM_TYPES;
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            int amt = internalReserves[resBase + k];
            if (amt > 0) {
                g.store.depositNearest(wx, wy, k, amt);
                internalReserves[resBase + k] = 0;
            }
        }

        renumber(g.world, wx, wy, MINE_ENTITY_ID_BASE + mineSlot, NO_ENTITY);

        mineCount = last;
        if (mineSlot < last) {
            worldX[mineSlot] = worldX[last];
            worldY[mineSlot] = worldY[last];
            levels[mineSlot] = levels[last];
            unlockedTunnelCounts[mineSlot] = unlockedTunnelCounts[last];
            totalReserveStored[mineSlot] = totalReserveStored[last];
            built[mineSlot] = built[last];
            marbleNeed[mineSlot] = marbleNeed[last];
            basaltNeed[mineSlot] = basaltNeed[last];
            workNeed[mineSlot] = workNeed[last];
            paidCost[mineSlot] = paidCost[last];
            caravanOff[mineSlot] = caravanOff[last];

            int dstTunnelBase = mineSlot * MAX_TUNNELS_PER_MINE;
            int srcTunnelBase = last * MAX_TUNNELS_PER_MINE;
            for (int t = 0; t < MAX_TUNNELS_PER_MINE; t++) {
                tunnelResourceTypes[dstTunnelBase + t] = tunnelResourceTypes[srcTunnelBase + t];
                tunnelAssignedWorkers[dstTunnelBase + t] = tunnelAssignedWorkers[srcTunnelBase + t];
                tunnelInsideWorkers[dstTunnelBase + t] = tunnelInsideWorkers[srcTunnelBase + t];
                tunnelWorkProgress[dstTunnelBase + t] = tunnelWorkProgress[srcTunnelBase + t];
                tunnelAssignedWorkers[srcTunnelBase + t] = 0;
                tunnelInsideWorkers[srcTunnelBase + t] = 0;
                tunnelWorkProgress[srcTunnelBase + t] = 0;
            }

            int lastResBase = last * MAX_ITEM_TYPES;
            for (int k = 0; k < MAX_ITEM_TYPES; k++) {
                internalReserves[resBase + k] = internalReserves[lastResBase + k];
                internalReserves[lastResBase + k] = 0;
            }

            renumber(g.world, worldX[mineSlot], worldY[mineSlot], MINE_ENTITY_ID_BASE + last, MINE_ENTITY_ID_BASE + mineSlot);
        } else {
            totalReserveStored[last] = 0;
            int srcTunnelBase = last * MAX_TUNNELS_PER_MINE;
            for (int t = 0; t < MAX_TUNNELS_PER_MINE; t++) {
                tunnelAssignedWorkers[srcTunnelBase + t] = 0;
                tunnelInsideWorkers[srcTunnelBase + t] = 0;
                tunnelWorkProgress[srcTunnelBase + t] = 0;
            }
        }

        built[last] = false;
        marbleNeed[last] = 0;
        basaltNeed[last] = 0;
        workNeed[last] = 0;
        paidCost[last] = 0;
        caravanOff[last] = false;

        g.onMineSwapRemoved(mineSlot, last);
        if (refundMarble > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_MARBLE, refundMarble);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_MARBLE, refundMarble, 0);
        }
        if (refundBasalt > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_BASALT, refundBasalt);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_BASALT, refundBasalt, 0);
        }
        if (refundCopper > 0) {
            g.store.depositNearest(wx, wy, RESOURCE_COPPER, refundCopper);
            g.emit(WorldEvents.EVT_DELIVERY, wx + 0.5f, wy + 0.5f, RESOURCE_COPPER, refundCopper, 0);
        }
        return true;
    }

    /** Yıkımda dönecek mermer, bazalt ve bakır (inşa, seviye yükseltmeleri ve tüneller). */
    private int[] demolishRefunds(int mineSlot) {
        int marble = paidCost(mineSlot), basalt = marble, copper = 0;
        if (!built[mineSlot]) {
            return new int[]{Math.max(0, marble - marbleNeed[mineSlot]), Math.max(0, basalt - basaltNeed[mineSlot]), 0};
        }
        for (byte l = 1; l < levels[mineSlot]; l++) {
            basalt += getEffectiveUpgradeBasaltCost(l);
            copper += getEffectiveUpgradeCopperCost(l);
        }
        for (int t = 1; t < unlockedTunnelCounts[mineSlot]; t++) {
            int tunCost = getEffectiveUnlockTunnelCost(t);
            copper += tunCost;
            marble += tunCost;
        }
        return new int[]{marble / 2, basalt / 2, copper / 2};
    }

    /** Yıkımda depolara gidecek toplam miktar: maden rezervi ve iade. */
    public int demolishSpaceNeeded(int mineSlot) {
        int[] refund = demolishRefunds(mineSlot);
        return getTotalReserveInMine(mineSlot) + refund[0] + refund[1] + refund[2];
    }

    private int paidCost(int mineSlot) {
        if (paidCost[mineSlot] > 0) return paidCost[mineSlot];
        return Math.max(getEffectiveBuildCost(), Math.max(marbleNeed[mineSlot], basaltNeed[mineSlot]));
    }

    void completeBuild(int mineSlot) {
        checkMineSlot(mineSlot);
        built[mineSlot] = true;
        marbleNeed[mineSlot] = 0;
        basaltNeed[mineSlot] = 0;
        workNeed[mineSlot] = 0;
    }

    public boolean isMineBuilt(int mineSlot) {
        checkMineSlot(mineSlot);
        return built[mineSlot];
    }

    public int buildProgressPercent(int mineSlot) {
        checkMineSlot(mineSlot);
        if (built[mineSlot]) return 100;
        int total = paidCost(mineSlot) * 2 + BUILD_MINE_WORK_TICKS;
        int left = marbleNeed[mineSlot] + basaltNeed[mineSlot] + workNeed[mineSlot];
        return Math.max(0, Math.min(99, 100 * (total - left) / Math.max(1, total)));
    }

    /**
     * Maden binasının seviyesini 1 artırır (Seviye 1 -> ... -> Maksimum Seviye 6).
     * Seviye arttığında yeni derin cevherler açılır, tünel başına Yugg kapasitesi (5 * Seviye) artar
     * ve maksimum açılabilecek tünel sınırı (Seviye + 2) yükselir.
     *
     * @param storageManager Maliyet düşülecek depo yöneticisi (Ücretsiz test/yükseltme için null verilebilir).
     * @return Yükseltme başarılıysa true.
     */
    public boolean upgradeMineLevel(int mineSlot, StorageManager storageManager) {
        checkMineSlot(mineSlot);
        if (!built[mineSlot]) {
            return false;
        }
        byte currentLvl = levels[mineSlot];
        if (currentLvl >= MINE_MAX_LEVEL) {
            return false;
        }
        int beams = getUpgradeBeamCost(currentLvl);
        if (storageManager != null) {
            if (beams > 0 && !storageManager.hasEnoughAcrossAll(ITEM_STEEL_BEAM, beams)) return false;
            int basaltCost = getEffectiveUpgradeBasaltCost(currentLvl);
            int copperCost = getEffectiveUpgradeCopperCost(currentLvl);
            if (!storageManager.consumeResourcesAcrossAll(RESOURCE_BASALT, basaltCost, RESOURCE_COPPER, copperCost)) {
                return false;
            }
            if (beams > 0) storageManager.withdrawAcrossAll(ITEM_STEEL_BEAM, beams);
        }
        levels[mineSlot] = (byte) (currentLvl + 1);
        return true;
    }

    /**
     * Madende yeni bir tünel açar (Seviye 2 ve üzerinde, o seviyenin maksimum tünel sınırına kadar).
     *
     * @param storageManager Maliyet düşülecek depo yöneticisi (Ücretsiz test için null verilebilir).
     * @return Yeni tünel açıldıysa true.
     */
    public boolean unlockNewTunnel(int mineSlot, StorageManager storageManager) {
        checkMineSlot(mineSlot);
        if (!built[mineSlot]) {
            return false;
        }
        byte lvl = levels[mineSlot];
        int currentTunnels = unlockedTunnelCounts[mineSlot];
        int maxTunnels = getMaxTunnelsForLevel(lvl);
        if (currentTunnels >= maxTunnels) {
            return false;
        }
        if (storageManager != null) {
            int copperCost = getEffectiveUnlockTunnelCost(currentTunnels);
            int marbleCost = getEffectiveUnlockTunnelCost(currentTunnels);
            if (!storageManager.consumeResourcesAcrossAll(RESOURCE_COPPER, copperCost, RESOURCE_MARBLE, marbleCost)) {
                return false;
            }
        }
        int newTunnelIdx = currentTunnels;
        unlockedTunnelCounts[mineSlot] = (byte) (currentTunnels + 1);
        tunnelResourceTypes[mineSlot * MAX_TUNNELS_PER_MINE + newTunnelIdx] = RESOURCE_COPPER;
        return true;
    }

    /**
     * Belirtilen tünelde çıkarılacak cevher türünü ayarlar (Sadece o maden seviyesinde açık olan cevherler seçilebilir).
     */
    public boolean setTunnelResource(int mineSlot, int tunnelIdx, byte resourceType) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        if (!isResourceUnlockedAtLevel(levels[mineSlot], resourceType)) {
            return false;
        }
        int flatIdx = mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx;
        if (tunnelResourceTypes[flatIdx] != resourceType) {
            tunnelResourceTypes[flatIdx] = resourceType;
            tunnelWorkProgress[flatIdx] = 0;
        }
        return true;
    }

    /**
     * Tünelde çıkarılacak cevheri o seviyede açık olan bir sonraki cevhere geçirir (UI döngüsel seçim butonu için).
     */
    public byte cycleTunnelResource(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        byte lvl = levels[mineSlot];
        int availCount = getAvailableResourceCountForLevel(lvl);
        int flatIdx = mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx;
        byte current = tunnelResourceTypes[flatIdx];

        int nextPos = 0;
        for (int i = 0; i < availCount; i++) {
            if (MINE_ORE_PROGRESSION[i] == current) {
                nextPos = (i + 1) % availCount;
                break;
            }
        }
        byte nextRes = MINE_ORE_PROGRESSION[nextPos];
        tunnelResourceTypes[flatIdx] = nextRes;
        tunnelWorkProgress[flatIdx] = 0;
        return nextRes;
    }

    public static int workTicksPerOreUnit(byte oreType, boolean campaignMode) {
        if (!campaignMode) return WORK_TICKS_PER_ORE_UNIT;
        return switch (oreType) {
            case RESOURCE_COAL -> 70;
            case RESOURCE_TIN -> 90;
            case RESOURCE_IRON -> 110;
            case RESOURCE_BRAMIT -> 140;
            case RESOURCE_RAMTIN -> 170;
            default -> WORK_TICKS_PER_ORE_UNIT;
        };
    }

    /**
     * 20 TPS Simülasyon Güncellemesi:
     * Her madenin açık tünellerini tarar. SADECE madenin içine girmiş olan (tunnelInsideWorkers > 0)
     * Yugg'lar üretim yapar; içeride Yugg yoksa üretim yapılmaz.
     * Çıkan cevherler madenin kendi iç rezervinde (internalReserves) birikir.
     */
    public void updateTick() { updateTick(null, -1, false); }

    void updateTick(int[] downtime) { updateTick(downtime, -1, false); }

    void updateTick(int[] downtime, int lord, boolean miracleActive) {
        updateTick(downtime, lord, miracleActive, 0L, false);
    }

    void updateTick(int[] downtime, int lord, boolean miracleActive, long time, boolean deepDrills) {
        updateTick(downtime, lord, miracleActive, time, deepDrills, null);
    }

    /** Tünelde alet takımıyla çalışan madenci sayısı; her tick yeniden sayılır. */
    private transient int[] tunnelTooled;

    void clearTooled() {
        if (tunnelTooled == null) tunnelTooled = new int[tunnelInsideWorkers.length];
        else java.util.Arrays.fill(tunnelTooled, 0);
    }

    void addTooled(int mineSlot, int tunnelIdx) {
        tunnelTooled[mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx]++;
    }

    void updateTick(int[] downtime, int lord, boolean miracleActive, long time, boolean deepDrills, Game game) {
        for (int m = 0; m < mineCount; m++) {
            if (!built[m] || (downtime != null && downtime[m] > 0)) continue;
            int openTunnels = unlockedTunnelCounts[m];
            int baseIdx = m * MAX_TUNNELS_PER_MINE;

            for (int t = 0; t < openTunnels; t++) {
                int flatIdx = baseIdx + t;
                int activeInside = tunnelInsideWorkers[flatIdx];
                if (activeInside <= 0) {
                    continue;
                }
                byte oreType = tunnelResourceTypes[flatIdx];
                if (oreType <= RESOURCE_NONE || oreType >= MAX_ITEM_TYPES) {
                    continue;
                }

                // İçerideki Yugg sayısı kadar iş ilerlemesi ekle (+Korhan verimi, +Ayin Coşkusu, +Derin Matkaplar)
                int workGain = activeInside;
                if (lord == DivineDemand.LORD_KORHAN) {
                    workGain += Math.max(1, activeInside / 2);
                }
                if (miracleActive) {
                    workGain += Math.max(1, activeInside / 2);
                }
                if (tunnelTooled != null) workGain += (tunnelTooled[flatIdx] + (int) (time & 1)) / 2; // Aletli madenci yarı kat hızlı
                if (deepDrills && (time % 20) < 7) {
                    workGain += activeInside;
                }
                if (game != null && game.ancientLoreCount > 0
                        && (time % 20) < Math.min(5, game.ancientLoreCount)) {
                    workGain += activeInside;
                }
                tunnelWorkProgress[flatIdx] += workGain;
                int oreCost = workTicksPerOreUnit(oreType, lord >= 0);
                if (tunnelWorkProgress[flatIdx] >= oreCost) {
                    int producedUnits = tunnelWorkProgress[flatIdx] / oreCost;
                    tunnelWorkProgress[flatIdx] %= oreCost;

                    internalReserves[m * MAX_ITEM_TYPES + oreType] += producedUnits;
                    totalReserveStored[m] += producedUnits;
                    if (game != null && producedUnits > 0) {
                        game.emit(WorldEvents.EVT_MINE_PRODUCE, worldX[m] + 0.5f, worldY[m] + 0.5f, oreType, producedUnits, m);
                    }
                }
            }
        }
    }

    /**
     * Maden Taşıyıcısı (JOB_MINE_HAULER) Yugg madenin kapısına geldiğinde iç rezervde birikmiş cevherden çeker.
     * En çok birikmiş olan cevher türünü önceliklendirir.
     *
     * @param maxAmount Yugg'un taşıma kapasitesi (örn. 10)
     * @param outItemType Çekilen cevherin türünü döndürmek için 1 elemanlı dizi (veya sadece getMostAbundantReserveType ile kullanılır)
     * @return Çekilen miktar.
     */
    public int withdrawReserve(int mineSlot, byte itemType, int maxAmount) {
        checkMineSlot(mineSlot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES || maxAmount <= 0) {
            return 0;
        }
        int idx = mineSlot * MAX_ITEM_TYPES + itemType;
        int current = internalReserves[idx];
        int taken = Math.min(current, maxAmount);
        if (taken <= 0) {
            return 0;
        }
        internalReserves[idx] -= taken;
        totalReserveStored[mineSlot] -= taken;
        return taken;
    }

    /**
     * Belirtilen madende şu an iç rezervde bulunan en yüksek miktarlı cevher türünü döner (Hiç yoksa RESOURCE_NONE).
     */
    public byte getMostAbundantReserveType(int mineSlot) {
        checkMineSlot(mineSlot);
        if (totalReserveStored[mineSlot] <= 0) {
            return RESOURCE_NONE;
        }
        byte bestType = RESOURCE_NONE;
        int bestAmt = 0;
        int baseIdx = mineSlot * MAX_ITEM_TYPES;
        for (byte res : MINE_ORE_PROGRESSION) {
            int amt = internalReserves[baseIdx + res];
            if (amt > bestAmt) {
                bestAmt = amt;
                bestType = res;
            }
        }
        return bestType;
    }

    /**
     * Verilen koordinata en yakın ve iç rezervinde taşınmayı bekleyen cevher bulunan Maden slotunu döner (Yoksa -1).
     */
    public int findNearestMineWithReserve(int fromWx, int fromWy) {
        return findNearestMineWithReserve(fromWx, fromWy, null);
    }

    int findNearestMineWithReserve(int fromWx, int fromWy, Game game) {
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int m = 0; m < mineCount; m++) {
            if (totalReserveStored[m] <= 0 || (game != null && game.nextOre(m) == RESOURCE_NONE)) {
                continue;
            }
            int dx = worldX[m] - fromWx;
            int dy = worldY[m] - fromWy;
            int distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestSlot = m;
            }
        }
        return bestSlot;
    }

    // --- YUGG ATAMA VE İÇERİ GİRME / ÇIKMA SAYAÇ METOTLARI (YuggColonyManager Tarafından Çağrılır) ---

    public boolean canAssignWorkerToTunnel(int mineSlot, int tunnelIdx) {
        if (mineSlot < 0 || mineSlot >= mineCount) {
            return false;
        }
        if (tunnelIdx < 0 || tunnelIdx >= unlockedTunnelCounts[mineSlot]) {
            return false;
        }
        int flatIdx = mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx;
        int maxWorkers = getMaxWorkersPerTunnelForLevel(levels[mineSlot]);
        return tunnelAssignedWorkers[flatIdx] < maxWorkers;
    }

    void onWorkerAssignedToTunnel(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        tunnelAssignedWorkers[mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx]++;
    }

    void onWorkerEnteredTunnel(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        tunnelInsideWorkers[mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx]++;
    }

    void onWorkerLeftTunnelTemporarily(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        int flatIdx = mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx;
        if (tunnelInsideWorkers[flatIdx] > 0) {
            tunnelInsideWorkers[flatIdx]--;
        }
    }

    void onWorkerUnassignedFromTunnel(int mineSlot, int tunnelIdx, boolean wasInside) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        int flatIdx = mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx;
        if (tunnelAssignedWorkers[flatIdx] > 0) {
            tunnelAssignedWorkers[flatIdx]--;
        }
        if (wasInside && tunnelInsideWorkers[flatIdx] > 0) {
            tunnelInsideWorkers[flatIdx]--;
        }
    }

    // --- SORGULAMA (GETTER) METOTLARI ---

    public int getMineCount() {
        return mineCount;
    }

    public int getMineSlotAt(int wx, int wy) {
        for (int m = 0; m < mineCount; m++) {
            if (Plot.covers(worldX[m], worldY[m], Plot.SIDE, Plot.SOUTH, wx, wy)) {
                return m;
            }
        }
        return -1;
    }

    public int getMineWorldX(int mineSlot) {
        checkMineSlot(mineSlot);
        return worldX[mineSlot];
    }

    public int getMineWorldY(int mineSlot) {
        checkMineSlot(mineSlot);
        return worldY[mineSlot];
    }

    public byte getMineLevel(int mineSlot) {
        checkMineSlot(mineSlot);
        return levels[mineSlot];
    }

    public int getUnlockedTunnelCount(int mineSlot) {
        checkMineSlot(mineSlot);
        return unlockedTunnelCounts[mineSlot];
    }

    public int getMaxTunnelCount(int mineSlot) {
        checkMineSlot(mineSlot);
        return getMaxTunnelsForLevel(levels[mineSlot]);
    }

    public int getMaxWorkersPerTunnel(int mineSlot) {
        checkMineSlot(mineSlot);
        return getMaxWorkersPerTunnelForLevel(levels[mineSlot]);
    }

    public byte getTunnelResource(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        return tunnelResourceTypes[mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx];
    }

    public int getTunnelAssignedWorkers(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        return tunnelAssignedWorkers[mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx];
    }

    public int getTunnelInsideWorkers(int mineSlot, int tunnelIdx) {
        checkMineAndTunnel(mineSlot, tunnelIdx);
        return tunnelInsideWorkers[mineSlot * MAX_TUNNELS_PER_MINE + tunnelIdx];
    }

    public int getTotalAssignedWorkersInMine(int mineSlot) {
        checkMineSlot(mineSlot);
        int sum = 0;
        int open = unlockedTunnelCounts[mineSlot];
        int base = mineSlot * MAX_TUNNELS_PER_MINE;
        for (int t = 0; t < open; t++) {
            sum += tunnelAssignedWorkers[base + t];
        }
        return sum;
    }

    public int getTotalInsideWorkersInMine(int mineSlot) {
        checkMineSlot(mineSlot);
        int sum = 0;
        int open = unlockedTunnelCounts[mineSlot];
        int base = mineSlot * MAX_TUNNELS_PER_MINE;
        for (int t = 0; t < open; t++) {
            sum += tunnelInsideWorkers[base + t];
        }
        return sum;
    }

    /** Yalnızca testler: rezerve hazır cevher koyar. */
    void addReserve(int mineSlot, byte itemType, int amount) {
        internalReserves[mineSlot * MAX_ITEM_TYPES + itemType] += amount;
        totalReserveStored[mineSlot] += amount;
    }

    public int getReserveAmount(int mineSlot, byte itemType) {
        checkMineSlot(mineSlot);
        if (itemType <= RESOURCE_NONE || itemType >= MAX_ITEM_TYPES) {
            return 0;
        }
        return internalReserves[mineSlot * MAX_ITEM_TYPES + itemType];
    }

    public int getTotalReserveInMine(int mineSlot) {
        checkMineSlot(mineSlot);
        return totalReserveStored[mineSlot];
    }

    private void checkMineSlot(int mineSlot) {
        if (mineSlot < 0 || mineSlot >= mineCount) {
            throw new IndexOutOfBoundsException("Gecersiz Maden slotu: " + mineSlot);
        }
    }

    private void checkMineAndTunnel(int mineSlot, int tunnelIdx) {
        checkMineSlot(mineSlot);
        if (tunnelIdx < 0 || tunnelIdx >= unlockedTunnelCounts[mineSlot]) {
            throw new IndexOutOfBoundsException("Gecersiz veya kilitli Tunel indeksi: " + tunnelIdx);
        }
    }
}
