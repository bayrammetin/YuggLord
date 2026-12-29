package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import java.util.Arrays;

/**
 * Ray vagonları. Her vagon bir madene bağlıdır: önünden yüklenir, raydaki yapıların ve depoların önünden geçerken boşaltır, geri döner.
 * Yalnızca madenden çıkan cevheri taşır; çok yük alır, yavaş gider ve bir vagoncu sürmedikçe durur.
 */
public final class Wagons implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int PER_MINE = 4, LIMIT = 64, LOAD = 90;
    /** Yaya Yugg adım başına 0,15 kare yürür. */
    public static final float SPEED = .10f;
    private static final int LOADING_TICKS = 40, UNLOADING_TICKS = 12;
    /** Yarım yükten azı için yola çıkmaz; atölye de bu kadar boşalmadan hedef olmaz. */
    private static final int WORTH_LOADING = 20, WORTH_VISITING = 8;
    /** Madenin 1., 2., 3. ve 4. vagonunun bedeli: ürün, adet... */
    private static final int[][] COST = {
            {ITEM_REFINED_COPPER, 8, ITEM_BASALT_BLOCK, 4}, {ITEM_BRONZE, 6, ITEM_BASALT_BLOCK, 6}, {ITEM_STEEL, 6, ITEM_BRONZE, 4}, {ITEM_STEEL_BEAM, 4, ITEM_STEEL, 4}};

    public int size;
    private final int[] mine = new int[LIMIT], driver = new int[LIMIT], cargo = new int[LIMIT], wait = new int[LIMIT];
    private final byte[] item = new byte[LIMIT], dir = new byte[LIMIT];
    private final boolean[] loading = new boolean[LIMIT];
    private final float[] x = new float[LIMIT], y = new float[LIMIT];
    /** Son vardığı ve gitmekte olduğu ray karesi. */
    private final int[] tileX = new int[LIMIT], tileY = new int[LIMIT], nextX = new int[LIMIT], nextY = new int[LIMIT];

    // Ray ağı: sıralı kare anahtarları ve komşuları; ray değişince yenilenir
    private transient long[] nodes;
    private transient int[] links, prev, dist, queue;
    private transient int version, targetDepot;

    public float getX(int k) { return x[k]; }
    public float getY(int k) { return y[k]; }
    public byte getItem(int k) { return cargo[k] > 0 ? item[k] : RESOURCE_NONE; }
    public int getCargo(int k) { return cargo[k]; }
    public byte getDir(int k) { return dir[k]; }
    public int getMine(int k) { return mine[k]; }
    public boolean isDriven(Game g, int k) { return driver[k] >= 0 && g.people.isWagoning(driver[k]); }
    public boolean isMoving(Game g, int k) { return isDriven(g, k) && g.people.getState(driver[k]) == YuggColonyManager.STATE_WAGON_DRIVE && wait[k] == 0; }

    public int count(int m) {
        int n = 0;
        for (int k = 0; k < size; k++) if (mine[k] == m) n++;
        return n;
    }

    /** Madenin sıradaki vagonunun bedeli; hepsi alındıysa boş. */
    public int[] cost(int m) { return costOf(count(m)); }
    static int[] costOf(int n) { return n < PER_MINE ? COST[n] : new int[0]; }

    public static int capacity(Game g) { return g.demand.hasBlessing(Blessings.STRONG_HAULERS) ? LOAD * 8 / 5 : LOAD; }

    /** Maden kurulu ve önünde döşenmiş ray var. */
    public static boolean railAt(Game g, int m) {
        return g.mines.isMineBuilt(m) && Roads.has(g.world, g.mines.getMineWorldX(m), g.mines.getMineWorldY(m) + 1, Roads.RAIL);
    }

    public boolean canAfford(Game g, int m) {
        int[] cost = cost(m);
        for (int k = 0; k < cost.length; k += 2) if (!g.store.hasEnoughAcrossAll((byte) cost[k], cost[k + 1])) return false;
        return cost.length > 0;
    }

    public boolean buy(Game g, int m) {
        if (size == LIMIT || !railAt(g, m) || !canAfford(g, m)) return false;
        int[] cost = cost(m);
        int k = size++, fx = g.mines.getMineWorldX(m), fy = g.mines.getMineWorldY(m) + 1;
        for (int c = 0; c < cost.length; c += 2) {
            g.store.withdrawAcrossAll((byte) cost[c], cost[c + 1]);
            g.emit(WorldEvents.EVT_SPEND, fx + .5f, fy + .5f, (byte) cost[c], cost[c + 1], 0);
        }
        mine[k] = m;
        driver[k] = -1;
        cargo[k] = wait[k] = 0;
        loading[k] = false;
        dir[k] = Plot.EAST;
        place(k, fx, fy);
        return true;
    }

    private void place(int k, int tx, int ty) {
        tileX[k] = nextX[k] = tx;
        tileY[k] = nextY[k] = ty;
        x[k] = tx + .5f;
        y[k] = ty + .5f;
    }

    /** Maden yıkılınca vagonlarından geri gelecekler: yükleri ve bedellerinin yarısı. */
    private int[] refund(int m) {
        int[] back = new int[MAX_ITEM_TYPES];
        int nth = 0;
        for (int k = 0; k < size; k++) {
            if (mine[k] != m) continue;
            if (cargo[k] > 0) back[item[k]] += cargo[k];
            int[] cost = costOf(nth++);
            for (int c = 0; c < cost.length; c += 2) back[cost[c]] += cost[c + 1] / 2;
        }
        return back;
    }

    public int refundSpace(int m) { return Arrays.stream(refund(m)).sum(); }

    /** Yıkılan madenin vagonları kalkar, son sıradaki maden onun numarasını alır. */
    void onMineRemoved(Game g, int removed, int last) {
        int[] back = refund(removed);
        for (byte i = 1; i < MAX_ITEM_TYPES; i++) if (back[i] > 0) g.store.depositNearest(g.mines.getMineWorldX(removed), g.mines.getMineWorldY(removed), i, back[i]);
        for (int k = size - 1; k >= 0; k--) if (mine[k] == removed) {
            int from = --size;
            mine[k] = mine[from];
            driver[k] = driver[from];
            cargo[k] = cargo[from];
            wait[k] = wait[from];
            item[k] = item[from];
            dir[k] = dir[from];
            loading[k] = loading[from];
            x[k] = x[from];
            y[k] = y[from];
            tileX[k] = tileX[from];
            tileY[k] = tileY[from];
            nextX[k] = nextX[from];
            nextY[k] = nextY[from];
        }
        for (int k = 0; k < size; k++) if (mine[k] == last) mine[k] = removed;
    }

    void onYuggRemoved(int removed, int last) {
        for (int k = 0; k < size; k++) {
            if (driver[k] == removed) driver[k] = -1;
            else if (driver[k] == last) driver[k] = removed;
        }
    }

    // --- Ray ağı ---

    private static long key(int tx, int ty) { return (long) tx << 32 | ty & 0xffffffffL; }

    private int node(int tx, int ty) { return Math.max(-1, Arrays.binarySearch(nodes, key(tx, ty))); }

    private void refresh(Game g) {
        if (nodes != null && version == g.roads.railVersion) return;
        version = g.roads.railVersion;
        int n = g.roads.railCount();
        nodes = new long[n];
        for (int k = 0; k < n; k++) nodes[k] = key(g.roads.tileX(Roads.RAIL, k), g.roads.tileY(Roads.RAIL, k));
        Arrays.sort(nodes);
        links = new int[4 * n];
        prev = new int[n];
        dist = new int[n];
        queue = new int[n];
        for (int k = 0; k < n; k++) for (int d = 0; d < 4; d++) links[4 * k + d] = node((int) (nodes[k] >> 32) + Plot.dx(d), (int) nodes[k] + Plot.dy(d));
    }

    /** Verilen kareden bütün bağlı rayların uzaklığını bulur; bağlı olmayanınki -1 kalır. */
    private void spread(int from) {
        Arrays.fill(dist, -1);
        int head = 0, tail = 0;
        dist[from] = 0;
        prev[from] = -1;
        queue[tail++] = from;
        while (head < tail) {
            int k = queue[head++];
            for (int d = 0; d < 4; d++) {
                int to = links[4 * k + d];
                if (to < 0 || dist[to] >= 0) continue;
                dist[to] = dist[k] + 1;
                prev[to] = k;
                queue[tail++] = to;
            }
        }
    }

    private int mineNode(Game g, int k) { return node(g.mines.getMineWorldX(mine[k]), g.mines.getMineWorldY(mine[k]) + 1); }

    /** Yapının bu cevherden alabileceği miktar: tarifin girdileri ve dökümhanenin kömürü. */
    private static int wants(Game g, int b, byte ore) {
        Sites s = g.sites;
        int t = s.type[b];
        if (!s.built[b] || s.paused[b] || !Sites.works(t)) return 0;
        byte made = s.product[b];
        int room = 0;
        if (Sites.inputA(t, made) == ore) room += Sites.INPUT_BUFFER_CAP - s.inA[b];
        if (Sites.inputBCount(t, made) > 0 && Sites.inputB(t, made) == ore) room += Sites.INPUT_BUFFER_CAP - s.inB[b];
        if (ore == RESOURCE_COAL && Sites.fuelCost(t, made) > 0) room += Sites.FUEL_BUFFER_CAP - s.fuelBuf[b];
        return Math.max(0, room);
    }

    private static int fill(Game g, int b, byte ore, int amount) {
        Sites s = g.sites;
        int t = s.type[b], left = Math.min(amount, wants(g, b, ore)), given = left;
        byte made = s.product[b];
        if (Sites.inputA(t, made) == ore) {
            int n = Math.min(left, Sites.INPUT_BUFFER_CAP - s.inA[b]);
            s.inA[b] += (short) n;
            left -= n;
        }
        if (Sites.inputBCount(t, made) > 0 && Sites.inputB(t, made) == ore) {
            int n = Math.min(left, Sites.INPUT_BUFFER_CAP - s.inB[b]);
            s.inB[b] += (short) n;
            left -= n;
        }
        if (left > 0) s.addFuel(b, ore, left);
        return given;
    }

    /** spread sonrasında cevherin gideceği kare: önce bekleyen en yakın atölye, yoksa en yakın depo (targetDepot). Yoksa -1. */
    private int destination(Game g, byte ore) {
        int best = -1;
        targetDepot = -1;
        for (int b = 0; b < g.sites.size; b++) {
            if (wants(g, b, ore) < WORTH_VISITING) continue;
            int n = node(g.sites.frontX(b), g.sites.frontY(b));
            if (n >= 0 && dist[n] >= 0 && (best < 0 || dist[n] < dist[best])) best = n;
        }
        if (best >= 0) return best;
        StorageManager store = g.store;
        for (int s = 0; s < store.getStorageCount(); s++) {
            if (!store.isStorageBuilt(s) || !store.accepts(s, ore) || store.getRemainingSpace(s) <= 0) continue;
            int n = node(store.getFrontX(s), store.getFrontY(s));
            if (n < 0 || dist[n] < 0 || best >= 0 && dist[n] >= dist[best]) continue;
            best = n;
            targetDepot = s;
        }
        return best;
    }

    /** Raydan teslim edilebilecek cevher: önce sunununki, sonra depoda azalan, sonra madende en çok biriken. spread madenden yapılmış olmalı. */
    private byte ore(Game g, int m) {
        byte best = RESOURCE_NONE;
        long rank = 0;
        for (byte i = 1; i < MAX_ITEM_TYPES; i++) {
            int n = g.mines.getReserveAmount(m, i), stored = g.store.getTotalStoredAcrossAll(i);
            boolean offered = g.demand.remaining(i) > stored;
            if (n < (offered ? 1 : WORTH_LOADING) || destination(g, i) < 0 || targetDepot >= 0 && stored >= g.stockLimit(i)) continue;
            long value = n + (offered ? 1_000_000 : Math.max(0, 30 - stored) * 10_000L);
            if (value <= rank) continue;
            rank = value;
            best = i;
        }
        return best;
    }

    // --- Vagoncu (YuggColonyManager) ---

    int wagonOf(int yugg) {
        for (int k = 0; k < size; k++) if (driver[k] == yugg) return k;
        return -1;
    }

    void release(int k) { driver[k] = -1; }

    /** Sürücüsüz ve yapacak işi olan en yakın vagon; yoksa -1. */
    int claim(Game g, int yugg, float px, float py) {
        refresh(g);
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int k = 0; k < size; k++) {
            float dx = x[k] - px, dy = y[k] - py, d = dx * dx + dy * dy;
            if (isDriven(g, k) || d >= bestDist || !hasWork(g, k)) continue;
            best = k;
            bestDist = d;
        }
        if (best >= 0) driver[best] = yugg;
        return best;
    }

    private boolean hasWork(Game g, int k) {
        int front = mineNode(g, k), at = node(tileX[k], tileY[k]);
        if (at < 0) at = front;
        if (at < 0) return false;
        if (cargo[k] > 0) {
            spread(at);
            return destination(g, item[k]) >= 0;
        }
        if (front < 0) return false;
        spread(front);
        return dist[at] >= 0 && ore(g, mine[k]) != RESOURCE_NONE;
    }

    /** Vagonu bir adım ilerletir. Yapacak iş kalmadıysa false döner; vagon olduğu yerde bekler. */
    boolean drive(Game g, int k) {
        refresh(g);
        if (wait[k] > 0) {
            if (--wait[k] == 0 && loading[k]) load(g, k);
            return true;
        }
        if (tileX[k] != nextX[k] || tileY[k] != nextY[k]) {
            float dx = nextX[k] + .5f - x[k], dy = nextY[k] + .5f - y[k], left = Math.abs(dx) + Math.abs(dy);
            if (left > SPEED) {
                x[k] += Math.signum(dx) * Math.min(SPEED, Math.abs(dx));
                y[k] += Math.signum(dy) * Math.min(SPEED, Math.abs(dy));
                return true;
            }
            place(k, nextX[k], nextY[k]);
        }
        int at = node(tileX[k], tileY[k]), front = mineNode(g, k);
        if (at < 0) { // Altındaki ray söküldü: madenin önüne döner
            if (front < 0) return false;
            place(k, g.mines.getMineWorldX(mine[k]), g.mines.getMineWorldY(mine[k]) + 1);
            return true;
        }
        if (cargo[k] > 0) {
            int before = cargo[k];
            for (int b = 0; b < g.sites.size && cargo[k] > 0; b++) {
                if (g.sites.frontX(b) != tileX[k] || g.sites.frontY(b) != tileY[k]) continue;
                delivered(g, k, fill(g, b, item[k], cargo[k]));
            }
            if (cargo[k] > 0) {
                spread(at);
                int to = destination(g, item[k]);
                if (to < 0) return false;
                if (to != at) {
                    if (cargo[k] == before) steer(k, to);
                    else wait[k] = UNLOADING_TICKS;
                    return true;
                }
                if (targetDepot >= 0) delivered(g, k, g.store.deposit(targetDepot, item[k], cargo[k]));
            }
            wait[k] = UNLOADING_TICKS;
            return true;
        }
        if (front < 0) return false;
        spread(front);
        if (dist[at] < 0) return false;
        if (at != front) {
            step(k, prev[at]);
            return true;
        }
        if (ore(g, mine[k]) == RESOURCE_NONE) return false;
        for (int o = 0; o < size; o++) if (o != k && loading[o] && mine[o] == mine[k] && isDriven(g, o)) return true; // Sırayla yüklenirler, rayda aralıklı giderler
        loading[k] = true;
        wait[k] = LOADING_TICKS;
        return true;
    }

    private void load(Game g, int k) {
        loading[k] = false;
        int front = mineNode(g, k);
        if (front < 0) return;
        spread(front);
        byte ore = ore(g, mine[k]);
        if (ore == RESOURCE_NONE) return;
        item[k] = ore;
        cargo[k] = g.mines.withdrawReserve(mine[k], ore, capacity(g));
    }

    private void delivered(Game g, int k, int amount) {
        if (amount <= 0) return;
        cargo[k] -= amount;
        g.emit(WorldEvents.EVT_DELIVERY, x[k], y[k], item[k], amount, 0);
    }

    /** spread(at) sonrasında hedefe giden ilk kareye yönelir. */
    private void steer(int k, int to) {
        while (dist[to] > 1) to = prev[to];
        step(k, to);
    }

    private void step(int k, int to) {
        nextX[k] = (int) (nodes[to] >> 32);
        nextY[k] = (int) nodes[to];
        for (byte d = 0; d < 4; d++) if (Plot.dx(d) == nextX[k] - tileX[k] && Plot.dy(d) == nextY[k] - tileY[k]) dir[k] = d;
    }
}
