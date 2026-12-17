package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Directed mine → depot lines. Distance and progress use tile units. */
public final class Routes implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private static final int LIMIT = MineManager.MAX_MINES;
    public final int[] mode = new int[LIMIT], amount = new int[LIMIT], delivered = new int[LIMIT];
    public final byte[] item = new byte[LIMIT];
    public final float[] position = new float[LIMIT];
    private final int[][] pathX = new int[LIMIT][], pathY = new int[LIMIT][];
    public static final int CHANNEL = 1, TRAIN = 2, CREW = 3;
    public static final int DEPOT_X = 35, DEPOT_Y = 32;
    private static final int[] DX = {1, -1, 0, 0}, DY = {0, 0, 1, -1};

    public int length(int i) { return pathX[i].length - 1; }

    private static float interpolate(int[] axis, float d) {
        int k = (int)d;
        if (k >= axis.length-1) return axis[axis.length-1];
        return axis[k] + (axis[k+1]-axis[k])*(d-k);
    }
    public float wx(int i, float d) { return interpolate(pathX[i],d); }
    public float wy(int i, float d) { return interpolate(pathY[i],d); }

    public boolean occupied(int tx, int ty) {
        for (int i = 0; i < LIMIT; i++) if (mode[i] != 0)
            for (int d = 1; d < length(i); d++) if (pathX[i][d] == tx && pathY[i][d] == ty) return true;
        return false;
    }

    // Only runs on a construction command. One visited bitmap per unlocked chunk.
    private boolean plan(Game g, int i) {
        int cells = g.world.getLoadedChunkCount() * TILES_PER_CHUNK;
        int[] xs = new int[cells], ys = new int[cells], parent = new int[cells];
        var visited = new java.util.IdentityHashMap<Chunk,java.util.BitSet>();
        for (Chunk c : g.world.loadedSlots()) if (c != null) visited.put(c,new java.util.BitSet(TILES_PER_CHUNK));
        xs[0] = g.mines.getMineWorldX(i);
        ys[0] = g.mines.getMineWorldY(i);
        parent[0] = -1;
        int tail = 1;
        for (int head = 0; head < tail; head++) {
            for (int dir = 0; dir < 4; dir++) {
                int x = xs[head]+DX[dir], y = ys[head]+DY[dir];
                if (x == DEPOT_X && y == DEPOT_Y) {
                    int n = 1;
                    for (int p = head; p >= 0; p = parent[p]) n++;
                    pathX[i] = new int[n];
                    pathY[i] = new int[n];
                    pathX[i][--n] = x;
                    pathY[i][n] = y;
                    for (int p = head; p >= 0; p = parent[p]) {
                        pathX[i][--n] = xs[p];
                        pathY[i][n] = ys[p];
                    }
                    return true;
                }
                Chunk c = g.world.getChunk(x>>6,y>>6);
                if (c == null) continue;
                int cell = Chunk.toIndex(x&63,y&63);
                var seen = visited.get(c);
                if (seen.get(cell) || (c.occupancyFlags[cell] & (FLAG_HAS_BUILDING|FLAG_CAVE_ENTRANCE)) != 0) continue;
                seen.set(cell);
                xs[tail] = x;
                ys[tail] = y;
                parent[tail++] = head;
            }
        }
        return false;
    }

    public boolean build(Game g, int i, int kind) {
        if (i < 0 || i >= g.mines.getMineCount() || kind < 1 || kind > 2 || mode[i] >= kind
                || g.demand.level() < kind + 1) return false;
        if (!g.store.hasEnoughAcrossAll(RESOURCE_BASALT,10) || !g.store.hasEnoughAcrossAll(RESOURCE_COPPER,10*kind)) return false;
        if (mode[i] == 0 && !plan(g,i)) return false;
        if (!g.store.consumeResourcesAcrossAll(RESOURCE_BASALT, 10, RESOURCE_COPPER, 10 * kind)) return false;
        mode[i] = kind;
        return true;
    }

    public int crewNeeded(int i) {
        int n = 0;
        for (int j = 0; j <= i; j++) if (mode[j] == TRAIN) n += CREW;
        return n;
    }

    void tick(Game g) {
        for (int i = 0; i < g.mines.getMineCount(); i++) {
            if (mode[i] == 0) continue;
            boolean rail = mode[i] == TRAIN;
            if (rail && g.people.getJobCount(JOB_DRIVER) < crewNeeded(i)) continue;
            if (amount[i] == 0) {
                if (g.store.getRemainingSpace(0) == 0) continue;
                item[i] = g.nextOre(i);
                if (item[i] == RESOURCE_NONE) continue;
                if (rail && g.store.withdraw(0, ITEM_FUEL, 1) == 0) continue;
                amount[i] = g.mines.withdrawReserve(i, item[i], rail ? 120 : 4);
            }
            position[i] = Math.min(length(i), position[i] + (rail ? .48f : .17f));
            if (position[i] >= length(i)) {
                int unloaded = g.store.deposit(0, item[i], amount[i]);
                amount[i] -= unloaded;
                delivered[i] += unloaded;
                if (amount[i] == 0) position[i] = 0;
            }
        }
    }
}
