package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Veri Odaklı (SoA / Zero-GC) Yugg İşçi, Toplama (Kaynak -> Depo), Maden İçinde Çalışma (Tünel Kazımı),
 * Maden Rezervi Taşıma (Maden -> Depo) ve Sunu Taşıma (Depo -> Sunak) Yöneticisi.
 *
 * Hiçbir tekil "Yugg" nesnesi oluşturmaz; tüm işçilerin konumu, görevi, durumu, çalıştığı maden/tünel
 * ve sırtında taşıdığı materyal bilgisi düz ilkel (primitive) dizilerde tutulur ve 20 TPS hızında güncellenir.
 */
public final class YuggColonyManager {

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
        CentralAltar altar = world.getCentralAltar();

        for (int i = 0; i < yuggCount; i++) {
            byte role = jobRoles[i];

            // 1) Eğer Yugg Maden İşçisi (JOB_MINE_WORKER) ise ve sırtında yük yoksa:
            if (role == JOB_MINE_WORKER && carriedItemAmount[i] <= 0) {
                updateMineWorker(i, mineManager, altar, currentTick);
                continue;
            }

            // 2) Eğer Yugg'un sırtında yük varsa ve görevi Sunak Taşıyıcısı DEĞİLSE -> Önce Depoya bırakmalı
            if (carriedItemAmount[i] > 0 && role != JOB_HAUL_TO_ALTAR) {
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
                    continue;
                }
            }

            // 3) Görev Rolüne Göre Durum Makinesi
            if (role == JOB_IDLE) {
                updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            } else if (role >= JOB_GATHER_COPPER && role <= JOB_GATHER_MUSHROOM) {
                byte desiredResource = jobToResourceType(role);
                updateGatherer(i, desiredResource, world, storageManager, altar, currentTick);
            } else if (role == JOB_MINE_HAULER) {
                updateMineHauler(i, storageManager, mineManager, altar, currentTick);
            } else if (role == JOB_HAUL_TO_ALTAR) {
                updateAltarHauler(i, world, storageManager, altar, currentTick);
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
                                  CentralAltar altar, long currentTick) {
        if (mineManager == null || storageManager.findNearestStorageWithSpace((int) tilePosX[i], (int) tilePosY[i]) < 0) {
            updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            return;
        }

        int mineSlot = mineManager.findNearestMineWithReserve((int) tilePosX[i], (int) tilePosY[i]);
        if (mineSlot >= 0) {
            states[i] = STATE_WALK_TO_MINE_PICKUP;
            targetTileX[i] = mineManager.getMineWorldX(mineSlot);
            targetTileY[i] = mineManager.getMineWorldY(mineSlot);
            if (moveTowardsTarget(i)) {
                byte abundantType = mineManager.getMostAbundantReserveType(mineSlot);
                if (abundantType != RESOURCE_NONE) {
                    int taken = mineManager.withdrawReserve(mineSlot, abundantType, CARRY_CAPACITY_PER_YUGG);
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
                                StorageManager storageManager, CentralAltar altar, long currentTick) {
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
                    short mined = chunk.mineSurfaceResource(lx, ly, CARRY_CAPACITY_PER_YUGG);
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
                                   CentralAltar altar, long currentTick) {
        if (carriedItemAmount[i] > 0) {
            states[i] = STATE_WALK_TO_ALTAR_OFFER;
            targetTileX[i] = altar.worldX;
            targetTileY[i] = altar.worldY;
            if (moveTowardsTarget(i)) {
                altar.offerMaterial(carriedItemType[i], carriedItemAmount[i]);
                carriedItemAmount[i] = 0;
                carriedItemType[i] = RESOURCE_NONE;
                states[i] = STATE_IDLE_WANDER;
            }
            return;
        }

        int slot = storageManager.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], selectedAltarHaulResource);
        if (slot >= 0) {
            states[i] = STATE_WALK_TO_STORAGE_PICKUP;
            targetStorageSlot[i] = slot;
            targetTileX[i] = storageManager.getStorageWorldX(slot);
            targetTileY[i] = storageManager.getStorageWorldY(slot);
            if (moveTowardsTarget(i)) {
                int taken = storageManager.withdraw(slot, selectedAltarHaulResource, CARRY_CAPACITY_PER_YUGG);
                if (taken > 0) {
                    carriedItemType[i] = selectedAltarHaulResource;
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

        for (int cy = -2; cy <= 2; cy++) {
            for (int cx = -2; cx <= 2; cx++) {
                Chunk chunk = world.getChunk(cx, cy);
                if (chunk == null) {
                    continue;
                }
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
