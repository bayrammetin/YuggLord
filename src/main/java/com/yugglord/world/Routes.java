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

    public int targetStorageSlot(Game g, int i) {
        if (mode[i] == 0 || pathX[i] == null || pathX[i].length == 0) return -1;
        int end = pathX[i].length - 1;
        int slot = g.store.getStorageSlotAt(pathX[i][end], pathY[i][end]);
        return (slot >= 0 && g.store.isStorageBuilt(slot)) ? slot : -1;
    }

    private static float interpolate(int[] axis, float d) {
        int k = (int)d;
        if (k >= axis.length-1) return axis[axis.length-1];
        return axis[k] + (axis[k+1]-axis[k])*(d-k);
    }
    public float wx(int i, float d) { return interpolate(pathX[i],d); }
    public float wy(int i, float d) { return interpolate(pathY[i],d); }

    public boolean occupied(int tx, int ty) {
        for (int i = 0; i < LIMIT; i++) if (mode[i] != 0 && pathX[i] != null)
            for (int d = 1; d < length(i); d++) if (pathX[i][d] == tx && pathY[i][d] == ty) return true;
        return false;
    }

    // Only runs on a construction command (or storage relocation). BFS reaches the nearest reachable built Storage building.
    private boolean plan(Game g, int i) {
        if (g.store.getBuiltStorageCount() <= 0) return false;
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
                int storeSlot = g.store.getStorageSlotAt(x, y);
                if (storeSlot >= 0 && g.store.isStorageBuilt(storeSlot)) {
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

    void onStorageDemolished(Game g, int wx, int wy) {
        for (int i = 0; i < g.mines.getMineCount(); i++) {
            if (mode[i] == 0 || pathX[i] == null) continue;
            int end = pathX[i].length - 1;
            if (pathX[i][end] == wx && pathY[i][end] == wy) {
                if (plan(g, i)) {
                    position[i] = Math.min(position[i], length(i));
                } else {
                    if (amount[i] > 0) {
                        g.store.depositNearest(wx, wy, item[i], amount[i]);
                    }
                    clearSlot(i);
                }
            }
        }
    }

    void onMineSwapRemoved(int removed, int last) {
        if (removed < last) {
            mode[removed] = mode[last];
            amount[removed] = amount[last];
            delivered[removed] = delivered[last];
            item[removed] = item[last];
            position[removed] = position[last];
            pathX[removed] = pathX[last];
            pathY[removed] = pathY[last];
        }
        clearSlot(last);
    }

    void clearSlot(int i) {
        mode[i] = 0;
        amount[i] = 0;
        delivered[i] = 0;
        item[i] = RESOURCE_NONE;
        position[i] = 0f;
        pathX[i] = null;
        pathY[i] = null;
    }

    public int crewNeeded(int i) {
        int n = 0;
        for (int j = 0; j <= i; j++) if (mode[j] == TRAIN) n += CREW;
        return n;
    }

    void tick(Game g) {
        for (int i = 0; i < g.mines.getMineCount(); i++) {
            if (mode[i] == 0 || !g.mines.isMineBuilt(i)) continue;
            int dstSlot = targetStorageSlot(g, i);
            if (dstSlot < 0) {
                if (!plan(g, i)) continue;
                dstSlot = targetStorageSlot(g, i);
                if (dstSlot < 0) continue;
            }
            boolean rail = mode[i] == TRAIN;
            if (rail && g.people.getJobCount(JOB_DRIVER) < crewNeeded(i)) continue;
            if (amount[i] == 0) {
                if (g.store.getRemainingSpace(dstSlot) == 0) continue;
                item[i] = g.nextOre(i);
                if (item[i] == RESOURCE_NONE) continue;
                if (rail && g.store.withdraw(dstSlot, ITEM_FUEL, 1) == 0
                        && g.store.withdrawNearest(g.mines.getMineWorldX(i), g.mines.getMineWorldY(i), ITEM_FUEL, 1) == 0) continue;
                amount[i] = g.mines.withdrawReserve(i, item[i], rail ? 120 : 4);
            }
            position[i] = Math.min(length(i), position[i] + (rail ? .48f : .17f));
            if (position[i] >= length(i)) {
                int unloaded = g.store.deposit(dstSlot, item[i], amount[i]);
                amount[i] -= unloaded;
                delivered[i] += unloaded;
                if (amount[i] == 0) position[i] = 0;
            }
        }
    }
}
