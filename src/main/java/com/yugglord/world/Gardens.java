package com.yugglord.world;

import com.yugglord.core.Lang;
import static com.yugglord.world.TileConstants.*;

/**
 * Oyuncunun dikdörtgen çizerek açtığı mantar bahçeleri. Her kare ayrı bir yataktır: bahçıvan eker, mantar kendi kendine
 * büyür, bahçıvan olgunlaşanı toplayıp depoya taşır. Kare üstünde yürünür ama bina kurulamaz (FLAG_RESERVED).
 */
public final class Gardens implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int LIMIT = 32, MIN_SIDE = 2, MAX_SIDE = 8, PLOTS = MAX_SIDE * MAX_SIDE;
    /** Kayalı kare bahçede kalır ama ekilmez. */
    public static final byte ROCK = 0, EMPTY = 1, GROWING = 2, RIPE = 3;
    public static final byte[] CROPS = {RESOURCE_WILD_MUSHROOM, ITEM_FIBER_MUSHROOM, ITEM_CALM_MUSHROOM};
    public static final String[] CROP_INFO = Lang.list("garden.yemeklik", "garden.liflik", "garden.sakinlik");
    static final short SOW_TICKS = 18, PICK_TICKS = 12;
    private static final int STEP = 10;

    public int size;
    public final int[] x = new int[LIMIT], y = new int[LIMIT], w = new int[LIMIT], h = new int[LIMIT];
    public final byte[] crop = new byte[LIMIT];
    private final byte[] state = new byte[LIMIT * PLOTS], planted = new byte[LIMIT * PLOTS];
    private final short[] growth = new short[LIMIT * PLOTS];
    private final boolean[] rich = new boolean[LIMIT * PLOTS];

    public static boolean isCrop(byte item) {
        for (byte c : CROPS) if (c == item) return true;
        return false;
    }

    /** Ekimden hasada kadar geçen simülasyon adımı; kayalık ve mağara çevresinde üçte bir kısalır. */
    public static int growTicks(byte crop) {
        return crop == RESOURCE_WILD_MUSHROOM ? 600 : crop == ITEM_FIBER_MUSHROOM ? 750 : 900;
    }

    /** Bir yataktan çıkan mantar. */
    public static int yieldOf(byte crop, Game g) {
        int n = crop == RESOURCE_WILD_MUSHROOM ? 4 : crop == ITEM_FIBER_MUSHROOM ? 4 : 2;
        if (g != null && g.demand.hasBlessing(Blessings.BOUNTIFUL_SPORES)) n *= 2;
        return g != null && g.demand.lord == DivineDemand.LORD_MORYA ? n * 3 / 2 : n;
    }

    public int at(int wx, int wy) {
        for (int i = 0; i < size; i++) if (wx >= x[i] && wy >= y[i] && wx < x[i] + w[i] && wy < y[i] + h[i]) return i;
        return -1;
    }

    /** Karenin yatak numarası; bahçenin içinde olmalıdır. */
    public int plotAt(int i, int wx, int wy) { return (wy - y[i]) * MAX_SIDE + wx - x[i]; }
    public int plotX(int i, int plot) { return x[i] + plot % MAX_SIDE; }
    public int plotY(int i, int plot) { return y[i] + plot / MAX_SIDE; }
    public boolean inside(int i, int plot) { return plot % MAX_SIDE < w[i] && plot / MAX_SIDE < h[i]; }
    public byte state(int i, int plot) { return state[i * PLOTS + plot]; }
    public byte planted(int i, int plot) { return planted[i * PLOTS + plot]; }
    public boolean rich(int i, int plot) { return rich[i * PLOTS + plot]; }

    /** 0..1 büyüme. */
    public float ripeness(int i, int plot) {
        int k = i * PLOTS + plot;
        return state[k] == RIPE ? 1f : state[k] == GROWING ? growth[k] / (float) growTicks(planted[k]) : 0f;
    }

    public int count(int i, byte wanted) {
        int n = 0;
        for (int p = 0; p < PLOTS; p++) if (inside(i, p) && state(i, p) == wanted) n++;
        return n;
    }

    private static boolean freeTile(Game g, int wx, int wy) {
        byte terrain = g.world.getTerrainAt(wx, wy);
        return terrain != TERRAIN_VOID && terrain != TERRAIN_WATER
                && !(Math.abs(wx - 32) <= 1 && wy >= 29 && wy <= 33)
                && !g.world.hasFlagAt(wx, wy, FLAG_HAS_BUILDING) && !g.world.hasFlagAt(wx, wy, FLAG_CAVE_ENTRANCE)
                && !g.world.hasFlagAt(wx, wy, FLAG_ANCIENT_RUIN) && !g.world.hasFlagAt(wx, wy, FLAG_FAUNA_LAIR)
                && !g.world.hasFlagAt(wx, wy, FLAG_RESERVED) && g.world.getRoadAt(wx, wy) == 0 && !g.fauna.isBuildingBlockedByLair(wx, wy);
    }

    public boolean valid(Game g, int wx, int wy, int width, int height) {
        return size < LIMIT && width >= MIN_SIDE && height >= MIN_SIDE && free(g, wx, wy, width, height, -1);
    }

    /** Bahçe bu dikdörtgene genişletilip daraltılabilir mi; yeni alan eskisiyle en az bir kare paylaşmalıdır. */
    public boolean canResize(Game g, int n, int wx, int wy, int width, int height) {
        return n >= 0 && n < size && width >= MIN_SIDE && height >= MIN_SIDE
                && wx < x[n] + w[n] && wx + width > x[n] && wy < y[n] + h[n] && wy + height > y[n]
                && free(g, wx, wy, width, height, n);
    }

    /** self numaralı bahçenin kendi kareleri dolu sayılmaz; yeni bahçede -1'dir. */
    private boolean free(Game g, int wx, int wy, int width, int height, int self) {
        if (width > MAX_SIDE || height > MAX_SIDE) return false;
        int soil = 0;
        for (int j = 0; j < height; j++) for (int i = 0; i < width; i++) {
            if ((self < 0 || at(wx + i, wy + j) != self) && !freeTile(g, wx + i, wy + j)) return false;
            if (!Pathfinder.isSurfaceBoulder(g.world, wx + i, wy + j)) soil++;
        }
        return soil > 0;
    }

    /** Bahçeyi açar. Alandaki yabani mantarlar hasada hazır yatak olur, kayalar yerinde kalır. Bahçe numarasını veya -1 döner. */
    public int create(Game g, int wx, int wy, int width, int height, byte kind) {
        return isCrop(kind) && valid(g, wx, wy, width, height) ? lay(g, wx, wy, width, height, kind) : -1;
    }

    private int lay(Game g, int wx, int wy, int width, int height, byte kind) {
        int n = size++;
        x[n] = wx;
        y[n] = wy;
        w[n] = width;
        h[n] = height;
        crop[n] = kind;
        for (int p = 0; p < PLOTS; p++) openPlot(g, n, p);
        return n;
    }

    private void openPlot(Game g, int n, int p) {
        int k = n * PLOTS + p;
        state[k] = ROCK;
        planted[k] = RESOURCE_NONE;
        growth[k] = 0;
        rich[k] = false;
        if (!inside(n, p)) return;
        int px = plotX(n, p), py = plotY(n, p);
        Chunk c = g.world.getChunk(px >> CHUNK_SHIFT, py >> CHUNK_SHIFT);
        c.addFlag(px & CHUNK_MASK, py & CHUNK_MASK, FLAG_RESERVED);
        if (Pathfinder.isSurfaceBoulder(g.world, px, py)) return;
        rich[k] = Sites.fertile(g.world, px, py);
        if (g.world.getSurfaceResourceTypeAt(px, py) == RESOURCE_WILD_MUSHROOM) {
            c.setSurfaceResource(px & CHUNK_MASK, py & CHUNK_MASK, RESOURCE_NONE, (short) 0);
            state[k] = RIPE;
            planted[k] = RESOURCE_WILD_MUSHROOM;
        } else {
            state[k] = EMPTY;
        }
    }

    /** Bahçeyi genişletir veya daraltır. Kalan yataklar ekinini korur, dışarıda kalanlar ekiniyle birlikte kapanır. */
    public boolean resize(Game g, int n, int wx, int wy, int width, int height) {
        if (!canResize(g, n, wx, wy, width, height)) return false;
        int ox = x[n], oy = y[n], ow = w[n], oh = h[n], from = n * PLOTS;
        byte[] oldState = java.util.Arrays.copyOfRange(state, from, from + PLOTS), oldPlanted = java.util.Arrays.copyOfRange(planted, from, from + PLOTS);
        short[] oldGrowth = java.util.Arrays.copyOfRange(growth, from, from + PLOTS);
        boolean[] oldRich = java.util.Arrays.copyOfRange(rich, from, from + PLOTS);
        x[n] = wx;
        y[n] = wy;
        w[n] = width;
        h[n] = height;
        for (int j = oy; j < oy + oh; j++) for (int i = ox; i < ox + ow; i++) if (at(i, j) != n) release(g, i, j);
        for (int p = 0; p < PLOTS; p++) {
            int i = plotX(n, p) - ox, j = plotY(n, p) - oy;
            if (!inside(n, p) || i < 0 || j < 0 || i >= ow || j >= oh) {
                openPlot(g, n, p);
                continue;
            }
            int old = j * MAX_SIDE + i;
            state[from + p] = oldState[old];
            planted[from + p] = oldPlanted[old];
            growth[from + p] = oldGrowth[old];
            rich[from + p] = oldRich[old];
        }
        g.people.onGardenResized(n);
        return true;
    }

    private static void release(Game g, int px, int py) {
        g.world.getChunk(px >> CHUNK_SHIFT, py >> CHUNK_SHIFT).removeFlag(px & CHUNK_MASK, py & CHUNK_MASK, FLAG_RESERVED);
    }

    /** v0.6'daki mantar bağının yerine en çok 3 × 3 bahçe açar. */
    int replaceFarm(Game g, int wx, int wy) {
        for (int side = 3; side >= 1; side--) for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) {
            if (size < LIMIT && free(g, wx - i, wy - j, side, side, -1)) return lay(g, wx - i, wy - j, side, side, RESOURCE_WILD_MUSHROOM);
        }
        return -1;
    }

    public void setCrop(int i, byte kind) {
        if (i >= 0 && i < size && isCrop(kind)) crop[i] = kind; // Büyüyen yataklar eski türüyle hasat edilir
    }

    public boolean remove(Game g, int i) {
        if (i < 0 || i >= size) return false;
        for (int p = 0; p < PLOTS; p++) if (inside(i, p)) release(g, plotX(i, p), plotY(i, p));
        int last = --size;
        if (i < last) {
            x[i] = x[last];
            y[i] = y[last];
            w[i] = w[last];
            h[i] = h[last];
            crop[i] = crop[last];
            System.arraycopy(state, last * PLOTS, state, i * PLOTS, PLOTS);
            System.arraycopy(planted, last * PLOTS, planted, i * PLOTS, PLOTS);
            System.arraycopy(growth, last * PLOTS, growth, i * PLOTS, PLOTS);
            System.arraycopy(rich, last * PLOTS, rich, i * PLOTS, PLOTS);
        }
        g.people.onGardenRemoved(i, last);
        return true;
    }

    /** Kayalı yatak, içindeki kaya kazılıp bitince ekilebilir toprağa döner. */
    void tick(Game g) {
        if (g.time % STEP != 0) return;
        for (int i = 0; i < size; i++) for (int p = 0; p < PLOTS; p++) {
            if (!inside(i, p)) continue;
            int k = i * PLOTS + p;
            if (state[k] == GROWING) {
                growth[k] += (short) (rich[k] ? STEP * 3 / 2 : STEP);
                if (growth[k] >= growTicks(planted[k])) state[k] = RIPE;
            } else if (state[k] == ROCK && !Pathfinder.isSurfaceBoulder(g.world, plotX(i, p), plotY(i, p))) {
                state[k] = EMPTY;
            }
        }
    }

    void sow(int i, int plot) {
        int k = i * PLOTS + plot;
        state[k] = GROWING;
        planted[k] = crop[i];
        growth[k] = 0;
    }

    /** Yatağı boşaltır, çıkan miktarı döner. */
    int pick(Game g, int i, int plot) {
        state[i * PLOTS + plot] = EMPTY;
        byte crop = planted[i * PLOTS + plot];
        return crop == RESOURCE_WILD_MUSHROOM ? g.moreFood(yieldOf(crop, g)) : yieldOf(crop, g);
    }
}
