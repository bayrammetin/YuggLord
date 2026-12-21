package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

public final class Fauna implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private static final int LIMIT = 256;
    public static final byte ORDER_NONE = 0, ORDER_HUNT = 1, ORDER_TAME = 2;
    public final int[] x = new int[LIMIT], y = new int[LIMIT], respawn = new int[LIMIT];
    public final byte[] order = new byte[LIMIT];
    public final boolean[] engaged = new boolean[LIMIT];
    private final int[] homeX = new int[LIMIT], homeY = new int[LIMIT];
    public int size, mounts, beetles;
    public static String name(int i) { return i % 2 == 0 ? "Taş böceği" : "Kaya kertenkelesi"; }

    void populate(Chunk c) {
        for (int k = 0; k < c.getCaveCount() && size <= LIMIT-4; k++) {
            int cell = c.getCaveTileIndex(k);
            for (int j = 0; j < 4; j++) {
                x[size] = homeX[size] = c.chunkX * 64 + (cell & 63) + (j % 2 == 0 ? -2 : 2);
                y[size] = homeY[size] = c.chunkY * 64 + (cell >> 6) + (j < 2 ? -2 : 2);
                order[size] = ORDER_NONE;
                engaged[size] = false;
                size++;
            }
        }
    }

    public int at(int a, int b) {
        for (int i = 0; i < size; i++) if (respawn[i] == 0 && x[i] == a && y[i] == b) return i;
        return -1;
    }

    /**
     * Hayvan için fiziksel avlama veya evcilleştirme emri verir (uzaktan anında et/binek ışınlamaz;
     * Avcı/Bakıcı veya boştaki Yugg hayvanın yanına yürüyerek işlemi fiziksel olarak gerçekleştirir).
     */
    public boolean interact(Game g, int i, boolean tame) {
        if (i < 0 || i >= size || respawn[i] != 0 || order[i] != ORDER_NONE) return false;
        if (tame) {
            if (!g.store.hasEnoughAcrossAll(RESOURCE_WILD_MUSHROOM, 6)) return false;
            order[i] = ORDER_TAME;
        } else {
            if (g.store.getTotalRemainingSpaceAcrossAll() < 12) return false;
            order[i] = ORDER_HUNT;
        }
        return true;
    }

    public boolean cancelOrder(Game g, int i) {
        if (i < 0 || i >= size || order[i] == ORDER_NONE) return false;
        order[i] = ORDER_NONE;
        engaged[i] = false;
        g.people.onFaunaOrderCancelled(i);
        return true;
    }

    void completeHunt(int i) {
        if (i < 0 || i >= size) return;
        order[i] = ORDER_NONE;
        engaged[i] = false;
        respawn[i] = 1800;
    }

    void completeTame(int i) {
        if (i < 0 || i >= size) return;
        order[i] = ORDER_NONE;
        engaged[i] = false;
        mounts++;
        if (i % 2 == 0) beetles++;
        respawn[i] = 1800;
    }

    void tick(Game g) {
        for (int i = 0; i < size; i++) {
            if (respawn[i] > 0) {
                respawn[i]--;
                if (respawn[i] == 0) {
                    x[i] = homeX[i];
                    y[i] = homeY[i];
                    order[i] = ORDER_NONE;
                    engaged[i] = false;
                }
                continue;
            }
            if (engaged[i]) continue;
            if ((g.time + i * 11) % 65 != 0) continue;
            int a = x[i] + g.rng.nextInt(3)-1, b = y[i] + g.rng.nextInt(3)-1;
            if (Math.abs(a-homeX[i]) <= 3 && Math.abs(b-homeY[i]) <= 3
                    && !g.world.hasFlagAt(a,b,FLAG_HAS_BUILDING) && !g.world.hasFlagAt(a,b,FLAG_CAVE_ENTRANCE)
                    && at(a,b) < 0) { x[i] = a; y[i] = b; }
        }
    }
}
