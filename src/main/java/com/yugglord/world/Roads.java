package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import java.util.Arrays;

/**
 * Oyuncunun çizdiği patikalar ve raylar. İkisi de yapıya değil, kapısının önündeki kareye uğrar; bir kare ikisini birden
 * taşıyabilir. Karenin durumu Chunk.road içindedir, burada kurulmayı bekleyenlerin sırası ve kurulu karelerin listesi durur.
 * Bedel çizilirken ödenir, kareyi boştaki bir Yugg döşer.
 */
public final class Roads implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final byte PATH = 1, RAIL = 2;
    /** Henüz döşenmemiş karenin biti, türün bitinin iki solundadır. */
    static final int PENDING_SHIFT = 2;
    /** Bir çizimdeki en çok kare ve aynı anda döşenmeyi bekleyebilen kare sayısı. */
    public static final int LINE = 48, QUEUE = 512;
    /** Patikada yürüyüş hızı çarpanı. */
    public static final float PATH_SPEED = 1.5f;
    /** Rayın açıldığı sunu sayısı. */
    public static final int RAIL_CYCLE = 2;
    private static final int PATH_WORK = 6, RAIL_WORK = 16;
    private static final int[] PATH_COST = {RESOURCE_BASALT, 1}, RAIL_COST = {ITEM_BASALT_BLOCK, 1, ITEM_REFINED_COPPER, 1};
    /** plan sonucundaki kareler: kurulamaz, kurulacak, zaten var. */
    public static final byte BLOCKED = 0, FREE = 1, LAID = 2;

    /** Kurulu kareler: [patika, ray][sıra]. */
    private final int[] count = new int[2];
    private final int[][] tileX = {new int[64], new int[64]}, tileY = {new int[64], new int[64]};
    private int waiting;
    private final int[] queueX = new int[QUEUE], queueY = new int[QUEUE];
    private final byte[] queueKind = new byte[QUEUE];
    private final short[] queueWork = new short[QUEUE];
    /** Ray değiştikçe artar; Wagons hat haritasını buna göre yeniler. */
    int railVersion;

    public int pathCount() { return count[0]; }
    public int railCount() { return count[1]; }
    int tileX(byte kind, int k) { return tileX[kind - 1][k]; }
    int tileY(byte kind, int k) { return tileY[kind - 1][k]; }
    public int waitingCount() { return waiting; }

    /** Bir karenin bedeli: ürün, adet, ürün, adet... */
    public static int[] cost(byte kind) { return kind == RAIL ? RAIL_COST : PATH_COST; }

    /** Uzun kenarı önce giden, tek köşeli hat: x ve y sırayla. */
    public static int[] line(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0), n = Math.min(LINE, dx + dy + 1), x = x0, y = y0;
        int[] out = new int[2 * n];
        for (int k = 0; k < n; k++) {
            out[2 * k] = x;
            out[2 * k + 1] = y;
            if (dx >= dy ? x != x1 : y == y1) x += Integer.signum(x1 - x0);
            else y += Integer.signum(y1 - y0);
        }
        return out;
    }

    static boolean has(WorldGrid w, int x, int y, byte kind) { return (w.getRoadAt(x, y) & kind) != 0; }

    private static boolean planned(WorldGrid w, int x, int y, byte kind) { return (w.getRoadAt(x, y) & (kind | kind << PENDING_SHIFT)) != 0; }

    private static boolean ground(Game g, int x, int y) {
        return !Pathfinder.isHardObstacle(g.world, x, y) && g.world.getSurfaceResourceTypeAt(x, y) == RESOURCE_NONE
                && !g.world.hasFlagAt(x, y, FLAG_RESERVED) && !Plot.underCave(g.world, x, y);
    }

    /** Ray yalnızca bir madenin önünden başlar veya oradan gelen raya eklenir. */
    private static boolean joined(Game g, int x, int y) {
        for (int m = 0; m < g.mines.getMineCount(); m++) if (g.mines.getMineWorldX(m) == x && g.mines.getMineWorldY(m) + 1 == y) return true;
        for (int d = 0; d < 4; d++) if (planned(g.world, x + Plot.dx(d), y + Plot.dy(d), RAIL)) return true;
        return false;
    }

    /** Hattaki her karenin durumu; önizleme ile kurulum aynı kararı verir. Ray çizimi madenden uzak uçtan da başlayabilir. */
    public byte[] plan(Game g, byte kind, int[] line) {
        int n = line.length / 2;
        byte[] out = new byte[n];
        for (int k = 0; k < n; k++) out[k] = planned(g.world, line[2 * k], line[2 * k + 1], kind) ? LAID : ground(g, line[2 * k], line[2 * k + 1]) ? FREE : BLOCKED;
        if (kind != RAIL) return out;
        if (g.demand.level() < RAIL_CYCLE) {
            Arrays.fill(out, BLOCKED);
            return out;
        }
        boolean[] linked = new boolean[n];
        for (int k = 0; k < n; k++) linked[k] = out[k] == LAID || out[k] == FREE && (joined(g, line[2 * k], line[2 * k + 1]) || k > 0 && linked[k - 1]);
        for (int k = n - 2; k >= 0; k--) linked[k] |= out[k] == FREE && linked[k + 1];
        for (int k = 0; k < n; k++) if (!linked[k]) out[k] = BLOCKED;
        return out;
    }

    private static boolean affordable(Game g, byte kind) {
        if (kind == PATH) return g.canAffordBlueprint(0, PATH_COST[1]); // Şantiyelerin bekleyen bazaltına dokunmaz
        for (int k = 0; k < RAIL_COST.length; k += 2) if (!g.store.hasEnoughAcrossAll((byte) RAIL_COST[k], RAIL_COST[k + 1])) return false;
        return true;
    }

    /** Hattaki uygun kareleri sıraya alır; malzeme veya sıra bitince durur. Alınan kare sayısını döner. */
    public int lay(Game g, byte kind, int x0, int y0, int x1, int y1) {
        int[] line = line(x0, y0, x1, y1);
        byte[] plan = plan(g, kind, line);
        int n = plan.length, made = 0;
        // Ray madene bağlı uçtan ilerler; malzeme yarıda biterse kopuk parça kalmaz
        for (boolean more = true; more; ) {
            more = false;
            for (int k = 0; k < n && waiting < QUEUE; k++) {
                int x = line[2 * k], y = line[2 * k + 1];
                if (plan[k] != FREE || kind == RAIL && !joined(g, x, y)) continue;
                if (!affordable(g, kind)) return spent(g, kind, made, x1, y1);
                for (int c = 0; c < cost(kind).length; c += 2) g.store.withdrawAcrossAll((byte) cost(kind)[c], cost(kind)[c + 1]);
                enqueue(g, kind, x, y);
                plan[k] = LAID;
                made++;
                more = kind == RAIL;
            }
        }
        return spent(g, kind, made, x1, y1);
    }

    private static int spent(Game g, byte kind, int made, int x, int y) {
        if (made > 0) for (int k = 0; k < cost(kind).length; k += 2)
            g.emit(WorldEvents.EVT_SPEND, x + .5f, y + .5f, (byte) cost(kind)[k], made * cost(kind)[k + 1], 0);
        return made;
    }

    private void enqueue(Game g, byte kind, int x, int y) {
        int s = 0;
        while (queueKind[s] != 0) s++;
        queueKind[s] = kind;
        queueX[s] = x;
        queueY[s] = y;
        queueWork[s] = (short) (kind == RAIL ? RAIL_WORK : PATH_WORK);
        waiting++;
        g.siege.clearRubble(x, y);
        g.world.setRoadAt(x, y, (byte) (g.world.getRoadAt(x, y) | kind << PENDING_SHIFT));
    }

    /** Hattaki yolları söker: döşenmemiş karenin tümü, döşenmişin yarısı geri gelir. Depoda yer yoksa -1. */
    public int remove(Game g, int x0, int y0, int x1, int y1) {
        int[] line = line(x0, y0, x1, y1), back = new int[MAX_ITEM_TYPES];
        int gone = 0, space = 0;
        for (int k = 0; k < line.length; k += 2) for (byte kind = PATH; kind <= RAIL; kind++) {
            int road = g.world.getRoadAt(line[k], line[k + 1]), share = (road & kind) != 0 ? 1 : (road & kind << PENDING_SHIFT) != 0 ? 2 : 0;
            for (int c = 0; c < cost(kind).length; c += 2) back[cost(kind)[c]] += share * cost(kind)[c + 1];
            if (share > 0) gone++;
        }
        for (int n : back) space += n / 2;
        if (g.store.getTotalRemainingSpaceAcrossAll() < space) return -1;
        for (int k = 0; k < line.length; k += 2) clear(g, line[k], line[k + 1]);
        for (byte item = 1; item < MAX_ITEM_TYPES; item++) if (back[item] / 2 > 0) {
            g.store.depositNearest(x1, y1, item, back[item] / 2);
            g.emit(WorldEvents.EVT_DELIVERY, x1 + .5f, y1 + .5f, item, back[item] / 2, 0);
        }
        return gone;
    }

    private void clear(Game g, int x, int y) {
        int road = g.world.getRoadAt(x, y);
        if (road == 0) return;
        for (int s = 0; s < QUEUE; s++) if (queueKind[s] != 0 && queueX[s] == x && queueY[s] == y) drop(s);
        for (int t = 0; t < 2; t++) for (int k = 0; k < count[t]; k++) if (tileX[t][k] == x && tileY[t][k] == y) {
            tileX[t][k] = tileX[t][--count[t]];
            tileY[t][k] = tileY[t][count[t]];
            if (t == RAIL - 1) railVersion++;
            break;
        }
        g.world.setRoadAt(x, y, (byte) 0);
    }

    private void drop(int s) {
        queueKind[s] = 0;
        queueWork[s] = 0;
        waiting--;
    }

    // --- Döşeyen Yugglar (YuggColonyManager) ---

    int workLeft(int s) { return s >= 0 && s < QUEUE && queueKind[s] != 0 ? queueWork[s] : 0; }
    int queueX(int s) { return queueX[s]; }
    int queueY(int s) { return queueY[s]; }

    /** Başkasının üstlenmediği en yakın kare; yoksa -1. */
    int nearestWaiting(int x, int y, boolean[] claimed) {
        int best = -1, bestDist = Integer.MAX_VALUE;
        for (int s = 0; s < QUEUE; s++) {
            if (queueKind[s] == 0 || claimed[s]) continue;
            int dx = queueX[s] - x, dy = queueY[s] - y, d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = s;
            }
        }
        return best;
    }

    void work(Game g, int s, int step) {
        if (workLeft(s) == 0 || (queueWork[s] -= (short) Math.min(step, queueWork[s])) > 0) return;
        int x = queueX[s], y = queueY[s];
        byte kind = queueKind[s];
        drop(s);
        g.world.setRoadAt(x, y, (byte) (g.world.getRoadAt(x, y) & ~(kind << PENDING_SHIFT) | kind));
        int t = kind - 1;
        if (count[t] == tileX[t].length) {
            tileX[t] = Arrays.copyOf(tileX[t], 2 * count[t]);
            tileY[t] = Arrays.copyOf(tileY[t], 2 * count[t]);
        }
        tileX[t][count[t]] = x;
        tileY[t][count[t]++] = y;
        if (kind == RAIL) railVersion++;
    }

    void finishAll(Game g) {
        for (int s = 0; s < QUEUE; s++) work(g, s, workLeft(s));
    }

    /** Ulaşılamayan kare sıradan çıkar, bedeli geri gelir. */
    void giveUp(Game g, int s) {
        if (workLeft(s) == 0) return;
        int x = queueX[s], y = queueY[s];
        byte kind = queueKind[s];
        drop(s);
        g.world.setRoadAt(x, y, (byte) (g.world.getRoadAt(x, y) & ~(kind << PENDING_SHIFT)));
        for (int c = 0; c < cost(kind).length; c += 2) g.store.depositNearest(x, y, (byte) cost(kind)[c], cost(kind)[c + 1]);
    }

    // --- Yol arama ---

    /** İki nokta arasındaki yürüyüşü kısaltabilecek bir patika var mı? Yoksa yol, patikalar hiç yokmuş gibi aranır. */
    boolean mayHelp(int sx, int sy, int gx, int gy) {
        int direct = 10 * Pathfinder.heuristic(sx, sy, gx, gy);
        int[] xs = tileX[0], ys = tileY[0];
        for (int p = 0; p < count[0]; p++)
            if (Pathfinder.PATH_COST * (Pathfinder.heuristic(sx, sy, xs[p], ys[p]) + Pathfinder.heuristic(xs[p], ys[p], gx, gy)) < direct) return true;
        return false;
    }
}
