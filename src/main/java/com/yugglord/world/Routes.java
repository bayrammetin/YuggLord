package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Oyuncu çizimli döküm kanalları ve gerçek raylı vagon sistemi.
 * Hatlar otomatik BFS yerine kare kare manuel döşenir ve koordinat uç noktalarına bağlıdır.
 */
public final class Routes implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int LIMIT = MineManager.MAX_MINES;

    // Eski kayıtlarla (GameSave) uyumluluk için korunan seri alanlar
    public final int[] mode = new int[LIMIT], amount = new int[LIMIT], delivered = new int[LIMIT];
    public final byte[] item = new byte[LIMIT];
    public final float[] position = new float[LIMIT];
    private final int[][] pathX = new int[LIMIT][], pathY = new int[LIMIT][];

    // Aşama 2.2: Vagon fiziksel dönüş, lokomotifçi ve canlı yakıt durumu (ilkel SoA dizileri)
    public byte[] state = new byte[LIMIT];
    public boolean[] returning = new boolean[LIMIT];
    public float[] fuel = new float[LIMIT];
    public int[] fuelConsumed = new int[LIMIT];
    public byte[] crewAssigned = new byte[LIMIT];

    // Fiziksel Yugg hat inşası durumu (kare kare iskele -> tamamlanmış hat)
    public boolean[] built = new boolean[LIMIT];
    public short[] buildWork = new short[LIMIT];
    public short[] buildTotal = new short[LIMIT];
    public boolean[] buildFromEnd = new boolean[LIMIT];

    public static final int CHANNEL = 1, TRAIN = 2, CREW = 3;
    public static final int DEPOT_X = 35, DEPOT_Y = 32;
    public static final int END_NONE = 0, END_MINE = 1, END_STORAGE = 2, END_SITE = 3;

    public static final byte STATE_IDLE = 0, STATE_WAIT_CREW = 1, STATE_WAIT_FUEL = 2,
            STATE_TO_DEST = 3, STATE_UNLOADING = 4, STATE_RETURNING = 5, STATE_BUILDING = 6;
    public static final String[] STATE_NAMES = {
        "Hazır",
        "Lokomotifçi bekliyor",
        "Yakıt bekliyor",
        "Seferde (gidiş)",
        "Boşaltıyor",
        "Fiziksel dönüşte",
        "İnşa ediliyor"
    };

    public static final float FUEL_PER_ITEM = 100f;
    public static final float FUEL_BURN_LOADED = 2.5f, FUEL_BURN_EMPTY = 1.5f;
    public static final float CHANNEL_SPEED = 0.17f, TRAIN_SPEED_LOADED = 0.48f, TRAIN_SPEED_RETURN = 0.62f;
    public static final int CHANNEL_CAP = 4, TRAIN_CAP = 120, MAX_PATH_LEN = 512;

    // Manuel çizim taslağı (kalıcı değil)
    private transient int draftKind;
    private transient int draftLen;
    private transient int[] draftX;
    private transient int[] draftY;

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (state == null || state.length != LIMIT) state = new byte[LIMIT];
        if (returning == null || returning.length != LIMIT) returning = new boolean[LIMIT];
        if (fuel == null || fuel.length != LIMIT) fuel = new float[LIMIT];
        if (fuelConsumed == null || fuelConsumed.length != LIMIT) fuelConsumed = new int[LIMIT];
        if (crewAssigned == null || crewAssigned.length != LIMIT) crewAssigned = new byte[LIMIT];
        if (built == null || built.length != LIMIT) {
            built = new boolean[LIMIT];
            buildWork = new short[LIMIT];
            buildTotal = new short[LIMIT];
            buildFromEnd = new boolean[LIMIT];
            for (int i = 0; i < LIMIT; i++) {
                if (mode[i] != 0) built[i] = true;
            }
        }
        if (buildWork == null || buildWork.length != LIMIT) buildWork = new short[LIMIT];
        if (buildTotal == null || buildTotal.length != LIMIT) buildTotal = new short[LIMIT];
        if (buildFromEnd == null || buildFromEnd.length != LIMIT) buildFromEnd = new boolean[LIMIT];

        // Eski kayıtlardan yüklenen aktif hatları yeni durum makinesine güvenle taşı
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            int len = pathX[i].length - 1;
            if (position[i] < 0f) position[i] = 0f;
            if (position[i] > len) position[i] = len;
            if (state[i] == STATE_IDLE) {
                if (amount[i] > 0) {
                    state[i] = position[i] >= len ? STATE_UNLOADING : STATE_TO_DEST;
                    if (mode[i] == TRAIN && fuel[i] <= 0f) {
                        fuel[i] = FUEL_PER_ITEM;
                    }
                } else if (mode[i] == TRAIN && position[i] > 0f) {
                    returning[i] = true;
                    state[i] = STATE_RETURNING;
                    if (fuel[i] <= 0f) {
                        fuel[i] = FUEL_PER_ITEM * 0.5f;
                    }
                }
            }
        }
    }

    // --- GEOMETRİ VE SORGULAMA ---

    public int length(int i) {
        if (i < 0 || i >= LIMIT || pathX[i] == null || pathX[i].length < 2) return 0;
        return pathX[i].length - 1;
    }

    public int startX(int i) { return pathX[i][0]; }
    public int startY(int i) { return pathY[i][0]; }
    public int endX(int i) { return pathX[i][pathX[i].length - 1]; }
    public int endY(int i) { return pathY[i][pathY[i].length - 1]; }
    public int tileX(int i, int k) { return pathX[i][k]; }
    public int tileY(int i, int k) { return pathY[i][k]; }

    public boolean isBuilt(int i) {
        return i >= 0 && i < LIMIT && mode[i] != 0 && built[i];
    }

    public int buildProgressPercent(int i) {
        if (i < 0 || i >= LIMIT || mode[i] == 0) return 0;
        if (built[i]) return 100;
        int total = Math.max(1, buildTotal[i]);
        int done = Math.max(0, total - buildWork[i]);
        return Math.min(99, done * 100 / total);
    }

    public int builtTileCount(int i) {
        if (i < 0 || i >= LIMIT || pathX[i] == null || pathX[i].length == 0) return 0;
        int n = pathX[i].length;
        if (built[i]) return n;
        int total = Math.max(1, buildTotal[i]);
        int done = Math.max(0, total - buildWork[i]);
        return Math.min(n, done * n / total);
    }

    public boolean isTileBuilt(int i, int pathIdx) {
        if (i < 0 || i >= LIMIT || pathX[i] == null) return false;
        if (built[i]) return true;
        int n = pathX[i].length;
        int cnt = builtTileCount(i);
        if (cnt <= 0) return false;
        return buildFromEnd[i] ? (pathIdx >= n - cnt) : (pathIdx < cnt);
    }

    private int buildFrontierIdx(int i) {
        int n = pathX[i].length;
        int cnt = Math.max(0, Math.min(n - 1, builtTileCount(i)));
        return buildFromEnd[i] ? (n - 1 - cnt) : cnt;
    }

    public int buildFrontierX(int i) {
        if (i < 0 || i >= LIMIT || pathX[i] == null || pathX[i].length == 0) return DEPOT_X;
        return pathX[i][buildFrontierIdx(i)];
    }

    public int buildFrontierY(int i) {
        if (i < 0 || i >= LIMIT || pathY[i] == null || pathY[i].length == 0) return DEPOT_Y;
        return pathY[i][buildFrontierIdx(i)];
    }

    public void advanceBuildWork(Game g, int slot, int step) {
        if (slot < 0 || slot >= LIMIT || mode[slot] == 0 || built[slot]) return;
        buildWork[slot] = (short) Math.max(0, buildWork[slot] - Math.max(1, step));
        if (buildWork[slot] <= 0) {
            int fx = buildFrontierX(slot), fy = buildFrontierY(slot);
            built[slot] = true;
            buildWork[slot] = 0;
            state[slot] = STATE_IDLE;
            if (g != null) {
                g.emit(WorldEvents.EVT_BUILD_COMPLETE, fx + 0.5f, fy + 0.5f, RESOURCE_NONE, 0, mode[slot]);
            }
        }
    }

    public void completeBuild(int slot) {
        if (slot < 0 || slot >= LIMIT || mode[slot] == 0) return;
        built[slot] = true;
        buildWork[slot] = 0;
        if (state[slot] == STATE_BUILDING) state[slot] = STATE_IDLE;
    }

    public int targetStorageSlot(Game g, int i) {
        if (i < 0 || i >= LIMIT || mode[i] == 0 || pathX[i] == null || pathX[i].length == 0) return -1;
        int end = pathX[i].length - 1;
        int slot = g.store.getStorageSlotAt(pathX[i][end], pathY[i][end]);
        return (slot >= 0 && g.store.isStorageBuilt(slot)) ? slot : -1;
    }

    private static float interpolate(int[] axis, float d) {
        if (axis == null || axis.length == 0) return 0f;
        if (d <= 0f) return axis[0];
        int k = (int) d;
        if (k >= axis.length - 1) return axis[axis.length - 1];
        return axis[k] + (axis[k + 1] - axis[k]) * (d - k);
    }

    public float wx(int i, float d) { return interpolate(pathX[i], d); }
    public float wy(int i, float d) { return interpolate(pathY[i], d); }

    public boolean occupied(int tx, int ty) {
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] != 0 && pathX[i] != null && pathX[i].length >= 2) {
                for (int d = 1; d < pathX[i].length - 1; d++) {
                    if (pathX[i][d] == tx && pathY[i][d] == ty) return true;
                }
            }
        }
        return false;
    }

    /** Önce ara karelerde, yoksa uç noktalarda bulunan aktif hattın slotunu döner (-1 = yok). */
    public int lineAt(int wx, int wy) {
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            for (int d = 1; d < pathX[i].length - 1; d++) {
                if (pathX[i][d] == wx && pathY[i][d] == wy) return i;
            }
        }
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            if (!built[i]) {
                state[i] = STATE_BUILDING;
                crewAssigned[i] = 0;
                continue;
            }
            int end = pathX[i].length - 1;
            if ((pathX[i][0] == wx && pathY[i][0] == wy) || (pathX[i][end] == wx && pathY[i][end] == wy)) return i;
        }
        return -1;
    }

    public int countLinesForEndpoint(int wx, int wy) {
        int count = 0;
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            if (!built[i]) {
                state[i] = STATE_BUILDING;
                crewAssigned[i] = 0;
                continue;
            }
            int end = pathX[i].length - 1;
            if ((pathX[i][0] == wx && pathY[i][0] == wy) || (pathX[i][end] == wx && pathY[i][end] == wy)) count++;
        }
        return count;
    }

    public int totalDeliveredForEndpoint(int wx, int wy) {
        int sum = 0;
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            if (!built[i]) {
                state[i] = STATE_BUILDING;
                crewAssigned[i] = 0;
                continue;
            }
            int end = pathX[i].length - 1;
            if ((pathX[i][0] == wx && pathY[i][0] == wy) || (pathX[i][end] == wx && pathY[i][end] == wy)) {
                sum += delivered[i];
            }
        }
        return sum;
    }

    public int activeLineCount() {
        int n = 0;
        for (int i = 0; i < LIMIT; i++) if (mode[i] != 0) n++;
        return n;
    }

    public int fuelPercent(int i) {
        if (i < 0 || i >= LIMIT) return 0;
        return Math.round(Math.max(0f, Math.min(100f, fuel[i] * 100f / FUEL_PER_ITEM)));
    }

    // --- UÇ NOKTA VE MALİYET KURALLARI ---

    public int endpointKindAt(Game g, int wx, int wy) {
        int m = g.mines.getMineSlotAt(wx, wy);
        if (m >= 0 && g.mines.isMineBuilt(m)) return END_MINE;
        int st = g.store.getStorageSlotAt(wx, wy);
        if (st >= 0 && g.store.isStorageBuilt(st)) return END_STORAGE;
        int site = g.sites.at(wx, wy);
        if (site >= 0 && g.sites.built[site] && Sites.works(g.sites.type[site])) return END_SITE;
        return END_NONE;
    }

    public String endpointLabel(Game g, int wx, int wy) {
        int m = g.mines.getMineSlotAt(wx, wy);
        if (m >= 0 && g.mines.isMineBuilt(m)) return "Maden #" + (m + 1);
        int st = g.store.getStorageSlotAt(wx, wy);
        if (st >= 0 && g.store.isStorageBuilt(st)) return "Depo #" + (st + 1);
        int site = g.sites.at(wx, wy);
        if (site >= 0 && g.sites.built[site]) return Sites.NAMES[g.sites.type[site]];
        return "Bilinmeyen";
    }

    private boolean siteAcceptsInput(Game g, int siteIdx) {
        if (siteIdx < 0 || siteIdx >= g.sites.size || !g.sites.built[siteIdx]) return false;
        int t = g.sites.type[siteIdx];
        byte prod = g.sites.product[siteIdx];
        return Sites.inputA(t, prod) != RESOURCE_NONE || Sites.fuelCost(t, prod) > 0;
    }

    public boolean canStartDraw(Game g, int kind, int wx, int wy) {
        return (kind == CHANNEL || kind == TRAIN)
                && g.demand.level() >= kind + 1
                && findFreeSlot() >= 0
                && endpointKindAt(g, wx, wy) != END_NONE;
    }

    public boolean canConnect(Game g, int sx, int sy, int dx, int dy) {
        if (sx == dx && sy == dy) return false;
        int sk = endpointKindAt(g, sx, sy);
        int dk = endpointKindAt(g, dx, dy);
        if (sk == END_NONE || dk == END_NONE) return false;
        return switch (sk) {
            case END_MINE -> dk == END_STORAGE || (dk == END_SITE && siteAcceptsInput(g, g.sites.at(dx, dy)));
            case END_STORAGE -> dk == END_STORAGE || (dk == END_SITE && siteAcceptsInput(g, g.sites.at(dx, dy)));
            case END_SITE -> dk == END_STORAGE;
            default -> false;
        };
    }

    public boolean canLayIntermediate(Game g, int wx, int wy) {
        return g.world.getTerrainAt(wx, wy) != TERRAIN_VOID
                && !(Math.abs(wx - 32) <= 1 && wy >= 29 && wy <= 32)
                && !g.world.hasFlagAt(wx, wy, FLAG_HAS_BUILDING)
                && !g.world.hasFlagAt(wx, wy, FLAG_CAVE_ENTRANCE)
                && !g.world.hasFlagAt(wx, wy, FLAG_CENTRAL_ALTAR)
                && !g.world.hasFlagAt(wx, wy, FLAG_SOLID)
                && !occupied(wx, wy);
    }

    public static int basaltCost(int kind, int steps) {
        return Math.max(2, (steps + 1) / 2);
    }

    public static int copperCost(int kind, int steps) {
        return Math.max(2 * kind, ((steps + 1) / 2) * kind);
    }

    public static int upgradeBasaltCost(int steps) {
        return Math.max(2, (steps + 1) / 4);
    }

    public static int upgradeCopperCost(int steps) {
        return Math.max(2, (steps + 1) / 2);
    }

    private int findFreeSlot() {
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0) return i;
        }
        return -1;
    }

    // --- KARE KARE MANUEL ÇİZİM ---

    public boolean isDrawing() { return draftKind != 0 && draftLen > 0 && draftX != null && draftY != null; }
    public int draftKind() { return draftKind; }
    public int draftLength() { return draftLen; }
    public int draftTileX(int k) { return draftX[k]; }
    public int draftTileY(int k) { return draftY[k]; }

    public boolean beginDraw(Game g, int kind, int wx, int wy) {
        if (!canStartDraw(g, kind, wx, wy)) return false;
        if (draftX == null || draftX.length != MAX_PATH_LEN) {
            draftX = new int[MAX_PATH_LEN];
            draftY = new int[MAX_PATH_LEN];
        }
        draftKind = kind;
        draftLen = 1;
        draftX[0] = wx;
        draftY[0] = wy;
        return true;
    }

    public boolean canExtendDraw(Game g, int wx, int wy) {
        if (!isDrawing()) return false;
        int lx = draftX[draftLen - 1], ly = draftY[draftLen - 1];
        if (Math.abs(wx - lx) + Math.abs(wy - ly) != 1) return false;
        if (draftLen >= 2 && wx == draftX[draftLen - 2] && wy == draftY[draftLen - 2]) return true;
        if (draftLen >= 2 && canConnect(g, draftX[0], draftY[0], lx, ly)) return false;
        if (draftLen >= MAX_PATH_LEN) return false;
        for (int k = 0; k < draftLen; k++) {
            if (draftX[k] == wx && draftY[k] == wy) return false;
        }
        return canConnect(g, draftX[0], draftY[0], wx, wy) || canLayIntermediate(g, wx, wy);
    }

    public boolean extendDraw(Game g, int wx, int wy) {
        if (!isDrawing()) return false;
        int lx = draftX[draftLen - 1], ly = draftY[draftLen - 1];
        if (Math.abs(wx - lx) + Math.abs(wy - ly) != 1) return false;
        if (draftLen >= 2 && wx == draftX[draftLen - 2] && wy == draftY[draftLen - 2]) {
            draftLen--;
            return true;
        }
        if (draftLen >= 2 && canConnect(g, draftX[0], draftY[0], lx, ly)) return false;
        if (draftLen >= MAX_PATH_LEN) return false;
        for (int k = 0; k < draftLen; k++) {
            if (draftX[k] == wx && draftY[k] == wy) return false;
        }
        if (!canConnect(g, draftX[0], draftY[0], wx, wy) && !canLayIntermediate(g, wx, wy)) return false;
        draftX[draftLen] = wx;
        draftY[draftLen] = wy;
        draftLen++;
        return true;
    }

    public void undoDrawStep() {
        if (!isDrawing()) return;
        if (draftLen > 1) draftLen--;
        else cancelDraw();
    }

    public void cancelDraw() {
        draftKind = 0;
        draftLen = 0;
    }

    public boolean canCommitDraw(Game g) {
        return isDrawing() && draftLen >= 2
                && canConnect(g, draftX[0], draftY[0], draftX[draftLen - 1], draftY[draftLen - 1]);
    }

    public int commitDraw(Game g) {
        if (!canCommitDraw(g) || g.demand.level() < draftKind + 1) return -1;
        int slot = findFreeSlot();
        if (slot < 0) return -1;
        int steps = draftLen - 1;
        int bc = basaltCost(draftKind, steps);
        int cc = copperCost(draftKind, steps);
        if (!g.store.consumeResourcesAcrossAll(RESOURCE_BASALT, bc, RESOURCE_COPPER, cc)) return -1;

        pathX[slot] = new int[draftLen];
        pathY[slot] = new int[draftLen];
        System.arraycopy(draftX, 0, pathX[slot], 0, draftLen);
        System.arraycopy(draftY, 0, pathY[slot], 0, draftLen);
        mode[slot] = draftKind;
        amount[slot] = 0;
        delivered[slot] = 0;
        item[slot] = RESOURCE_NONE;
        position[slot] = 0f;
        state[slot] = STATE_BUILDING;
        returning[slot] = false;
        fuel[slot] = 0f;
        fuelConsumed[slot] = 0;
        crewAssigned[slot] = 0;
        short totalWork = (short) Math.max(12, steps * 4);
        built[slot] = false;
        buildTotal[slot] = totalWork;
        buildWork[slot] = totalWork;
        int startKind = endpointKindAt(g, pathX[slot][0], pathY[slot][0]);
        int endKind = endpointKindAt(g, pathX[slot][draftLen - 1], pathY[slot][draftLen - 1]);
        if (endKind == END_STORAGE && startKind != END_STORAGE) {
            buildFromEnd[slot] = true;
        } else if (startKind == END_STORAGE && endKind != END_STORAGE) {
            buildFromEnd[slot] = false;
        } else {
            int sd = Math.abs(pathX[slot][0] - 32) + Math.abs(pathY[slot][0] - 32);
            int ed = Math.abs(pathX[slot][draftLen - 1] - 32) + Math.abs(pathY[slot][draftLen - 1] - 32);
            buildFromEnd[slot] = ed < sd;
        }
        cancelDraw();
        g.emit(WorldEvents.EVT_SPEND, endX(slot) + 0.5f, endY(slot) + 0.5f, RESOURCE_BASALT, bc, 0);
        g.emit(WorldEvents.EVT_SPEND, endX(slot) + 0.5f, endY(slot) + 0.5f, RESOURCE_COPPER, cc, 0);
        return slot;
    }

    public int buildPath(Game g, int kind, int[] xs, int[] ys) {
        if (xs == null || ys == null || xs.length != ys.length || xs.length < 2) return -1;
        if (!beginDraw(g, kind, xs[0], ys[0])) return -1;
        for (int k = 1; k < xs.length; k++) {
            if (!extendDraw(g, xs[k], ys[k])) {
                cancelDraw();
                return -1;
            }
        }
        int slot = commitDraw(g);
        if (slot < 0) cancelDraw();
        return slot;
    }

    // --- YÜKSELTME VE SÖKME ---

    public boolean upgradeLine(Game g, int slot) {
        if (slot < 0 || slot >= LIMIT || mode[slot] != CHANNEL || !built[slot] || pathX[slot] == null || pathX[slot].length < 2) {
            return false;
        }
        if (g.demand.level() < TRAIN + 1) return false;
        int steps = length(slot);
        int ub = upgradeBasaltCost(steps);
        int uc = upgradeCopperCost(steps);
        if (!g.store.consumeResourcesAcrossAll(RESOURCE_BASALT, ub, RESOURCE_COPPER, uc)) {
            return false;
        }
        mode[slot] = TRAIN;
        fuel[slot] = 0f;
        returning[slot] = false;
        crewAssigned[slot] = 0;
        state[slot] = amount[slot] > 0
                ? (position[slot] >= steps ? STATE_UNLOADING : STATE_TO_DEST)
                : STATE_IDLE;
        g.emit(WorldEvents.EVT_SPEND, startX(slot) + 0.5f, startY(slot) + 0.5f, RESOURCE_BASALT, ub, 0);
        g.emit(WorldEvents.EVT_SPEND, startX(slot) + 0.5f, startY(slot) + 0.5f, RESOURCE_COPPER, uc, 0);
        return true;
    }

    public boolean demolishLine(Game g, int slot) {
        if (slot < 0 || slot >= LIMIT || mode[slot] == 0) return false;
        int kind = mode[slot];
        int steps = length(slot);
        int refundX = (pathX[slot] != null && pathX[slot].length > 0) ? pathX[slot][0] : DEPOT_X;
        int refundY = (pathY[slot] != null && pathY[slot].length > 0) ? pathY[slot][0] : DEPOT_Y;
        if (amount[slot] > 0 && item[slot] != RESOURCE_NONE && pathX[slot] != null && pathX[slot].length > 0) {
            int dropX = Math.round(wx(slot, position[slot]));
            int dropY = Math.round(wy(slot, position[slot]));
            g.store.depositNearest(dropX, dropY, item[slot], amount[slot]);
        }
        boolean wasBuilt = built[slot];
        int rb = wasBuilt ? basaltCost(kind, steps) / 2 : basaltCost(kind, steps);
        int rc = wasBuilt ? copperCost(kind, steps) / 2 : copperCost(kind, steps);
        clearSlot(slot);
        if (rb > 0) {
            g.store.depositNearest(refundX, refundY, RESOURCE_BASALT, rb);
            g.emit(WorldEvents.EVT_DELIVERY, refundX + 0.5f, refundY + 0.5f, RESOURCE_BASALT, rb, 0);
        }
        if (rc > 0) {
            g.store.depositNearest(refundX, refundY, RESOURCE_COPPER, rc);
            g.emit(WorldEvents.EVT_DELIVERY, refundX + 0.5f, refundY + 0.5f, RESOURCE_COPPER, rc, 0);
        }
        return true;
    }

    void onEndpointDemolished(Game g, int wx, int wy) {
        if (isDrawing() && draftX[0] == wx && draftY[0] == wy) {
            cancelDraw();
        }
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            int end = pathX[i].length - 1;
            if ((pathX[i][0] == wx && pathY[i][0] == wy) || (pathX[i][end] == wx && pathY[i][end] == wy)) {
                demolishLine(g, i);
            }
        }
    }

    void onStorageDemolished(Game g, int wx, int wy) {
        onEndpointDemolished(g, wx, wy);
    }

    void clearSlot(int i) {
        mode[i] = 0;
        amount[i] = 0;
        delivered[i] = 0;
        item[i] = RESOURCE_NONE;
        position[i] = 0f;
        pathX[i] = null;
        pathY[i] = null;
        state[i] = STATE_IDLE;
        returning[i] = false;
        fuel[i] = 0f;
        fuelConsumed[i] = 0;
        crewAssigned[i] = 0;
        built[i] = false;
        buildWork[i] = 0;
        buildTotal[i] = 0;
        buildFromEnd[i] = false;
    }

    // --- EKİP VE YAKIT TAKİBİ ---

    public int crewNeeded(int i) {
        int n = 0;
        for (int j = 0; j <= Math.min(i, LIMIT - 1); j++) {
            if (mode[j] == TRAIN) n += CREW;
        }
        return n;
    }

    public int totalCrewNeeded() {
        return crewNeeded(LIMIT - 1);
    }

    private boolean refuelTrain(Game g, int i, int sx, int sy, int dx, int dy) {
        int dstSlot = g.store.getStorageSlotAt(dx, dy);
        int srcSlot = g.store.getStorageSlotAt(sx, sy);
        int pulled = 0;
        if (dstSlot >= 0 && g.store.isStorageBuilt(dstSlot)) {
            pulled = g.store.withdraw(dstSlot, ITEM_FUEL, 1);
        }
        if (pulled == 0 && srcSlot >= 0 && g.store.isStorageBuilt(srcSlot)) {
            pulled = g.store.withdraw(srcSlot, ITEM_FUEL, 1);
        }
        if (pulled == 0) {
            pulled = g.store.withdrawNearest(Math.round(wx(i, position[i])), Math.round(wy(i, position[i])), ITEM_FUEL, 1);
        }
        if (pulled > 0) {
            fuel[i] = Math.min(FUEL_PER_ITEM, fuel[i] + FUEL_PER_ITEM);
            fuelConsumed[i]++;
            return true;
        }
        return false;
    }

    private boolean hasReverseRoute(int sx, int sy, int dx, int dy) {
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            if (!built[i]) {
                state[i] = STATE_BUILDING;
                crewAssigned[i] = 0;
                continue;
            }
            int end = pathX[i].length - 1;
            if (pathX[i][0] == sx && pathY[i][0] == sy && pathX[i][end] == dx && pathY[i][end] == dy) {
                return true;
            }
        }
        return false;
    }

    private byte pickMineOreForStorage(Game g, int m, int dstSlot) {
        byte ore = g.nextOre(m);
        if (ore == RESOURCE_NONE && dstSlot >= 0
                && g.store.getRemainingSpace(dstSlot) > Math.max(16, g.store.getCapacity(dstSlot) / 5)) {
            ore = g.mines.getMostAbundantReserveType(m);
        }
        return ore;
    }

    private boolean canLoadFromEndpoint(Game g, int srcKind, int sx, int sy, int dstKind, int dx, int dy) {
        if (srcKind == END_MINE && dstKind == END_STORAGE) {
            int m = g.mines.getMineSlotAt(sx, sy);
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            return m >= 0 && dstSlot >= 0 && g.store.getRemainingSpace(dstSlot) > 0 && pickMineOreForStorage(g, m, dstSlot) != RESOURCE_NONE;
        }
        if (srcKind == END_MINE && dstKind == END_SITE) {
            int m = g.mines.getMineSlotAt(sx, sy);
            int site = g.sites.at(dx, dy);
            if (m < 0 || site < 0 || g.sites.paused[site]) return false;
            return pickItemForSiteFromMine(g, m, site) != RESOURCE_NONE;
        }
        if (srcKind == END_STORAGE && dstKind == END_SITE) {
            int srcSlot = g.store.getStorageSlotAt(sx, sy);
            int site = g.sites.at(dx, dy);
            if (srcSlot < 0 || site < 0 || g.sites.paused[site]) return false;
            return pickItemForSiteFromStorage(g, srcSlot, site) != RESOURCE_NONE;
        }
        if (srcKind == END_SITE && dstKind == END_STORAGE) {
            int site = g.sites.at(sx, sy);
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            return site >= 0 && dstSlot >= 0 && g.sites.outBuf[site] > 0 && g.store.getRemainingSpace(dstSlot) > 0;
        }
        if (srcKind == END_STORAGE && dstKind == END_STORAGE) {
            int srcSlot = g.store.getStorageSlotAt(sx, sy);
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            if (srcSlot < 0 || dstSlot < 0 || g.store.getRemainingSpace(dstSlot) <= 0) return false;
            boolean rev = hasReverseRoute(dx, dy, sx, sy);
            return pickItemForStorageTransfer(g, srcSlot, dstSlot, rev) != RESOURCE_NONE;
        }
        return false;
    }

    private byte pickItemForSiteFromMine(Game g, int m, int site) {
        int t = g.sites.type[site];
        byte prod = g.sites.product[site];
        if (Sites.fuelCost(t, prod) > 0 && g.sites.fuelBuf[site] < Sites.FUEL_BUFFER_CAP
                && g.mines.getReserveAmount(m, RESOURCE_COAL) > 0) {
            return RESOURCE_COAL;
        }
        byte reqA = Sites.inputA(t, prod);
        if (reqA != RESOURCE_NONE && g.sites.inA[site] < Sites.INPUT_BUFFER_CAP
                && g.mines.getReserveAmount(m, reqA) > 0) {
            return reqA;
        }
        byte reqB = Sites.inputB(t, prod);
        if (reqB != RESOURCE_NONE && g.sites.inB[site] < Sites.INPUT_BUFFER_CAP
                && g.mines.getReserveAmount(m, reqB) > 0) {
            return reqB;
        }
        return RESOURCE_NONE;
    }

    private byte pickItemForSiteFromStorage(Game g, int srcSlot, int site) {
        int t = g.sites.type[site];
        byte prod = g.sites.product[site];
        int fCost = Sites.fuelCost(t, prod);
        byte reqA = Sites.inputA(t, prod);
        int reqACnt = Sites.inputACount(t, prod);
        byte reqB = Sites.inputB(t, prod);
        int reqBCnt = Sites.inputBCount(t, prod);

        // Önce üretimi tıkayan acil eksikler
        if (fCost > 0 && g.sites.fuelBuf[site] < fCost) {
            if (g.store.getStoredAmount(srcSlot, RESOURCE_COAL) > 0) return RESOURCE_COAL;
            if (g.store.getStoredAmount(srcSlot, ITEM_FUEL) > 0) return ITEM_FUEL;
        }
        if (reqA != RESOURCE_NONE && g.sites.inA[site] < reqACnt
                && g.store.getStoredAmount(srcSlot, reqA) > 0) {
            return reqA;
        }
        if (reqB != RESOURCE_NONE && g.sites.inB[site] < reqBCnt
                && g.store.getStoredAmount(srcSlot, reqB) > 0) {
            return reqB;
        }
        // Sonra tampon kapasitesi dolmamış girdiler
        if (fCost > 0 && g.sites.fuelBuf[site] < Sites.FUEL_BUFFER_CAP) {
            if (g.store.getStoredAmount(srcSlot, RESOURCE_COAL) > 0) return RESOURCE_COAL;
            if (g.store.getStoredAmount(srcSlot, ITEM_FUEL) > 0) return ITEM_FUEL;
        }
        if (reqA != RESOURCE_NONE && g.sites.inA[site] < Sites.INPUT_BUFFER_CAP
                && g.store.getStoredAmount(srcSlot, reqA) > 0) {
            return reqA;
        }
        if (reqB != RESOURCE_NONE && g.sites.inB[site] < Sites.INPUT_BUFFER_CAP
                && g.store.getStoredAmount(srcSlot, reqB) > 0) {
            return reqB;
        }
        return RESOURCE_NONE;
    }

    private int siteBufferSpaceForItem(Game g, int site, byte k) {
        int t = g.sites.type[site];
        byte prod = g.sites.product[site];
        byte reqA = Sites.inputA(t, prod);
        byte reqB = Sites.inputB(t, prod);
        boolean needsFuel = Sites.fuelCost(t, prod) > 0;
        int space = 0;
        if (k == reqA) space += Math.max(0, Sites.INPUT_BUFFER_CAP - g.sites.inA[site]);
        if (k == reqB) space += Math.max(0, Sites.INPUT_BUFFER_CAP - g.sites.inB[site]);
        if (needsFuel && (k == RESOURCE_COAL || k == ITEM_FUEL)) {
            space += Math.max(0, Sites.FUEL_BUFFER_CAP - g.sites.fuelBuf[site]);
        }
        return space;
    }

    private byte pickItemForStorageTransfer(Game g, int srcSlot, int dstSlot, boolean hasReverse) {
        byte best = RESOURCE_NONE;
        int bestScore = 0;
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            int srcAmt = g.store.getStoredAmount(srcSlot, k);
            if (srcAmt <= 0) continue;
            int dstAmt = g.store.getStoredAmount(dstSlot, k);
            int surplus = hasReverse ? (srcAmt - dstAmt) : srcAmt;
            if (surplus <= 0) continue;
            if (g.demand.remaining(k) > 0) return k;
            if (surplus > bestScore) {
                bestScore = surplus;
                best = k;
            }
        }
        return best;
    }

    private void loadCargo(Game g, int i, int srcKind, int sx, int sy, int dstKind, int dx, int dy, int cap) {
        if (srcKind == END_MINE && dstKind == END_STORAGE) {
            int m = g.mines.getMineSlotAt(sx, sy);
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            if (m < 0 || dstSlot < 0 || g.store.getRemainingSpace(dstSlot) <= 0) return;
            byte ore = pickMineOreForStorage(g, m, dstSlot);
            if (ore == RESOURCE_NONE) return;
            int taken = g.mines.withdrawReserve(m, ore, Math.min(cap, g.store.getRemainingSpace(dstSlot)));
            if (taken > 0) {
                item[i] = ore;
                amount[i] = taken;
            }
            return;
        }
        if (srcKind == END_MINE && dstKind == END_SITE) {
            int m = g.mines.getMineSlotAt(sx, sy);
            int site = g.sites.at(dx, dy);
            if (m < 0 || site < 0 || g.sites.paused[site]) return;
            byte k = pickItemForSiteFromMine(g, m, site);
            if (k == RESOURCE_NONE) return;
            int space = siteBufferSpaceForItem(g, site, k);
            if (space <= 0) return;
            int taken = g.mines.withdrawReserve(m, k, Math.min(cap, space));
            if (taken > 0) {
                item[i] = k;
                amount[i] = taken;
            }
            return;
        }
        if (srcKind == END_STORAGE && dstKind == END_SITE) {
            int srcSlot = g.store.getStorageSlotAt(sx, sy);
            int site = g.sites.at(dx, dy);
            if (srcSlot < 0 || site < 0 || g.sites.paused[site]) return;
            byte k = pickItemForSiteFromStorage(g, srcSlot, site);
            if (k == RESOURCE_NONE) return;
            int space = siteBufferSpaceForItem(g, site, k);
            if (space <= 0) return;
            int taken = g.store.withdraw(srcSlot, k, Math.min(cap, space));
            if (taken > 0) {
                item[i] = k;
                amount[i] = taken;
            }
            return;
        }
        if (srcKind == END_SITE && dstKind == END_STORAGE) {
            int site = g.sites.at(sx, sy);
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            if (site < 0 || dstSlot < 0) return;
            int space = g.store.getRemainingSpace(dstSlot);
            int avail = g.sites.outBuf[site];
            if (space <= 0 || avail <= 0) return;
            int taken = Math.min(cap, Math.min(avail, space));
            g.sites.outBuf[site] -= (short) taken;
            item[i] = g.sites.product[site];
            amount[i] = taken;
            return;
        }
        if (srcKind == END_STORAGE && dstKind == END_STORAGE) {
            int srcSlot = g.store.getStorageSlotAt(sx, sy);
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            if (srcSlot < 0 || dstSlot < 0) return;
            int space = g.store.getRemainingSpace(dstSlot);
            if (space <= 0) return;
            boolean rev = hasReverseRoute(dx, dy, sx, sy);
            byte k = pickItemForStorageTransfer(g, srcSlot, dstSlot, rev);
            if (k == RESOURCE_NONE) return;
            int srcAmt = g.store.getStoredAmount(srcSlot, k);
            int dstAmt = g.store.getStoredAmount(dstSlot, k);
            int maxMove = rev ? (srcAmt - dstAmt + 1) / 2 : srcAmt;
            int taken = g.store.withdraw(srcSlot, k, Math.min(cap, Math.min(space, maxMove)));
            if (taken > 0) {
                item[i] = k;
                amount[i] = taken;
            }
        }
    }

    private int unloadCargo(Game g, int dstKind, int dx, int dy, byte k, int qty) {
        if (qty <= 0 || k == RESOURCE_NONE) return 0;
        if (dstKind == END_STORAGE) {
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            if (dstSlot < 0 || !g.store.isStorageBuilt(dstSlot)) return 0;
            return g.store.deposit(dstSlot, k, qty);
        }
        if (dstKind == END_SITE) {
            int site = g.sites.at(dx, dy);
            if (site < 0 || !g.sites.built[site]) return g.store.depositNearest(dx, dy, k, qty);
            int t = g.sites.type[site];
            byte prod = g.sites.product[site];
            byte reqA = Sites.inputA(t, prod);
            byte reqB = Sites.inputB(t, prod);
            boolean needsFuel = Sites.fuelCost(t, prod) > 0;
            boolean acceptsFuel = needsFuel && (k == RESOURCE_COAL || k == ITEM_FUEL);
            boolean acceptsA = (k == reqA);
            boolean acceptsB = (k == reqB);

            // Reçete yoldayken değiştiyse yük kilitlenmesin, en yakın depoya aktar
            if (!acceptsFuel && !acceptsA && !acceptsB) {
                return g.store.depositNearest(dx, dy, k, qty);
            }

            int remaining = qty;
            if (k == RESOURCE_COAL && needsFuel && reqB == RESOURCE_COAL) {
                // Çelik dökümhanesinde kömür hem yakıt hem B girdisidir; düşük olan tampona dengeli dağıt
                while (remaining > 0) {
                    int fSpace = Math.max(0, Sites.FUEL_BUFFER_CAP - g.sites.fuelBuf[site]);
                    int bSpace = Math.max(0, Sites.INPUT_BUFFER_CAP - g.sites.inB[site]);
                    if (fSpace <= 0 && bSpace <= 0) break;
                    if (fSpace > 0 && (bSpace <= 0 || g.sites.fuelBuf[site] <= g.sites.inB[site])) {
                        g.sites.fuelBuf[site]++;
                    } else {
                        g.sites.inB[site]++;
                    }
                    remaining--;
                }
                return qty - remaining;
            }
            if (acceptsFuel) {
                int add = Math.min(remaining, Math.max(0, Sites.FUEL_BUFFER_CAP - g.sites.fuelBuf[site]));
                g.sites.fuelBuf[site] += (short) add;
                remaining -= add;
            }
            if (remaining > 0 && acceptsA) {
                int add = Math.min(remaining, Math.max(0, Sites.INPUT_BUFFER_CAP - g.sites.inA[site]));
                g.sites.inA[site] += (short) add;
                remaining -= add;
            }
            if (remaining > 0 && acceptsB) {
                int add = Math.min(remaining, Math.max(0, Sites.INPUT_BUFFER_CAP - g.sites.inB[site]));
                g.sites.inB[site] += (short) add;
                remaining -= add;
            }
            return qty - remaining;
        }
        return 0;
    }

    public String diagnosticHint(Game g, int i) {
        if (i < 0 || i >= LIMIT || mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) return "";
        int st = state[i];
        if (st == STATE_BUILDING || !built[i]) {
            return "Yugg'lar hattı kare kare inşa ediyor (%" + buildProgressPercent(i) + ").";
        }
        if (st == STATE_WAIT_CREW) {
            return "Eksik ekip: " + Math.max(0, CREW - crewAssigned[i]) + " lokomotifçi daha ata.";
        }
        if (st == STATE_WAIT_FUEL) {
            return "Yakıt yok! İmbik kurup 'Yakıt' (4 Mantar → 2 Yakıt) üret.";
        }
        if (st == STATE_TO_DEST) return "Yüklü olarak hedefe ilerliyor.";
        if (st == STATE_UNLOADING) return "Hedefe yük boşaltılıyor.";
        if (st == STATE_RETURNING) return "Vagon başlangıç noktasına fiziksel dönüyor.";
        int end = pathX[i].length - 1;
        int sx = pathX[i][0], sy = pathY[i][0];
        int dx = pathX[i][end], dy = pathY[i][end];
        int srcKind = endpointKindAt(g, sx, sy);
        int dstKind = endpointKindAt(g, dx, dy);
        if (srcKind == END_MINE) {
            int m = g.mines.getMineSlotAt(sx, sy);
            if (m >= 0 && g.mines.getTotalReserveInMine(m) <= 0) {
                return "Maden rezervi boş: Tünele madenci ata.";
            }
        }
        if (dstKind == END_STORAGE) {
            int dstSlot = g.store.getStorageSlotAt(dx, dy);
            if (dstSlot >= 0 && g.store.getRemainingSpace(dstSlot) <= 0) {
                return "Hedef depo dolu: Depoyu yükselt veya yeni depo kur.";
            }
        }
        if (srcKind == END_SITE) {
            int site = g.sites.at(sx, sy);
            if (site >= 0 && g.sites.outBuf[site] <= 0) {
                return "Kaynak yapıda henüz hazır ürün yok.";
            }
        }
        if (dstKind == END_SITE) {
            int site = g.sites.at(dx, dy);
            if (site >= 0 && g.sites.paused[site]) {
                return "Hedef yapı duraklatılmış.";
            }
        }
        return "Kaynakta taşınacak ürün bekleniyor.";
    }

    // --- 20 TPS DURUM MAKİNESİ ---

    void tick(Game g) {
        boolean express = g.demand.hasBlessing(Blessings.EXPRESS_ROUTES);
        int chCap = express ? CHANNEL_CAP * 2 : CHANNEL_CAP;
        float chSpeed = express ? CHANNEL_SPEED * 1.4f : CHANNEL_SPEED;
        float trLoaded = express ? TRAIN_SPEED_LOADED * 1.35f : TRAIN_SPEED_LOADED;
        float trReturn = express ? TRAIN_SPEED_RETURN * 1.35f : TRAIN_SPEED_RETURN;
        float burnMul = express ? 0.65f : 1.0f;
        int availableDrivers = g.people.getJobCount(JOB_DRIVER);
        for (int i = 0; i < LIMIT; i++) {
            if (mode[i] == 0 || pathX[i] == null || pathX[i].length < 2) continue;
            if (!built[i]) {
                state[i] = STATE_BUILDING;
                crewAssigned[i] = 0;
                continue;
            }
            int end = pathX[i].length - 1;
            int sx = pathX[i][0], sy = pathY[i][0];
            int dx = pathX[i][end], dy = pathY[i][end];
            int srcKind = endpointKindAt(g, sx, sy);
            int dstKind = endpointKindAt(g, dx, dy);
            if (srcKind == END_NONE || dstKind == END_NONE) {
                crewAssigned[i] = 0;
                continue;
            }

            if (mode[i] == CHANNEL) {
                crewAssigned[i] = 0;
                if (amount[i] == 0) {
                    loadCargo(g, i, srcKind, sx, sy, dstKind, dx, dy, chCap);
                    if (amount[i] > 0) {
                        position[i] = 0f;
                        state[i] = STATE_TO_DEST;
                    } else {
                        state[i] = STATE_IDLE;
                        continue;
                    }
                }
                position[i] = Math.min(end, position[i] + chSpeed);
                if (position[i] >= end) {
                    state[i] = STATE_UNLOADING;
                    int unloaded = unloadCargo(g, dstKind, dx, dy, item[i], amount[i]);
                    if (unloaded > 0) {
                        g.emit(WorldEvents.EVT_DELIVERY, dx + 0.5f, dy + 0.5f, item[i], unloaded, 1);
                    }
                    amount[i] -= unloaded;
                    delivered[i] += unloaded;
                    if (amount[i] == 0) {
                        item[i] = RESOURCE_NONE;
                        position[i] = 0f;
                        state[i] = STATE_IDLE;
                    }
                }
                continue;
            }

            // Raylı vagon sistemi: canlı lokomotifçi ekibi + canlı yakıt + fiziksel gidiş-dönüş
            int assigned = Math.min(CREW, availableDrivers);
            crewAssigned[i] = (byte) assigned;
            availableDrivers -= assigned;
            if (assigned < CREW) {
                state[i] = STATE_WAIT_CREW;
                continue;
            }
            if (state[i] == STATE_WAIT_CREW) {
                state[i] = returning[i]
                        ? STATE_RETURNING
                        : (amount[i] > 0 ? (position[i] >= end ? STATE_UNLOADING : STATE_TO_DEST) : STATE_IDLE);
            }

            switch (state[i]) {
                case STATE_IDLE -> {
                    if (fuel[i] <= 0f && !refuelTrain(g, i, sx, sy, dx, dy)) {
                        state[i] = STATE_WAIT_FUEL;
                        break;
                    }
                    if (!canLoadFromEndpoint(g, srcKind, sx, sy, dstKind, dx, dy)) break;
                    loadCargo(g, i, srcKind, sx, sy, dstKind, dx, dy, TRAIN_CAP);
                    if (amount[i] > 0) {
                        returning[i] = false;
                        position[i] = 0f;
                        state[i] = STATE_TO_DEST;
                    }
                }
                case STATE_WAIT_FUEL -> {
                    if (refuelTrain(g, i, sx, sy, dx, dy)) {
                        state[i] = returning[i]
                                ? STATE_RETURNING
                                : (amount[i] > 0 ? (position[i] >= end ? STATE_UNLOADING : STATE_TO_DEST) : STATE_IDLE);
                    }
                }
                case STATE_TO_DEST -> {
                    if (fuel[i] <= 0f && !refuelTrain(g, i, sx, sy, dx, dy)) {
                        state[i] = STATE_WAIT_FUEL;
                        break;
                    }
                    float prev = position[i];
                    position[i] = Math.min(end, prev + trLoaded);
                    float moved = position[i] - prev;
                    fuel[i] = Math.max(0f, fuel[i] - moved * FUEL_BURN_LOADED * burnMul);
                    if (position[i] >= end) {
                        position[i] = end;
                        state[i] = STATE_UNLOADING;
                    }
                }
                case STATE_UNLOADING -> {
                    int unloaded = unloadCargo(g, dstKind, dx, dy, item[i], amount[i]);
                    if (unloaded > 0) {
                        g.emit(WorldEvents.EVT_DELIVERY, dx + 0.5f, dy + 0.5f, item[i], unloaded, 1);
                    }
                    amount[i] -= unloaded;
                    delivered[i] += unloaded;
                    if (amount[i] == 0) {
                        item[i] = RESOURCE_NONE;
                        returning[i] = true;
                        state[i] = STATE_RETURNING;
                    }
                }
                case STATE_RETURNING -> {
                    if (fuel[i] <= 0f && !refuelTrain(g, i, sx, sy, dx, dy)) {
                        state[i] = STATE_WAIT_FUEL;
                        break;
                    }
                    float prev = position[i];
                    position[i] = Math.max(0f, prev - trReturn);
                    float moved = prev - position[i];
                    fuel[i] = Math.max(0f, fuel[i] - moved * FUEL_BURN_EMPTY * burnMul);
                    if (position[i] <= 0f) {
                        position[i] = 0f;
                        returning[i] = false;
                        state[i] = STATE_IDLE;
                    }
                }
                default -> state[i] = STATE_IDLE;
            }
        }
    }
}
