package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Sıfır-GC (Zero-Allocation) Izgara Tabanlı 8-Yönlü A* Yol Bulma Sistemi (Pathfinder).
 *
 * Mimari Özellikler:
 * - Binaların (FLAG_HAS_BUILDING), katı kayaların/duvarların (FLAG_SOLID), mağaraların (FLAG_CAVE_ENTRANCE)
 *   ve Merkezi Altın Sunağın ((32,32) ve (32,31) anıt gövdesi) içinden geçilmesini kesin olarak engeller.
 * - Köşe kesmeyi (corner-cutting) önler: çapraz adım atabilmek için her iki dikey/yatay komşu karenin de açık olması şarttır.
 * - Yüzey kaya damarlarının (Mermer, Bakır, Bazalt) etrafından dolaşmayı tercih eder.
 * - Tüm açık küme (binary min-heap), düğüm havuzu ve ziyaret tablosu (stamp tabanlı O(1) sıfırlamalı açık adresleme)
 *   önceden ayrılmış düz ilkel (primitive) dizilerde çalışır; tick başına 0 nesne üretir.
 */
public final class Pathfinder {

    private static final int MAX_NODES = 16384; // 4 tam bölge; daha küçük havuz uzak ama ulaşılabilir hedefleri "yol yok" sayıyordu
    private static final int TABLE_SIZE = 32768; // 2'nin kuvveti (> MAX_NODES * 1.5)
    private static final int TABLE_MASK = TABLE_SIZE - 1;

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DY = {0, 0, 1, -1, 1, -1, 1, -1};

    // Açık adreslemeli stamp tabanlı ziyaret tablosu
    private final long[] tableKeys = new long[TABLE_SIZE];
    private final int[] tableNodeIdx = new int[TABLE_SIZE];
    private final int[] tableStamp = new int[TABLE_SIZE];
    private int currentStamp = 1;

    // A* Düğüm havuzu (SoA)
    private final int[] nodeX = new int[MAX_NODES];
    private final int[] nodeY = new int[MAX_NODES];
    private final int[] nodeG = new int[MAX_NODES];
    private final int[] nodeParent = new int[MAX_NODES];
    private final int[] nodeState = new int[MAX_NODES]; // 1 = open, 2 = closed

    // İkili Min-Heap (Binary Min-Heap, 1-tabanlı indeksleme)
    private final int[] heapNode = new int[MAX_NODES + 1];
    private final int[] heapF = new int[MAX_NODES + 1];
    private int heapSize = 0;

    // Geri izleme tamponu
    private final int[] revX = new int[MAX_NODES];
    private final int[] revY = new int[MAX_NODES];

    /**
     * Belirtilen dünya karesinin içinden transit geçiş yapılamayacak katı bir engel olup olmadığını döner.
     */
    public static boolean isHardObstacle(WorldGrid world, int wx, int wy) {
        Chunk chunk = world.getChunk(wx >> CHUNK_SHIFT, wy >> CHUNK_SHIFT);
        if (chunk == null) {
            return true;
        }
        int idx = Chunk.toIndex(wx & CHUNK_MASK, wy & CHUNK_MASK);
        byte terrain = chunk.terrainTypes[idx];
        if (terrain == TERRAIN_VOID || terrain == TERRAIN_WATER) {
            return true;
        }
        // Merkezi Altın Sunak anıtının üst kaidesi (32, 31)
        if (wx == 32 && wy == 31) {
            return true;
        }
        byte flags = chunk.occupancyFlags[idx];
        return (flags & (FLAG_SOLID | FLAG_HAS_BUILDING | FLAG_CAVE_ENTRANCE | FLAG_CENTRAL_ALTAR
                | FLAG_ANCIENT_RUIN | FLAG_FAUNA_LAIR)) != 0;
    }

    /**
     * Belirtilen karede yüzey kaya kütlesi (Mermer, Bakır, Bazalt damarı) olup olmadığını döner.
     */
    public static boolean isSurfaceBoulder(WorldGrid world, int wx, int wy) {
        byte res = world.getSurfaceResourceTypeAt(wx, wy);
        return res == RESOURCE_MARBLE || res == RESOURCE_COPPER || res == RESOURCE_BASALT;
    }

    /**
     * Başlangıç ve hedef kare arasında hiçbir bina, kaya, mağara, sunak veya köşe kesme engeli bulunmayan
     * doğrudan açık görüş/yürüyüş hattı olup olmadığını her açıda (Supercover Raycast) O(mesafe) sürede kontrol eder.
     */
    public static boolean hasClearLineOfSight(WorldGrid world, int sx, int sy, int gx, int gy) {
        if (sx == gx && sy == gy) {
            return true;
        }
        byte goalTerrain = world.getTerrainAt(gx, gy);
        if (goalTerrain == TERRAIN_VOID || goalTerrain == TERRAIN_WATER) {
            return false;
        }
        int dx = Math.abs(gx - sx);
        int dy = Math.abs(gy - sy);
        int stepX = sx < gx ? 1 : -1;
        int stepY = sy < gy ? 1 : -1;
        int err = dx - dy;
        int e2;
        int cx = sx;
        int cy = sy;

        while (cx != gx || cy != gy) {
            e2 = err << 1;
            boolean moveX = e2 > -dy;
            boolean moveY = e2 < dx;
            if (moveX && moveY) {
                // Köşe geçişinde her iki dikey/yatay komşu kare de katı engel olmamalı
                if (isHardObstacle(world, cx + stepX, cy) || isHardObstacle(world, cx, cy + stepY)) {
                    return false;
                }
                err -= dy;
                err += dx;
                cx += stepX;
                cy += stepY;
            } else if (moveX) {
                // Çizgi komşu kare sınırına çok yakınsa süper-örtü (supercover) kontrolü
                if (dy > 0 && Math.abs(err - dy) < (dx >> 1)) {
                    int sideY = cy + stepY;
                    if ((cx != gx || sideY != gy) && isHardObstacle(world, cx, sideY)) {
                        return false;
                    }
                }
                err -= dy;
                cx += stepX;
            } else {
                if (dx > 0 && Math.abs(err + dx) < (dy >> 1)) {
                    int sideX = cx + stepX;
                    if ((sideX != gx || cy != gy) && isHardObstacle(world, sideX, cy)) {
                        return false;
                    }
                }
                err += dx;
                cy += stepY;
            }

            boolean isGoal = (cx == gx && cy == gy);
            if (!isGoal && (isHardObstacle(world, cx, cy) || isSurfaceBoulder(world, cx, cy))) {
                return false;
            }
        }
        return true;
    }

    /** Patika karesine girmenin bedeli; açık toprakta 10'dur. Patika bir buçuk kat hızlıdır, bedeli biraz daha düşük olduğu için küçük dolanmalarda da seçilir. */
    static final int PATH_COST = 6, PATH_COST_DIAGONAL = 9;

    /** Patikaları kullanarak yol arar: üstünde ilerler, hedefe en uygun yerde çıkıp kısa yoldan varır. */
    int findPath(WorldGrid world, Roads roads, int sx, int sy, int gx, int gy, short[] outX, short[] outY, int offset, int max) {
        boolean paths = roads != null && roads.mayHelp(sx, sy, gx, gy);
        int n = findPath(world, paths, sx, sy, gx, gy, outX, outY, offset, max);
        return n < 0 && paths ? findPath(world, false, sx, sy, gx, gy, outX, outY, offset, max) : n; // Düğüm havuzu patika ararken dolmuş olabilir
    }

    public int findPath(WorldGrid world, int sx, int sy, int gx, int gy, short[] outX, short[] outY, int offset, int max) {
        return findPath(world, false, sx, sy, gx, gy, outX, outY, offset, max);
    }

    /**
     * (sx, sy) karesinden (gx, gy) karesine engellerin etrafından dolaşan en kısa yolu hesaplar.
     * Doğrusal (aynı yöndeki) adımları sıkıştırarak yalnızca dönüş noktalarını ve hedef kareyi
     * outWaypointsX / outWaypointsY dizilerine (offset'ten başlayarak en fazla maxWaypoints adet) yazar.
     *
     * @return Yazılan waypoint sayısı (> 0: yol bulundu, 0: zaten hedefte, -1: hedefe ulaşılabilir yol yok).
     */
    private int findPath(WorldGrid world, boolean paths, int sx, int sy, int gx, int gy,
                        short[] outWaypointsX, short[] outWaypointsY, int outOffset, int maxWaypoints) {
        if (sx == gx && sy == gy) {
            outWaypointsX[outOffset] = (short) gx;
            outWaypointsY[outOffset] = (short) gy;
            return 1;
        }
        byte goalTerrain = world.getTerrainAt(gx, gy);
        if (goalTerrain == TERRAIN_VOID || goalTerrain == TERRAIN_WATER) {
            return -1;
        }

        // Hızlı doğrudan açık hat kontrolü (Arada engel yoksa her açıda A* kuyruğu açmadan anında döner)
        if (!paths && Math.abs(gx - sx) <= 64 && Math.abs(gy - sy) <= 64 && hasClearLineOfSight(world, sx, sy, gx, gy)) {
            outWaypointsX[outOffset] = (short) gx;
            outWaypointsY[outOffset] = (short) gy;
            return 1;
        }

        if (enclosed(world, sx, sy, gx, gy)) {
            return -1;
        }

        nextStamp();
        heapSize = 0;

        int nodeCount = 1;
        nodeX[0] = sx;
        nodeY[0] = sy;
        nodeG[0] = 0;
        nodeParent[0] = -1;
        nodeState[0] = 1;
        putTable(pack(sx, sy), 0);
        int near = paths ? PATH_COST : 10; // Kalan yolun tahmini en ucuz zemini varsaymalı
        heapPush(0, heuristic(sx, sy, gx, gy) * near / 10);

        int goalNode = -1;

        while (heapSize > 0) {
            int curr = heapPop();
            if (nodeState[curr] == 2) {
                continue;
            }
            nodeState[curr] = 2;

            int cx = nodeX[curr];
            int cy = nodeY[curr];
            if (cx == gx && cy == gy) {
                goalNode = curr;
                break;
            }

            int baseG = nodeG[curr];

            for (int d = 0; d < 8; d++) {
                int dx = DX[d];
                int dy = DY[d];
                int nx = cx + dx;
                int ny = cy + dy;
                boolean isGoal = (nx == gx && ny == gy);

                Chunk nChunk = world.getChunk(nx >> CHUNK_SHIFT, ny >> CHUNK_SHIFT);
                if (nChunk == null) {
                    continue;
                }
                int localIdx = Chunk.toIndex(nx & CHUNK_MASK, ny & CHUNK_MASK);
                byte terrain = nChunk.terrainTypes[localIdx];
                if (terrain == TERRAIN_VOID || terrain == TERRAIN_WATER) {
                    continue;
                }

                if (!isGoal && isHardObstacleInChunk(nChunk, localIdx, nx, ny)) {
                    continue;
                }

                // Çapraz harekette köşe kesme yasağı
                if (dx != 0 && dy != 0) {
                    if (isHardObstacle(world, cx + dx, cy) || isHardObstacle(world, cx, cy + dy)) {
                        continue;
                    }
                }

                int stepCost = (d < 4)
                        ? (terrain == TERRAIN_STONE ? 12 : 10)
                        : (terrain == TERRAIN_STONE ? 17 : 14);
                if (paths && nChunk.roads != null && (nChunk.roads[localIdx] & Roads.PATH) != 0) {
                    stepCost = d < 4 ? PATH_COST : PATH_COST_DIAGONAL;
                }
                if (!isGoal) {
                    byte res = nChunk.surfaceResourceTypes[localIdx];
                    if (res == RESOURCE_MARBLE || res == RESOURCE_COPPER || res == RESOURCE_BASALT) {
                        stepCost += 70; // Yüzey kayalarının etrafından dolaş
                    }
                }

                int tentativeG = baseG + stepCost;
                long key = pack(nx, ny);
                int existing = getTable(key);

                if (existing >= 0) {
                    if (nodeState[existing] == 2 || tentativeG >= nodeG[existing]) {
                        continue;
                    }
                    nodeG[existing] = tentativeG;
                    nodeParent[existing] = curr;
                    heapPush(existing, tentativeG + heuristic(nx, ny, gx, gy) * near / 10);
                } else {
                    if (nodeCount >= MAX_NODES) {
                        continue;
                    }
                    int idx = nodeCount++;
                    nodeX[idx] = nx;
                    nodeY[idx] = ny;
                    nodeG[idx] = tentativeG;
                    nodeParent[idx] = curr;
                    nodeState[idx] = 1;
                    putTable(key, idx);
                    heapPush(idx, tentativeG + heuristic(nx, ny, gx, gy) * near / 10);
                }
            }
        }

        if (goalNode < 0) {
            return -1;
        }

        // Yolu hedeften başlangıca doğru çıkar (başlangıç karesi hariç)
        int rawLen = 0;
        for (int p = goalNode; p > 0; p = nodeParent[p]) {
            revX[rawLen] = nodeX[p];
            revY[rawLen] = nodeY[p];
            rawLen++;
        }

        // String-Pulling (Theta* tarzı görüş hattı yumuşatma): açık alanlarda yapay 45° zikzakları kaldırır,
        // engellerin köşelerini ise kesmeden doğal açıyla dolaşır.
        int written = 0;
        int anchorX = sx;
        int anchorY = sy;
        int cursor = rawLen - 1;
        while (cursor >= 0 && written < maxWaypoints) {
            if (written == maxWaypoints - 1) {
                outWaypointsX[outOffset + written] = (short) revX[cursor];
                outWaypointsY[outOffset + written] = (short) revY[cursor];
                written++;
                break;
            }
            int chosen = cursor;
            int farthest = 0;
            if (paths && Roads.has(world, revX[cursor], revY[cursor], Roads.PATH)) { // Patikada yalnızca düz parça kısaltılır, köşesi kesilmez
                int dx = revX[cursor] - anchorX, dy = revY[cursor] - anchorY;
                while (chosen > 0 && revX[chosen - 1] - revX[chosen] == dx && revY[chosen - 1] - revY[chosen] == dy
                        && Roads.has(world, revX[chosen - 1], revY[chosen - 1], Roads.PATH)) chosen--;
                farthest = cursor;
            } else if (paths) { // Patika dışında görüş hattı en çok sıradaki patikaya kadar uzar
                farthest = cursor;
                while (farthest > 0 && !Roads.has(world, revX[farthest], revY[farthest], Roads.PATH)) farthest--;
            }
            for (int probe = farthest; probe < cursor; probe++) {
                if (hasClearLineOfSight(world, anchorX, anchorY, revX[probe], revY[probe])) {
                    chosen = probe;
                    break;
                }
            }
            anchorX = revX[chosen];
            anchorY = revY[chosen];
            outWaypointsX[outOffset + written] = (short) anchorX;
            outWaypointsY[outOffset + written] = (short) anchorY;
            written++;
            cursor = chosen - 1;
        }
        return written;
    }

    private static boolean isHardObstacleInChunk(Chunk chunk, int localIdx, int wx, int wy) {
        if (wx == 32 && wy == 31) {
            return true;
        }
        return (chunk.occupancyFlags[localIdx] & (FLAG_SOLID | FLAG_HAS_BUILDING | FLAG_CAVE_ENTRANCE | FLAG_CENTRAL_ALTAR
                | FLAG_ANCIENT_RUIN | FLAG_FAUNA_LAIR)) != 0;
    }

    static int heuristic(int x, int y, int gx, int gy) {
        int dx = Math.abs(gx - x);
        int dy = Math.abs(gy - y);
        return 10 * (dx + dy) - 6 * Math.min(dx, dy);
    }

    private static long pack(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    private void nextStamp() {
        currentStamp++;
        if (currentStamp == Integer.MAX_VALUE) {
            for (int i = 0; i < TABLE_SIZE; i++) {
                tableStamp[i] = 0;
            }
            currentStamp = 1;
        }
    }

    private static int hash(long key) {
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (int) h & TABLE_MASK;
    }

    private int getTable(long key) {
        int idx = hash(key);
        while (tableStamp[idx] == currentStamp) {
            if (tableKeys[idx] == key) {
                return tableNodeIdx[idx];
            }
            idx = (idx + 1) & TABLE_MASK;
        }
        return -1;
    }

    private void putTable(long key, int nodeIdx) {
        int idx = hash(key);
        while (tableStamp[idx] == currentStamp) {
            if (tableKeys[idx] == key) {
                tableNodeIdx[idx] = nodeIdx;
                return;
            }
            idx = (idx + 1) & TABLE_MASK;
        }
        tableStamp[idx] = currentStamp;
        tableKeys[idx] = key;
        tableNodeIdx[idx] = nodeIdx;
    }

    private void heapPush(int nodeIdx, int fScore) {
        int pos = ++heapSize;
        while (pos > 1) {
            int parent = pos >>> 1;
            if (heapF[parent] <= fScore) {
                break;
            }
            heapNode[pos] = heapNode[parent];
            heapF[pos] = heapF[parent];
            pos = parent;
        }
        heapNode[pos] = nodeIdx;
        heapF[pos] = fScore;
    }

    private int heapPop() {
        int top = heapNode[1];
        int lastNode = heapNode[heapSize];
        int lastF = heapF[heapSize--];
        int pos = 1;
        while ((pos << 1) <= heapSize) {
            int child = pos << 1;
            if (child < heapSize && heapF[child + 1] < heapF[child]) {
                child++;
            }
            if (lastF <= heapF[child]) {
                break;
            }
            heapNode[pos] = heapNode[child];
            heapF[pos] = heapF[child];
            pos = child;
        }
        if (heapSize >= 1) {
            heapNode[pos] = lastNode;
            heapF[pos] = lastF;
        }
        return top;
    }

    private static final int POCKET = 40;
    private final int[] pocketX = new int[POCKET], pocketY = new int[POCKET];

    /**
     * Hedef dört yanı kapalı küçük bir cepte mi? Köşeden çapraz geçilemediği için hedeften dört yöne yayılmak yeter.
     * Baştan elenmezse her deneme bütün haritayı arar ve oyunu takar.
     */
    private boolean enclosed(WorldGrid world, int sx, int sy, int gx, int gy) {
        int found = 1;
        pocketX[0] = gx;
        pocketY[0] = gy;
        for (int n = 0; n < found; n++) next:
        for (int d = 0; d < 4; d++) {
            int x = pocketX[n] + DX[d], y = pocketY[n] + DY[d];
            if (x == sx && y == sy) return false;
            byte ground = world.getTerrainAt(x, y);
            if (ground == TERRAIN_VOID || ground == TERRAIN_WATER || isHardObstacle(world, x, y)) continue;
            for (int k = 0; k < found; k++) if (pocketX[k] == x && pocketY[k] == y) continue next;
            if (found == POCKET) return false;
            pocketX[found] = x;
            pocketY[found++] = y;
        }
        return true;
    }
}
