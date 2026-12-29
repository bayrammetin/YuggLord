package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import static com.yugglord.world.TileConstants.*;

import com.yugglord.core.Lang;

/**
 * Canavar saldırıları: ne zaman geleceği, sunağa yürüyüşü, yıktığı yapılar, havadaki cida ve kayalar.
 * Canavar düz bir çizgide sunağa ilerler; önünde yapı varsa yıkar, menziline giren askerle dövüşür.
 */
public final class Siege implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final byte ANTALAGON = 0, GOLEM = 1, DENTRA = 2, SAPLING = 3;
    public static final String[] NAMES = Lang.list("beast.antalagon", "beast.golem", "beast.dentra", "beast.filiz");
    private static final int KINDS = 3;
    /** Yugg adımı 0,15 karedir; hepsi ondan yavaştır. */
    static final float[] SPEED = {.095f, .055f, .075f, .085f};
    public static final int[] MAX_HP = {2300, 3300, 1300, 420};
    static final int[] DAMAGE = {24, 17, 20, 11}, COOLDOWN = {32, 50, 32, 26};
    /** Askere vurabildiği uzaklık; golem kaya fırlatır, Dentra-mûn sarmaşığını kırbaç gibi savurur. */
    static final float[] REACH = {2.1f, 7f, 2.9f, 1.7f};
    /** Vuruşun kaçıncı adımında hasar verdiği; çizimdeki saldırı karesi bununla eşleşir. */
    public static final int WINDUP = 9;
    private static final int BUILDING_FACTOR = 3;
    /** Yıkılan golem üç saniye sonra yeri sarsar. */
    public static final int QUAKE_DELAY = 60, QUAKE_DAMAGE = 60;
    public static final float QUAKE_RADIUS = 3.6f;
    private static final int GROWTH_PERCENT = 12;

    public static final int LIMIT = 8;
    public int size;
    final byte[] type = new byte[LIMIT];
    final float[] x = new float[LIMIT], y = new float[LIMIT];
    final int[] hp = new int[LIMIT], fullHp = new int[LIMIT], id = new int[LIMIT];
    /** Saldırının geçen adımı; -1 ise vurmuyor. */
    final int[] strike = new int[LIMIT], wait = new int[LIMIT];
    /** Golem yıkıldıysa sarsıntıya kalan süre. */
    final int[] fallen = new int[LIMIT];
    private final float[] aimX = new float[LIMIT], aimY = new float[LIMIT];
    private final boolean[] walking = new boolean[LIMIT], left = new boolean[LIMIT];
    /** Vurulan canavar ve asker bu kadar adım yavaşlar, ilk FLASH adımında kırmızı yanar. */
    public static final int STAGGER = 16, FLASH = 7;
    private static final float STAGGER_SPEED = .65f;
    private transient int[] stagger = new int[LIMIT], flash = new int[LIMIT];
    private int nextId = 1;

    // --- Havadaki cida ve kayalar ---
    public static final int SHOTS = 96;
    public static final byte SHOT_CIDA = 0, SHOT_ROCK = 1;
    private static final float SHOT_SPEED = .42f;
    public int shots;
    private final float[] fromX = new float[SHOTS], fromY = new float[SHOTS], toX = new float[SHOTS], toY = new float[SHOTS];
    private final int[] shotAge = new int[SHOTS], shotLife = new int[SHOTS], shotFoe = new int[SHOTS], shotDamage = new int[SHOTS];
    private final byte[] shotKind = new byte[SHOTS];

    // --- Yapı hasarı ve harabeler ---
    public static final int ALTAR_HP = 1600;
    private static final int SCARS = 128, REPAIR = 5;
    public int altarHp = ALTAR_HP;
    private int scars;
    private final int[] scarX = new int[SCARS], scarY = new int[SCARS], scarDamage = new int[SCARS];
    /** Bu saldırıda yağmalanıp geçilen ama yıkılmayan yapılar: son depo ve madenler. */
    private int passed;
    private final int[] passedX = new int[SCARS], passedY = new int[SCARS];
    public static final int RUBBLE = 128;
    public int rubble;
    public final int[] rubbleX = new int[RUBBLE], rubbleY = new int[RUBBLE];

    // --- Saldırı zamanı ---
    public static final int ARMY_CYCLE = 3, NORMAL_WARNING = 90 * 20;
    /** Normal modda ordu istendi mi, ilk canavar çağrıldı mı. */
    private boolean armyAsked, summoned;
    private int countdown;
    public int attacks, victories;

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        stagger = new int[LIMIT];
        flash = new int[LIMIT];
    }

    /** Vuruş parlaması: 1 yeni vuruldu, 0 parlamıyor. */
    public float flashOf(int i) { return flash[i] / (float) FLASH; }
    public byte typeOf(int i) { return type[i]; }
    public float xOf(int i) { return x[i]; }
    public float yOf(int i) { return y[i]; }
    public int hpOf(int i) { return hp[i]; }
    public int fullHpOf(int i) { return fullHp[i]; }
    public int idOf(int i) { return id[i]; }
    public int strikeOf(int i) { return strike[i]; }
    public boolean isWalking(int i) { return walking[i]; }
    public boolean facesLeft(int i) { return left[i]; }
    public boolean isFallen(int i) { return fallen[i] > 0; }
    public int quakeTicksLeft(int i) { return fallen[i]; }
    public byte shotKind(int s) { return shotKind[s]; }
    public float shotProgress(int s) { return shotAge[s] / (float) shotLife[s]; }
    public float shotX(int s) { return fromX[s] + (toX[s] - fromX[s]) * shotProgress(s); }
    public float shotY(int s) { return fromY[s] + (toY[s] - fromY[s]) * shotProgress(s); }
    public float shotDirX(int s) { return toX[s] - fromX[s]; }
    public float shotDirY(int s) { return toY[s] - fromY[s]; }

    public int byId(int wanted) {
        for (int i = 0; i < size; i++) if (id[i] == wanted && fallen[i] == 0) return i;
        return -1;
    }

    /** Menzildeki en yakın ayakta canavar; yoksa -1. */
    public int nearest(float px, float py, float range) {
        int best = -1;
        float bestDist = range * range;
        for (int i = 0; i < size; i++) {
            float dx = x[i] - px, dy = y[i] - py, d = dx * dx + dy * dy;
            if (fallen[i] > 0 || d > bestDist) continue;
            bestDist = d;
            best = i;
        }
        return best;
    }

    // --- Ne zaman saldırır ---

    /** Normal modda ordu istenip henüz kurulmadıysa sununun süresi durur. */
    public boolean waitingForArmy(Game g) {
        return g.difficulty == Game.NORMAL && !summoned && g.demand.level() >= ARMY_CYCLE && !g.demand.finished();
    }

    /** Canavarın gelmesine kalan adım; saldırı beklenmiyorsa 0. */
    public int ticksToAttack(Game g) {
        if (countdown > 0) return countdown;
        return hardWarning(g) ? g.demand.patienceTicks : 0;
    }

    private static boolean hardWarning(Game g) {
        return hardAttacks(g)
                && g.demand.patienceTicks > 0 && g.demand.patienceTicks <= Game.IMPATIENCE_TICKS;
    }

    /** Zor modda ilk sunudan önce kışla kurulamadığı için canavar da gelmez. */
    private static boolean hardAttacks(Game g) {
        return g.difficulty == Game.HARD && g.demand.level() >= 1 && !g.demand.finished();
    }

    private void schedule(Game g) {
        if (waitingForArmy(g)) {
            if (!armyAsked) {
                armyAsked = true;
                g.announce(t("siege.orduKur", Army.READY_SIZE), Game.EVENT_TONE_RED, 32, 32);
                g.triggerLordEvent(t("siege.orduBaslik", DivineDemand.NAMES[g.demand.lord]), t("siege.orduMetin"),
                        t("siege.orduKur", Army.READY_SIZE), Game.EVENT_TONE_RED, 2 * Game.LORD_EVENT_DURATION_TICKS);
            }
            if (g.time % 20 == 0 && g.army.count(g, 0) >= Army.READY_SIZE) {
                summoned = true;
                warn(g);
            }
        }
        if (countdown > 0 && --countdown == 0) attack(g);
    }

    private void warn(Game g) {
        countdown = NORMAL_WARNING;
        g.announce(t("siege.geliyor", NORMAL_WARNING / 20), Game.EVENT_TONE_RED, 32, 32);
        g.triggerLordEvent(t("siege.geliyorBaslik"), t("siege.geliyorMetin"), t("siege.geliyor", NORMAL_WARNING / 20),
                Game.EVENT_TONE_RED, Game.LORD_EVENT_DURATION_TICKS);
    }

    /** Sunu tamamlandı: Normal modda ilk savaştan sonra her sunu yeni bir canavar getirir. */
    void onCycle(Game g) {
        if (g.demand.finished()) countdown = 0; // Son sunudan sonra yeni canavar gelmez
        else if (g.difficulty == Game.NORMAL && victories > 0 && size == 0 && countdown == 0) warn(g);
    }

    /** Lordun süresi doldu; Zor modda canavar o anda gelir. */
    void onPatienceOver(Game g) {
        if (hardAttacks(g) && size == 0) attack(g);
    }

    void attack(Game g) {
        spawn(g, (byte) g.rng.nextInt(KINDS));
    }

    void summon(Game g, byte beast) {
        countdown = 0;
        summoned = true;
        spawn(g, beast);
    }

    /** Açık bölgelerin kenarında, sunağa düz yolu olan bir yerden canavar çıkarır. */
    int spawn(Game g, byte kind) {
        float bestX = 32.5f, bestY = 60f, best = 0;
        for (int tries = 0; tries < 12 && best < 24; tries++) {
            double angle = g.rng.nextDouble() * Math.PI * 2;
            float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle), d = 4;
            while (d < 120 && g.world.getTerrainAt((int) Math.floor(32.5f + dx * d), (int) Math.floor(31.5f + dy * d)) != TERRAIN_VOID) d++;
            d -= 3;
            if (d <= best) continue;
            best = d;
            bestX = 32.5f + dx * d;
            bestY = 31.5f + dy * d;
        }
        int hpNow = MAX_HP[kind] * (100 + GROWTH_PERCENT * attacks) / 100;
        attacks++;
        int i = add(kind, bestX, bestY, hpNow);
        g.announce(t("siege.saldiriyor", NAMES[kind]), Game.EVENT_TONE_RED, (int) bestX, (int) bestY);
        g.triggerLordEvent(NAMES[kind], t(new String[]{"siege.antalagonMetin", "siege.golemMetin", "siege.dentraMetin"}[kind]),
                t("siege.sunagiKoru"), Game.EVENT_TONE_RED, Game.LORD_EVENT_DURATION_TICKS);
        g.emit(WorldEvents.EVT_BEAST_ARRIVES, bestX, bestY, RESOURCE_NONE, 0, kind);
        return i;
    }

    /** Önizleme görüntüleri için canavarı sunağın önüne koyar. */
    public void preview(Game g, int kind) {
        size = shots = 0;
        int i = spawn(g, (byte) kind);
        x[i] = 36;
        y[i] = 42;
    }

    public void clearPreview() { size = shots = 0; }

    private int add(byte kind, float px, float py, int life) {
        if (size == LIMIT) return -1;
        int i = size++;
        type[i] = kind;
        x[i] = px;
        y[i] = py;
        hp[i] = fullHp[i] = life;
        id[i] = nextId++;
        strike[i] = -1;
        wait[i] = fallen[i] = stagger[i] = flash[i] = 0;
        walking[i] = true;
        left[i] = px > 32.5f;
        return i;
    }

    private void removeBeast(int i) {
        int last = --size;
        type[i] = type[last];
        x[i] = x[last];
        y[i] = y[last];
        hp[i] = hp[last];
        fullHp[i] = fullHp[last];
        id[i] = id[last];
        strike[i] = strike[last];
        wait[i] = wait[last];
        fallen[i] = fallen[last];
        stagger[i] = stagger[last];
        flash[i] = flash[last];
        aimX[i] = aimX[last];
        aimY[i] = aimY[last];
        walking[i] = walking[last];
        left[i] = left[last];
    }

    // --- Her adım ---

    void tick(Game g) {
        schedule(g);
        moveShots(g);
        fireTowers(g);
        for (int i = size - 1; i >= 0 && !g.gameOver; i--) act(g, i);
        if (g.time % 20 != 0) return;
        if (size > 0) {
            for (int i = 0; i < size; i++) g.people.applyLocalFearWave(x[i], y[i], 7f, 5);
            return;
        }
        altarHp = Math.min(ALTAR_HP, altarHp + REPAIR);
        for (int s = scars - 1; s >= 0; s--) if ((scarDamage[s] -= REPAIR) <= 0) heal(s);
        g.army.rest(g);
    }

    private void act(Game g, int i) {
        if (fallen[i] > 0) {
            if (--fallen[i] == 0) quake(g, i);
            return;
        }
        if (wait[i] > 0) wait[i]--;
        if (stagger[i] > 0) stagger[i]--;
        if (flash[i] > 0) flash[i]--;
        walking[i] = false;
        if (strike[i] >= 0) {
            strike[i]++;
            if (strike[i] == WINDUP) land(g, i);
            if (strike[i] >= 2 * WINDUP) strike[i] = -1;
            return;
        }
        int foe = g.army.nearestSoldier(g, x[i], y[i], REACH[type[i]]);
        if (foe >= 0) {
            swing(i, g.people.getTilePosX(foe), g.people.getTilePosY(foe));
            return;
        }
        int tower = towerNear(g, x[i], y[i], REACH[type[i]]);
        if (tower >= 0) {
            swing(i, nearX(g, tower, x[i]), nearY(g, tower, y[i]));
            return;
        }
        float dx = 32.5f - x[i], dy = 31.5f - y[i], dist = (float) Math.hypot(dx, dy);
        if (dist < 2.2f) {
            swing(i, 32.5f, 31.5f);
            return;
        }
        dx /= dist;
        dy /= dist;
        for (float ahead = 0; ahead <= 1.2f; ahead += .4f) {
            int bx = (int) Math.floor(x[i] + dx * ahead), by = (int) Math.floor(y[i] + dy * ahead);
            if (!blocks(g, bx, by)) continue;
            swing(i, bx + .5f, by + .5f);
            return;
        }
        float step = SPEED[type[i]] * (stagger[i] > 0 ? STAGGER_SPEED : 1f);
        x[i] += dx * step;
        y[i] += dy * step;
        walking[i] = true;
        if (Math.abs(dx) > .1f) left[i] = dx < 0;
    }

    private void swing(int i, float tx, float ty) {
        if (Math.abs(tx - x[i]) > .2f) left[i] = tx < x[i];
        if (wait[i] > 0) return;
        aimX[i] = tx;
        aimY[i] = ty;
        strike[i] = 0;
        wait[i] = COOLDOWN[type[i]];
    }

    /** Vuruşun indiği an. */
    private void land(Game g, int i) {
        byte k = type[i];
        float d = (float) Math.hypot(aimX[i] - x[i], aimY[i] - y[i]);
        if (k == GOLEM && d > 2.4f) {
            shoot(SHOT_ROCK, x[i], y[i] - 1.2f, aimX[i], aimY[i], 0, DAMAGE[k]);
            return;
        }
        g.emit(WorldEvents.EVT_BEAST_HIT, aimX[i], aimY[i], RESOURCE_NONE, 0, k);
        if (k == DENTRA) {
            g.army.hurtArea(g, x[i], y[i], REACH[k], DAMAGE[k]);
            g.army.flingArea(g, x[i], y[i], REACH[k]);
        } else g.army.hurtArea(g, aimX[i], aimY[i], k == SAPLING ? .4f : 1.1f, DAMAGE[k]);
        hitGround(g, aimX[i], aimY[i], DAMAGE[k] * BUILDING_FACTOR);
    }

    private void hitGround(Game g, float px, float py, int damage) {
        int bx = (int) Math.floor(px), by = (int) Math.floor(py);
        if (Math.abs(px - 32.5f) <= 1.5f && Math.abs(py - 31.5f) <= 1.5f) {
            altarHp = Math.max(0, altarHp - damage);
            if (altarHp == 0) g.triggerDefeat(Game.DEFEAT_ALTAR);
        } else if (blocks(g, bx, by)) hurtBuilding(g, bx, by, damage);
    }

    /** Oyuncunun ve kulelerin verdiği hasar. */
    void hurt(Game g, int i, int damage) {
        if (i < 0 || i >= size || fallen[i] > 0) return;
        hp[i] -= damage;
        stagger[i] = STAGGER;
        if (flash[i] == 0) flash[i] = FLASH; // Art arda vuruşlarda sürekli kırmızı kalmasın, yanıp sönsün
        g.emit(WorldEvents.EVT_BEAST_HURT, x[i], y[i], RESOURCE_NONE, damage, type[i]);
        if (hp[i] > 0) return;
        hp[i] = 0;
        byte k = type[i];
        float px = x[i], py = y[i];
        int share = fullHp[i] * MAX_HP[SAPLING] / MAX_HP[DENTRA];
        g.emit(WorldEvents.EVT_BEAST_DIES, px, py, RESOURCE_NONE, 0, k);
        if (k == GOLEM) {
            fallen[i] = QUAKE_DELAY;
            strike[i] = -1;
            walking[i] = false;
            g.announce(t("siege.golemYikildi"), Game.EVENT_TONE_GOLD, (int) px, (int) py);
            return;
        }
        removeBeast(i);
        if (k == DENTRA) {
            add(SAPLING, px - .8f, py, share);
            add(SAPLING, px + .8f, py, share);
            g.announce(t("siege.bolundu"), Game.EVENT_TONE_RED, (int) px, (int) py);
        }
        if (size == 0) win(g, px, py);
    }

    private void quake(Game g, int i) {
        float px = x[i], py = y[i];
        removeBeast(i);
        g.emit(WorldEvents.EVT_QUAKE, px, py, RESOURCE_NONE, 0, 0);
        g.army.hurtArea(g, px, py, QUAKE_RADIUS, QUAKE_DAMAGE);
        g.people.applyLocalFearWave(px, py, QUAKE_RADIUS, 30);
        int r = (int) QUAKE_RADIUS;
        java.util.Set<Long> hit = new java.util.HashSet<>(); // Çok kareli yapı tek kez sarsılsın
        for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
            int bx = (int) Math.floor(px) + dx, by = (int) Math.floor(py) + dy;
            if (dx * dx + dy * dy > QUAKE_RADIUS * QUAKE_RADIUS || !blocks(g, bx, by)) continue;
            if (hit.add(door(g, bx, by))) hurtBuilding(g, bx, by, 3 * QUAKE_DAMAGE);
        }
        if (size == 0) win(g, px, py);
    }

    private void win(Game g, float px, float py) {
        victories++;
        passed = 0;
        g.demand.wrath = Math.max(0, g.demand.wrath - 20);
        int came = g.celebrateVictory();
        g.announce(t("siege.zafer", came), Game.EVENT_TONE_MINT, (int) px, (int) py);
        g.triggerLordEvent(t("siege.zaferBaslik"), t("siege.zaferMetin"), t("siege.zafer", came), Game.EVENT_TONE_MINT, Game.LORD_EVENT_DURATION_TICKS);
    }

    // --- Cidacı kulesi ---

    public static final float TOWER_RANGE = 9f;
    static final int TOWER_DAMAGE = 13, TOWER_PERIOD = 36;

    private static int towerNear(Game g, float px, float py, float range) {
        if (g.sites.count[Sites.TOWER] > 0) for (int s = 0; s < g.sites.size; s++) {
            if (g.sites.type[s] != Sites.TOWER || !g.sites.built[s]) continue;
            float dx = nearX(g, s, px) - px, dy = nearY(g, s, py) - py;
            if (dx * dx + dy * dy <= range * range) return s;
        }
        return -1;
    }

    /** Yapı tabanının bu noktaya en yakın yeri. */
    private static float nearX(Game g, int s, float px) { return Math.clamp(px, g.sites.left(s) + .5f, g.sites.left(s) + g.sites.side[s] - .5f); }
    private static float nearY(Game g, int s, float py) { return Math.clamp(py, g.sites.top(s) + .5f, g.sites.top(s) + g.sites.side[s] - .5f); }

    /** Kule menzilindeki canavara cida atar; elindeki cida bitince depodan bir tane alır. */
    private void fireTowers(Game g) {
        if (size == 0 || g.sites.count[Sites.TOWER] == 0) return;
        for (int s = 0; s < g.sites.size; s++) {
            if (g.sites.type[s] != Sites.TOWER || !g.sites.built[s] || g.sites.paused[s] || (g.time + 7L * s) % TOWER_PERIOD != 0) continue;
            float tx = g.sites.centerX(s), ty = g.sites.centerY(s);
            int foe = nearest(tx, ty, TOWER_RANGE);
            if (foe < 0) continue;
            if (g.sites.inA[s] == 0) g.sites.inA[s] = (short) (Sites.SHOTS_PER_CIDA * g.store.withdrawNearest(g.sites.x[s], g.sites.y[s], ITEM_CIDA, 1));
            if (g.sites.inA[s] == 0) continue;
            g.sites.inA[s]--;
            shoot(SHOT_CIDA, tx, ty - (g.sites.side[s] > 1 ? 2.4f : 1.1f), x[foe], y[foe] - .6f, id[foe], TOWER_DAMAGE);
        }
    }

    // --- Cida ve kaya ---

    void shoot(byte kind, float sx, float sy, float tx, float ty, int foe, int damage) {
        if (shots == SHOTS) return;
        int s = shots++;
        shotKind[s] = kind;
        fromX[s] = sx;
        fromY[s] = sy;
        toX[s] = tx;
        toY[s] = ty;
        shotFoe[s] = foe;
        shotDamage[s] = damage;
        shotAge[s] = 0;
        shotLife[s] = Math.max(4, Math.round((float) Math.hypot(tx - sx, ty - sy) / (kind == SHOT_ROCK ? SHOT_SPEED * .7f : SHOT_SPEED)));
    }

    private void moveShots(Game g) {
        for (int s = shots - 1; s >= 0; s--) {
            int foe = shotKind[s] == SHOT_CIDA ? byId(shotFoe[s]) : -1;
            if (foe >= 0) { // Yürüyen canavarı izler
                toX[s] = x[foe];
                toY[s] = y[foe] - .6f;
            }
            if (++shotAge[s] < shotLife[s]) continue;
            byte kind = shotKind[s];
            float tx = toX[s], ty = toY[s];
            int damage = shotDamage[s], last = --shots;
            shotKind[s] = shotKind[last];
            fromX[s] = fromX[last];
            fromY[s] = fromY[last];
            toX[s] = toX[last];
            toY[s] = toY[last];
            shotAge[s] = shotAge[last];
            shotLife[s] = shotLife[last];
            shotFoe[s] = shotFoe[last];
            shotDamage[s] = shotDamage[last];
            if (kind == SHOT_CIDA) {
                if (foe >= 0) hurt(g, foe, damage);
            } else {
                g.emit(WorldEvents.EVT_BEAST_HIT, tx, ty, RESOURCE_NONE, 0, GOLEM);
                g.army.hurtArea(g, tx, ty, 1.2f, damage);
                hitGround(g, tx, ty, damage * BUILDING_FACTOR);
            }
        }
    }

    // --- Yapılar ---

    /** Karedeki yapının kapı karesi (üst 32 bit x, alt 32 bit y); hasar ve yağma bütün yapı için burada tutulur. */
    private static long door(Game g, int bx, int by) {
        int s = g.sites.at(bx, by), depot = s >= 0 ? -1 : g.store.getStorageSlotAt(bx, by), mine = s >= 0 || depot >= 0 ? -1 : g.mines.getMineSlotAt(bx, by);
        int x = s >= 0 ? g.sites.x[s] : depot >= 0 ? g.store.getStorageWorldX(depot) : mine >= 0 ? g.mines.getMineWorldX(mine) : bx;
        int y = s >= 0 ? g.sites.y[s] : depot >= 0 ? g.store.getStorageWorldY(depot) : mine >= 0 ? g.mines.getMineWorldY(mine) : by;
        return (long) x << 32 | y & 0xffffffffL;
    }

    private boolean blocks(Game g, int bx, int by) {
        long door = door(g, bx, by);
        for (int p = 0; p < passed; p++) if (passedX[p] == (int) (door >> 32) && passedY[p] == (int) door) return false;
        return g.sites.at(bx, by) >= 0 || g.store.getStorageSlotAt(bx, by) >= 0 || g.mines.getMineSlotAt(bx, by) >= 0;
    }

    private static int siteHp(int type) {
        return switch (type) {
            case Sites.HOME, Sites.DUMP -> 420;
            case Sites.WALL -> 360;
            case Sites.TOWER -> 700;
            case Sites.BARN, Sites.BARRACKS -> 800;
            default -> 550;
        };
    }

    public static int buildingHp(Game g, int bx, int by) {
        int s = g.sites.at(bx, by), depot = g.store.getStorageSlotAt(bx, by);
        if (s >= 0 ? !g.sites.built[s] : depot >= 0 && !g.store.isStorageBuilt(depot)) return 80;
        return (s >= 0 ? siteHp(g.sites.type[s]) : 900) * (100 + g.demand.sturdyBonus()) / 100;
    }

    /** Karedeki yapının aldığı, henüz onarılmamış hasar. */
    public int damageAt(Game g, int bx, int by) {
        long door = door(g, bx, by);
        int k = scarOf((int) (door >> 32), (int) door);
        return k < 0 ? 0 : scarDamage[k];
    }

    private int scarOf(int bx, int by) {
        for (int k = 0; k < scars; k++) if (scarX[k] == bx && scarY[k] == by) return k;
        return -1;
    }

    private void heal(int k) {
        int last = --scars;
        scarX[k] = scarX[last];
        scarY[k] = scarY[last];
        scarDamage[k] = scarDamage[last];
    }

    private void hurtBuilding(Game g, int bx, int by, int damage) {
        long door = door(g, bx, by);
        int ax = (int) (door >> 32), ay = (int) door, k = scarOf(ax, ay);
        if (k < 0) {
            if (scars == SCARS) heal(0);
            k = scars++;
            scarX[k] = ax;
            scarY[k] = ay;
            scarDamage[k] = 0;
        }
        scarDamage[k] += damage;
        if (scarDamage[k] < buildingHp(g, bx, by)) return;
        heal(k);
        collapse(g, bx, by);
    }

    /** Yapı yıkılır, yerinde harabe kalır. Koloninin son deposu yağmalanır, maden göçer ama ikisi de ayakta kalır. */
    private void collapse(Game g, int bx, int by) {
        int s = g.sites.at(bx, by), depot = g.store.getStorageSlotAt(bx, by), mine = g.mines.getMineSlotAt(bx, by);
        String name;
        if (s >= 0) {
            name = Sites.NAMES[g.sites.type[s]];
            addRubble(g.sites.left(s), g.sites.top(s), g.sites.side[s]);
            g.sites.collapse(g, s);
        } else if (depot >= 0) {
            name = t("hud.depo");
            int left = g.store.getLeft(depot), top = g.store.getTop(depot), side = g.store.getSide(depot);
            long door = door(g, bx, by);
            if (g.store.collapse(g, depot)) addRubble(left, top, side);
            else pass((int) (door >> 32), (int) door);
        } else {
            name = t("hud.maden");
            g.hazard[mine] = 3;
            g.downtime[mine] = Math.max(g.downtime[mine], 1200);
            pass(g.mines.getMineWorldX(mine), g.mines.getMineWorldY(mine));
        }
        g.people.applyLocalFearWave(bx + .5f, by + .5f, 8f, 12);
        g.emit(WorldEvents.EVT_COLLAPSE, bx + .5f, by + .5f, RESOURCE_NONE, 0, 0);
        g.announce(t("siege.yikildi", name), Game.EVENT_TONE_RED, bx, by);
    }

    private void pass(int bx, int by) {
        if (passed == SCARS) return;
        passedX[passed] = bx;
        passedY[passed++] = by;
    }

    /** Büyük yapının harabesi seyrek yığınlardır; tek karelik surda tek yığın kalır. */
    private void addRubble(int left, int top, int side) {
        for (int y = 0; y < side; y++) for (int x = y & 1; x < side; x += 2) addRubble(left + x, top + y);
    }

    private void addRubble(int bx, int by) {
        clearRubble(bx, by);
        if (rubble == RUBBLE) clearRubble(rubbleX[0], rubbleY[0]);
        rubbleX[rubble] = bx;
        rubbleY[rubble++] = by;
    }

    /** Harabenin üstüne yapı kurulunca kalıntı kalkar. */
    void clearRubble(int bx, int by) {
        for (int r = 0; r < rubble; r++) if (rubbleX[r] == bx && rubbleY[r] == by) {
            rubble--;
            System.arraycopy(rubbleX, r + 1, rubbleX, r, rubble - r); // En eski harabe hep başta
            System.arraycopy(rubbleY, r + 1, rubbleY, r, rubble - r);
            return;
        }
    }
}
