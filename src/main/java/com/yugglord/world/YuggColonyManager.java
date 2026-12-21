package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Veri Odaklı (SoA / Zero-GC) Yugg İşçi, Toplama (Kaynak -> Depo), Maden İçinde Çalışma (Tünel Kazımı),
 * Maden Rezervi Taşıma (Maden -> Depo) ve Sunu Taşıma (Depo -> Sunak) Yöneticisi.
 *
 * Hiçbir tekil "Yugg" nesnesi oluşturmaz; tüm işçilerin konumu, görevi, durumu, çalıştığı maden/tünel
 * ve sırtında taşıdığı materyal bilgisi düz ilkel (primitive) dizilerde tutulur ve 20 TPS hızında güncellenir.
 */
public final class YuggColonyManager implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    public static final int MAX_YUGGS = 2048;
    public static final short CARRY_CAPACITY_PER_YUGG = 10;
    public static final short HARVEST_DURATION_TICKS = 10; // 20 TPS'de 0.5 saniye kazım süresi
    public static final float MOVE_SPEED_TILES_PER_TICK = 0.15f; // Saniyede 3 kare yürüme hızı

    // İşçi Durum Makinesi (State Machine) Sabitleri
    public static final byte STATE_IDLE_WANDER = 0;
    public static final byte STATE_WALK_TO_RESOURCE = 1;
    public static final byte STATE_HARVESTING = 2;
    public static final byte STATE_WALK_TO_STORAGE_DROP = 3;
    public static final byte STATE_WALK_TO_STORAGE_PICKUP = 4;
    public static final byte STATE_WALK_TO_ALTAR_OFFER = 5;
    public static final byte STATE_WALK_TO_MINE_ENTER = 6;   // Madene atanan Yugg maden kapısına yürüyor
    public static final byte STATE_INSIDE_MINE_WORKING = 7;  // Yugg madenin içine girdi (haritada görünmez) ve tünelde çalışıyor
    public static final byte STATE_WALK_TO_MINE_PICKUP = 8;  // Maden Taşıyıcısı madende biriken cevheri almaya gidiyor

    public static final byte CALM = 0, PANIC = 1, FIGHT = 2, MAD = 3;
    public final byte[] hunger = new byte[MAX_YUGGS], energy = new byte[MAX_YUGGS],
            obedience = new byte[MAX_YUGGS], fear = new byte[MAX_YUGGS],
            satisfaction = new byte[MAX_YUGGS], mood = new byte[MAX_YUGGS];
    public final boolean[] sleeping = new boolean[MAX_YUGGS], mounted = new boolean[MAX_YUGGS];
    public final boolean[] ridingBeetle = new boolean[MAX_YUGGS];
    private final int[] station = new int[MAX_YUGGS];
    private int nextStation;

    private static byte clamp(int v) { return (byte)Math.max(0, Math.min(100, v)); }

    // Swap-remove all components, including a miner's assignment and unfinished trips.
    private void remove(Game g, int i) {
        if (jobRoles[i] == JOB_MINE_WORKER)
            g.mines.onWorkerUnassignedFromTunnel(assignedMineSlot[i], assignedTunnelIdx[i], isYuggInsideMine(i));
        if (carriedItemAmount[i] > 0)
            g.store.depositNearest((int) tilePosX[i], (int) tilePosY[i], carriedItemType[i], carriedItemAmount[i]);
        jobCounts[jobRoles[i]]--;
        int last = --yuggCount;
        tilePosX[i] = tilePosX[last];
        tilePosY[i] = tilePosY[last];
        jobRoles[i] = jobRoles[last];
        states[i] = states[last];
        targetTileX[i] = targetTileX[last];
        targetTileY[i] = targetTileY[last];
        targetStorageSlot[i] = targetStorageSlot[last];
        assignedMineSlot[i] = assignedMineSlot[last];
        assignedTunnelIdx[i] = assignedTunnelIdx[last];
        carriedItemType[i] = carriedItemType[last];
        carriedItemAmount[i] = carriedItemAmount[last];
        timerTicks[i] = timerTicks[last];
        station[i] = station[last];
        hunger[i] = hunger[last];
        energy[i] = energy[last];
        obedience[i] = obedience[last];
        fear[i] = fear[last];
        satisfaction[i] = satisfaction[last];
        mood[i] = mood[last];
        sleeping[i] = sleeping[last];
        mounted[i] = mounted[last];
        ridingBeetle[i] = ridingBeetle[last];
    }

    boolean sacrifice(Game g) {
        for (int i = yuggCount-1; i >= 0; i--) {
            if (jobRoles[i] == JOB_IDLE && carriedItemAmount[i] == 0) {
                remove(g, i);
                return true;
            }
        }
        return false;
    }

    void needs(Game g) {
        int loyalty = 0;
        g.danger = 0;
        int faith = Math.min(10, g.sites.count[Sites.SHRINE] * 5);
        for (int i = yuggCount-1; i >= 0; i--) {
            boolean housed = i < g.beds();
            int wx = (int) tilePosX[i], wy = (int) tilePosY[i];
            hunger[i] = clamp(hunger[i] + 1);
            if (hunger[i] >= 60 && (g.store.withdrawNearest(wx, wy, ITEM_MEAT, 1) > 0
                    || g.store.withdrawNearest(wx, wy, RESOURCE_WILD_MUSHROOM, 1) > 0)) hunger[i] = 0;
            energy[i] = clamp(energy[i] + (sleeping[i] ? (housed ? 14 : 4) : jobRoles[i] == JOB_IDLE ? 2 : -1));
            if (energy[i] < 10) sleeping[i] = true;
            if (energy[i] >= 90) sleeping[i] = false;
            fear[i] = clamp(fear[i] + (hunger[i] > 70 ? 5 : -3) + (housed ? 0 : 2) - faith);
            if (fear[i] >= 45 && g.store.withdrawNearest(wx, wy, ITEM_SALVE, 1) > 0) {
                fear[i] = 0;
                energy[i] = 100;
            }
            satisfaction[i] = clamp(100 - hunger[i]/2 - (100-energy[i])/4 - (housed ? 0 : 30));
            obedience[i] = clamp(30 + satisfaction[i]*7/10 - fear[i]*2/3 + faith*3);
            mood[i] = obedience[i] >= 40 ? CALM : obedience[i] >= 25 ? PANIC : obedience[i] >= 10 ? FIGHT : MAD;
            if (mood[i] == FIGHT && yuggCount > 1) {
                int victim = (i+1)%yuggCount;
                energy[victim] = clamp(energy[victim]-12);
                g.raids++;
            }
            if (mood[i] == MAD && g.time % 200 == 0 && yuggCount > 3 && g.rng.nextInt(5) == 0) {
                remove(g, i);
                g.fled++;
                continue;
            }
            if (mood[i] != CALM) g.danger++;
            loyalty += obedience[i];
        }
        g.obedience = loyalty / Math.max(1, yuggCount);
    }

    void updateGame(Game g) {
        int animals = g.fauna.mounts;
        for (int i = 0; i < yuggCount; i++) {
            mounted[i] = animals > 0 && (jobRoles[i] == JOB_MINE_HAULER || jobRoles[i] >= 1 && jobRoles[i] <= 4);
            ridingBeetle[i] = mounted[i] && animals <= g.fauna.beetles;
            if (mounted[i]) animals--;
        }
        update(g.world, g.store, g.mines, g.time, g);
    }

    private short capacity(int i, Game g) {
        return (short)(CARRY_CAPACITY_PER_YUGG * (mounted[i] ? 3 : 1) * (g != null && g.demand.level() >= 5 ? 2 : 1));
    }

    private void craft(Game g, int i) {
        Sites s = g.sites;
        if (station[i] < 0) {
            for (int j = 0; j < s.size; j++) {
                int b = nextStation % s.size;
                nextStation = (b + 1) % s.size;
                byte input = Sites.input(s.type[b]);
                if (s.paused[b] || !Sites.works(s.type[b]) || s.slag[b] >= Sites.SLAG_LIMIT) continue;
                if (g.store.getTotalStoredAcrossAll(s.product[b]) >= g.stockLimit(s.product[b])) continue;
                if (input == RESOURCE_NONE ? g.store.getTotalRemainingSpaceAcrossAll() < 1 : !g.store.hasEnoughAcrossAll(input, 4)) continue;
                station[i] = b;
                timerTicks[i] = 40;
                break;
            }
            if (station[i] < 0) return;
        }
        int b = station[i];
        if (b >= s.size || s.paused[b] || s.slag[b] >= Sites.SLAG_LIMIT) {
            station[i] = -1;
            return;
        }
        byte input = Sites.input(s.type[b]);
        if (input != RESOURCE_NONE && (carriedItemType[i] != input || carriedItemAmount[i] < 4)) {
            if (carriedItemAmount[i] > 0 && carriedItemType[i] != input) {
                station[i] = -1;
                return;
            }
            int needed = 4 - carriedItemAmount[i];
            int slot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], input);
            if (slot < 0) {
                station[i] = -1;
                return;
            }
            targetStorageSlot[i] = slot;
            targetTileX[i] = g.store.getStorageWorldX(slot);
            targetTileY[i] = g.store.getStorageWorldY(slot);
            states[i] = STATE_WALK_TO_STORAGE_PICKUP;
            if (moveTowardsTarget(i)) {
                int taken = g.store.withdraw(slot, input, needed);
                if (taken <= 0) {
                    if (carriedItemAmount[i] == 0) station[i] = -1;
                    return;
                }
                carriedItemType[i] = input;
                carriedItemAmount[i] += (short) taken;
            }
            return;
        }
        targetTileX[i] = s.x[b];
        targetTileY[i] = s.y[b];
        if (moveTowardsTarget(i) && --timerTicks[i] <= 0) {
            carriedItemType[i] = s.product[b];
            carriedItemAmount[i] = (short)(s.type[b] == Sites.FARM ? (g.demand.level() >= 4 ? 12 : 6) : 2);
            if (s.type[b] == Sites.FOUNDRY) s.slag[b]++;
            station[i] = -1;
            states[i] = STATE_WALK_TO_STORAGE_DROP;
        }
    }

    void onSiteDemolished(int removedIdx, int lastIdx) {
        for (int i = 0; i < yuggCount; i++) {
            if (station[i] == removedIdx) {
                station[i] = -1;
                if (carriedItemAmount[i] == 0) states[i] = STATE_IDLE_WANDER;
            } else if (station[i] == lastIdx) {
                station[i] = removedIdx;
            }
        }
    }

    void onStorageDemolished(int removedSlot, int lastSlot) {
        for (int i = 0; i < yuggCount; i++) {
            if (targetStorageSlot[i] == removedSlot) {
                targetStorageSlot[i] = -1;
                if (states[i] == STATE_WALK_TO_STORAGE_PICKUP) {
                    states[i] = STATE_IDLE_WANDER;
                }
            } else if (targetStorageSlot[i] == lastSlot) {
                targetStorageSlot[i] = removedSlot;
            }
        }
    }

    void onMineDemolished(MineManager mineManager, int removedSlot, int lastSlot) {
        int wx = mineManager.getMineWorldX(removedSlot);
        int wy = mineManager.getMineWorldY(removedSlot);
        for (int i = 0; i < yuggCount; i++) {
            if (jobRoles[i] == JOB_MINE_WORKER && assignedMineSlot[i] == removedSlot) {
                if (states[i] == STATE_INSIDE_MINE_WORKING) {
                    tilePosX[i] = wx + 0.5f;
                    tilePosY[i] = wy + 0.8f;
                }
                jobCounts[JOB_MINE_WORKER]--;
                jobRoles[i] = JOB_IDLE;
                jobCounts[JOB_IDLE]++;
                assignedMineSlot[i] = -1;
                assignedTunnelIdx[i] = -1;
                states[i] = STATE_IDLE_WANDER;
                timerTicks[i] = 0;
            } else if (jobRoles[i] == JOB_MINE_WORKER && assignedMineSlot[i] == lastSlot) {
                assignedMineSlot[i] = removedSlot;
            } else if (jobRoles[i] == JOB_MINE_HAULER && states[i] == STATE_WALK_TO_MINE_PICKUP
                    && targetTileX[i] == wx && targetTileY[i] == wy) {
                states[i] = STATE_IDLE_WANDER;
            }
        }
    }

    private int unclaimed(DivineDemand demand, byte item) {
        int left = demand.remaining(item);
        for (int j = 0; j < yuggCount && left > 0; j++)
            if (jobRoles[j] == JOB_HAUL_TO_ALTAR && carriedItemType[j] == item) left -= carriedItemAmount[j];
        return Math.max(0, left);
    }

    private int yuggCount = 0;

    // --- STRUCTURE OF ARRAYS (SoA) İLKEL DİZİLER ---
    private final float[] tilePosX = new float[MAX_YUGGS];
    private final float[] tilePosY = new float[MAX_YUGGS];
    private final byte[] jobRoles = new byte[MAX_YUGGS];
    private final byte[] states = new byte[MAX_YUGGS];
    private final int[] targetTileX = new int[MAX_YUGGS];
    private final int[] targetTileY = new int[MAX_YUGGS];
    private final int[] targetStorageSlot = new int[MAX_YUGGS];
    private final int[] assignedMineSlot = new int[MAX_YUGGS];
    private final int[] assignedTunnelIdx = new int[MAX_YUGGS];
    private final byte[] carriedItemType = new byte[MAX_YUGGS];
    private final short[] carriedItemAmount = new short[MAX_YUGGS];
    private final short[] timerTicks = new short[MAX_YUGGS];

    // Her rolde çalışan Yugg sayısı (Yönetim paneli için O(1) erişim)
    private final int[] jobCounts = new int[TOTAL_JOB_TYPES];

    // Yönetim panelinden seçilen: Depodan -> Sunağa taşınacak aktif kaynak türü
    private byte selectedAltarHaulResource = RESOURCE_COPPER;

    /**
     * Haritaya yeni bir Yugg işçisi ekler.
     *
     * @return Eklenen Yugg'un dizi indeksi (0..yuggCount-1)
     */
    public int spawnYugg(float startTileX, float startTileY, byte initialJob) {
        if (yuggCount >= MAX_YUGGS) {
            throw new IllegalStateException("Maksimum Yugg sinirina ulasildi: " + MAX_YUGGS);
        }
        if (initialJob < 0 || initialJob >= TOTAL_JOB_TYPES || initialJob == JOB_MINE_WORKER) {
            initialJob = JOB_IDLE;
        }
        int id = yuggCount++;
        tilePosX[id] = startTileX;
        tilePosY[id] = startTileY;
        jobRoles[id] = initialJob;
        states[id] = STATE_IDLE_WANDER;
        targetTileX[id] = (int) startTileX;
        targetTileY[id] = (int) startTileY;
        targetStorageSlot[id] = -1;
        assignedMineSlot[id] = -1;
        assignedTunnelIdx[id] = -1;
        carriedItemType[id] = RESOURCE_NONE;
        carriedItemAmount[id] = 0;
        timerTicks[id] = (short) ((id * 17) & 31);
        hunger[id] = mood[id] = fear[id] = 0;
        energy[id] = satisfaction[id] = obedience[id] = 100;
        sleeping[id] = mounted[id] = false;
        station[id] = -1;
        jobCounts[initialJob]++;
        return id;
    }

    /**
     * Yönetim Panelinden (+) butonuna basıldığında:
     * Boşta (JOB_IDLE) olan 1 Yugg'u belirtilen toplama veya taşıma görevine atar.
     * (Maden tüneli işçileri için assignIdleWorkerToMineTunnel kullanılır).
     *
     * @return Boşta işçi bulunup atandıysa true, boşta işçi yoksa false.
     */
    public boolean assignIdleWorkerToJob(byte newJob) {
        if (newJob <= JOB_IDLE || newJob >= TOTAL_JOB_TYPES || newJob == JOB_MINE_WORKER || jobCounts[JOB_IDLE] <= 0) {
            return false;
        }
        for (int i = 0; i < yuggCount; i++) {
            if (jobRoles[i] == JOB_IDLE) {
                jobCounts[JOB_IDLE]--;
                jobRoles[i] = newJob;
                jobCounts[newJob]++;
                states[i] = STATE_IDLE_WANDER;
                timerTicks[i] = 0;
                return true;
            }
        }
        return false;
    }

    /**
     * Yönetim Panelinden (-) butonuna basıldığında:
     * Belirtilen görevde çalışan 1 Yugg'u görevden alıp Boşta (JOB_IDLE) durumuna geçirir.
     *
     * @return Görevden alınan işçi varsa true, o görevde kimse yoksa false.
     */
    public boolean unassignWorkerFromJob(byte currentJob) {
        if (currentJob <= JOB_IDLE || currentJob >= TOTAL_JOB_TYPES || currentJob == JOB_MINE_WORKER || jobCounts[currentJob] <= 0) {
            return false;
        }
        for (int i = yuggCount - 1; i >= 0; i--) {
            if (jobRoles[i] == currentJob) {
                station[i] = -1;
                jobCounts[currentJob]--;
                jobRoles[i] = JOB_IDLE;
                jobCounts[JOB_IDLE]++;
                states[i] = STATE_IDLE_WANDER;
                timerTicks[i] = 0;
                return true;
            }
        }
        return false;
    }

    /**
     * Maden Yönetim Panelinden bir tünelin (+) butonuna basıldığında:
     * Boşta (JOB_IDLE) olan ve o madene en yakın Yugg'u seçilen madenin seçilen tüneline atar.
     * Yugg önce yürüyerek madenin kapısına gider (STATE_WALK_TO_MINE_ENTER), kapıya ulaştığında
     * madenin içine girer (STATE_INSIDE_MINE_WORKING), haritadan kaybolur ve tünelde üretime başlar.
     *
     * @return Atama başarılıysa true, boşta Yugg yoksa veya tünel kapasitesi (5 * Seviye) doluysa false.
     */
    public boolean assignIdleWorkerToMineTunnel(MineManager mineManager, int mineSlot, int tunnelIdx) {
        if (mineManager == null || jobCounts[JOB_IDLE] <= 0) {
            return false;
        }
        if (!mineManager.canAssignWorkerToTunnel(mineSlot, tunnelIdx)) {
            return false;
        }

        int mineWx = mineManager.getMineWorldX(mineSlot);
        int mineWy = mineManager.getMineWorldY(mineSlot);

        // Madene en yakın boşta (JOB_IDLE) Yugg'u seç
        int bestYugg = -1;
        float bestDistSq = Float.MAX_VALUE;
        for (int i = 0; i < yuggCount; i++) {
            if (jobRoles[i] == JOB_IDLE) {
                float dx = tilePosX[i] - (mineWx + 0.5f);
                float dy = tilePosY[i] - (mineWy + 0.5f);
                float distSq = dx * dx + dy * dy;
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    bestYugg = i;
                }
            }
        }

        if (bestYugg < 0) {
            return false;
        }

        jobCounts[JOB_IDLE]--;
        jobRoles[bestYugg] = JOB_MINE_WORKER;
        jobCounts[JOB_MINE_WORKER]++;

        assignedMineSlot[bestYugg] = mineSlot;
        assignedTunnelIdx[bestYugg] = tunnelIdx;
        targetTileX[bestYugg] = mineWx;
        targetTileY[bestYugg] = mineWy;
        states[bestYugg] = STATE_WALK_TO_MINE_ENTER;
        timerTicks[bestYugg] = 0;

        mineManager.onWorkerAssignedToTunnel(mineSlot, tunnelIdx);
        return true;
    }

    /**
     * Maden Yönetim Panelinden bir tünelin (-) butonuna basıldığında:
     * O tünelde çalışan (veya o tünele yürümekte olan) 1 Yugg'u görevden çıkarır.
     * Eğer Yugg madenin içindeyse madenin kapısından haritaya geri çıkar (görünür olur) ve JOB_IDLE durumuna geçer.
     */
    public boolean unassignWorkerFromMineTunnel(MineManager mineManager, int mineSlot, int tunnelIdx) {
        if (mineManager == null || jobCounts[JOB_MINE_WORKER] <= 0) {
            return false;
        }
        if (mineSlot < 0 || mineSlot >= mineManager.getMineCount()) {
            return false;
        }
        if (tunnelIdx < 0 || tunnelIdx >= mineManager.getUnlockedTunnelCount(mineSlot)) {
            return false;
        }
        if (mineManager.getTunnelAssignedWorkers(mineSlot, tunnelIdx) <= 0) {
            return false;
        }

        // Önce henüz yolda olan (içeri girmemiş) bir Yugg varsa onu iptal et, yoksa içeride çalışanı dışarı çıkar
        int chosenYugg = -1;
        for (int i = yuggCount - 1; i >= 0; i--) {
            if (jobRoles[i] == JOB_MINE_WORKER
                    && assignedMineSlot[i] == mineSlot
                    && assignedTunnelIdx[i] == tunnelIdx) {
                chosenYugg = i;
                if (states[i] == STATE_WALK_TO_MINE_ENTER) {
                    break; // Yoldakini öncelikli iptal et
                }
            }
        }

        if (chosenYugg < 0) {
            return false;
        }

        boolean wasInside = (states[chosenYugg] == STATE_INSIDE_MINE_WORKING);
        mineManager.onWorkerUnassignedFromTunnel(mineSlot, tunnelIdx, wasInside);

        if (wasInside) {
            // Maden kapısından haritaya geri çıkar
            tilePosX[chosenYugg] = mineManager.getMineWorldX(mineSlot) + 0.5f;
            tilePosY[chosenYugg] = mineManager.getMineWorldY(mineSlot) + 0.8f;
        }

        jobCounts[JOB_MINE_WORKER]--;
        jobRoles[chosenYugg] = JOB_IDLE;
        jobCounts[JOB_IDLE]++;
        assignedMineSlot[chosenYugg] = -1;
        assignedTunnelIdx[chosenYugg] = -1;
        states[chosenYugg] = STATE_IDLE_WANDER;
        timerTicks[chosenYugg] = 0;
        return true;
    }

    /**
     * Geriye dönük uyumluluk için (MineManager olmadan çağrılan testler için).
     */
    public void updateTick(WorldGrid world, StorageManager storageManager, long currentTick) {
        updateTick(world, storageManager, null, currentTick);
    }

    /**
     * 20 TPS Simülasyon Güncellemesi:
     * Tüm Yugg'ların yüzey toplama (Kaynak -> Depo), maden içi çalışma (Maden Tüneli),
     * maden rezervi taşıma (Maden -> Depo) ve sunu taşıma (Depo -> Sunak) görevlerini ilerletir.
     */
    public void updateTick(WorldGrid world, StorageManager storageManager, MineManager mineManager, long currentTick) {
        update(world, storageManager, mineManager, currentTick, null);
    }

    private void update(WorldGrid world, StorageManager storageManager, MineManager mineManager, long currentTick, Game game) {
        CentralAltar altar = world.getCentralAltar();

        for (int i = 0; i < yuggCount; i++) {
            byte role = jobRoles[i];
            if (game != null) {
                if (sleeping[i] || mood[i] >= FIGHT || (mood[i] == PANIC && (currentTick & 1) == 0)) continue;
                if (role == JOB_CRAFTER && (station[i] >= 0 || carriedItemAmount[i] == 0)) {
                    craft(game, i);
                    continue;
                }
                if (role == JOB_DRIVER && carriedItemAmount[i] == 0) continue;
            }

            // 1) Eğer Yugg Maden İşçisi (JOB_MINE_WORKER) ise ve sırtında yük yoksa:
            if (role == JOB_MINE_WORKER && carriedItemAmount[i] <= 0) {
                updateMineWorker(i, mineManager, altar, currentTick);
                continue;
            }

            // 2) Eğer Yugg'un sırtında yük varsa ve görevi Sunak Taşıyıcısı DEĞİLSE -> Önce Depoya bırakmalı
            if (carriedItemAmount[i] > 0 && (role != JOB_HAUL_TO_ALTAR || (game != null && game.demand.remaining(carriedItemType[i]) == 0))) {
                int storageSlot = storageManager.findNearestStorageWithSpace((int) tilePosX[i], (int) tilePosY[i]);
                if (storageSlot >= 0) {
                    targetStorageSlot[i] = storageSlot;
                    targetTileX[i] = storageManager.getStorageWorldX(storageSlot);
                    targetTileY[i] = storageManager.getStorageWorldY(storageSlot);
                    states[i] = STATE_WALK_TO_STORAGE_DROP;

                    if (moveTowardsTarget(i)) {
                        int stored = storageManager.deposit(storageSlot, carriedItemType[i], carriedItemAmount[i]);
                        carriedItemAmount[i] -= (short) stored;
                        if (carriedItemAmount[i] <= 0) {
                            carriedItemAmount[i] = 0;
                            carriedItemType[i] = RESOURCE_NONE;
                            states[i] = (role == JOB_MINE_WORKER) ? STATE_WALK_TO_MINE_ENTER : STATE_IDLE_WANDER;
                        }
                    }
                }
                continue;
            }

            // 3) Görev Rolüne Göre Durum Makinesi
            if (role == JOB_IDLE) {
                updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            } else if (role >= JOB_GATHER_COPPER && role <= JOB_GATHER_MUSHROOM) {
                byte desiredResource = jobToResourceType(role);
                if (game != null && storageManager.getTotalStoredAcrossAll(desiredResource) >= game.stockLimit(desiredResource)) continue;
                updateGatherer(i, desiredResource, world, storageManager, altar, currentTick, game);
            } else if (role == JOB_MINE_HAULER) {
                updateMineHauler(i, storageManager, mineManager, altar, currentTick, game);
            } else if (role == JOB_HAUL_TO_ALTAR) {
                updateAltarHauler(i, world, storageManager, altar, currentTick, game);
            }
        }
    }

    /**
     * Maden Tüneli İşçisi (JOB_MINE_WORKER):
     * - STATE_WALK_TO_MINE_ENTER: Madenin kapısına doğru yürür. Kapıya vardığı anda madenin içine girer
     *   (STATE_INSIDE_MINE_WORKING), haritada görünmez olur ve MineManager içindeki aktif çalışan sayısını artırır.
     * - STATE_INSIDE_MINE_WORKING: Madenin içindedir, haritada çizilmez; üretimi MineManager.updateTick() ilerletir.
     */
    private void updateMineWorker(int i, MineManager mineManager, CentralAltar altar, long currentTick) {
        if (mineManager == null || assignedMineSlot[i] < 0 || assignedMineSlot[i] >= mineManager.getMineCount()) {
            updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            return;
        }
        if (states[i] == STATE_INSIDE_MINE_WORKING) {
            // Madenin içinde tünelde çalışıyor (haritada görünmez)
            return;
        }

        int mSlot = assignedMineSlot[i];
        targetTileX[i] = mineManager.getMineWorldX(mSlot);
        targetTileY[i] = mineManager.getMineWorldY(mSlot);
        states[i] = STATE_WALK_TO_MINE_ENTER;

        if (moveTowardsTarget(i)) {
            states[i] = STATE_INSIDE_MINE_WORKING;
            mineManager.onWorkerEnteredTunnel(mSlot, assignedTunnelIdx[i]);
        }
    }

    /**
     * Maden Taşıyıcısı (JOB_MINE_HAULER - Maden -> Depo):
     * İç rezervinde cevher birikmiş en yakın Madene yürür, kapıdan cevheri sırtına alır (maks 10 birim)
     * ve en yakın boş yeri olan Depoya taşır.
     */
    private void updateMineHauler(int i, StorageManager storageManager, MineManager mineManager,
                                  CentralAltar altar, long currentTick, Game game) {
        if (mineManager == null || storageManager.findNearestStorageWithSpace((int) tilePosX[i], (int) tilePosY[i]) < 0) {
            updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            return;
        }

        int mineSlot = mineManager.findNearestMineWithReserve((int) tilePosX[i], (int) tilePosY[i], game);
        if (mineSlot >= 0) {
            states[i] = STATE_WALK_TO_MINE_PICKUP;
            targetTileX[i] = mineManager.getMineWorldX(mineSlot);
            targetTileY[i] = mineManager.getMineWorldY(mineSlot);
            if (moveTowardsTarget(i)) {
                byte abundantType = game == null ? mineManager.getMostAbundantReserveType(mineSlot) : game.nextOre(mineSlot);
                if (abundantType != RESOURCE_NONE) {
                    int taken = mineManager.withdrawReserve(mineSlot, abundantType, capacity(i, game));
                    if (taken > 0) {
                        carriedItemType[i] = abundantType;
                        carriedItemAmount[i] = (short) taken;
                        states[i] = STATE_WALK_TO_STORAGE_DROP;
                        return;
                    }
                }
                states[i] = STATE_IDLE_WANDER;
            }
        } else {
            updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
        }
    }

    private void updateGatherer(int i, byte desiredResource, WorldGrid world,
                                StorageManager storageManager, CentralAltar altar, long currentTick, Game game) {
        byte st = states[i];

        if (st == STATE_WALK_TO_RESOURCE) {
            if (world.getSurfaceResourceTypeAt(targetTileX[i], targetTileY[i]) != desiredResource) {
                states[i] = STATE_IDLE_WANDER;
                return;
            }
            if (moveTowardsTarget(i)) {
                states[i] = STATE_HARVESTING;
                timerTicks[i] = HARVEST_DURATION_TICKS;
            }
        } else if (st == STATE_HARVESTING) {
            if (world.getSurfaceResourceTypeAt(targetTileX[i], targetTileY[i]) != desiredResource) {
                states[i] = STATE_IDLE_WANDER;
                return;
            }
            if (timerTicks[i] > 0) {
                timerTicks[i]--;
            } else {
                int cx = WorldGrid.toChunkCoord(targetTileX[i]);
                int cy = WorldGrid.toChunkCoord(targetTileY[i]);
                int lx = WorldGrid.toLocalCoord(targetTileX[i]);
                int ly = WorldGrid.toLocalCoord(targetTileY[i]);
                Chunk chunk = world.getChunk(cx, cy);
                if (chunk != null) {
                    short mined = chunk.mineSurfaceResource(lx, ly, capacity(i, game));
                    if (mined > 0) {
                        carriedItemType[i] = desiredResource;
                        carriedItemAmount[i] = mined;
                        states[i] = STATE_WALK_TO_STORAGE_DROP;
                        return;
                    }
                }
                states[i] = STATE_IDLE_WANDER;
            }
        } else {
            int storageSlot = storageManager.findNearestStorageWithSpace((int) tilePosX[i], (int) tilePosY[i]);
            if (storageSlot >= 0 && findNearestSurfaceResource(i, desiredResource, world)) {
                states[i] = STATE_WALK_TO_RESOURCE;
            } else {
                updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            }
        }
    }

    private void updateAltarHauler(int i, WorldGrid world, StorageManager storageManager,
                                   CentralAltar altar, long currentTick, Game game) {
        if (carriedItemAmount[i] > 0) {
            states[i] = STATE_WALK_TO_ALTAR_OFFER;
            targetTileX[i] = altar.worldX;
            targetTileY[i] = altar.worldY;
            if (moveTowardsTarget(i)) {
                int offered = game == null ? carriedItemAmount[i] : Math.min(game.demand.remaining(carriedItemType[i]), carriedItemAmount[i]);
                altar.offerMaterial(carriedItemType[i], offered);
                carriedItemAmount[i] -= (short) offered;
                if (carriedItemAmount[i] > 0) return;
                carriedItemType[i] = RESOURCE_NONE;
                states[i] = STATE_IDLE_WANDER;
            }
            return;
        }

        byte chosen = selectedAltarHaulResource;
        int limit = capacity(i, game);
        if (game != null) {
            chosen = RESOURCE_NONE;
            for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
                if (game.demand.remaining(k) > 0 && storageManager.getTotalStoredAcrossAll(k) > 0) {
                    int left = unclaimed(game.demand,k);
                    if (left > 0) { chosen = k; limit = Math.min(limit,left); break; }
                }
            }
            if (chosen == RESOURCE_NONE) return;
        }
        int slot = storageManager.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], chosen);
        if (slot >= 0) {
            states[i] = STATE_WALK_TO_STORAGE_PICKUP;
            targetStorageSlot[i] = slot;
            targetTileX[i] = storageManager.getStorageWorldX(slot);
            targetTileY[i] = storageManager.getStorageWorldY(slot);
            if (moveTowardsTarget(i)) {
                int taken = storageManager.withdraw(slot, chosen, limit);
                if (taken > 0) {
                    carriedItemType[i] = chosen;
                    carriedItemAmount[i] = (short) taken;
                    states[i] = STATE_WALK_TO_ALTAR_OFFER;
                    targetTileX[i] = altar.worldX;
                    targetTileY[i] = altar.worldY;
                } else {
                    states[i] = STATE_IDLE_WANDER;
                }
            }
        } else {
            updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
        }
    }

    private void updateIdleWander(int i, int centerX, int centerY, long currentTick) {
        states[i] = STATE_IDLE_WANDER;
        if (timerTicks[i] > 0) {
            timerTicks[i]--;
            moveTowardsTarget(i);
            return;
        }
        int hash = (int) ((i * 31L + currentTick * 13L) & 0x7FFFFFFF);
        int offsetX = (hash % 11) - 5;
        int offsetY = ((hash / 11) % 9) - 4;
        targetTileX[i] = centerX + offsetX;
        targetTileY[i] = centerY + offsetY;
        timerTicks[i] = (short) (25 + (hash % 30));
    }

    private boolean findNearestSurfaceResource(int yuggIdx, byte resourceType, WorldGrid world) {
        int fromX = (int) tilePosX[yuggIdx];
        int fromY = (int) tilePosY[yuggIdx];
        int bestWx = -1;
        int bestWy = -1;
        int bestDistSq = Integer.MAX_VALUE;

        int tieBreaker = yuggIdx & 7;

        for (Chunk chunk : world.loadedSlots()) {
                if (chunk == null) continue;
                int cx = chunk.chunkX, cy = chunk.chunkY;
                for (int ly = 0; ly < CHUNK_SIZE; ly++) {
                    for (int lx = 0; lx < CHUNK_SIZE; lx++) {
                        if (chunk.getSurfaceResourceType(lx, ly) == resourceType) {
                            int wx = (cx << CHUNK_SHIFT) | lx;
                            int wy = (cy << CHUNK_SHIFT) | ly;
                            int dx = wx - fromX;
                            int dy = wy - fromY;
                            int distSq = dx * dx + dy * dy + (((wx + wy + tieBreaker) & 3));
                            if (distSq < bestDistSq) {
                                bestDistSq = distSq;
                                bestWx = wx;
                                bestWy = wy;
                            }
                        }
                    }
                }
        }

        if (bestDistSq != Integer.MAX_VALUE) {
            targetTileX[yuggIdx] = bestWx;
            targetTileY[yuggIdx] = bestWy;
            return true;
        }
        return false;
    }

    private boolean moveTowardsTarget(int i) {
        float destX = targetTileX[i] + 0.5f;
        float destY = targetTileY[i] + 0.5f;
        float dx = destX - tilePosX[i];
        float dy = destY - tilePosY[i];
        float distSq = dx * dx + dy * dy;

        if (distSq <= MOVE_SPEED_TILES_PER_TICK * MOVE_SPEED_TILES_PER_TICK) {
            tilePosX[i] = destX;
            tilePosY[i] = destY;
            return true;
        }
        float dist = (float) Math.sqrt(distSq);
        tilePosX[i] += (dx / dist) * MOVE_SPEED_TILES_PER_TICK;
        tilePosY[i] += (dy / dist) * MOVE_SPEED_TILES_PER_TICK;
        return false;
    }

    public static byte jobToResourceType(byte jobRole) {
        return switch (jobRole) {
            case JOB_GATHER_COPPER -> RESOURCE_COPPER;
            case JOB_GATHER_MARBLE -> RESOURCE_MARBLE;
            case JOB_GATHER_BASALT -> RESOURCE_BASALT;
            case JOB_GATHER_MUSHROOM -> RESOURCE_WILD_MUSHROOM;
            default -> RESOURCE_NONE;
        };
    }

    /**
     * Belirtilen Yugg şu an madenin içinde çalışıyor mu?
     * (Madenin içindeyse harita üzerinde çizilmez / görünmez olur).
     */
    public boolean isYuggInsideMine(int id) {
        return states[id] == STATE_INSIDE_MINE_WORKING;
    }

    public int getYuggCount() {
        return yuggCount;
    }

    public int getJobCount(byte jobRole) {
        if (jobRole < 0 || jobRole >= TOTAL_JOB_TYPES) {
            return 0;
        }
        return jobCounts[jobRole];
    }

    public float getTilePosX(int id) {
        return tilePosX[id];
    }

    public float getTilePosY(int id) {
        return tilePosY[id];
    }

    public byte getJobRole(int id) {
        return jobRoles[id];
    }

    public byte getState(int id) {
        return states[id];
    }

    public int getAssignedMineSlot(int id) {
        return assignedMineSlot[id];
    }

    public int getAssignedTunnelIdx(int id) {
        return assignedTunnelIdx[id];
    }

    public byte getCarriedItemType(int id) {
        return carriedItemType[id];
    }

    public short getCarriedItemAmount(int id) {
        return carriedItemAmount[id];
    }

    public byte getSelectedAltarHaulResource() {
        return selectedAltarHaulResource;
    }

    public void setSelectedAltarHaulResource(byte resourceType) {
        if (resourceType > RESOURCE_NONE && resourceType < MAX_ITEM_TYPES) {
            this.selectedAltarHaulResource = resourceType;
        }
    }
}
