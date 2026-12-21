package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

public final class Sites implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int HOME = 0, SHRINE = 1, FOUNDRY = 2, CUTTER = 3, DUMP = 4, FARM = 5, STILL = 6;
    public static final String[] NAMES = {"Konut", "Tapınak", "Dökümhane", "Taş atölyesi", "Atık sahası", "Mantar bağı", "İmbik"};
    public static final int[] COST = {8, 12, 15, 12, 6, 10, 12};
    public static final String[] INFO = {"+12 yatak", "İtaati artırır", "4 bakır → 2 saf bakır + cüruf",
            "4 bazalt → 2 blok", "Cürufu boşaltır", "Kayalık veya mağara yakını", "4 mantar → 2 ürün"};
    public static final byte[] POTIONS = {ITEM_MUSHROOM_LIQUOR, ITEM_SALVE, ITEM_FUEL};
    public static final int SLAG_LIMIT = 4;
    public static final int BUILD_WORK_TICKS = 16;
    public static final int LIMIT = 256;
    public int size, waste;
    public final int[] x = new int[LIMIT], y = new int[LIMIT], type = new int[LIMIT], slag = new int[LIMIT];
    public final boolean[] paused = new boolean[LIMIT], built = new boolean[LIMIT];
    public final short[] marbleNeed = new short[LIMIT], basaltNeed = new short[LIMIT], workNeed = new short[LIMIT];
    public final byte[] product = new byte[LIMIT];
    public final int[] count = new int[NAMES.length];

    public int at(int wx, int wy) {
        for (int i = 0; i < size; i++) if (x[i] == wx && y[i] == wy) return i;
        return -1;
    }

    public int buildProgressPercent(int i) {
        if (i < 0 || i >= size) return 0;
        if (built[i]) return 100;
        int total = COST[type[i]] * 2 + BUILD_WORK_TICKS;
        int left = marbleNeed[i] + basaltNeed[i] + workNeed[i];
        return Math.max(0, Math.min(99, 100 * (total - left) / Math.max(1, total)));
    }

    public int findNearestBuiltOfType(int targetType, int fromWx, int fromWy) {
        int best = -1;
        int bestDistSq = Integer.MAX_VALUE;
        for (int i = 0; i < size; i++) {
            if (!built[i] || paused[i] || type[i] != targetType) continue;
            int dx = x[i] - fromWx, dy = y[i] - fromWy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                best = i;
            }
        }
        return best;
    }

    public static boolean works(int t) { return t == FOUNDRY || t == CUTTER || t == STILL || t == FARM; }

    public static byte input(int t) {
        return switch (t) {
            case FOUNDRY -> RESOURCE_COPPER;
            case CUTTER -> RESOURCE_BASALT;
            case STILL -> RESOURCE_WILD_MUSHROOM;
            default -> RESOURCE_NONE;
        };
    }

    public static boolean fertile(WorldGrid w, int x, int y) {
        if (w.getTerrainAt(x, y) == TERRAIN_STONE) return true;
        for (int j = -3; j <= 3; j++)
            for (int i = -3; i <= 3; i++)
                if (w.hasFlagAt(x+i, y+j, FLAG_CAVE_ENTRANCE)) return true;
        return false;
    }

    public boolean valid(Game g, int t, int wx, int wy) {
        return t >= 0 && t < NAMES.length && size < LIMIT && (t < FOUNDRY || g.demand.level() >= 1)
            && !(Math.abs(wx-32) <= 1 && wy >= 29 && wy <= 32)
            && g.world.getTerrainAt(wx, wy) != TERRAIN_VOID
            && !g.world.hasFlagAt(wx, wy, FLAG_HAS_BUILDING) && !g.world.hasFlagAt(wx, wy, FLAG_CAVE_ENTRANCE)
            && g.world.getSurfaceResourceTypeAt(wx, wy) == RESOURCE_NONE && !g.routes.occupied(wx, wy)
            && (t != FARM || fertile(g.world, wx, wy));
    }

    /**
     * Haritaya yapıyı önce şantiye/iskele (built = false) olarak yerleştirir.
     * Malzemeler uzaktan silinmez; Yugg'lar depodan mermer ve bazalt taşıyarak fiziksel olarak inşa eder.
     */
    public boolean build(Game g, int t, int wx, int wy) {
        if (!valid(g, t, wx, wy) || !g.canAffordBlueprint(COST[t], COST[t])) return false;
        g.world.getChunk(wx >> 6, wy >> 6).setBuildingEntity(wx & 63, wy & 63, 3000 + size);
        type[size] = t;
        x[size] = wx;
        y[size] = wy;
        slag[size] = 0;
        paused[size] = false;
        built[size] = false;
        marbleNeed[size] = (short) COST[t];
        basaltNeed[size] = (short) COST[t];
        workNeed[size] = BUILD_WORK_TICKS;
        product[size] = switch (t) {
            case FOUNDRY -> ITEM_REFINED_COPPER;
            case CUTTER -> ITEM_BASALT_BLOCK;
            case FARM -> RESOURCE_WILD_MUSHROOM;
            case STILL -> ITEM_MUSHROOM_LIQUOR;
            default -> RESOURCE_NONE;
        };
        size++;
        return true;
    }

    void completeBuild(int idx) {
        if (idx < 0 || idx >= size || built[idx]) return;
        built[idx] = true;
        marbleNeed[idx] = 0;
        basaltNeed[idx] = 0;
        workNeed[idx] = 0;
        count[type[idx]]++;
    }

    /**
     * Belirtilen indeksteki yapıyı veya şantiyeyi yıkar.
     * Tamamlanmış yapılarda maliyetin %50'sini, henüz şantiye aşamasındaysa şantiyeye teslim edilmiş malzemelerin %100'ünü iade eder.
     */
    public boolean demolish(Game g, int siteIdx) {
        if (siteIdx < 0 || siteIdx >= size) return false;
        int wx = x[siteIdx], wy = y[siteIdx], t = type[siteIdx];
        boolean wasBuilt = built[siteIdx];
        int refundMarble = wasBuilt ? (COST[t] / 2) : (COST[t] - marbleNeed[siteIdx]);
        int refundBasalt = wasBuilt ? (COST[t] / 2) : (COST[t] - basaltNeed[siteIdx]);

        Chunk c = g.world.getChunk(wx >> 6, wy >> 6);
        if (c != null) c.setBuildingEntity(wx & 63, wy & 63, NO_ENTITY);
        if (wasBuilt) count[t]--;
        int last = --size;
        if (siteIdx < last) {
            x[siteIdx] = x[last];
            y[siteIdx] = y[last];
            type[siteIdx] = type[last];
            slag[siteIdx] = slag[last];
            paused[siteIdx] = paused[last];
            built[siteIdx] = built[last];
            marbleNeed[siteIdx] = marbleNeed[last];
            basaltNeed[siteIdx] = basaltNeed[last];
            workNeed[siteIdx] = workNeed[last];
            product[siteIdx] = product[last];
            Chunk moved = g.world.getChunk(x[siteIdx] >> 6, y[siteIdx] >> 6);
            if (moved != null) moved.setBuildingEntity(x[siteIdx] & 63, y[siteIdx] & 63, 3000 + siteIdx);
        }
        slag[last] = 0;
        paused[last] = false;
        built[last] = false;
        marbleNeed[last] = 0;
        basaltNeed[last] = 0;
        workNeed[last] = 0;
        product[last] = RESOURCE_NONE;

        if (refundMarble > 0) g.store.depositNearest(wx, wy, RESOURCE_MARBLE, refundMarble);
        if (refundBasalt > 0) g.store.depositNearest(wx, wy, RESOURCE_BASALT, refundBasalt);
        g.people.onSiteDemolished(siteIdx, last);
        return true;
    }
}
