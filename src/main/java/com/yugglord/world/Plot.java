package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Yapının haritadaki kare tabanı. Yapının x, y konumu kapı karesidir; taban, kapının baktığı yönün tersine doğru uzanır.
 * Yugglar kapı karesine yalnızca önündeki kareden girer. Patika ve ray da yapıya değil bu ön kareye uğrar (Roads).
 */
public final class Plot {
    /** Kapının baktığı yön; R tuşu bu sırayla döndürür. */
    public static final byte SOUTH = 0, EAST = 1, NORTH = 2, WEST = 3;
    public static final int SIDE = 4, BARN_SIDE = 8;
    private static final int[] DX = {0, 1, 0, -1}, DY = {1, 0, -1, 0};

    private Plot() {
    }

    public static int dx(int dir) { return DX[dir]; }
    public static int dy(int dir) { return DY[dir]; }

    /** Kapının bulunduğu kenardaki sırası. Yan kapı, çizimdeki basamağa denk gelsin diye ortanın bir altındadır. */
    private static int offset(int side, int dir) { return dir == EAST || dir == WEST ? side / 2 : (side - 1) / 2; }

    public static int left(int x, int side, int dir) { return dir == EAST ? x - side + 1 : dir == WEST ? x : x - offset(side, dir); }
    public static int top(int y, int side, int dir) { return dir == SOUTH ? y - side + 1 : dir == NORTH ? y : y - offset(side, dir); }

    /** Tabanı left, top köşesinden başlayan yapının kapı karesi; yerleştirirken yapı farenin altında ortalanır. */
    public static int doorX(int left, int side, int dir) { return dir == EAST ? left + side - 1 : dir == WEST ? left : left + offset(side, dir); }
    public static int doorY(int top, int side, int dir) { return dir == SOUTH ? top + side - 1 : dir == NORTH ? top : top + offset(side, dir); }

    public static boolean covers(int x, int y, int side, int dir, int wx, int wy) {
        int left = left(x, side, dir), top = top(y, side, dir);
        return wx >= left && wx < left + side && wy >= top && wy < top + side;
    }

    /** Yeni yapıya uygun boş kare: açık arazi, üstünde kaynak, yapı veya başka bir kapının önü yok. */
    static boolean open(Game g, int wx, int wy) {
        return g.world.getSurfaceResourceTypeAt(wx, wy) == RESOURCE_NONE && ground(g, wx, wy);
    }

    private static boolean ground(Game g, int wx, int wy) {
        byte terrain = g.world.getTerrainAt(wx, wy);
        return !(Math.abs(wx - 32) <= 1 && wy >= 29 && wy <= 33) && terrain != TERRAIN_VOID && terrain != TERRAIN_WATER
                && !g.world.hasFlagAt(wx, wy, TAKEN) && g.world.getRoadAt(wx, wy) == 0
                && !g.fauna.isBuildingBlockedByLair(wx, wy)
                && !keptClear(g, wx, wy);
    }

    static final byte TAKEN = (byte) (FLAG_HAS_BUILDING | FLAG_CAVE_ENTRANCE | FLAG_CENTRAL_ALTAR | FLAG_ANCIENT_RUIN | FLAG_FAUNA_LAIR | FLAG_RESERVED);

    /** Kapı önleri ile henüz maden kurulmamış mağaraların çevresi boş kalır. */
    static boolean keptClear(Game g, int wx, int wy) {
        return g.sites.isFront(wx, wy) || g.store.isFront(wx, wy) || nearCave(g.world, wx, wy);
    }

    private static boolean nearCave(WorldGrid w, int wx, int wy) { return caveAround(w, wx, wy, true); }

    /** Mağaraya kurulacak madenin altında kalacak kare; önündeki kareye yol döşenebilir. */
    static boolean underCave(WorldGrid w, int wx, int wy) { return caveAround(w, wx, wy, false); }

    private static boolean caveAround(WorldGrid w, int wx, int wy, boolean front) {
        for (int cy = wy - SIDE >> CHUNK_SHIFT; cy <= wy + SIDE >> CHUNK_SHIFT; cy++) for (int cx = wx - SIDE >> CHUNK_SHIFT; cx <= wx + SIDE >> CHUNK_SHIFT; cx++) {
            Chunk c = w.getChunk(cx, cy);
            if (c == null) continue;
            for (int s = 0; s < c.getCaveCount(); s++) {
                int cell = c.getCaveTileIndex(s), x = cx << CHUNK_SHIFT | cell & CHUNK_MASK, y = cy << CHUNK_SHIFT | cell >> CHUNK_SHIFT;
                if (covers(x, y, SIDE, SOUTH, wx, wy) || front && wx == x && wy == y + 1) return true;
            }
        }
        return false;
    }

    /** Kapının önü yürünebilir olmalı ve orada toplanacak kaynak bulunmamalıdır. */
    public static boolean frontOpen(Game g, int x, int y, int dir) {
        int fx = x + DX[dir], fy = y + DY[dir];
        return !Pathfinder.isHardObstacle(g.world, fx, fy) && g.world.getSurfaceResourceTypeAt(fx, fy) == RESOURCE_NONE;
    }

    /** Kapısı x, y olacak yapı buraya sığar mı? */
    public static boolean fits(Game g, int x, int y, int side, int dir) { return fits(g, x, y, side, dir, false); }

    /** bury: altta kalan damara izin verir; damar yapı yıkılınca geri gelir (Chunk.isSurfaceBuried). */
    private static boolean fits(Game g, int x, int y, int side, int dir, boolean bury) {
        if (!frontOpen(g, x, y, dir)) return false;
        int left = left(x, side, dir), top = top(y, side, dir);
        for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) if (!(bury ? ground(g, left + i, top + j) : open(g, left + i, top + j))) return false;
        return true;
    }

    /** Tabandaki karelere yapının numarasını yazar; NO_ENTITY yapıyı kaldırır. */
    static void mark(WorldGrid w, int x, int y, int side, int dir, int entity, byte flag) {
        int left = left(x, side, dir), top = top(y, side, dir);
        for (int wy = top; wy < top + side; wy++) for (int wx = left; wx < left + side; wx++) {
            Chunk c = w.getChunk(wx >> CHUNK_SHIFT, wy >> CHUNK_SHIFT);
            if (c == null) continue;
            c.setBuildingEntity(wx & CHUNK_MASK, wy & CHUNK_MASK, entity);
            if (flag == 0) continue;
            if (entity == NO_ENTITY) c.removeFlag(wx & CHUNK_MASK, wy & CHUNK_MASK, flag);
            else c.addFlag(wx & CHUNK_MASK, wy & CHUNK_MASK, flag);
        }
    }

    /**
     * Eski kayıttaki küçük yapı, kapısı yerinde kalarak hangi yöne büyüyebilir? Hiçbir yapının yolunu kapatmayan ilk yön;
     * yer yoksa -1. Oyuncu yeri yeniden seçemediği için altta damar kalabilir. Çağırmadan önce yapının kendi kareleri boşaltılmış olmalıdır.
     */
    static int growDirection(Game g, int x, int y, int side) {
        int before = -1;
        for (int dir = 0; dir < 4; dir++) {
            if (!fits(g, x, y, side, dir, true)) continue;
            if (before < 0) before = reachableDoors(g);
            mark(g.world, x, y, side, dir, 0, (byte) 0);
            boolean ok = reachableDoors(g) >= before;
            mark(g.world, x, y, side, dir, NO_ENTITY, (byte) 0);
            if (ok) return dir;
        }
        return -1;
    }

    /** Sunağın yanından yürüyerek girilebilen yapı, depo ve madenlerin sayısı. */
    static int reachableDoors(Game g) {
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<Long> next = new java.util.ArrayDeque<>();
        next.add(key(32, 33));
        next.add(key(31, 32));
        next.add(key(33, 32));
        while (!next.isEmpty()) {
            long at = next.poll();
            int x = (int) (at >> 32), y = (int) at;
            if (Pathfinder.isHardObstacle(g.world, x, y) || !seen.add(at)) continue;
            for (int d = 0; d < 4; d++) next.add(key(x + DX[d], y + DY[d]));
        }
        int doors = 0;
        for (int i = 0; i < g.sites.size; i++) if (entered(seen, g.sites.x[i], g.sites.y[i])) doors++;
        for (int s = 0; s < g.store.getStorageCount(); s++) if (entered(seen, g.store.getStorageWorldX(s), g.store.getStorageWorldY(s))) doors++;
        for (int m = 0; m < g.mines.getMineCount(); m++) if (entered(seen, g.mines.getMineWorldX(m), g.mines.getMineWorldY(m))) doors++;
        return doors;
    }

    private static long key(int x, int y) { return (long) x << 32 | y & 0xffffffffL; }

    private static boolean entered(java.util.Set<Long> seen, int x, int y) {
        for (int d = 0; d < 4; d++) if (seen.contains(key(x + DX[d], y + DY[d]))) return true;
        return false;
    }
}
