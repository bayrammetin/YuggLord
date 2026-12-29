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
    public static final short HUNT_DURATION_TICKS = 15;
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
    public static final byte STATE_BUILD_PICKUP = 9;         // Şantiye için depodan inşaat malzemesi almaya gidiyor
    public static final byte STATE_BUILD_DELIVER = 10;       // Sırtındaki inşaat malzemesini şantiyeye götürüyor
    public static final byte STATE_BUILD_WORK = 11;          // Şantiyede fiziksel inşa çalışması yapıyor
    public static final byte STATE_SLAG_PICKUP = 12;         // Dökümhanede biriken cürufu almaya gidiyor
    public static final byte STATE_SLAG_DROP = 13;           // Sırtındaki cürufu Atık Sahasına taşıyor
    public static final byte STATE_NEED_FOOD = 14;           // Acıktı; yemek için Depoya yürüyor
    public static final byte STATE_NEED_SLEEP = 15;          // Yoruldu; dinlenmek için Konuta/barınağa yürüyor veya uyuyor
    public static final byte STATE_NEED_CALM = 16;           // Korktu; sakinleşmek için Tapınağa veya Merhem deposuna gidiyor
    public static final byte STATE_HUNT_WALK = 17;           // Avcı Yugg hayvanın yanına yürüyüp avlıyor
    public static final byte STATE_TAME_FEED_PICKUP = 18;    // Evcilleştirme için Depodan 6 mantar almaya gidiyor
    public static final byte STATE_TAME_WALK = 19;           // 6 mantarla hayvanın yanına yürüyüp evcilleştiriyor
    public static final byte STATE_LAIR_FEED_PICKUP = 20;    // Fauna yuvasını yatıştırmak için Depodan 10 mantar alıyor
    public static final byte STATE_LAIR_WORK = 21;           // Fauna yuvasını temizleme veya yatıştırma çalışması

    public static final byte STATE_GARDEN_WORK = 22;         // Bahçıvan yatağa yürüyor, ekiyor veya topluyor

    // Bakıcının ahır işleri; targetRef ahırın yapı numarasıdır
    public static final byte STATE_FEED_PICKUP = 23, STATE_FEED_DROP = 24, STATE_SLAUGHTER = 25, STATE_BARN_COLLECT = 26;
    public static final int SLAUGHTER_TICKS = 60;

    private static final byte BUILD_NONE = 0, BUILD_SITE = 1, BUILD_STORAGE = 2, BUILD_MINE = 3, BUILD_ROAD = 4;
    private static final int PATH_STRIDE = 24;

    public static final byte CALM = 0, PANIC = 1, FIGHT = 2, MAD = 3;
    public final byte[] hunger = new byte[MAX_YUGGS], energy = new byte[MAX_YUGGS],
            obedience = new byte[MAX_YUGGS], fear = new byte[MAX_YUGGS],
            satisfaction = new byte[MAX_YUGGS], mood = new byte[MAX_YUGGS];
    public final boolean[] sleeping = new boolean[MAX_YUGGS];
    private final int[] station = new int[MAX_YUGGS];
    private final byte[] buildKind = new byte[MAX_YUGGS];
    private final int[] buildSlot = new int[MAX_YUGGS];
    private final byte[] buildRes = new byte[MAX_YUGGS];
    private final short[] buildAmt = new short[MAX_YUGGS];
    private final int[] targetRef = new int[MAX_YUGGS];

    // Engel sakınmalı A* yol bulma (Pathfinder) ve Yugg başına sıkıştırılmış waypoint dizileri (SoA / Zero-GC)
    private transient Pathfinder pathfinder;
    private transient WorldGrid activeWorld;
    private transient Game activeGame;
    private transient float speedMultiplier = 1f;
    private final short[] wpX = new short[MAX_YUGGS * PATH_STRIDE];
    private final short[] wpY = new short[MAX_YUGGS * PATH_STRIDE];
    private final byte[] wpLen = new byte[MAX_YUGGS];
    private final byte[] wpIdx = new byte[MAX_YUGGS];
    private final int[] pathGoalX = new int[MAX_YUGGS];
    private final int[] pathGoalY = new int[MAX_YUGGS];
    private final byte[] pathCooldown = new byte[MAX_YUGGS];
    private int nextStation;
    /** Eldeki alet takımının kalan ömrü (tick). Eski kayıtlarda yoktur. */
    private short[] toolLife = new short[MAX_YUGGS];
    public static final int TOOL_LIFE = 2400, TOOL_HARVEST_WEAR = 60, TOOL_EXTRA_LOAD = 5;

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (toolLife == null || toolLife.length != MAX_YUGGS) toolLife = new short[MAX_YUGGS];
        if (joy == null || joy.length != MAX_YUGGS) joy = new short[MAX_YUGGS];
        if (garden == null || garden.length != MAX_YUGGS) {
            garden = new int[MAX_YUGGS];
            java.util.Arrays.fill(garden, -1);
        }
        if (jobCounts.length != TOTAL_JOB_TYPES) jobCounts = java.util.Arrays.copyOf(jobCounts, TOTAL_JOB_TYPES); // Eski kayıtta yeni meslekler yok
    }

    /** Neşenin kalan saniyesi (Tavern). */
    private short[] joy = new short[MAX_YUGGS];
    public boolean isJoyful(int i) { return joy[i] > 0; }
    public int joyfulCount() {
        int n = 0;
        for (int i = 0; i < yuggCount; i++) if (joy[i] > 0) n++;
        return n;
    }
    void cheerAll() {
        for (int i = 0; i < yuggCount; i++) {
            joy[i] = Tavern.JOY_SECONDS;
            fear[i] = clamp(fear[i] - Tavern.FESTIVAL_CALM);
        }
    }

    /** Bahçıvanın bahçesi; -1 ise işçisi en az olan bahçeyi kendisi seçer. */
    private int[] garden = new int[MAX_YUGGS];

    public int getFarmerCount(int gardenIdx) {
        int n = 0;
        if (jobCounts[JOB_FARMER] > 0) for (int i = 0; i < yuggCount; i++) if (jobRoles[i] == JOB_FARMER && garden[i] == gardenIdx) n++;
        return n;
    }

    /** Bahçeye en yakın boştaki Yugg'ı bahçıvan yapar. */
    public boolean assignFarmer(Game g, int gardenIdx) {
        if (gardenIdx < 0 || gardenIdx >= g.gardens.size) return false;
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < yuggCount; i++) {
            if (jobRoles[i] != JOB_IDLE) continue;
            float dx = tilePosX[i] - g.gardens.x[gardenIdx], dy = tilePosY[i] - g.gardens.y[gardenIdx], d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        if (best < 0) return false;
        setJob(best, JOB_FARMER);
        garden[best] = gardenIdx;
        return true;
    }

    public boolean unassignFarmer(int gardenIdx) {
        for (int i = yuggCount - 1; i >= 0; i--) {
            if (jobRoles[i] != JOB_FARMER || garden[i] != gardenIdx) continue;
            setJob(i, JOB_IDLE);
            return true;
        }
        return false;
    }

    private void setJob(int i, byte job) {
        jobCounts[jobRoles[i]]--;
        jobRoles[i] = job;
        jobCounts[job]++;
        abandonTask(i);
        states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
        timerTicks[i] = 0;
    }

    // --- VAGONCULAR (Aşama 11) ---
    public static final byte STATE_WAGON_WALK = 38, STATE_WAGON_DRIVE = 39;

    /** Vagonuna yürüyor veya onu sürüyor. */
    boolean isWagoning(int i) { return i < yuggCount && jobRoles[i] == JOB_WAGONEER && (states[i] == STATE_WAGON_WALK || states[i] == STATE_WAGON_DRIVE); }

    /** Boş vagon varsa yanına gider ve sürer; yoksa false. İhtiyacı çıkınca vagonu olduğu yerde bırakır. */
    private boolean haulByWagon(Game g, int i) {
        Wagons w = g.wagons;
        int k = isWagoning(i) ? w.wagonOf(i) : -1;
        if (k < 0) {
            if (w.size == 0 || (g.time + i) % 10 != 0) return false;
            k = w.claim(g, i, tilePosX[i], tilePosY[i]);
            if (k < 0) return false;
            abandonTask(i);
            states[i] = STATE_WAGON_WALK;
        }
        if (states[i] == STATE_WAGON_WALK) {
            targetTileX[i] = (int) Math.floor(w.getX(k));
            targetTileY[i] = (int) Math.floor(w.getY(k));
            if (!moveTowardsTarget(i)) {
                if (wpLen[i] >= 0) return true;
                w.release(k);
                states[i] = STATE_IDLE_WANDER;
                return false;
            }
            states[i] = STATE_WAGON_DRIVE;
        }
        boolean busy = w.drive(g, k);
        tilePosX[i] = w.getX(k);
        tilePosY[i] = w.getY(k);
        wpLen[i] = 0;
        if (busy) return true;
        w.release(k);
        states[i] = STATE_IDLE_WANDER;
        return false;
    }

    // --- ASKERLER (Aşama 9) ---
    /** Eğitim: önce depodan donanımını alır, sonra kışlada çalışır. Hazır asker görev yerinde durur veya emirle yürür. */
    public static final byte STATE_RECRUIT_FETCH = 34, STATE_RECRUIT_TRAIN = 35, STATE_SOLDIER = 36;

    int recruitsAt(int barracks) {
        int n = 0;
        if (jobCounts[JOB_SOLDIER] > 0) for (int i = 0; i < yuggCount; i++) if (jobRoles[i] == JOB_SOLDIER && station[i] == barracks) n++;
        return n;
    }

    /** Kışlaya en yakın eli boş Yugg'ı askere alır; yoksa -1. */
    int recruit(Sites sites, int barracks) {
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < yuggCount; i++) {
            if (jobRoles[i] != JOB_IDLE || carriedItemAmount[i] > 0) continue;
            float dx = tilePosX[i] - sites.x[barracks], dy = tilePosY[i] - sites.y[barracks], d = dx * dx + dy * dy;
            if (d >= bestDist) continue;
            bestDist = d;
            best = i;
        }
        if (best < 0) return -1;
        setJob(best, JOB_SOLDIER);
        station[best] = barracks;
        states[best] = STATE_RECRUIT_FETCH;
        return best;
    }

    void discharge(int i) { setJob(i, JOB_IDLE); }

    private void soldier(Game g, int i) {
        Army a = g.army;
        if (a.training[i] > 0) {
            train(g, i);
            return;
        }
        if (a.cooldown[i] > 0) a.cooldown[i]--;
        if (a.stagger[i] > 0) a.stagger[i]--;
        if (a.angry[i] > 0) a.angry[i]--;
        if (a.fling[i] > 0) {
            flung(g, i);
            return;
        }
        if (!a.marching[i] && !g.underAttack() && updatePhysicalNeeds(g, i)) return;
        sleeping[i] = false;
        states[i] = STATE_SOLDIER;
        if (g.underAttack() && fight(g, i)) return;
        targetTileX[i] = a.postX[i];
        targetTileY[i] = a.postY[i];
        if (moveTowardsTarget(i)) a.marching[i] = false;
        else if (wpLen[i] < 0) { // Yol yoksa olduğu yerde kalır
            a.marching[i] = false;
            a.postX[i] = (int) Math.floor(tilePosX[i]);
            a.postY[i] = (int) Math.floor(tilePosY[i]);
        }
    }

    /** Savrulan asker havada emir dinlemez; önüne yapı çıkarsa orada durur. */
    private void flung(Game g, int i) {
        Army a = g.army;
        float power = a.fling[i]-- / (float) Army.FLING, x = tilePosX[i] + a.flingX[i] * power, y = tilePosY[i] + a.flingY[i] * power;
        states[i] = STATE_SOLDIER;
        sleeping[i] = false;
        wpLen[i] = 0; // Yolunu indiği yerden yeniden çizer
        int tx = (int) Math.floor(x), ty = (int) Math.floor(y);
        if (g.world.getTerrainAt(tx, ty) == TERRAIN_VOID || Pathfinder.isHardObstacle(g.world, tx, ty)) return;
        tilePosX[i] = x;
        tilePosY[i] = y;
    }

    /** Askerin son vuruşundan beri geçen süre canlandırmada kullanılır. */
    public static final byte STATE_SOLDIER_FIGHT = 37;

    /**
     * Emredilen canavara, yoksa askerin emrine göre seçtiğine yürür ve menzildeyse vurur. Dövüşecek canavar yoksa false.
     * Dövüşürken bekleme yeri askerle birlikte taşınır: savaş bitince geri dönmez, olduğu yerde kalır.
     */
    private boolean fight(Game g, int i) {
        Army a = g.army;
        byte k = a.kind[i];
        int b = a.foe[i] == 0 ? -1 : g.siege.byId(a.foe[i]);
        if (b < 0) a.foe[i] = 0;
        // Sabit duran asker yalnızca yaralanınca ve yerinden kıpırdamadan vurur
        boolean rooted = b < 0 && a.stance[i] == Army.HOLD;
        float range = Army.RANGE[k];
        if (b < 0 && !a.marching[i]) {
            if (!rooted) b = g.siege.nearest(tilePosX[i], tilePosY[i], a.stance[i] == Army.ATTACK ? Float.MAX_VALUE : Army.SIGHT[k]);
            else if (a.angry[i] > 0) {
                b = g.siege.nearest(tilePosX[i], tilePosY[i], Math.max(range, Army.RETALIATE));
                range = Math.max(range, Army.RETALIATE);
            }
        }
        if (b < 0) return false;
        float dx = g.siege.x[b] - tilePosX[i], dy = g.siege.y[b] - tilePosY[i];
        if (!rooted) a.stayHere(g, i);
        if (dx * dx + dy * dy <= range * range) {
            if (!rooted && k == Army.GUARD && a.cooldown[i] > 9 && crowded(i)) { // Vuruşlar arasında yanındakinden ayrılıp canavarın çevresine yayılır
                double angle = i * 2.4;
                targetTileX[i] = (int) Math.floor(g.siege.x[b] + 1.4 * Math.cos(angle));
                targetTileY[i] = (int) Math.floor(g.siege.y[b] + 1.4 * Math.sin(angle));
                if (!Pathfinder.isHardObstacle(g.world, targetTileX[i], targetTileY[i])) moveTowardsTarget(i);
            }
            states[i] = STATE_SOLDIER_FIGHT;
            if (a.cooldown[i] > 0) return true;
            a.cooldown[i] = (byte) Army.COOLDOWN[k];
            if (k == Army.THROWER) g.siege.shoot(Siege.SHOT_CIDA, tilePosX[i], tilePosY[i] - .4f, g.siege.x[b], g.siege.y[b] - .6f, g.siege.id[b], Army.damage(g, k));
            else g.siege.hurt(g, b, Army.damage(g, k));
            return true;
        }
        int gx = (int) Math.floor(g.siege.x[b]), gy = (int) Math.floor(g.siege.y[b]);
        if (k == Army.GUARD) { // Muhafızlar canavarın çevresine yayılır
            int ax = (int) Math.floor(g.siege.x[b] + 1.2 * Math.cos(i * 2.4)), ay = (int) Math.floor(g.siege.y[b] + 1.2 * Math.sin(i * 2.4));
            if (!Pathfinder.isHardObstacle(g.world, ax, ay)) {
                gx = ax;
                gy = ay;
            }
        }
        targetTileX[i] = gx;
        targetTileY[i] = gy;
        moveTowardsTarget(i);
        return true;
    }

    private boolean crowded(int i) {
        for (int j = 0; j < yuggCount; j++) if (j != i && jobRoles[j] == JOB_SOLDIER && Math.abs(tilePosX[j] - tilePosX[i]) < .5f && Math.abs(tilePosY[j] - tilePosY[i]) < .4f) return true;
        return false;
    }

    void fall(Game g, int i) { remove(g, i); }

    private void train(Game g, int i) {
        Army a = g.army;
        if (!a.geared[i]) {
            states[i] = STATE_RECRUIT_FETCH;
            int slot = g.store.nearestBuilt((int) tilePosX[i], (int) tilePosY[i]);
            if (slot >= 0) {
                targetTileX[i] = g.store.getStorageWorldX(slot);
                targetTileY[i] = g.store.getStorageWorldY(slot);
            }
            if (slot < 0 || moveTowardsTarget(i)) a.geared[i] = true;
            return;
        }
        states[i] = STATE_RECRUIT_TRAIN;
        if (station[i] < 0 || station[i] >= g.sites.size || g.sites.type[station[i]] != Sites.BARRACKS) {
            station[i] = g.sites.findNearestBuiltOfType(Sites.BARRACKS, (int) tilePosX[i], (int) tilePosY[i]);
            if (station[i] < 0) return; // Kışlası yıkıldı; yenisini bekler
        }
        int b = station[i];
        targetTileX[i] = g.sites.x[b];
        targetTileY[i] = g.sites.y[b];
        if (!moveTowardsTarget(i) || g.sites.paused[b] || --a.training[i] > 0) return;
        station[i] = -1;
        a.rally(g, i, g.sites.x[b] + 2 * Plot.dx(g.sites.dir[b]), g.sites.y[b] + 2 * Plot.dy(g.sites.dir[b]));
        a.marching[i] = true;
        g.emit(WorldEvents.EVT_SOLDIER_READY, g.sites.x[b] + .5f, g.sites.y[b] + .5f, RESOURCE_NONE, 1, a.kind[i]);
    }

    /** Yatak numaraları değiştiği için çalışan bahçıvanlar yatağını yeniden seçer. */
    void onGardenResized(int gd) {
        for (int i = 0; i < yuggCount; i++) if (garden[i] == gd && states[i] == STATE_GARDEN_WORK) {
            targetRef[i] = -1;
            states[i] = STATE_IDLE_WANDER;
        }
    }

    void onGardenRemoved(int removed, int last) {
        for (int i = 0; i < yuggCount; i++) {
            if (garden[i] != removed && garden[i] != last) continue;
            if (states[i] == STATE_GARDEN_WORK) {
                targetRef[i] = -1;
                states[i] = STATE_IDLE_WANDER;
            }
            garden[i] = garden[i] == removed ? -1 : removed;
        }
    }

    private static boolean wantsCrop(Game g, byte crop) {
        return g.store.getTotalStoredAcrossAll(crop) < g.stockLimit(crop) && g.store.getRemainingSpaceFor(crop) > 0;
    }

    /** Bahçıvanın bir sonraki yatağı: önce olgunlaşan, sonra boş olan; aynı uzaklıkta başkasının seçmediği. */
    private int choosePlot(Game g, int i, int gd) {
        Gardens f = g.gardens;
        int best = -1;
        float bestScore = Float.MAX_VALUE;
        boolean sow = carriedItemAmount[i] == 0;
        for (int p = 0; p < Gardens.PLOTS; p++) {
            if (!f.inside(gd, p)) continue;
            byte s = f.state(gd, p);
            if (s == Gardens.RIPE) {
                if (carriedItemAmount[i] > 0 ? f.planted(gd, p) != carriedItemType[i] : !wantsCrop(g, f.planted(gd, p))) continue;
            } else if (s != Gardens.EMPTY || !sow) continue;
            float dx = f.plotX(gd, p) + .5f - tilePosX[i], dy = f.plotY(gd, p) + .5f - tilePosY[i];
            float score = dx * dx + dy * dy + (s == Gardens.RIPE ? 0 : 1000);
            if (score < bestScore && !plotClaimed(gd, p, i)) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    /** Bahçıvanın seçtiği yataktaki işin toplam süresi. */
    public int gardenTicks(Game g, int i) {
        return targetRef[i] >= 0 && g.gardens.state(garden[i], targetRef[i]) == Gardens.EMPTY ? Gardens.SOW_TICKS : Gardens.PICK_TICKS;
    }

    private boolean plotClaimed(int gd, int plot, int except) {
        for (int j = 0; j < yuggCount; j++) {
            if (j != except && states[j] == STATE_GARDEN_WORK && garden[j] == gd && targetRef[j] == plot) return true;
        }
        return false;
    }

    /** Eker veya toplar; sırtı dolunca ya da toplanacak bir şey kalmayınca false döner, yük olağan yoldan depoya gider. */
    private boolean farm(Game g, int i) {
        Gardens f = g.gardens;
        if (carriedItemAmount[i] > 0 && states[i] != STATE_GARDEN_WORK) return false;
        if (garden[i] < 0 || garden[i] >= f.size) {
            int fewest = Integer.MAX_VALUE;
            for (int k = 0; k < f.size; k++) {
                int n = getFarmerCount(k);
                if (n < fewest) {
                    fewest = n;
                    garden[i] = k;
                }
            }
            if (fewest == Integer.MAX_VALUE) return false;
        }
        int gd = garden[i];
        if (states[i] != STATE_GARDEN_WORK || targetRef[i] < 0) {
            int plot = choosePlot(g, i, gd);
            if (plot < 0) return false;
            targetRef[i] = plot;
            states[i] = STATE_GARDEN_WORK;
            timerTicks[i] = f.state(gd, plot) == Gardens.RIPE ? Gardens.PICK_TICKS : Gardens.SOW_TICKS;
        }
        int plot = targetRef[i];
        byte s = f.state(gd, plot);
        if (s == Gardens.RIPE || s == Gardens.EMPTY) {
            targetTileX[i] = f.plotX(gd, plot);
            targetTileY[i] = f.plotY(gd, plot);
            if (!moveTowardsTarget(i) || --timerTicks[i] > 0) return true;
            if (s == Gardens.EMPTY) {
                f.sow(gd, plot);
            } else {
                carriedItemType[i] = f.planted(gd, plot);
                int got = f.pick(g, gd, plot);
                carriedItemAmount[i] += (short) got;
                g.emit(WorldEvents.EVT_HARVEST, targetTileX[i] + .5f, targetTileY[i] + .5f, carriedItemType[i], got, 0);
            }
        }
        targetRef[i] = -1;
        if (carriedItemAmount[i] >= capacity(i, g) || choosePlot(g, i, gd) < 0) states[i] = STATE_IDLE_WANDER;
        return true;
    }

    /** Yalnızca testler. */
    void placeForTest(int i, float x, float y) {
        tilePosX[i] = x;
        tilePosY[i] = y;
        wpLen[i] = 0;
    }

    public boolean hasTool(int i) { return toolLife[i] > 0; }

    private static boolean usesTool(byte role) {
        return role == JOB_MINE_WORKER || role >= JOB_GATHER_COPPER && role <= JOB_GATHER_MUSHROOM;
    }

    /** Aleti olmayan toplayıcı ve madenci, depoda varsa bir takım almaya yürür. Yolda ise true döner. */
    private boolean fetchTool(int i, StorageManager store) {
        if (toolLife[i] > 0 || !usesTool(jobRoles[i]) || states[i] == STATE_INSIDE_MINE_WORKING || states[i] == STATE_HARVESTING) return false;
        int slot = store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], ITEM_TOOLS);
        if (slot < 0) return false;
        targetStorageSlot[i] = slot;
        targetTileX[i] = store.getStorageWorldX(slot);
        targetTileY[i] = store.getStorageWorldY(slot);
        states[i] = STATE_WALK_TO_STORAGE_PICKUP;
        if (moveTowardsTarget(i)) {
            if (store.withdraw(slot, ITEM_TOOLS, 1) > 0) toolLife[i] = TOOL_LIFE;
            states[i] = STATE_IDLE_WANDER;
        }
        return true;
    }

    private short harvestLoad(int i, Game g) {
        return (short) (capacity(i, g) + (toolLife[i] > 0 ? TOOL_EXTRA_LOAD : 0));
    }

    private void wearTool(int i, int amount) {
        toolLife[i] = (short) Math.max(0, toolLife[i] - amount);
    }

    /** Önce sakin mantar, sonra merhem; özüt yalnızca sunudan artıyorsa harcanır. */
    private static byte calmingItem(Game g) {
        if (g.store.getTotalStoredAcrossAll(ITEM_CALM_MUSHROOM) > 0) return ITEM_CALM_MUSHROOM;
        if (g.store.getTotalStoredAcrossAll(ITEM_SALVE) > 0) return ITEM_SALVE;
        return g.store.getTotalStoredAcrossAll(ITEM_GLOWING_MUSHROOM_EXTRACT) > g.demand.remaining(ITEM_GLOWING_MUSHROOM_EXTRACT)
                ? ITEM_GLOWING_MUSHROOM_EXTRACT : RESOURCE_NONE;
    }

    Pathfinder pathfinder() {
        if (pathfinder == null) {
            pathfinder = new Pathfinder();
        }
        return pathfinder;
    }

    private static byte clamp(int v) { return (byte)Math.max(0, Math.min(100, v)); }

    // Swap-remove all components, including a miner's assignment and unfinished trips.
    private void remove(Game g, int i) {
        if (jobRoles[i] == JOB_MINE_WORKER)
            g.mines.onWorkerUnassignedFromTunnel(assignedMineSlot[i], assignedTunnelIdx[i], isYuggInsideMine(i));
        if ((states[i] == STATE_HUNT_WALK || states[i] == STATE_TAME_WALK) && targetRef[i] >= 0 && targetRef[i] < g.fauna.size)
            g.fauna.engaged[targetRef[i]] = false;
        if (carriedItemAmount[i] > 0) {
            if (carriedItemType[i] == ITEM_SLAG) {
                if (g.sites.count[Sites.DUMP] > 0) g.sites.waste += carriedItemAmount[i];
            } else {
                g.store.depositNearest((int) tilePosX[i], (int) tilePosY[i], carriedItemType[i], carriedItemAmount[i]);
            }
        }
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
        buildKind[i] = buildKind[last];
        buildSlot[i] = buildSlot[last];
        buildRes[i] = buildRes[last];
        buildAmt[i] = buildAmt[last];
        targetRef[i] = targetRef[last];
        hunger[i] = hunger[last];
        energy[i] = energy[last];
        obedience[i] = obedience[last];
        fear[i] = fear[last];
        satisfaction[i] = satisfaction[last];
        mood[i] = mood[last];
        sleeping[i] = sleeping[last];
        toolLife[i] = toolLife[last];
        toolLife[last] = 0;
        garden[i] = garden[last];
        joy[i] = joy[last];
        joy[last] = 0;
        g.fauna.onYuggRemoved(i, last);
        g.army.onRemoved(i, last);
        g.wagons.onYuggRemoved(i, last);
        wpLen[i] = wpLen[last];
        wpIdx[i] = wpIdx[last];
        pathGoalX[i] = pathGoalX[last];
        pathGoalY[i] = pathGoalY[last];
        pathCooldown[i] = pathCooldown[last];
        if (i < last) {
            System.arraycopy(wpX, last * PATH_STRIDE, wpX, i * PATH_STRIDE, PATH_STRIDE);
            System.arraycopy(wpY, last * PATH_STRIDE, wpY, i * PATH_STRIDE, PATH_STRIDE);
        }
        wpLen[last] = 0;
    }

    boolean sacrifice(Game g) {
        int worker = sacrificeCandidate();
        if (worker < 0) return false;
        remove(g, worker);
        return true;
    }

    int sacrificeCandidate() {
        for (int i = yuggCount - 1; i >= 0; i--) {
            if (jobRoles[i] == JOB_IDLE && carriedItemAmount[i] == 0) return i;
        }
        return -1;
    }

    int cargoForWorkshop(int site, byte item) {
        int amount = 0;
        for (int i = 0; i < yuggCount; i++) {
            if (station[i] == site && carriedItemType[i] == item) amount += carriedItemAmount[i];
        }
        return amount;
    }

    boolean carryingToStorage(byte item) {
        for (int i = 0; i < yuggCount; i++) {
            if (states[i] == STATE_WALK_TO_STORAGE_DROP && carriedItemType[i] == item && carriedItemAmount[i] > 0) return true;
        }
        return false;
    }

    /**
     * Her 20 tick'te (1 oyun saniyesi) Yugg'ların biyolojik ve psikolojik göstergelerini ilerletir.
     * Artık uzaktan sihirli yemek yeme, olduğu yerde donarak uyuma veya uzaktan merhem ışınlama YOKTUR;
     * acıkan Yugg Depoya yürür, yorulan Yugg Konuta/barınağa gidip uyur, korkan Yugg Tapınağa veya Depoya gider.
     */
    private static short craftDurationTicks(Game g, int siteType, byte product) {
        int base;
        if (siteType == Sites.FOUNDRY) {
            boolean korhan = g != null && g.demand.lord == DivineDemand.LORD_KORHAN;
            base = switch (product) {
                case ITEM_ANCIENT_ALLOY -> korhan ? 125 : 185;
                case ITEM_STEEL -> korhan ? 96 : 140;
                case ITEM_BRONZE -> korhan ? 72 : 105;
                default -> korhan ? 44 : 65;
            };
        } else if (siteType == Sites.STILL) {
            boolean morya = g != null && g.demand.lord == DivineDemand.LORD_MORYA;
            base = (product == ITEM_SALVE) ? (morya ? 80 : 100) : (morya ? 48 : 65);
        } else if (siteType == Sites.WORKSHOP) {
            base = switch (product) {
                case ITEM_RUNE_CORE -> 160;
                case ITEM_STEEL_BEAM, ITEM_HARNESS -> 110;
                default -> 85;
            };
        } else if (siteType == Sites.WEAVER) {
            base = product == ITEM_CLOTH ? 90 : 70;
        } else if (Sites.isMilitary(siteType)) {
            base = product == ITEM_PLATE_ARMOR ? 120 : 90;
        } else {
            base = 65;
        }
        if (g != null && g.demand.hasBlessing(Blessings.BLAST_FURNACE)) {
            base = Math.max(12, base * 7 / 10);
        }
        if (g != null) base = base * 100 / (100 + g.demand.craftBonus());
        return (short) base;
    }

    void needs(Game g) {
        int loyalty = 0;
        g.danger = 0;
        boolean isTasata = g.demand.lord == DivineDemand.LORD_TASATA;
        boolean isMorya = g.demand.lord == DivineDemand.LORD_MORYA;
        boolean hymn = g.demand.hasBlessing(Blessings.SANCTUARY_HYMN);
        int faith = isTasata ? Math.min(16, g.sites.count[Sites.SHRINE] * 8) : Math.min(10, g.sites.count[Sites.SHRINE] * 5);
        faith += Math.min(6, g.sites.shrineUpgrades() * 2);
        if (hymn) faith = faith * 3 / 2;
        int monumentObedience = isTasata ? (8 + Math.min(10, g.sites.monumentScore())) : 0;
        int ambientDread = isMorya ? 2 : 0;
        int hungerFearHigh = hymn ? 4 : 5;
        int unhousedFear = hymn ? 1 : 2;
        for (int i = yuggCount-1; i >= 0; i--) {
            boolean housed = i < g.beds();
            hunger[i] = clamp(hunger[i] + 1);
            boolean atHome = sleeping[i] && states[i] == STATE_NEED_SLEEP && targetRef[i] >= 0
                    && targetRef[i] < g.sites.size && g.sites.built[targetRef[i]] && g.sites.type[targetRef[i]] == Sites.HOME;
            int lairAura = g.fauna.lairCount > 0 ? g.fauna.getLairAuraAt(tilePosX[i], tilePosY[i]) : 0;
            int energyDelta;
            if (sleeping[i]) {
                energyDelta = atHome ? 18 : (housed ? 11 : 4);
            } else if (states[i] == STATE_NEED_SLEEP || states[i] == STATE_NEED_FOOD || states[i] == STATE_NEED_CALM) {
                energyDelta = 0;
            } else {
                energyDelta = (jobRoles[i] == JOB_IDLE && states[i] == STATE_IDLE_WANDER && lairAura >= 0) ? 2 : -1;
            }
            energy[i] = clamp(energy[i] + energyDelta);
            if (sleeping[i] && energy[i] >= 90) {
                sleeping[i] = false;
                if (states[i] == STATE_NEED_SLEEP) {
                    states[i] = STATE_IDLE_WANDER;
                    targetRef[i] = -1;
                }
            }
            fear[i] = clamp(fear[i] + (hunger[i] > 70 ? hungerFearHigh : -3) + (housed ? 0 : unhousedFear) + ambientDread - faith);
            // Fauna yuvası etki alanı ve aktif zengin tehlikeli damar yakınlık etkisi
            if (lairAura < 0) {
                fear[i] = clamp(fear[i] + (jobRoles[i] == JOB_HUNTER ? 1 : 4));
                if (jobRoles[i] != JOB_HUNTER) {
                    energy[i] = clamp(energy[i] - 2);
                }
            } else if (lairAura > 0) {
                fear[i] = clamp(fear[i] - 2);
            }
            if (!g.demand.hasBlessing(Blessings.SEISMIC_SUPPORTS)) {
                int ytx = (int) Math.floor(tilePosX[i]), yty = (int) Math.floor(tilePosY[i]);
                Chunk yChunk = g.world.getChunk(WorldGrid.toChunkCoord(ytx), WorldGrid.toChunkCoord(yty));
                if (yChunk != null && yChunk.getRichVeinCount() > 0) {
                    int rvCount = yChunk.getRichVeinCount();
                    int lx = WorldGrid.toLocalCoord(ytx), ly = WorldGrid.toLocalCoord(yty);
                    for (int rv = 0; rv < rvCount; rv++) {
                        int rvIdx = yChunk.getRichVeinTileIndex(rv);
                        if (rvIdx < 0 || yChunk.surfaceResourceAmounts[rvIdx] <= 0 || yChunk.isSurfaceBuried(rvIdx)) continue;
                        int rx = rvIdx & CHUNK_MASK, ry = rvIdx >> CHUNK_SHIFT;
                        if (Math.abs(rx - lx) <= 2 && Math.abs(ry - ly) <= 2) {
                            fear[i] = clamp(fear[i] + 2);
                            break;
                        }
                    }
                }
            }
            if (joy[i] > 0) joy[i]--;
            satisfaction[i] = clamp(100 - hunger[i]/2 - (100-energy[i])/4 - (housed ? 0 : 30));
            int fearPenalty = isMorya ? (fear[i] * 4 / 5) : (fear[i] * 2 / 3);
            obedience[i] = clamp(30 + satisfaction[i]*7/10 - fearPenalty + faith*3 + monumentObedience + (joy[i] > 0 ? Tavern.OBEDIENCE : 0));
            mood[i] = obedience[i] >= 40 ? CALM : obedience[i] >= 25 ? PANIC : obedience[i] >= 10 ? FIGHT : MAD;
            if (jobRoles[i] == JOB_SOLDIER) { // Asker korkmaz, sıradan ayrılmaz
                fear[i] = 0;
                obedience[i] = (byte) Math.max(60, obedience[i]);
                mood[i] = CALM;
            }
            if (mood[i] == FIGHT && yuggCount > 1) {
                int victim = (i+1)%yuggCount;
                energy[victim] = clamp(energy[victim]-12);
                g.raids++;
                if (g.time % 40 == 0) {
                    g.emit(WorldEvents.EVT_FIGHT_OR_FLEE, tilePosX[i], tilePosY[i], RESOURCE_NONE, 0, 0);
                }
            }
            if (mood[i] == MAD && g.time % 200 == 0 && g.rng.nextInt(5) == 0) {
                float fx = tilePosX[i], fy = tilePosY[i];
                remove(g, i);
                g.fled++;
                g.emit(WorldEvents.EVT_FIGHT_OR_FLEE, fx, fy, RESOURCE_NONE, 0, 1);
                continue;
            }
            if (mood[i] != CALM) g.danger++;
            loyalty += obedience[i];
        }
        g.obedience = yuggCount == 0 ? 0 : loyalty / yuggCount;
    }

    void applyWrathFearWave(int delta) {
        if (delta <= 0) return;
        for (int i = 0; i < yuggCount; i++) {
            fear[i] = clamp(fear[i] + delta);
            obedience[i] = clamp(obedience[i] - delta / 2);
            mood[i] = obedience[i] >= 40 ? CALM : obedience[i] >= 25 ? PANIC : obedience[i] >= 10 ? FIGHT : MAD;
        }
    }

    void applyCalmWave(int fearDelta, int obedienceDelta) {
        for (int i = 0; i < yuggCount; i++) {
            if (fearDelta > 0) fear[i] = clamp(fear[i] - fearDelta);
            if (obedienceDelta > 0) obedience[i] = clamp(obedience[i] + obedienceDelta);
            mood[i] = obedience[i] >= 40 ? CALM : obedience[i] >= 25 ? PANIC : obedience[i] >= 10 ? FIGHT : MAD;
        }
    }

    void applyLocalFearWave(float wx, float wy, float radius, int fearDelta) {
        if (fearDelta <= 0) return;
        float r2 = radius * radius;
        for (int i = 0; i < yuggCount; i++) {
            float dx = tilePosX[i] - wx, dy = tilePosY[i] - wy;
            if (dx * dx + dy * dy <= r2) {
                fear[i] = clamp(fear[i] + fearDelta);
                mood[i] = obedience[i] >= 40 ? CALM : obedience[i] >= 25 ? PANIC : obedience[i] >= 10 ? FIGHT : MAD;
            }
        }
    }

    void updateGame(Game g) {
        this.speedMultiplier = (g.isMiracleActive() ? 1.5f : 1.0f)
                * (g.demand.hasBlessing(Blessings.STRONG_HAULERS) ? 1.15f : 1.0f);
        update(g.world, g.store, g.mines, g.time, g);
        this.speedMultiplier = 1.0f;
    }

    private short capacity(int i, Game g) {
        return (short) (g != null && g.demand.hasBlessing(Blessings.STRONG_HAULERS) ? CARRY_CAPACITY_PER_YUGG * 8 / 5 : CARRY_CAPACITY_PER_YUGG);
    }

    private boolean craft(Game g, int i) {
        Sites s = g.sites;
        int slagLimit = Sites.slagLimit(g);
        if (station[i] < 0) {
            // Önce öncelikli yapılar, aynı öncelikte olanlar sırayla
            int start = s.size == 0 ? 0 : nextStation % s.size;
            for (byte priority = 1; priority >= -1 && station[i] < 0; priority--) {
                for (int j = 0; j < s.size; j++) {
                    int b = (start + j) % s.size;
                    int t = s.type[b];
                    if (s.getPriority(b) != priority || !s.built[b] || s.paused[b] || !Sites.works(t) || s.slag[b] >= slagLimit) continue;
                    if ((s.outBuf[b] <= 0 || g.store.getRemainingSpaceFor(s.product[b]) <= 0)
                            && (s.pulp[b] < Sites.PULP_LOAD || g.store.getRemainingSpaceFor(ITEM_PULP) <= 0)) {
                        byte block = s.blocker(g, b);
                        if (block == Sites.NO_FUEL) s.noFuel[b] = true;
                        if (block != Sites.RUNNING) continue;
                        s.noFuel[b] = false;
                    }
                    station[i] = b;
                    nextStation = (b + 1) % s.size;
                    timerTicks[i] = craftDurationTicks(g, t, s.product[b]);
                    break;
                }
            }
            if (station[i] < 0) return false;
        }
        int b = station[i];
        if (b >= s.size || !s.built[b] || s.paused[b] || !Sites.works(s.type[b]) || s.slag[b] >= slagLimit) {
            station[i] = -1;
            return false;
        }
        int t = s.type[b];
        byte prod = s.product[b];
        byte resA = Sites.inputA(t, prod);
        int needA = Sites.inputACount(t, prod);
        byte resB = Sites.inputB(t, prod);
        int needB = Sites.inputBCount(t, prod);
        int needFuel = Sites.fuelCost(t, prod);

        // Sırtında bu istasyonun ihtiyacı olan hammadde/yakıt varsa istasyona teslim et
        if (carriedItemAmount[i] > 0) {
            byte carried = carriedItemType[i];
            boolean matchesA = carried == resA && resA != RESOURCE_NONE && s.inA[b] < Sites.INPUT_BUFFER_CAP;
            boolean matchesB = carried == resB && resB != RESOURCE_NONE && s.inB[b] < Sites.INPUT_BUFFER_CAP;
            boolean matchesFuel = needFuel > 0 && (carried == RESOURCE_COAL || carried == ITEM_FUEL)
                    && s.fuelBuf[b] < Sites.FUEL_BUFFER_CAP;
            if (!matchesA && !matchesB && !matchesFuel) {
                station[i] = -1;
                return false;
            }
            targetTileX[i] = s.x[b];
            targetTileY[i] = s.y[b];
            if (moveTowardsTarget(i)) {
                int amt = carriedItemAmount[i];
                if (matchesB && carried == RESOURCE_COAL) {
                    int fillB = Math.min(amt, Math.max(0, needB - s.inB[b]));
                    s.inB[b] += (short) fillB;
                    amt -= fillB;
                    if (amt > 0 && matchesFuel) {
                        int fillF = Math.min(amt, Sites.FUEL_BUFFER_CAP - s.fuelBuf[b]);
                        s.addFuel(b, carried, fillF);
                        amt -= fillF;
                    }
                    if (amt > 0) {
                        int extraB = Math.min(amt, Sites.INPUT_BUFFER_CAP - s.inB[b]);
                        s.inB[b] += (short) extraB;
                        amt -= extraB;
                    }
                } else if (matchesFuel && carried == ITEM_FUEL) {
                    int fillF = Math.min(amt, Sites.FUEL_BUFFER_CAP - s.fuelBuf[b]);
                    s.addFuel(b, carried, fillF);
                    amt -= fillF;
                } else if (matchesA && s.inA[b] < needA) {
                    int fillA = Math.min(amt, Sites.INPUT_BUFFER_CAP - s.inA[b]);
                    s.inA[b] += (short) fillA;
                    amt -= fillA;
                } else if (matchesB && s.inB[b] < needB) {
                    int fillB = Math.min(amt, Sites.INPUT_BUFFER_CAP - s.inB[b]);
                    s.inB[b] += (short) fillB;
                    amt -= fillB;
                } else if (matchesFuel) {
                    int fillF = Math.min(amt, Sites.FUEL_BUFFER_CAP - s.fuelBuf[b]);
                    s.addFuel(b, carried, fillF);
                    amt -= fillF;
                } else if (matchesA) {
                    int fillA = Math.min(amt, Sites.INPUT_BUFFER_CAP - s.inA[b]);
                    s.inA[b] += (short) fillA;
                    amt -= fillA;
                } else if (matchesB) {
                    int fillB = Math.min(amt, Sites.INPUT_BUFFER_CAP - s.inB[b]);
                    s.inB[b] += (short) fillB;
                    amt -= fillB;
                }
                if (amt > 0) {
                    g.store.depositNearest(s.x[b], s.y[b], carried, amt);
                }
                carriedItemAmount[i] = 0;
                carriedItemType[i] = RESOURCE_NONE;
                if (s.fuelBuf[b] >= needFuel) s.noFuel[b] = false;
                timerTicks[i] = craftDurationTicks(g, t, prod);
            }
            return true;
        }

        // Biriken posa yem olarak depoya gider
        if (s.pulp[b] >= Sites.PULP_LOAD && g.store.getRemainingSpaceFor(ITEM_PULP) > 0) {
            targetTileX[i] = s.x[b];
            targetTileY[i] = s.y[b];
            if (moveTowardsTarget(i)) {
                int take = Math.min(s.pulp[b], capacity(i, g));
                carriedItemType[i] = ITEM_PULP;
                carriedItemAmount[i] = (short) take;
                s.pulp[b] -= (short) take;
                station[i] = -1;
                states[i] = STATE_WALK_TO_STORAGE_DROP;
            }
            return true;
        }

        // Çıktı tamponu doluysa veya girdiler yetersizken çıktı varsa depoya taşı
        boolean inputsReady = (resA == RESOURCE_NONE || s.inA[b] >= needA)
                && (resB == RESOURCE_NONE || s.inB[b] >= needB)
                && (needFuel == 0 || s.fuelBuf[b] >= needFuel);
        if (s.outBuf[b] > 0 && g.store.getRemainingSpaceFor(prod) > 0
                && (s.outBuf[b] >= Sites.OUTPUT_BUFFER_CAP || !inputsReady)) {
            targetTileX[i] = s.x[b];
            targetTileY[i] = s.y[b];
            if (moveTowardsTarget(i)) {
                int take = Math.min(s.outBuf[b], capacity(i, g));
                carriedItemType[i] = prod;
                carriedItemAmount[i] = (short) take;
                s.outBuf[b] -= (short) take;
                station[i] = -1;
                states[i] = STATE_WALK_TO_STORAGE_DROP;
            }
            return true;
        }

        // Eksik tamponları en yakın depodan fiziksel olarak doldur
        if (needFuel > 0 && s.fuelBuf[b] < needFuel) {
            int missingB = resB == RESOURCE_COAL ? Math.max(0, needB - s.inB[b]) : 0;
            int totalCoal = g.store.getTotalStoredAcrossAll(RESOURCE_COAL);
            int totalBio = g.store.getTotalStoredAcrossAll(ITEM_FUEL);
            boolean preferBio = totalCoal == 0 || (resB == RESOURCE_COAL && totalCoal - missingB < needFuel - s.fuelBuf[b] && totalBio > 0);
            byte fuelItem = preferBio ? ITEM_FUEL : RESOURCE_COAL;
            int slot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], fuelItem);
            if (slot < 0) {
                slot = g.store.findNearestStorageWithFuel((int) tilePosX[i], (int) tilePosY[i]);
                fuelItem = slot >= 0 && g.store.getStoredAmount(slot, RESOURCE_COAL) > 0 ? RESOURCE_COAL : ITEM_FUEL;
            }
            if (slot < 0) {
                s.noFuel[b] = true;
                station[i] = -1;
                return false;
            }
            int want = Math.min(Math.min(4 * needFuel, Sites.FUEL_BUFFER_CAP - s.fuelBuf[b]), capacity(i, g));
            if (fuelItem == RESOURCE_COAL && resB == RESOURCE_COAL) {
                int availCoal = Math.max(0, g.store.getStoredAmount(slot, RESOURCE_COAL) - missingB);
                if (availCoal <= 0 && g.store.getStoredAmount(slot, ITEM_FUEL) > 0) {
                    fuelItem = ITEM_FUEL;
                } else {
                    want = Math.min(want, Math.max(needFuel - s.fuelBuf[b], availCoal));
                }
            }
            targetStorageSlot[i] = slot;
            targetTileX[i] = g.store.getStorageWorldX(slot);
            targetTileY[i] = g.store.getStorageWorldY(slot);
            states[i] = STATE_WALK_TO_STORAGE_PICKUP;
            if (moveTowardsTarget(i)) {
                int taken = g.store.withdraw(slot, fuelItem, Math.max(1, want));
                if (taken <= 0) {
                    s.noFuel[b] = !g.store.hasAnyFuelAcrossAll();
                    station[i] = -1;
                    return true;
                }
                carriedItemType[i] = fuelItem;
                carriedItemAmount[i] = (short) taken;
            }
            return true;
        }
        if (resA != RESOURCE_NONE && s.inA[b] < needA) {
            int needed = Math.min(needA - s.inA[b], capacity(i, g));
            int slot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], resA);
            if (slot < 0) {
                station[i] = -1;
                return false;
            }
            targetStorageSlot[i] = slot;
            targetTileX[i] = g.store.getStorageWorldX(slot);
            targetTileY[i] = g.store.getStorageWorldY(slot);
            states[i] = STATE_WALK_TO_STORAGE_PICKUP;
            if (moveTowardsTarget(i)) {
                int taken = g.store.withdraw(slot, resA, needed);
                if (taken <= 0) {
                    station[i] = -1;
                    return true;
                }
                carriedItemType[i] = resA;
                carriedItemAmount[i] = (short) taken;
            }
            return true;
        }
        if (resB != RESOURCE_NONE && s.inB[b] < needB) {
            int needed = Math.min(needB - s.inB[b], capacity(i, g));
            int slot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], resB);
            if (slot < 0) {
                station[i] = -1;
                return false;
            }
            targetStorageSlot[i] = slot;
            targetTileX[i] = g.store.getStorageWorldX(slot);
            targetTileY[i] = g.store.getStorageWorldY(slot);
            states[i] = STATE_WALK_TO_STORAGE_PICKUP;
            if (moveTowardsTarget(i)) {
                int taken = g.store.withdraw(slot, resB, needed);
                if (taken <= 0) {
                    station[i] = -1;
                    return true;
                }
                carriedItemType[i] = resB;
                carriedItemAmount[i] = (short) taken;
            }
            return true;
        }

        // Tüm tamponlar hazır: istasyona yürüyüp üretimi gerçekleştir
        targetTileX[i] = s.x[b];
        targetTileY[i] = s.y[b];
        if (moveTowardsTarget(i)) {
            if (g.demand.wrath >= 40 && g.time % 2 == 0) return true;
            timerTicks[i] -= (short) (g.isMiracleActive() ? 2 : 1);
            if (timerTicks[i] <= 0) {
                if (s.inA[b] < needA || s.inB[b] < needB || s.fuelBuf[b] < needFuel) {
                    timerTicks[i] = craftDurationTicks(g, t, prod);
                    return true;
                }
                if (needA > 0) s.inA[b] -= (short) needA;
                if (needB > 0) s.inB[b] -= (short) needB;
                if (needFuel > 0) s.burnFuel(b, needFuel);
                s.noFuel[b] = false;
                int produced = Sites.outputCount(t, prod, g);
                if (prod == ITEM_MUSHROOM_LIQUOR) produced = g.moreFood(produced);
                s.outBuf[b] += (short) produced;
                if (produced > 0) {
                    g.emit(WorldEvents.EVT_CRAFT_DONE, s.x[b] + 0.5f, s.y[b] + 0.5f, prod, produced, t);
                }
                if (prod == ITEM_FIBER) s.pulp[b] = (short) Math.min(Sites.PULP_CAP, s.pulp[b] + Sites.PULP_PER_CRAFT);
                if (t == Sites.FOUNDRY) s.slag[b] = Math.min(slagLimit, s.slag[b] + s.nextSmeltSlag(g));
                int take = Math.min(s.outBuf[b], capacity(i, g));
                carriedItemType[i] = prod;
                carriedItemAmount[i] = (short) take;
                s.outBuf[b] -= (short) take;
                station[i] = -1;
                states[i] = STATE_WALK_TO_STORAGE_DROP;
            }
        }
        return true;
    }

    int carriedForBlueprints(byte resType) {
        int sum = 0;
        for (int i = 0; i < yuggCount; i++) {
            if (states[i] == STATE_BUILD_DELIVER && buildKind[i] != BUILD_NONE && carriedItemType[i] == resType) {
                sum += carriedItemAmount[i];
            }
        }
        return sum;
    }

    private int blueprintNeed(Game g, byte kind, int slot, byte resType) {
        return switch (kind) {
            case BUILD_SITE -> (slot >= 0 && slot < g.sites.size && !g.sites.built[slot])
                    ? (resType == RESOURCE_MARBLE ? g.sites.marbleNeed[slot] : g.sites.basaltNeed[slot]) : 0;
            case BUILD_STORAGE -> (slot >= 0 && slot < g.store.getStorageCount() && !g.store.isStorageBuilt(slot))
                    ? (resType == RESOURCE_MARBLE ? g.store.marbleNeed[slot] : g.store.basaltNeed[slot]) : 0;
            case BUILD_MINE -> (slot >= 0 && slot < g.mines.getMineCount() && !g.mines.isMineBuilt(slot))
                    ? (resType == RESOURCE_MARBLE ? g.mines.marbleNeed[slot] : g.mines.basaltNeed[slot]) : 0;
            default -> 0;
        };
    }

    private int blueprintWorkLeft(Game g, byte kind, int slot) {
        return switch (kind) {
            case BUILD_SITE -> (slot >= 0 && slot < g.sites.size && !g.sites.built[slot]) ? g.sites.workNeed[slot] : 0;
            case BUILD_STORAGE -> (slot >= 0 && slot < g.store.getStorageCount() && !g.store.isStorageBuilt(slot)) ? g.store.workNeed[slot] : 0;
            case BUILD_MINE -> (slot >= 0 && slot < g.mines.getMineCount() && !g.mines.isMineBuilt(slot)) ? g.mines.workNeed[slot] : 0;
            case BUILD_ROAD -> g.roads.workLeft(slot);
            default -> 0;
        };
    }

    private int blueprintX(Game g, byte kind, int slot) {
        return switch (kind) {
            case BUILD_SITE -> g.sites.x[slot];
            case BUILD_STORAGE -> g.store.getStorageWorldX(slot);
            case BUILD_MINE -> g.mines.getMineWorldX(slot);
            case BUILD_ROAD -> g.roads.queueX(slot);
            default -> 32;
        };
    }

    private int blueprintY(Game g, byte kind, int slot) {
        return switch (kind) {
            case BUILD_SITE -> g.sites.y[slot];
            case BUILD_STORAGE -> g.store.getStorageWorldY(slot);
            case BUILD_MINE -> g.mines.getMineWorldY(slot);
            case BUILD_ROAD -> g.roads.queueY(slot);
            default -> 32;
        };
    }

    private void deliverBlueprintMaterial(Game g, byte kind, int slot, byte resType, short amount) {
        switch (kind) {
            case BUILD_SITE -> {
                if (resType == RESOURCE_MARBLE) g.sites.marbleNeed[slot] = (short) Math.max(0, g.sites.marbleNeed[slot] - amount);
                else if (resType == RESOURCE_BASALT) g.sites.basaltNeed[slot] = (short) Math.max(0, g.sites.basaltNeed[slot] - amount);
            }
            case BUILD_STORAGE -> {
                if (resType == RESOURCE_MARBLE) g.store.marbleNeed[slot] = (short) Math.max(0, g.store.marbleNeed[slot] - amount);
                else if (resType == RESOURCE_BASALT) g.store.basaltNeed[slot] = (short) Math.max(0, g.store.basaltNeed[slot] - amount);
            }
            case BUILD_MINE -> {
                if (resType == RESOURCE_MARBLE) g.mines.marbleNeed[slot] = (short) Math.max(0, g.mines.marbleNeed[slot] - amount);
                else if (resType == RESOURCE_BASALT) g.mines.basaltNeed[slot] = (short) Math.max(0, g.mines.basaltNeed[slot] - amount);
            }
        }
    }

    private void advanceBlueprintWork(Game g, byte kind, int slot) {
        int step = g.demand.hasBlessing(Blessings.PREFAB_MASONRY) ? 2 : 1;
        switch (kind) {
            case BUILD_ROAD -> g.roads.work(g, slot, step);
            case BUILD_SITE -> {
                if (g.sites.workNeed[slot] > 0) g.sites.workNeed[slot] = (short) Math.max(0, g.sites.workNeed[slot] - step);
                if (g.sites.marbleNeed[slot] == 0 && g.sites.basaltNeed[slot] == 0 && g.sites.workNeed[slot] <= 0) {
                    g.sites.completeBuild(slot);
                    g.emit(WorldEvents.EVT_BUILD_COMPLETE, blueprintX(g, kind, slot) + 0.5f, blueprintY(g, kind, slot) + 0.5f, RESOURCE_NONE, g.sites.type[slot] == Sites.WALL ? 1 : 0, kind);
                }
            }
            case BUILD_STORAGE -> {
                if (g.store.workNeed[slot] > 0) g.store.workNeed[slot] = (short) Math.max(0, g.store.workNeed[slot] - step);
                if (g.store.marbleNeed[slot] == 0 && g.store.basaltNeed[slot] == 0 && g.store.workNeed[slot] <= 0) {
                    g.store.completeBuild(slot);
                    g.emit(WorldEvents.EVT_BUILD_COMPLETE, blueprintX(g, kind, slot) + 0.5f, blueprintY(g, kind, slot) + 0.5f, RESOURCE_NONE, 0, kind);
                }
            }
            case BUILD_MINE -> {
                if (g.mines.workNeed[slot] > 0) g.mines.workNeed[slot] = (short) Math.max(0, g.mines.workNeed[slot] - step);
                if (g.mines.marbleNeed[slot] == 0 && g.mines.basaltNeed[slot] == 0 && g.mines.workNeed[slot] <= 0) {
                    g.mines.completeBuild(slot);
                    g.emit(WorldEvents.EVT_BUILD_COMPLETE, blueprintX(g, kind, slot) + 0.5f, blueprintY(g, kind, slot) + 0.5f, RESOURCE_NONE, 0, kind);
                }
            }
        }
    }

    private int unclaimedBlueprintNeed(Game g, byte kind, int slot, byte resType, int excludeYugg) {
        int left = blueprintNeed(g, kind, slot, resType);
        if (left <= 0) return 0;
        for (int j = 0; j < yuggCount && left > 0; j++) {
            if (j == excludeYugg || buildKind[j] != kind || buildSlot[j] != slot) continue;
            if (states[j] == STATE_BUILD_PICKUP && buildRes[j] == resType) {
                left -= buildAmt[j];
            } else if (states[j] == STATE_BUILD_DELIVER && carriedItemType[j] == resType) {
                left -= carriedItemAmount[j];
            }
        }
        return Math.max(0, left);
    }

    private boolean tryClaimSpecificBlueprint(Game g, int i, byte kind, int slot) {
        int cap = capacity(i, g);
        for (byte res : new byte[]{RESOURCE_MARBLE, RESOURCE_BASALT}) {
            int unclaimed = unclaimedBlueprintNeed(g, kind, slot, res, i);
            if (unclaimed > 0) {
                int storeSlot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], res);
                if (storeSlot >= 0) {
                    buildKind[i] = kind;
                    buildSlot[i] = slot;
                    buildRes[i] = res;
                    buildAmt[i] = (short) Math.min(unclaimed, cap);
                    targetStorageSlot[i] = storeSlot;
                    targetTileX[i] = g.store.getStorageWorldX(storeSlot);
                    targetTileY[i] = g.store.getStorageWorldY(storeSlot);
                    states[i] = STATE_BUILD_PICKUP;
                    return true;
                }
            }
        }
        if (blueprintWorkLeft(g, kind, slot) > 0) {
            buildKind[i] = kind;
            buildSlot[i] = slot;
            buildRes[i] = RESOURCE_NONE;
            buildAmt[i] = 0;
            targetTileX[i] = blueprintX(g, kind, slot);
            targetTileY[i] = blueprintY(g, kind, slot);
            states[i] = STATE_BUILD_WORK;
            return true;
        }
        return false;
    }

    private boolean tryStartConstructionTask(Game g, int i) {
        if (carriedItemAmount[i] > 0) return false;
        int wx = (int) tilePosX[i], wy = (int) tilePosY[i];
        byte bestKind = BUILD_NONE;
        int bestSlot = -1;
        int bestDistSq = Integer.MAX_VALUE;

        for (int s = 0; s < g.sites.size; s++) {
            if (g.sites.built[s]) continue;
            if (!canContributeToBlueprint(g, BUILD_SITE, s, i)) continue;
            int dx = g.sites.x[s] - wx, dy = g.sites.y[s] - wy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) { bestDistSq = d2; bestKind = BUILD_SITE; bestSlot = s; }
        }
        for (int s = 0; s < g.store.getStorageCount(); s++) {
            if (g.store.isStorageBuilt(s)) continue;
            if (!canContributeToBlueprint(g, BUILD_STORAGE, s, i)) continue;
            int dx = g.store.getStorageWorldX(s) - wx, dy = g.store.getStorageWorldY(s) - wy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) { bestDistSq = d2; bestKind = BUILD_STORAGE; bestSlot = s; }
        }
        for (int m = 0; m < g.mines.getMineCount(); m++) {
            if (g.mines.isMineBuilt(m)) continue;
            if (!canContributeToBlueprint(g, BUILD_MINE, m, i)) continue;
            int dx = g.mines.getMineWorldX(m) - wx, dy = g.mines.getMineWorldY(m) - wy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) { bestDistSq = d2; bestKind = BUILD_MINE; bestSlot = m; }
        }

        return bestKind != BUILD_NONE && tryClaimSpecificBlueprint(g, i, bestKind, bestSlot) || tryStartRoad(g, i);
    }

    private transient boolean[] roadClaimed;

    /** Yapı işi yoksa çizilmiş patika ve rayları döşer; her kareye bir Yugg yeter. */
    private boolean tryStartRoad(Game g, int i) {
        if (g.roads.waitingCount() == 0) return false;
        if (roadClaimed == null) roadClaimed = new boolean[Roads.QUEUE];
        java.util.Arrays.fill(roadClaimed, false);
        for (int j = 0; j < yuggCount; j++) if (j != i && buildKind[j] == BUILD_ROAD && buildSlot[j] >= 0 && states[j] == STATE_BUILD_WORK) roadClaimed[buildSlot[j]] = true;
        int slot = g.roads.nearestWaiting((int) tilePosX[i], (int) tilePosY[i], roadClaimed);
        return slot >= 0 && tryClaimSpecificBlueprint(g, i, BUILD_ROAD, slot);
    }

    private boolean canContributeToBlueprint(Game g, byte kind, int slot, int i) {
        if (unclaimedBlueprintNeed(g, kind, slot, RESOURCE_MARBLE, i) > 0
                && g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) > 0) return true;
        if (unclaimedBlueprintNeed(g, kind, slot, RESOURCE_BASALT, i) > 0
                && g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) > 0) return true;
        if (blueprintWorkLeft(g, kind, slot) <= 0) return false;
        // Tüm malzemeler teslim edildiyse veya yoldaysa en fazla 2 çekiç ustası şantiyede hazır bekleyip inşa edebilir
        if (unclaimedBlueprintNeed(g, kind, slot, RESOURCE_MARBLE, i) == 0
                && unclaimedBlueprintNeed(g, kind, slot, RESOURCE_BASALT, i) == 0) {
            int workersOnSite = 0;
            for (int j = 0; j < yuggCount; j++) {
                if (j != i && states[j] == STATE_BUILD_WORK && buildKind[j] == kind && buildSlot[j] == slot) {
                    workersOnSite++;
                }
            }
            return workersOnSite < 2;
        }
        return false;
    }

    private void updateBuilderState(Game g, int i) {
        byte kind = buildKind[i];
        int slot = buildSlot[i];
        if (kind == BUILD_NONE || (blueprintNeed(g, kind, slot, RESOURCE_MARBLE) == 0
                && blueprintNeed(g, kind, slot, RESOURCE_BASALT) == 0
                && blueprintWorkLeft(g, kind, slot) <= 0)) {
            buildKind[i] = BUILD_NONE;
            buildSlot[i] = -1;
            states[i] = STATE_IDLE_WANDER;
            return;
        }
        if (states[i] == STATE_BUILD_PICKUP) {
            byte res = buildRes[i];
            int neededNow = blueprintNeed(g, kind, slot, res);
            if (neededNow <= 0) {
                buildKind[i] = BUILD_NONE;
                states[i] = STATE_IDLE_WANDER;
                return;
            }
            int sSlot = targetStorageSlot[i];
            if (sSlot < 0 || sSlot >= g.store.getStorageCount() || !g.store.isStorageBuilt(sSlot)
                    || g.store.getStoredAmount(sSlot, res) <= 0) {
                sSlot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], res);
                if (sSlot < 0) {
                    buildKind[i] = BUILD_NONE;
                    states[i] = STATE_IDLE_WANDER;
                    return;
                }
                targetStorageSlot[i] = sSlot;
            }
            targetTileX[i] = g.store.getStorageWorldX(sSlot);
            targetTileY[i] = g.store.getStorageWorldY(sSlot);
            if (moveTowardsTarget(i)) {
                int toTake = Math.min(capacity(i, g), Math.max(1, Math.min(buildAmt[i], neededNow)));
                int taken = g.store.withdraw(sSlot, res, toTake);
                if (taken > 0) {
                    carriedItemType[i] = res;
                    carriedItemAmount[i] = (short) taken;
                    targetTileX[i] = blueprintX(g, kind, slot);
                    targetTileY[i] = blueprintY(g, kind, slot);
                    states[i] = STATE_BUILD_DELIVER;
                } else {
                    buildKind[i] = BUILD_NONE;
                    states[i] = STATE_IDLE_WANDER;
                }
            }
        } else if (states[i] == STATE_BUILD_DELIVER) {
            byte res = carriedItemType[i];
            int neededNow = blueprintNeed(g, kind, slot, res);
            if (neededNow <= 0) {
                buildKind[i] = BUILD_NONE;
                states[i] = STATE_WALK_TO_STORAGE_DROP;
                return;
            }
            targetTileX[i] = blueprintX(g, kind, slot);
            targetTileY[i] = blueprintY(g, kind, slot);
            if (moveTowardsTarget(i)) {
                short used = (short) Math.min(neededNow, carriedItemAmount[i]);
                deliverBlueprintMaterial(g, kind, slot, res, used);
                if (used > 0) {
                    g.emit(WorldEvents.EVT_SPEND, blueprintX(g, kind, slot) + 0.5f, blueprintY(g, kind, slot) + 0.5f, res, used, 0);
                }
                carriedItemAmount[i] -= used;
                if (carriedItemAmount[i] <= 0) {
                    carriedItemAmount[i] = 0;
                    carriedItemType[i] = RESOURCE_NONE;
                    if (blueprintNeed(g, kind, slot, RESOURCE_MARBLE) == 0
                            && blueprintNeed(g, kind, slot, RESOURCE_BASALT) == 0
                            && blueprintWorkLeft(g, kind, slot) > 0) {
                        states[i] = STATE_BUILD_WORK;
                    } else {
                        buildKind[i] = BUILD_NONE;
                        states[i] = STATE_IDLE_WANDER;
                    }
                } else {
                    buildKind[i] = BUILD_NONE;
                    states[i] = STATE_WALK_TO_STORAGE_DROP;
                }
            }
        } else if (states[i] == STATE_BUILD_WORK) {
            targetTileX[i] = blueprintX(g, kind, slot);
            targetTileY[i] = blueprintY(g, kind, slot);
            if (moveTowardsTarget(i)) {
                if (blueprintNeed(g, kind, slot, RESOURCE_MARBLE) == 0
                        && blueprintNeed(g, kind, slot, RESOURCE_BASALT) == 0) {
                    advanceBlueprintWork(g, kind, slot);
                    if (blueprintWorkLeft(g, kind, slot) <= 0) {
                        buildKind[i] = BUILD_NONE;
                        buildSlot[i] = -1;
                        states[i] = STATE_IDLE_WANDER;
                    }
                } else if (unclaimedBlueprintNeed(g, kind, slot, RESOURCE_MARBLE, i) > 0
                        || unclaimedBlueprintNeed(g, kind, slot, RESOURCE_BASALT, i) > 0) {
                    // Hala sahiplenilmemiş malzeme varsa gidip depodan getirsin
                    buildKind[i] = BUILD_NONE;
                    states[i] = STATE_IDLE_WANDER;
                }
            } else if (kind == BUILD_ROAD && wpLen[i] < 0 && !boxedIn(g.world, (int) Math.floor(tilePosX[i]), (int) Math.floor(tilePosY[i]))) {
                g.roads.giveUp(g, slot);
            }
        }
    }

    private boolean isFoundrySlagClaimed(int foundryIdx, int excludeYugg) {
        for (int j = 0; j < yuggCount; j++) {
            if (j != excludeYugg && states[j] == STATE_SLAG_PICKUP && targetRef[j] == foundryIdx) {
                return true;
            }
        }
        return false;
    }

    private boolean tryStartSlagPickup(Game g, int i, boolean onlyJammed) {
        if (carriedItemAmount[i] > 0) return false;
        if (g.sites.findNearestBuiltOfType(Sites.DUMP, (int) tilePosX[i], (int) tilePosY[i]) < 0) return false;
        int slagLimit = Sites.slagLimit(g);
        int wx = (int) tilePosX[i], wy = (int) tilePosY[i];
        int bestFoundry = -1;
        int bestScore = Integer.MAX_VALUE;
        for (int f = 0; f < g.sites.size; f++) {
            if (!g.sites.built[f] || g.sites.type[f] != Sites.FOUNDRY || g.sites.slag[f] <= 0) continue;
            if (onlyJammed && g.sites.slag[f] < slagLimit) continue;
            if (isFoundrySlagClaimed(f, i)) continue;
            int dx = g.sites.x[f] - wx, dy = g.sites.y[f] - wy;
            int score = (dx * dx + dy * dy) - g.sites.slag[f] * 32;
            if (score < bestScore) {
                bestScore = score;
                bestFoundry = f;
            }
        }
        if (bestFoundry < 0) return false;
        targetRef[i] = bestFoundry;
        targetTileX[i] = g.sites.x[bestFoundry];
        targetTileY[i] = g.sites.y[bestFoundry];
        states[i] = STATE_SLAG_PICKUP;
        return true;
    }

    private void updateSlagPickup(Game g, int i) {
        int f = targetRef[i];
        if (f < 0 || f >= g.sites.size || !g.sites.built[f] || g.sites.type[f] != Sites.FOUNDRY || g.sites.slag[f] <= 0
                || g.sites.findNearestBuiltOfType(Sites.DUMP, (int) tilePosX[i], (int) tilePosY[i]) < 0) {
            targetRef[i] = -1;
            states[i] = STATE_IDLE_WANDER;
            return;
        }
        targetTileX[i] = g.sites.x[f];
        targetTileY[i] = g.sites.y[f];
        if (moveTowardsTarget(i)) {
            int take = Math.min(g.sites.slag[f], capacity(i, g));
            if (take > 0) {
                g.sites.slag[f] -= take;
                carriedItemType[i] = ITEM_SLAG;
                carriedItemAmount[i] = (short) take;
                targetRef[i] = -1;
                states[i] = STATE_SLAG_DROP;
            } else {
                targetRef[i] = -1;
                states[i] = STATE_IDLE_WANDER;
            }
        }
    }

    private boolean isAnimalClaimed(int animalIdx, int excludeYugg) {
        for (int j = 0; j < yuggCount; j++) {
            if (j == excludeYugg) continue;
            if ((states[j] == STATE_HUNT_WALK || states[j] == STATE_HUNT_GEAR || states[j] == STATE_TAME_FEED_PICKUP || states[j] == STATE_TAME_WALK)
                    && targetRef[j] == animalIdx) {
                return true;
            }
        }
        return false;
    }

    /** Hayvanın yanında onu avlayan veya evcilleştiren bir Yugg hâlâ var mı? */
    boolean isAnimalBeingHandled(int animalIdx) {
        for (int j = 0; j < yuggCount; j++) {
            if ((states[j] == STATE_HUNT_WALK || states[j] == STATE_TAME_WALK) && targetRef[j] == animalIdx) {
                return true;
            }
        }
        return false;
    }

    /**
     * Rol değişiminde önceki göreve ait tüm bağları koparır. Eski şantiye kaydı kalırsa o şantiye yıkıldığında
     * madendeki işçinin durumu sıfırlanıp tünelde iki kez sayılır; uyku bayrağı kalırsa Yugg uyurken çalışır.
     */
    private void abandonTask(int i) {
        station[i] = -1;
        buildKind[i] = BUILD_NONE;
        buildSlot[i] = -1;
        targetRef[i] = -1;
        sleeping[i] = false;
        garden[i] = -1;
    }

    private boolean isLairClaimed(int lairIdx, int excludeYugg) {
        for (int j = 0; j < yuggCount; j++) {
            if (j == excludeYugg) continue;
            if ((states[j] == STATE_LAIR_FEED_PICKUP || states[j] == STATE_LAIR_WORK)
                    && targetRef[j] == lairIdx) {
                return true;
            }
        }
        return false;
    }

    private boolean tryStartFaunaTask(Game g, int i, boolean allowAutoHunt) {
        if (carriedItemAmount[i] > 0) return false;
        if (tryStartCarcass(g, i)) return true;
        int wx = (int) tilePosX[i], wy = (int) tilePosY[i];
        int bestIdx = -1;
        int bestDistSq = Integer.MAX_VALUE;
        boolean bestIsTame = false;

        int meatYield = g.demand.hasBlessing(Blessings.BOUNTIFUL_SPORES) ? 18 : 12;

        // 1) Önce oyuncunun verdiği açık Avlama / Evcilleştirme emirleri
        for (int a = 0; a < g.fauna.size; a++) {
            if (g.fauna.respawn[a] != 0 || g.fauna.order[a] == Fauna.ORDER_NONE) continue;
            if (isAnimalClaimed(a, i)) continue;
            boolean tame = g.fauna.order[a] == Fauna.ORDER_TAME;
            if (tame) {
                if (!g.store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, 6)) continue;
            } else {
                if (g.store.getRemainingSpaceFor(ITEM_MEAT) < meatYield) continue;
            }
            int dx = g.fauna.x[a] - wx, dy = g.fauna.y[a] - wy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                bestIdx = a;
                bestIsTame = tame;
            }
        }

        if (bestIdx >= 0) {
            targetRef[i] = bestIdx;
            if (bestIsTame) {
                states[i] = STATE_TAME_FEED_PICKUP;
                timerTicks[i] = 15;
            } else {
                startHunt(g, i, bestIdx);
            }
            return true;
        }

        // 1b) Oyuncunun verdiği Fauna Yuvası Temizleme / Yatıştırma emirleri
        int bestLair = -1;
        int bestLairDistSq = Integer.MAX_VALUE;
        boolean bestLairPacify = false;
        for (int l = 0; l < g.fauna.lairCount; l++) {
            if (g.fauna.lairState[l] != Fauna.LAIR_ACTIVE || g.fauna.lairOrder[l] == Fauna.LAIR_ORDER_NONE) continue;
            if (isLairClaimed(l, i)) continue;
            boolean pacify = g.fauna.lairOrder[l] == Fauna.LAIR_ORDER_PACIFY;
            if (pacify) {
                if (!g.store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, Fauna.LAIR_PACIFY_MUSHROOM_COST)) continue;
            } else {
                if (g.store.getTotalRemainingSpaceAcrossAll() < Fauna.LAIR_CLEAR_MEAT_REWARD) continue;
            }
            int dx = g.fauna.lairX[l] - wx, dy = g.fauna.lairY[l] - wy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestLairDistSq) {
                bestLairDistSq = d2;
                bestLair = l;
                bestLairPacify = pacify;
            }
        }
        if (bestLair >= 0) {
            targetRef[i] = bestLair;
            if (bestLairPacify) {
                states[i] = STATE_LAIR_FEED_PICKUP;
                timerTicks[i] = 24;
            } else {
                states[i] = STATE_LAIR_WORK;
                targetTileX[i] = g.fauna.lairX[bestLair];
                targetTileY[i] = g.fauna.lairY[bestLair];
                timerTicks[i] = 30;
            }
            return true;
        }

        // 2) Atanmış Avcı/Bakıcı Yugg ise ve koloni et stoku limitin altındaysa otomatik avlan
        if (allowAutoHunt
                && g.store.getTotalStoredAcrossAll(ITEM_MEAT) < g.stockLimit(ITEM_MEAT)
                && g.store.getRemainingSpaceFor(ITEM_MEAT) >= meatYield) {
            boolean geared = freeGear(g) > 0; // Takımsız avcı iri hayvana ancak emirle gider
            for (int a = 0; a < g.fauna.size; a++) {
                if (g.fauna.respawn[a] != 0 || g.fauna.order[a] != Fauna.ORDER_NONE || g.fauna.isBeast(a) && !geared) continue;
                if (isAnimalClaimed(a, i)) continue;
                int dx = g.fauna.x[a] - wx, dy = g.fauna.y[a] - wy;
                int d2 = dx * dx + dy * dy;
                if (d2 < bestDistSq) {
                    bestDistSq = d2;
                    bestIdx = a;
                    bestIsTame = false;
                }
            }
        }

        if (bestIdx < 0) return false;
        startHunt(g, i, bestIdx);
        return true;
    }

    // İri av: takımı depodan al, avla, leşi taşı
    public static final byte STATE_HUNT_GEAR = 32, STATE_CARCASS = 33;
    public static final short BEAST_HUNT_TICKS = 160, GEARED_HUNT_TICKS = 60;
    /** Takımsız avcının aldığı korku ve yitirdiği güç. */
    private static final int BEAST_FEAR = 35, BEAST_WOUND = 40;

    /** Avın süresi; iri hayvanda takım elde taşınır ve işi kısaltır. */
    public short huntTicks(Game g, int i) {
        int a = targetRef[i];
        if (a < 0 || a >= g.fauna.size || !g.fauna.isBeast(a)) return HUNT_DURATION_TICKS;
        return carriedItemType[i] == ITEM_HUNT_GEAR && carriedItemAmount[i] > 0 ? GEARED_HUNT_TICKS : BEAST_HUNT_TICKS;
    }

    /** Depodaki av takımlarından, almaya giden avcıların payı düşülünce kalan. */
    private int freeGear(Game g) {
        int n = g.store.getTotalStoredAcrossAll(ITEM_HUNT_GEAR);
        for (int j = 0; j < yuggCount && n > 0; j++) if (states[j] == STATE_HUNT_GEAR && carriedItemAmount[j] == 0) n--;
        return n;
    }

    private void startHunt(Game g, int i, int animal) {
        targetRef[i] = animal;
        if (g.fauna.isBeast(animal) && freeGear(g) > 0) {
            states[i] = STATE_HUNT_GEAR;
            return;
        }
        states[i] = STATE_HUNT_WALK;
        targetTileX[i] = g.fauna.x[animal];
        targetTileY[i] = g.fauna.y[animal];
        timerTicks[i] = huntTicks(g, i);
    }

    private void fetchHuntGear(Game g, int i) {
        int a = targetRef[i];
        int slot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], ITEM_HUNT_GEAR);
        if (a < 0 || a >= g.fauna.size || g.fauna.respawn[a] != 0 || slot < 0 && g.fauna.order[a] != Fauna.ORDER_HUNT) {
            targetRef[i] = -1;
            states[i] = STATE_IDLE_WANDER;
            return;
        }
        if (slot >= 0) {
            targetTileX[i] = g.store.getStorageWorldX(slot);
            targetTileY[i] = g.store.getStorageWorldY(slot);
            if (!moveTowardsTarget(i) || g.store.withdraw(slot, ITEM_HUNT_GEAR, 1) <= 0) return;
            carriedItemType[i] = ITEM_HUNT_GEAR;
            carriedItemAmount[i] = 1;
        }
        states[i] = STATE_HUNT_WALK;
        timerTicks[i] = huntTicks(g, i);
    }

    private boolean tryStartCarcass(Game g, int i) {
        int best = -1, bestDist = Integer.MAX_VALUE;
        for (int a = 0; a < g.fauna.size; a++) {
            if (!g.fauna.hasCarcass(a) || g.fauna.carcassItem(g, a) == RESOURCE_NONE) continue;
            int left = g.fauna.getCarcassMeat(a) + g.fauna.getCarcassHide(a);
            for (int j = 0; j < yuggCount; j++) if (j != i && states[j] == STATE_CARCASS && targetRef[j] == a) left -= capacity(j, g);
            int dx = g.fauna.x[a] - (int) tilePosX[i], dy = g.fauna.y[a] - (int) tilePosY[i], d = dx * dx + dy * dy;
            if (left > 0 && d < bestDist) {
                bestDist = d;
                best = a;
            }
        }
        if (best < 0) return false;
        targetRef[i] = best;
        states[i] = STATE_CARCASS;
        return true;
    }

    private void carryCarcass(Game g, int i) {
        int a = targetRef[i];
        byte item = a >= 0 && a < g.fauna.size ? g.fauna.carcassItem(g, a) : RESOURCE_NONE;
        if (item != RESOURCE_NONE) {
            targetTileX[i] = g.fauna.x[a];
            targetTileY[i] = g.fauna.y[a];
            if (!moveTowardsTarget(i)) return;
            carriedItemType[i] = item;
            carriedItemAmount[i] = (short) g.fauna.takeCarcass(a, item, capacity(i, g));
        }
        targetRef[i] = -1;
        states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
    }

    // Kervancının adımları: hayvanı al, kaynağa git (targetRef maden veya depo), boşalt, ahıra dön
    public static final byte STATE_DROVE_FETCH = 27, STATE_DROVE_MINE = 28, STATE_DROVE_DEPOT = 29, STATE_DROVE_UNLOAD = 30, STATE_DROVE_RETURN = 31;
    private static final int NEAR_ROPE = 2;

    boolean isDriving(int i) {
        return i < yuggCount && jobRoles[i] == JOB_DROVER && states[i] >= STATE_DROVE_FETCH && states[i] <= STATE_DROVE_RETURN;
    }

    /** İzinli yerlerden, başka kervancıların payı düşülünce en çok malzemesi kalanı seçer. */
    private boolean chooseSource(Game g, int i) {
        int best = 0, bestRef = -1, bestDist = 0;
        byte bestState = 0;
        for (int k = 0; k < g.mines.getMineCount() + g.store.getStorageCount(); k++) {
            boolean mine = k < g.mines.getMineCount();
            int ref = mine ? k : k - g.mines.getMineCount();
            byte state = mine ? STATE_DROVE_MINE : STATE_DROVE_DEPOT;
            byte item = sourceItem(g, state, ref);
            if (item == RESOURCE_NONE) continue;
            int amount = mine ? g.mines.getTotalReserveInMine(ref) : g.store.getStoredAmount(ref, item);
            for (int j = 0; j < yuggCount; j++) if (j != i && states[j] == state && targetRef[j] == ref) amount -= Fauna.LIZARD_LOAD;
            int dx = sourceX(g, state, ref) - (int) tilePosX[i], dy = sourceY(g, state, ref) - (int) tilePosY[i], d = dx * dx + dy * dy;
            if (amount > best || amount == best && amount > 0 && d < bestDist) {
                best = amount;
                bestRef = ref;
                bestState = state;
                bestDist = d;
            }
        }
        if (bestRef < 0) return false;
        states[i] = bestState;
        targetRef[i] = bestRef;
        return true;
    }

    private static int sourceX(Game g, byte state, int ref) { return state == STATE_DROVE_MINE ? g.mines.getMineWorldX(ref) : g.store.getStorageWorldX(ref); }
    private static int sourceY(Game g, byte state, int ref) { return state == STATE_DROVE_MINE ? g.mines.getMineWorldY(ref) : g.store.getStorageWorldY(ref); }

    /** Kaynaktan alınacak ürün; yer kapalıysa, boşsa ya da ürünün gideceği izinli depo yoksa RESOURCE_NONE. */
    private static byte sourceItem(Game g, byte state, int ref) {
        if (state == STATE_DROVE_DEPOT) return ref >= 0 && ref < g.store.getStorageCount() ? g.store.caravanItem(ref) : RESOURCE_NONE;
        if (state != STATE_DROVE_MINE || ref < 0 || ref >= g.mines.getMineCount() || !g.mines.isMineBuilt(ref) || !g.mines.allowsCaravan(ref)) return RESOURCE_NONE;
        byte ore = g.nextOre(ref);
        return ore != RESOURCE_NONE && g.store.caravanDrop(ore, -1, g.mines.getMineWorldX(ref), g.mines.getMineWorldY(ref)) >= 0 ? ore : RESOURCE_NONE;
    }

    /** Yapacak iş yoksa false döner. */
    private boolean drive(Game g, int i) {
        Fauna f = g.fauna;
        StorageManager store = g.store;
        int m = f.ledBy(i), wx = (int) tilePosX[i], wy = (int) tilePosY[i];
        boolean roped = m >= 0 && f.isRoped(m);
        if (m >= 0 && !roped) {
            if (carriedItemAmount[i] > 0) return false;
            boolean penned = f.isPenned(m);
            states[i] = STATE_DROVE_FETCH;
            targetTileX[i] = penned ? g.sites.x[f.barnOf(m)] : (int) Math.floor(f.mountX[m]);
            targetTileY[i] = penned ? g.sites.y[f.barnOf(m)] : (int) Math.floor(f.mountY[m]);
            if (moveTowardsTarget(i)) f.rope(g, m);
            return true;
        }
        if (roped && f.distanceToLeader(g, m) > NEAR_ROPE + .5f) return true; // Geride kalan hayvanı bekler
        byte load = roped ? f.getCargoType(m) : carriedItemAmount[i] > 0 ? carriedItemType[i] : RESOURCE_NONE;
        if (load != RESOURCE_NONE) {
            int from = states[i] == STATE_DROVE_UNLOAD ? targetRef[i] : -1;
            int slot = store.caravanDrop(load, from, wx, wy);
            if (slot < 0) slot = store.findDropSlot(wx, wy, load); // Yoldayken bütün izinli depolar kapandı veya doldu
            states[i] = STATE_DROVE_UNLOAD;
            if (slot < 0) return true;
            targetTileX[i] = store.getStorageWorldX(slot);
            targetTileY[i] = store.getStorageWorldY(slot);
            if (!moveTowardsTarget(i) || roped && f.distanceToLeader(g, m) > NEAR_ROPE) return true;
            int stored = store.deposit(slot, load, roped ? f.getCargoAmount(m) : carriedItemAmount[i]);
            if (roped) f.unload(m, stored);
            else carriedItemAmount[i] -= (short) stored;
            if (!roped && carriedItemAmount[i] <= 0) carriedItemType[i] = RESOURCE_NONE;
            if (stored > 0) g.emit(WorldEvents.EVT_DELIVERY, targetTileX[i] + .5f, targetTileY[i] + .5f, load, stored, 0);
            return true;
        }
        if (roped && !f.isHarnessed(m)) { // Koşum bir kez takılır, eskimez
            int slot = store.findNearestStorageWithItem(wx, wy, ITEM_HARNESS);
            if (slot >= 0) {
                states[i] = STATE_DROVE_FETCH;
                targetTileX[i] = store.getStorageWorldX(slot);
                targetTileY[i] = store.getStorageWorldY(slot);
                if (moveTowardsTarget(i) && store.withdraw(slot, ITEM_HARNESS, 1) > 0) f.fitHarness(m);
                return true;
            }
        }
        boolean underway = sourceItem(g, states[i], targetRef[i]) != RESOURCE_NONE;
        if (!underway && !chooseSource(g, i)) {
            targetRef[i] = -1;
            if (!roped) return false;
            if (f.barnOf(m) < 0) {
                f.release(m);
                return false;
            }
            states[i] = STATE_DROVE_RETURN;
            targetTileX[i] = g.sites.x[f.barnOf(m)];
            targetTileY[i] = g.sites.y[f.barnOf(m)];
            if (moveTowardsTarget(i)) f.release(m);
            return true;
        }
        // Yola çıkmış kervancı boşalan hayvana dönmez; yoksa uzak madende hayvan elden ele dolaşır, yük hiç taşınmaz
        if (!roped && !underway) {
            int free = f.nearestFreePack(tilePosX[i], tilePosY[i]);
            if (free >= 0) {
                f.claim(free, i);
                states[i] = STATE_DROVE_FETCH;
                targetRef[i] = -1;
                return true;
            }
        }
        targetTileX[i] = sourceX(g, states[i], targetRef[i]);
        targetTileY[i] = sourceY(g, states[i], targetRef[i]);
        if (!moveTowardsTarget(i) || roped && f.distanceToLeader(g, m) > NEAR_ROPE) return true;
        boolean mine = states[i] == STATE_DROVE_MINE;
        byte item = sourceItem(g, states[i], targetRef[i]);
        int want = Math.min(roped ? f.packCapacity(g, m) : capacity(i, g), store.getRemainingSpaceFor(item));
        int taken = mine ? g.mines.withdrawReserve(targetRef[i], item, want) : store.withdraw(targetRef[i], item, want);
        if (roped) {
            f.load(m, item, taken);
        } else if (taken > 0) {
            carriedItemType[i] = item;
            carriedItemAmount[i] = (short) taken;
        }
        if (mine || taken <= 0) targetRef[i] = -1;
        states[i] = STATE_DROVE_UNLOAD;
        return true;
    }

    private static boolean isBarnWork(byte state) { return state >= STATE_FEED_PICKUP && state <= STATE_BARN_COLLECT; }

    private boolean barnClaimed(int b, byte from, byte to, int except) {
        for (int j = 0; j < yuggCount; j++) if (j != except && targetRef[j] == b && states[j] >= from && states[j] <= to) return true;
        return false;
    }

    /** Yemlik mantar, sofra ve sunu payından artıyorsa verilir. */
    private byte feedItem(Game g) {
        if (g.store.getTotalStoredAcrossAll(ITEM_PULP) > 0) return ITEM_PULP;
        int spare = g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) - 2 * yuggCount - g.demand.remaining(RESOURCE_WILD_MUSHROOM);
        return spare >= CARRY_CAPACITY_PER_YUGG ? RESOURCE_WILD_MUSHROOM : RESOURCE_NONE;
    }

    /** Önce aç ahır, sonra kesim, sonra ahırda bekleyen et ve kitin. */
    private boolean tryStartBarnTask(Game g, int i) {
        Sites s = g.sites;
        if (s.count[Sites.BARN] == 0) return false;
        byte best = 0;
        int bestBarn = -1, bestDist = Integer.MAX_VALUE;
        byte feed = feedItem(g);
        for (int b = 0; b < s.size; b++) {
            if (s.type[b] != Sites.BARN || !s.built[b]) continue;
            int herd = g.fauna.herd(b);
            byte work = 0;
            if (herd > 0 && s.inA[b] * 2 <= Sites.feedCapacity(s.level[b]) && feed != RESOURCE_NONE
                    && !barnClaimed(b, STATE_FEED_PICKUP, STATE_FEED_DROP, i)) work = STATE_FEED_PICKUP;
            else if (s.culling[b] && s.outBuf[b] < 3 * Fauna.SLAUGHTER_MEAT && !barnClaimed(b, STATE_SLAUGHTER, STATE_SLAUGHTER, i)) work = STATE_SLAUGHTER;
            else if (barnProduct(g, b) != RESOURCE_NONE && !barnClaimed(b, STATE_BARN_COLLECT, STATE_BARN_COLLECT, i)) work = STATE_BARN_COLLECT;
            if (work == 0) continue;
            int dx = s.x[b] - (int) tilePosX[i], dy = s.y[b] - (int) tilePosY[i], d = dx * dx + dy * dy;
            if (best == 0 || work < best || work == best && d < bestDist) {
                best = work;
                bestBarn = b;
                bestDist = d;
            }
        }
        if (bestBarn < 0) return false;
        targetRef[i] = bestBarn;
        states[i] = best;
        timerTicks[i] = SLAUGHTER_TICKS;
        return true;
    }

    /** Ahırda taşınmayı bekleyen ve depoda yeri olan ürün. */
    private static byte barnProduct(Game g, int b) {
        if (g.sites.outBuf[b] > 0 && g.store.getRemainingSpaceFor(ITEM_MEAT) > 0) return ITEM_MEAT;
        return g.sites.inB[b] > 0 && g.store.getRemainingSpaceFor(ITEM_CHITIN) > 0 ? ITEM_CHITIN : RESOURCE_NONE;
    }

    private void updateBarnTask(Game g, int i) {
        Sites s = g.sites;
        int b = targetRef[i];
        boolean done = b < 0 || b >= s.size || s.type[b] != Sites.BARN;
        if (!done && states[i] == STATE_FEED_PICKUP) {
            byte feed = feedItem(g);
            int slot = feed == RESOURCE_NONE ? -1 : g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], feed);
            if (slot < 0) {
                done = true;
            } else {
                targetStorageSlot[i] = slot;
                targetTileX[i] = g.store.getStorageWorldX(slot);
                targetTileY[i] = g.store.getStorageWorldY(slot);
                if (moveTowardsTarget(i)) {
                    int taken = g.store.withdraw(slot, feed, capacity(i, g));
                    carriedItemType[i] = feed;
                    carriedItemAmount[i] = (short) taken;
                    states[i] = STATE_FEED_DROP;
                    done = taken <= 0;
                }
            }
        } else if (!done) {
            targetTileX[i] = s.x[b];
            targetTileY[i] = s.y[b];
            if (!moveTowardsTarget(i)) return;
            if (states[i] == STATE_FEED_DROP) {
                // Bir mantar iki posanın yerini tutar
                int worth = carriedItemType[i] == ITEM_PULP ? 1 : 2, room = Sites.feedCapacity(s.level[b]) - s.inA[b];
                int used = Math.min(carriedItemAmount[i], (room + worth - 1) / worth);
                s.inA[b] += (short) (used * worth);
                carriedItemAmount[i] -= (short) used;
                g.emit(WorldEvents.EVT_SPEND, s.x[b] + .5f, s.y[b] + .5f, carriedItemType[i], used, 0);
                if (carriedItemAmount[i] == 0) carriedItemType[i] = RESOURCE_NONE;
            } else if (states[i] == STATE_SLAUGHTER) {
                if (!s.culling[b]) done = true;
                else if (--timerTicks[i] > 0) return;
                else g.fauna.slaughter(g, b);
            } else {
                byte item = barnProduct(g, b);
                if (item != RESOURCE_NONE) {
                    int left = item == ITEM_MEAT ? s.outBuf[b] : s.inB[b], take = Math.min(left, capacity(i, g));
                    if (item == ITEM_MEAT) s.outBuf[b] -= (short) take;
                    else s.inB[b] -= (short) take;
                    carriedItemType[i] = item;
                    carriedItemAmount[i] = (short) take;
                }
            }
            done = true;
        }
        if (!done) return;
        targetRef[i] = -1;
        if (carriedItemAmount[i] <= 0) carriedItemType[i] = RESOURCE_NONE;
        states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
    }

    private void updateLairTask(Game g, int i) {
        int l = targetRef[i];
        if (l < 0 || l >= g.fauna.lairCount || g.fauna.lairState[l] != Fauna.LAIR_ACTIVE
                || g.fauna.lairOrder[l] == Fauna.LAIR_ORDER_NONE) {
            targetRef[i] = -1;
            states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
            return;
        }
        boolean pacify = g.fauna.lairOrder[l] == Fauna.LAIR_ORDER_PACIFY;
        if (states[i] == STATE_LAIR_FEED_PICKUP) {
            if (!pacify) {
                targetRef[i] = -1;
                states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                return;
            }
            int needed = Fauna.LAIR_PACIFY_MUSHROOM_COST
                    - (carriedItemType[i] == RESOURCE_WILD_MUSHROOM ? carriedItemAmount[i] : 0);
            if (needed <= 0) {
                states[i] = STATE_LAIR_WORK;
                targetTileX[i] = g.fauna.lairX[l];
                targetTileY[i] = g.fauna.lairY[l];
                timerTicks[i] = 24;
                return;
            }
            int sSlot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], RESOURCE_WILD_MUSHROOM);
            if (sSlot < 0) {
                if (carriedItemAmount[i] == 0) {
                    targetRef[i] = -1;
                    states[i] = STATE_IDLE_WANDER;
                }
                return;
            }
            targetStorageSlot[i] = sSlot;
            targetTileX[i] = g.store.getStorageWorldX(sSlot);
            targetTileY[i] = g.store.getStorageWorldY(sSlot);
            if (moveTowardsTarget(i)) {
                int taken = g.store.withdraw(sSlot, RESOURCE_WILD_MUSHROOM, needed);
                if (taken > 0) {
                    carriedItemType[i] = RESOURCE_WILD_MUSHROOM;
                    carriedItemAmount[i] += (short) taken;
                    if (carriedItemAmount[i] >= Fauna.LAIR_PACIFY_MUSHROOM_COST) {
                        states[i] = STATE_LAIR_WORK;
                        targetTileX[i] = g.fauna.lairX[l];
                        targetTileY[i] = g.fauna.lairY[l];
                        timerTicks[i] = 24;
                    }
                }
            }
        } else if (states[i] == STATE_LAIR_WORK) {
            targetTileX[i] = g.fauna.lairX[l];
            targetTileY[i] = g.fauna.lairY[l];
            if (moveTowardsTarget(i)) {
                if (--timerTicks[i] <= 0) {
                    if (pacify) {
                        if (carriedItemType[i] == RESOURCE_WILD_MUSHROOM
                                && carriedItemAmount[i] >= Fauna.LAIR_PACIFY_MUSHROOM_COST) {
                            carriedItemAmount[i] -= Fauna.LAIR_PACIFY_MUSHROOM_COST;
                            if (carriedItemAmount[i] <= 0) {
                                carriedItemAmount[i] = 0;
                                carriedItemType[i] = RESOURCE_NONE;
                            }
                            g.fauna.completeLairPacify(g, l);
                        }
                    } else {
                        g.fauna.completeLairClear(g, l);
                    }
                    targetRef[i] = -1;
                    states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                }
            }
        }
    }

    void onLairOrderCancelled(int lairIdx) {
        for (int i = 0; i < yuggCount; i++) {
            if ((states[i] == STATE_LAIR_FEED_PICKUP || states[i] == STATE_LAIR_WORK)
                    && targetRef[i] == lairIdx) {
                targetRef[i] = -1;
                states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
            }
        }
    }

    private void updateFaunaTask(Game g, int i) {
        int a = targetRef[i];
        if (a < 0 || a >= g.fauna.size || g.fauna.respawn[a] != 0) {
            if (a >= 0 && a < g.fauna.size) g.fauna.engaged[a] = false;
            targetRef[i] = -1;
            states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
            return;
        }
        if (states[i] == STATE_HUNT_WALK) {
            if (g.fauna.order[a] == Fauna.ORDER_TAME) {
                g.fauna.engaged[a] = false;
                targetRef[i] = -1;
                states[i] = STATE_IDLE_WANDER;
                return;
            }
            targetTileX[i] = g.fauna.x[a];
            targetTileY[i] = g.fauna.y[a];
            if (moveTowardsTarget(i)) {
                g.fauna.engaged[a] = true;
                if (--timerTicks[i] <= 0) {
                    g.fauna.completeHunt(g, a);
                    if (g.fauna.isBeast(a)) {
                        if (carriedItemAmount[i] == 0) { // Takım yoksa hayvan avcıyı hırpalar
                            fear[i] = clamp(fear[i] + BEAST_FEAR);
                            energy[i] = clamp(energy[i] - BEAST_WOUND);
                        }
                        carriedItemType[i] = RESOURCE_NONE;
                        carriedItemAmount[i] = 0;
                        states[i] = STATE_CARCASS;
                        return;
                    }
                    targetRef[i] = -1;
                    carriedItemType[i] = ITEM_MEAT;
                    carriedItemAmount[i] = (short) g.moreFood(g.demand.hasBlessing(Blessings.BOUNTIFUL_SPORES) ? 18 : 12);
                    states[i] = STATE_WALK_TO_STORAGE_DROP;
                }
            }
        } else if (states[i] == STATE_TAME_FEED_PICKUP) {
            if (g.fauna.order[a] != Fauna.ORDER_TAME) {
                targetRef[i] = -1;
                states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                return;
            }
            int needed = 6 - (carriedItemType[i] == RESOURCE_WILD_MUSHROOM ? carriedItemAmount[i] : 0);
            if (needed <= 0) {
                states[i] = STATE_TAME_WALK;
                timerTicks[i] = 15;
                return;
            }
            int sSlot = g.store.findNearestStorageWithItem((int) tilePosX[i], (int) tilePosY[i], RESOURCE_WILD_MUSHROOM);
            if (sSlot < 0) {
                if (carriedItemAmount[i] == 0) {
                    targetRef[i] = -1;
                    states[i] = STATE_IDLE_WANDER;
                }
                return;
            }
            targetStorageSlot[i] = sSlot;
            targetTileX[i] = g.store.getStorageWorldX(sSlot);
            targetTileY[i] = g.store.getStorageWorldY(sSlot);
            if (moveTowardsTarget(i)) {
                int taken = g.store.withdraw(sSlot, RESOURCE_WILD_MUSHROOM, needed);
                if (taken > 0) {
                    carriedItemType[i] = RESOURCE_WILD_MUSHROOM;
                    carriedItemAmount[i] += (short) taken;
                    if (carriedItemAmount[i] >= 6) {
                        states[i] = STATE_TAME_WALK;
                        timerTicks[i] = 15;
                    }
                }
            }
        } else if (states[i] == STATE_TAME_WALK) {
            if (g.fauna.order[a] != Fauna.ORDER_TAME || carriedItemType[i] != RESOURCE_WILD_MUSHROOM || carriedItemAmount[i] < 6) {
                g.fauna.engaged[a] = false;
                targetRef[i] = -1;
                states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                return;
            }
            targetTileX[i] = g.fauna.x[a];
            targetTileY[i] = g.fauna.y[a];
            if (moveTowardsTarget(i)) {
                g.fauna.engaged[a] = true;
                if (--timerTicks[i] <= 0) {
                    carriedItemAmount[i] -= 6;
                    if (carriedItemAmount[i] <= 0) {
                        carriedItemAmount[i] = 0;
                        carriedItemType[i] = RESOURCE_NONE;
                    }
                    g.fauna.completeTame(a);
                    g.emit(WorldEvents.EVT_SPEND, g.fauna.x[a] + 0.5f, g.fauna.y[a] + 0.5f, RESOURCE_WILD_MUSHROOM, 6, 0);
                    targetRef[i] = -1;
                    states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                }
            }
        }
    }

    void onFaunaOrderCancelled(int animalIdx) {
        for (int i = 0; i < yuggCount; i++) {
            if ((states[i] == STATE_HUNT_WALK || states[i] == STATE_HUNT_GEAR || states[i] == STATE_TAME_FEED_PICKUP || states[i] == STATE_TAME_WALK)
                    && targetRef[i] == animalIdx) {
                targetRef[i] = -1;
                states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
            }
        }
    }

    private void interruptForPhysicalNeed(Game g, int i, byte newNeedState) {
        if (states[i] == STATE_INSIDE_MINE_WORKING && assignedMineSlot[i] >= 0 && assignedMineSlot[i] < g.mines.getMineCount()) {
            int mSlot = assignedMineSlot[i];
            g.mines.onWorkerLeftTunnelTemporarily(mSlot, assignedTunnelIdx[i]);
            tilePosX[i] = g.mines.getMineWorldX(mSlot) + 0.5f;
            tilePosY[i] = g.mines.getMineWorldY(mSlot) + 0.8f;
        }
        if ((states[i] == STATE_HUNT_WALK || states[i] == STATE_TAME_WALK) && targetRef[i] >= 0 && targetRef[i] < g.fauna.size) {
            g.fauna.engaged[targetRef[i]] = false;
        }
        station[i] = -1;
        buildKind[i] = BUILD_NONE;
        buildSlot[i] = -1;
        targetRef[i] = -1;
        sleeping[i] = false;
        states[i] = newNeedState;
        timerTicks[i] = 16;
    }

    private boolean updatePhysicalNeeds(Game g, int i) {
        StorageManager store = g.store;
        int wx = (int) tilePosX[i], wy = (int) tilePosY[i];

        if (states[i] == STATE_FEAST_WALK || states[i] == STATE_FEAST) return feast(g, i);

        // Zaten bir ihtiyaç yolculuğunda / dinlenmede ise sürdür
        if (states[i] == STATE_NEED_SLEEP) {
            if (sleeping[i]) {
                return true; // Konutta veya barınakta fiziksel olarak dinleniyor
            }
            int homeIdx = g.sites.findNearestBuiltOfType(Sites.HOME, wx, wy);
            if (homeIdx >= 0) {
                targetRef[i] = homeIdx;
                targetTileX[i] = g.sites.x[homeIdx];
                targetTileY[i] = g.sites.y[homeIdx];
            } else {
                targetRef[i] = -1;
                targetTileX[i] = 31 + (i % 3);
                targetTileY[i] = 33 + ((i / 3) % 2);
                while (targetTileY[i] < 48 && Pathfinder.isHardObstacle(g.world, targetTileX[i], targetTileY[i])) targetTileY[i]++; // Orada yapı varsa önünde yatar
            }
            if (moveTowardsTarget(i)) {
                sleeping[i] = true;
            }
            return true;
        }
        if (states[i] == STATE_NEED_FOOD) {
            if (hunger[i] < 20) {
                states[i] = STATE_IDLE_WANDER;
                return false;
            }
            int foodSlot = store.findNearestStorageWithFood(wx, wy);
            if (foodSlot < 0) {
                states[i] = STATE_IDLE_WANDER;
                return false;
            }
            targetStorageSlot[i] = foodSlot;
            targetTileX[i] = store.getStorageWorldX(foodSlot);
            targetTileY[i] = store.getStorageWorldY(foodSlot);
            if (moveTowardsTarget(i)) {
                if (store.withdraw(foodSlot, ITEM_MEAT, 1) > 0) {
                    hunger[i] = 0;
                    energy[i] = clamp(energy[i] + 10);
                } else if (store.withdraw(foodSlot, RESOURCE_WILD_MUSHROOM, 1) > 0) {
                    hunger[i] = 0;
                }
                states[i] = STATE_IDLE_WANDER;
            }
            return true;
        }
        if (states[i] == STATE_NEED_CALM) {
            if (fear[i] < 20) {
                states[i] = STATE_IDLE_WANDER;
                return false;
            }
            byte remedy = calmingItem(g);
            int salveSlot = remedy == RESOURCE_NONE ? -1 : store.findNearestStorageWithItem(wx, wy, remedy);
            int shrineIdx = g.sites.findNearestBuiltOfType(Sites.SHRINE, wx, wy);
            if (salveSlot < 0 && shrineIdx < 0) {
                states[i] = STATE_IDLE_WANDER;
                return false;
            }
            boolean useSalve = salveSlot >= 0;
            if (useSalve && shrineIdx >= 0) {
                int dsx = store.getStorageWorldX(salveSlot) - wx, dsy = store.getStorageWorldY(salveSlot) - wy;
                int dtx = g.sites.x[shrineIdx] - wx, dty = g.sites.y[shrineIdx] - wy;
                useSalve = (dsx * dsx + dsy * dsy) <= (dtx * dtx + dty * dty);
            }
            if (useSalve) {
                targetStorageSlot[i] = salveSlot;
                targetTileX[i] = store.getStorageWorldX(salveSlot);
                targetTileY[i] = store.getStorageWorldY(salveSlot);
                if (moveTowardsTarget(i)) {
                    if (store.withdraw(salveSlot, remedy, 1) > 0) {
                        fear[i] = remedy == ITEM_CALM_MUSHROOM ? clamp(fear[i] - 40) : 0;
                        if (remedy == ITEM_GLOWING_MUSHROOM_EXTRACT) obedience[i] = 100;
                        if (remedy != ITEM_CALM_MUSHROOM) energy[i] = 100;
                    }
                    states[i] = STATE_IDLE_WANDER;
                }
            } else {
                targetRef[i] = shrineIdx;
                targetTileX[i] = g.sites.x[shrineIdx];
                targetTileY[i] = g.sites.y[shrineIdx];
                if (moveTowardsTarget(i) && --timerTicks[i] <= 0) {
                    fear[i] = clamp(fear[i] - 35);
                    obedience[i] = clamp(obedience[i] + 15);
                    targetRef[i] = -1;
                    states[i] = STATE_IDLE_WANDER;
                }
            }
            return true;
        }

        // Sırtında malzeme taşımayan Yugg'larda kritik ihtiyaç eşiği kontrolü
        if (carriedItemAmount[i] == 0) {
            if (energy[i] < 12) {
                interruptForPhysicalNeed(g, i, STATE_NEED_SLEEP);
                return true;
            }
            if (hunger[i] >= 60 && store.findNearestStorageWithFood(wx, wy) >= 0) {
                interruptForPhysicalNeed(g, i, STATE_NEED_FOOD);
                return true;
            }
            if (fear[i] >= 45 && (calmingItem(g) != RESOURCE_NONE
                    || g.sites.findNearestBuiltOfType(Sites.SHRINE, wx, wy) >= 0)) {
                interruptForPhysicalNeed(g, i, STATE_NEED_CALM);
                return true;
            }
            if (joy[i] == 0 && g.sites.count[Sites.TAVERN] > 0 && (g.time + 7L * i) % 40 == 0 && visitTavern(g, i)) return true;
        }
        return false;
    }

    // --- ŞENLİK EVİ (Aşama 11) ---
    public static final byte STATE_FEAST_WALK = 40, STATE_FEAST = 41;

    /** Karnı tok, uykusunu almış Yugg boş yeri olan en yakın şenlik evine gider; likör konuk sayısına yetmeli. */
    private boolean visitTavern(Game g, int i) {
        if (hunger[i] >= 50 || energy[i] < 25 || g.underAttack()) return false;
        int best = -1, bestDist = Integer.MAX_VALUE, coming = 0;
        for (int j = 0; j < yuggCount; j++) if (states[j] == STATE_FEAST_WALK) coming++;
        if (Tavern.liquor(g) <= coming) return false;
        for (int s = 0; s < g.sites.size; s++) {
            if (!g.sites.built[s] || g.sites.type[s] != Sites.TAVERN || guests(s) >= Tavern.GUESTS) continue;
            int dx = g.sites.x[s] - (int) tilePosX[i], dy = g.sites.y[s] - (int) tilePosY[i], d = dx * dx + dy * dy;
            if (d >= bestDist) continue;
            bestDist = d;
            best = s;
        }
        if (best < 0) return false;
        interruptForPhysicalNeed(g, i, STATE_FEAST_WALK);
        targetRef[i] = best;
        return true;
    }

    public int guests(int tavern) {
        int n = 0;
        for (int j = 0; j < yuggCount; j++) if ((states[j] == STATE_FEAST_WALK || states[j] == STATE_FEAST) && targetRef[j] == tavern) n++;
        return n;
    }

    private boolean feast(Game g, int i) {
        int s = targetRef[i];
        boolean open = s >= 0 && s < g.sites.size && g.sites.built[s] && g.sites.type[s] == Sites.TAVERN && !g.underAttack();
        if (open && states[i] == STATE_FEAST_WALK) {
            targetTileX[i] = g.sites.x[s];
            targetTileY[i] = g.sites.y[s];
            if (!moveTowardsTarget(i)) {
                if (wpLen[i] >= 0) return true;
                open = false;
            } else if (Tavern.liquor(g) > 0) {
                g.store.withdrawAcrossAll(ITEM_MUSHROOM_LIQUOR, 1);
                states[i] = STATE_FEAST;
                timerTicks[i] = Tavern.STAY_TICKS;
                return true;
            } else open = false;
        }
        if (open && --timerTicks[i] > 0) return true;
        if (open) joy[i] = Tavern.JOY_SECONDS;
        targetRef[i] = -1;
        states[i] = STATE_IDLE_WANDER;
        return false;
    }

    void onSiteDemolished(int removedIdx, int lastIdx) {
        for (int i = 0; i < yuggCount; i++) {
            if (station[i] == removedIdx) {
                station[i] = -1;
                if (carriedItemAmount[i] == 0) states[i] = STATE_IDLE_WANDER;
            } else if (station[i] == lastIdx) {
                station[i] = removedIdx;
            }
            if (buildKind[i] == BUILD_SITE) {
                if (buildSlot[i] == removedIdx) {
                    buildKind[i] = BUILD_NONE;
                    buildSlot[i] = -1;
                    states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                } else if (buildSlot[i] == lastIdx) {
                    buildSlot[i] = removedIdx;
                }
            }
            if ((states[i] == STATE_FEAST_WALK || states[i] == STATE_FEAST || states[i] == STATE_SLAG_PICKUP || states[i] == STATE_NEED_SLEEP || states[i] == STATE_NEED_CALM || isBarnWork(states[i]))
                    && targetRef[i] >= 0) {
                if (targetRef[i] == removedIdx) {
                    targetRef[i] = -1;
                    if (states[i] == STATE_SLAG_PICKUP) states[i] = STATE_IDLE_WANDER;
                    if (isBarnWork(states[i])) states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                } else if (targetRef[i] == lastIdx) {
                    targetRef[i] = removedIdx;
                }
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
            if (buildKind[i] == BUILD_STORAGE) {
                if (buildSlot[i] == removedSlot) {
                    buildKind[i] = BUILD_NONE;
                    buildSlot[i] = -1;
                    states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                } else if (buildSlot[i] == lastSlot) {
                    buildSlot[i] = removedSlot;
                }
            }
        }
    }

    void onMineDemolished(MineManager mineManager, int removedSlot, int lastSlot) {
        int wx = mineManager.getMineWorldX(removedSlot);
        int wy = mineManager.getMineWorldY(removedSlot);
        for (int i = 0; i < yuggCount; i++) {
            if (buildKind[i] == BUILD_MINE) {
                if (buildSlot[i] == removedSlot) {
                    buildKind[i] = BUILD_NONE;
                    buildSlot[i] = -1;
                    states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
                } else if (buildSlot[i] == lastSlot) {
                    buildSlot[i] = removedSlot;
                }
            }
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
                abandonTask(i);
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

    int unclaimed(DivineDemand demand, byte item) {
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
    private int[] jobCounts = new int[TOTAL_JOB_TYPES];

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
        sleeping[id] = false;
        station[id] = -1;
        buildKind[id] = BUILD_NONE;
        buildSlot[id] = -1;
        buildRes[id] = RESOURCE_NONE;
        buildAmt[id] = 0;
        targetRef[id] = -1;
        garden[id] = -1;
        wpLen[id] = 0;
        wpIdx[id] = 0;
        pathGoalX[id] = (int) startTileX;
        pathGoalY[id] = (int) startTileY;
        pathCooldown[id] = 0;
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
        if (newJob <= JOB_IDLE || newJob >= TOTAL_JOB_TYPES || newJob == JOB_MINE_WORKER || newJob == JOB_SOLDIER || jobCounts[JOB_IDLE] <= 0) {
            return false;
        }
        for (int i = 0; i < yuggCount; i++) {
            if (jobRoles[i] == JOB_IDLE) {
                jobCounts[JOB_IDLE]--;
                jobRoles[i] = newJob;
                jobCounts[newJob]++;
                abandonTask(i);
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
        if (currentJob <= JOB_IDLE || currentJob >= TOTAL_JOB_TYPES || currentJob == JOB_MINE_WORKER || currentJob == JOB_SOLDIER || jobCounts[currentJob] <= 0) {
            return false;
        }
        for (int i = yuggCount - 1; i >= 0; i--) {
            if (jobRoles[i] == currentJob) {
                abandonTask(i);
                jobCounts[currentJob]--;
                jobRoles[i] = JOB_IDLE;
                jobCounts[JOB_IDLE]++;
                states[i] = carriedItemAmount[i] > 0 ? STATE_WALK_TO_STORAGE_DROP : STATE_IDLE_WANDER;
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

        abandonTask(bestYugg);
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
        abandonTask(chosenYugg);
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
        this.activeWorld = world;
        this.activeGame = game;
        try {
        CentralAltar altar = world.getCentralAltar();

        if (game != null) mineManager.clearTooled();
        for (int i = 0; i < yuggCount; i++) {
            byte role = jobRoles[i];
            if (game != null && role == JOB_SOLDIER) {
                soldier(game, i);
                continue;
            }
            if (game != null) {
                if (toolLife[i] > 0 && isYuggInsideMine(i)) {
                    wearTool(i, 1);
                    mineManager.addTooled(assignedMineSlot[i], assignedTunnelIdx[i]);
                }
                if (mood[i] >= FIGHT || (mood[i] == PANIC && (currentTick & 1) == 0)) continue;

                // Cüruf taşıyan Yugg cürufu normal depoya değil, mutlaka tamamlanmış bir Atık Sahasına götürür
                if (carriedItemAmount[i] > 0 && carriedItemType[i] == ITEM_SLAG) {
                    int dumpIdx = game.sites.findNearestBuiltOfType(Sites.DUMP, (int) tilePosX[i], (int) tilePosY[i]);
                    if (dumpIdx >= 0) {
                        states[i] = STATE_SLAG_DROP;
                        targetTileX[i] = game.sites.x[dumpIdx];
                        targetTileY[i] = game.sites.y[dumpIdx];
                        if (moveTowardsTarget(i)) {
                            game.sites.waste += carriedItemAmount[i];
                            carriedItemAmount[i] = 0;
                            carriedItemType[i] = RESOURCE_NONE;
                            states[i] = STATE_IDLE_WANDER;
                        }
                    } else {
                        updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
                    }
                    continue;
                }

                // Devam eden fiziksel şantiye inşası görevleri
                if (states[i] == STATE_BUILD_PICKUP || states[i] == STATE_BUILD_DELIVER || states[i] == STATE_BUILD_WORK) {
                    updateBuilderState(game, i);
                    continue;
                }

                // Devam eden fiziksel cüruf alma görevi
                if (states[i] == STATE_SLAG_PICKUP) {
                    updateSlagPickup(game, i);
                    continue;
                }

                // Devam eden fiziksel avcılık ve evcilleştirme görevleri
                if (states[i] == STATE_HUNT_WALK || states[i] == STATE_TAME_FEED_PICKUP || states[i] == STATE_TAME_WALK) {
                    updateFaunaTask(game, i);
                    continue;
                }

                if (states[i] == STATE_HUNT_GEAR) {
                    fetchHuntGear(game, i);
                    continue;
                }
                if (states[i] == STATE_CARCASS) {
                    carryCarcass(game, i);
                    continue;
                }

                // Devam eden fauna yuvası temizleme / yatıştırma görevleri
                if (states[i] == STATE_LAIR_FEED_PICKUP || states[i] == STATE_LAIR_WORK) {
                    updateLairTask(game, i);
                    continue;
                }

                if (isBarnWork(states[i])) {
                    updateBarnTask(game, i);
                    continue;
                }

                // Fiziksel ihtiyaç döngüsü (Yemek için Depo, Uyku için Konut, Korku için Tapınak/Merhem)
                if (updatePhysicalNeeds(game, i)) {
                    continue;
                }

                if (role == JOB_HUNTER && carriedItemAmount[i] == 0) {
                    if (tryStartBarnTask(game, i) || tryStartFaunaTask(game, i, true) || tryStartConstructionTask(game, i) || tryStartSlagPickup(game, i, false)) {
                        continue;
                    }
                    updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
                    continue;
                }

                if (role == JOB_FARMER && farm(game, i)) continue;

                if (role == JOB_DROVER && (carriedItemAmount[i] == 0 || states[i] == STATE_DROVE_UNLOAD)) {
                    if (drive(game, i) || tryStartConstructionTask(game, i) || tryStartSlagPickup(game, i, false)) continue;
                    updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
                    continue;
                }

                if (role == JOB_WAGONEER && carriedItemAmount[i] == 0) {
                    if (haulByWagon(game, i) || tryStartConstructionTask(game, i) || tryStartSlagPickup(game, i, false)) continue;
                    updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
                    continue;
                }

                if (role == JOB_CRAFTER && (station[i] >= 0 || carriedItemAmount[i] == 0)) {
                    if (station[i] >= 0) {
                        craft(game, i);
                        continue;
                    }
                    if (tryStartSlagPickup(game, i, true)) continue;
                    if (jobCounts[JOB_IDLE] == 0 && tryStartConstructionTask(game, i)) continue;
                    if (craft(game, i)) continue;
                    if (tryStartSlagPickup(game, i, false) || tryStartConstructionTask(game, i)) continue;
                    updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
                    continue;
                }
            }

            // 1) Eğer Yugg Maden İşçisi (JOB_MINE_WORKER) ise ve sırtında yük yoksa:
            if (role == JOB_MINE_WORKER && carriedItemAmount[i] <= 0) {
                if (game != null && assignedMineSlot[i] >= 0 && assignedMineSlot[i] < mineManager.getMineCount()
                        && !mineManager.isMineBuilt(assignedMineSlot[i])) {
                    if (tryClaimSpecificBlueprint(game, i, BUILD_MINE, assignedMineSlot[i])) {
                        continue;
                    }
                }
                if (game != null && fetchTool(i, storageManager)) continue;
                updateMineWorker(i, mineManager, altar, currentTick);
                continue;
            }

            // 2) Eğer Yugg'un sırtında yük varsa ve görevi Sunak Taşıyıcısı DEĞİLSE -> Önce Depoya bırakmalı
            if (carriedItemAmount[i] > 0 && (role != JOB_HAUL_TO_ALTAR || (game != null && game.demand.remaining(carriedItemType[i]) == 0))) {
                int storageSlot = storageManager.findDropSlot((int) tilePosX[i], (int) tilePosY[i], carriedItemType[i]);
                if (storageSlot >= 0) {
                    targetStorageSlot[i] = storageSlot;
                    targetTileX[i] = storageManager.getStorageWorldX(storageSlot);
                    targetTileY[i] = storageManager.getStorageWorldY(storageSlot);
                    states[i] = STATE_WALK_TO_STORAGE_DROP;

                    if (moveTowardsTarget(i)) {
                        int stored = storageManager.deposit(storageSlot, carriedItemType[i], carriedItemAmount[i]);
                        if (game != null && stored > 0) {
                            game.emit(WorldEvents.EVT_DELIVERY, storageManager.getStorageWorldX(storageSlot) + 0.5f,
                                    storageManager.getStorageWorldY(storageSlot) + 0.5f, carriedItemType[i], stored, 0);
                        }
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
            if (role == JOB_IDLE || role == JOB_FARMER) {
                if (game != null && (tryStartConstructionTask(game, i)
                        || tryStartSlagPickup(game, i, false)
                        || tryStartFaunaTask(game, i, false))) {
                    continue;
                }
                updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
            } else if (role >= JOB_GATHER_COPPER && role <= JOB_GATHER_MUSHROOM) {
                byte desiredResource = jobToResourceType(role);
                if (game != null && storageManager.getTotalStoredAcrossAll(desiredResource) >= game.stockLimit(desiredResource)) {
                    if (!tryStartConstructionTask(game, i) && !tryStartSlagPickup(game, i, false)) {
                        updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
                    }
                    continue;
                }
                if (game != null && fetchTool(i, storageManager)) continue;
                updateGatherer(i, desiredResource, world, storageManager, altar, currentTick, game);
            } else if (role == JOB_MINE_HAULER) {
                updateMineHauler(i, storageManager, mineManager, altar, currentTick, game);
            } else if (role == JOB_HAUL_TO_ALTAR) {
                updateAltarHauler(i, world, storageManager, altar, currentTick, game);
            }
        }
        } finally {
            this.activeGame = null;
        }
    }

    /**
     * Maden Tüneli İşçisi (JOB_MINE_WORKER):
     * - STATE_WALK_TO_MINE_ENTER: Madenin kapısına doğru yürür. Kapıya vardığı anda madenin içine girer
     *   (STATE_INSIDE_MINE_WORKING), haritada görünmez olur ve MineManager içindeki aktif çalışan sayısını artırır.
     * - STATE_INSIDE_MINE_WORKING: Madenin içindedir, haritada çizilmez; üretimi MineManager.updateTick() ilerletir.
     */
    private void updateMineWorker(int i, MineManager mineManager, CentralAltar altar, long currentTick) {
        if (mineManager == null || assignedMineSlot[i] < 0 || assignedMineSlot[i] >= mineManager.getMineCount()
                || !mineManager.isMineBuilt(assignedMineSlot[i])) {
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
        } else if (!relocateMisplaced(i, storageManager)) {
            updateIdleWander(i, altar.worldX, altar.worldY, currentTick);
        }
    }

    /** Madende iş yokken filtresi değişen depodaki eski stoku ürünü kabul eden depoya taşır. */
    private boolean relocateMisplaced(int i, StorageManager store) {
        int slot = store.findMisplacedSlot((int) tilePosX[i], (int) tilePosY[i]);
        if (slot < 0) return false;
        targetStorageSlot[i] = slot;
        targetTileX[i] = store.getStorageWorldX(slot);
        targetTileY[i] = store.getStorageWorldY(slot);
        states[i] = STATE_WALK_TO_STORAGE_PICKUP;
        if (moveTowardsTarget(i)) {
            byte item = store.misplacedItem(slot);
            int taken = store.withdraw(slot, item, Math.min(capacity(i, activeGame), store.getRemainingSpaceFor(item)));
            if (taken > 0) {
                carriedItemType[i] = item;
                carriedItemAmount[i] = (short) taken;
                states[i] = STATE_WALK_TO_STORAGE_DROP;
            }
        }
        return true;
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
                timerTicks[i] = (short) (toolLife[i] > 0 ? HARVEST_DURATION_TICKS / 2 : HARVEST_DURATION_TICKS);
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
                    int rvSlot = chunk.getRichVeinSlot(lx, ly);
                    if (rvSlot >= 0) {
                        byte hazardType = chunk.getRichVeinHazard(rvSlot);
                        byte bonusOre = chunk.getRichVeinBonusOre(rvSlot);
                        short req = (short) (harvestLoad(i, game) * 3 / 2);
                        short mined = chunk.mineSurfaceResource(lx, ly, req);
                        if (mined > 0) {
                            if (game != null) {
                                int bonusStored = 0;
                                if (bonusOre != RESOURCE_NONE && storageManager.getTotalRemainingSpaceAcrossAll() > 0) {
                                    bonusStored = storageManager.depositNearest(targetTileX[i], targetTileY[i], bonusOre, 2);
                                    if (bonusStored > 0) {
                                        game.emit(WorldEvents.EVT_DELIVERY, targetTileX[i] + 0.5f, targetTileY[i] + 0.5f, bonusOre, bonusStored, 0);
                                    }
                                }
                                boolean seismic = game.demand.hasBlessing(Blessings.SEISMIC_SUPPORTS);
                                int fGain = switch (hazardType) {
                                    case VEIN_HAZARD_GAS -> 18;
                                    case VEIN_HAZARD_MAGMA -> 14;
                                    default -> 22;
                                };
                                int eLoss = switch (hazardType) {
                                    case VEIN_HAZARD_GAS -> 12;
                                    case VEIN_HAZARD_MAGMA -> 20;
                                    default -> 10;
                                };
                                if (seismic) {
                                    fGain /= 2;
                                    eLoss /= 2;
                                }
                                fear[i] = clamp(fear[i] + fGain);
                                energy[i] = clamp(energy[i] - eLoss);
                                mood[i] = obedience[i] >= 40 ? CALM : obedience[i] >= 25 ? PANIC : obedience[i] >= 10 ? FIGHT : MAD;
                                game.emit(WorldEvents.EVT_HARVEST, targetTileX[i] + 0.5f, targetTileY[i] + 0.5f, desiredResource, mined, 0);
                                game.emit(WorldEvents.EVT_VEIN_HAZARD, targetTileX[i] + 0.5f, targetTileY[i] + 0.5f, bonusOre, bonusStored, hazardType);
                            }
                            carriedItemType[i] = desiredResource;
                            carriedItemAmount[i] = mined;
                            wearTool(i, TOOL_HARVEST_WEAR);
                            states[i] = STATE_WALK_TO_STORAGE_DROP;
                            return;
                        }
                    } else {
                        short mined = chunk.mineSurfaceResource(lx, ly, harvestLoad(i, game));
                        if (mined > 0) {
                            if (game != null) {
                                game.emit(WorldEvents.EVT_HARVEST, targetTileX[i] + 0.5f, targetTileY[i] + 0.5f, desiredResource, mined, 0);
                            }
                            carriedItemType[i] = desiredResource;
                            carriedItemAmount[i] = mined;
                            wearTool(i, TOOL_HARVEST_WEAR);
                            states[i] = STATE_WALK_TO_STORAGE_DROP;
                            return;
                        }
                    }
                }
                states[i] = STATE_IDLE_WANDER;
            }
        } else {
            int storageSlot = storageManager.findNearestStorageFor((int) tilePosX[i], (int) tilePosY[i], desiredResource);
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
                if (game != null && offered > 0) {
                    game.emit(WorldEvents.EVT_ALTAR_OFFER, altar.worldX + 0.5f, altar.worldY + 0.1f, carriedItemType[i], offered, 0);
                }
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
        int baseHash = (int) ((i * 31L + currentTick * 13L) & 0x7FFFFFFF);
        int chosenX = centerX;
        int chosenY = centerY + 1;
        for (int attempt = 0; attempt < 5; attempt++) {
            int h = (baseHash + attempt * 97) & 0x7FFFFFFF;
            int candX = centerX + (h % 11) - 5;
            int candY = centerY + ((h / 11) % 9) - 4;
            if (activeWorld == null || !Pathfinder.isHardObstacle(activeWorld, candX, candY)) {
                chosenX = candX;
                chosenY = candY;
                break;
            }
        }
        targetTileX[i] = chosenX;
        targetTileY[i] = chosenY;
        timerTicks[i] = (short) (25 + (baseHash % 30));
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

    private boolean stepTowardsPoint(int i, float destX, float destY, float speed) {
        float dx = destX - tilePosX[i];
        float dy = destY - tilePosY[i];
        float distSq = dx * dx + dy * dy;
        if (distSq <= speed * speed) {
            tilePosX[i] = destX;
            tilePosY[i] = destY;
            return true;
        }
        float dist = (float) Math.sqrt(distSq);
        tilePosX[i] += (dx / dist) * speed;
        tilePosY[i] += (dy / dist) * speed;
        return false;
    }

    private static boolean boxedIn(WorldGrid world, int x, int y) {
        return Pathfinder.isHardObstacle(world, x + 1, y) && Pathfinder.isHardObstacle(world, x - 1, y)
                && Pathfinder.isHardObstacle(world, x, y + 1) && Pathfinder.isHardObstacle(world, x, y - 1);
    }

    /** Çevresine bina kurulup kapalı kalan Yugg en yakın açık kareye doğru çıkar; yoksa sonsuza dek hapis kalır. */
    private void escapeEnclosure(int i, WorldGrid world, int sx, int sy, float speed) {
        if (!boxedIn(world, sx, sy)) return;
        int bestX = 0, bestY = 0, best = Integer.MAX_VALUE;
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int d = dx * dx + dy * dy;
            if (d == 0 || d >= best || Pathfinder.isHardObstacle(world, sx + dx, sy + dy)) continue;
            best = d;
            bestX = sx + dx;
            bestY = sy + dy;
        }
        if (best < Integer.MAX_VALUE) stepTowardsPoint(i, bestX + 0.5f, bestY + 0.5f, speed);
    }

    /**
     * Kuş uçuşu düz çizgi yürüyüşü yerine binaların, kayaların, mağaraların ve sunağın etrafından dolaşan
     * A* (Pathfinder) waypoint sistemini kullanarak Yugg'u hedef kareye ilerletir.
     */
    private boolean moveTowardsTarget(int i) {
        float speed = MOVE_SPEED_TILES_PER_TICK;
        if (speedMultiplier > 0f) speed *= speedMultiplier;
        if (activeGame != null && states[i] >= STATE_DROVE_MINE && states[i] <= STATE_DROVE_RETURN && activeGame.demand.hasBlessing(Blessings.SWIFT_MOUNTS)) speed *= 1.35f;
        if (activeGame != null && activeGame.fauna.lairCount > 0 && jobRoles[i] != JOB_HUNTER
                && activeGame.fauna.isInActiveLairTerritory(tilePosX[i], tilePosY[i])) {
            speed *= 0.75f;
        }
        if (joy[i] > 0 && jobRoles[i] != JOB_SOLDIER) speed *= 1f + Tavern.SPEED_PERCENT / 100f;
        if (jobRoles[i] == JOB_SOLDIER && activeGame != null && activeGame.army.stagger[i] > 0) speed *= Army.STAGGER_SPEED;
        int gx = targetTileX[i];
        int gy = targetTileY[i];
        WorldGrid world = this.activeWorld;
        if (world == null) {
            return stepTowardsPoint(i, gx + 0.5f, gy + 0.5f, speed);
        }

        int sx = (int) Math.floor(tilePosX[i]);
        int sy = (int) Math.floor(tilePosY[i]);
        // Askerler patikaya bakmaz: en kısa yoldan, kendi hızlarıyla yürür
        Roads roads = activeGame == null || jobRoles[i] == JOB_SOLDIER ? null : activeGame.roads;
        if (roads != null && Roads.has(world, sx, sy, Roads.PATH)) speed *= Roads.PATH_SPEED;
        if (states[i] == STATE_IDLE_WANDER) roads = null; // Gezinirken yol aranmaz
        if (sx == gx && sy == gy) {
            wpLen[i] = 0;
            return stepTowardsPoint(i, gx + 0.5f, gy + 0.5f, speed);
        }

        int base = i * PATH_STRIDE;
        if (pathGoalX[i] != gx || pathGoalY[i] != gy || wpLen[i] == 0 || (wpLen[i] > 0 && wpIdx[i] >= wpLen[i])) {
            if (wpLen[i] < 0 && pathGoalX[i] == gx && pathGoalY[i] == gy && pathCooldown[i] > 0) {
                pathCooldown[i]--;
                escapeEnclosure(i, world, sx, sy, speed);
                return false;
            }
            int len = pathfinder().findPath(world, roads, sx, sy, gx, gy, wpX, wpY, base, PATH_STRIDE);
            pathGoalX[i] = gx;
            pathGoalY[i] = gy;
            wpIdx[i] = 0;
            wpLen[i] = (byte) len;
            if (len <= 0) {
                pathCooldown[i] = 15;
                escapeEnclosure(i, world, sx, sy, speed);
                return false;
            }
        } else if (wpLen[i] < 0) {
            if (pathCooldown[i] > 0) {
                pathCooldown[i]--;
                escapeEnclosure(i, world, sx, sy, speed);
                return false;
            }
            int len = pathfinder().findPath(world, roads, sx, sy, gx, gy, wpX, wpY, base, PATH_STRIDE);
            wpIdx[i] = 0;
            wpLen[i] = (byte) len;
            if (len <= 0) {
                pathCooldown[i] = 15;
                escapeEnclosure(i, world, sx, sy, speed);
                return false;
            }
        }

        int wx = wpX[base + wpIdx[i]];
        int wy = wpY[base + wpIdx[i]];

        // Yol planlandıktan sonra önümüzdeki kareye yeni bir bina/engel kurulduysa anında yeniden planla
        boolean waypointBlocked = (wx != gx || wy != gy) && Pathfinder.isHardObstacle(world, wx, wy);
        if (!waypointBlocked) {
            float dx = (wx + 0.5f) - tilePosX[i];
            float dy = (wy + 0.5f) - tilePosY[i];
            float dist = (float) Math.hypot(dx, dy);
            if (dist > 0.05f) {
                int aheadX = (int) Math.floor(tilePosX[i] + (dx / dist) * Math.min(0.48f, dist));
                int aheadY = (int) Math.floor(tilePosY[i] + (dy / dist) * Math.min(0.48f, dist));
                if ((aheadX != sx || aheadY != sy) && (aheadX != gx || aheadY != gy)
                        && Pathfinder.isHardObstacle(world, aheadX, aheadY)) {
                    waypointBlocked = true;
                }
            }
        }
        if (waypointBlocked) {
            int len = pathfinder().findPath(world, roads, sx, sy, gx, gy, wpX, wpY, base, PATH_STRIDE);
            pathGoalX[i] = gx;
            pathGoalY[i] = gy;
            wpIdx[i] = 0;
            wpLen[i] = (byte) len;
            if (len <= 0) {
                pathCooldown[i] = 15;
                escapeEnclosure(i, world, sx, sy, speed);
                return false;
            }
            wx = wpX[base];
            wy = wpY[base];
        }

        if (stepTowardsPoint(i, wx + 0.5f, wy + 0.5f, speed)) {
            wpIdx[i]++;
            if (wx == gx && wy == gy) {
                wpLen[i] = 0;
                return true;
            }
        }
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

    static byte gathererFor(byte item) {
        for (byte role = JOB_GATHER_COPPER; role <= JOB_GATHER_MUSHROOM; role++) {
            if (jobToResourceType(role) == item) return role;
        }
        return JOB_IDLE;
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

    /** Süren işin (toplama, av, üretim) kalan simülasyon adımı. */
    public int getWorkTicksLeft(int id) {
        return timerTicks[id];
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
