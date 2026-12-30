package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Elle deneme için hazır koloni: üç sunu verilmiş, o ana kadar açılan her yapı kurulmuş, işçiler atanmıştır.
 * Yalnızca --scenario ile açılır. Sunağa taşıyıcı verilmez ve ordu istenenden küçük kalır; dördüncü sunuyu ve
 * ilk canavarı oyuncu kendi başlatır.
 */
public final class Scenario {
    private Scenario() { }

    public static final int OFFERINGS = 3;
    static final int YUGGS = 60, STOCK = 150;
    /** Kurulum sürerken tutulan miktar; her üründen bu kadarı tek depoya sığar. */
    private static final int BUILD_STOCK = 130;
    private static final int UPPER_ROW = 40, LOWER_ROW = 47, LAST_ROW = 54, BARN_ROW = 33;

    public static Game afterThirdOffering(int lord) {
        Game g = new Game(lord, Game.DEFAULT_SEED, Game.NORMAL);
        Guide.skip(g);
        while (g.demand.level() < OFFERINGS) {
            Cheats.finishOffering(g);
            g.tick();
            g.chooseBlessing(g.demand.getPendingChoice(0));
        }
        Cheats.stock(g, BUILD_STOCK);
        buildings(g);
        int mine = mine(g);
        Cheats.finishBuildings(g);
        products(g);
        roads(g, mine);
        gardens(g);
        workers(g, mine);
        // Koloni yerleşsin: işçiler işine, hayvanlar ahırına varır, vagon yola çıkar
        for (int i = 0; i < 1200; i++) {
            if (i % 100 == 0) Cheats.heal(g);
            g.tick();
        }
        Cheats.stock(g, STOCK);
        Cheats.heal(g);
        g.store.resetFlow();
        g.events().clear();
        return g;
    }

    private static void buildings(Game g) {
        row(g, UPPER_ROW, 12, Sites.HOME, Sites.HOME, Sites.HOME, Sites.HOME);
        clear(g, 34, UPPER_ROW - 3, 4, 5);
        int depot = g.store.buildStorage(g, 35, UPPER_ROW);
        placed(depot >= 0, "storage");
        g.store.setLevel(depot, STORAGE_MAX_LEVEL);
        row(g, UPPER_ROW, 39, Sites.CUTTER, Sites.FOUNDRY, Sites.FOUNDRY);
        row(g, LOWER_ROW, 12, Sites.STILL, Sites.STILL, Sites.WEAVER, Sites.WEAVER);
        row(g, LOWER_ROW, 34, Sites.WORKSHOP, Sites.SMITHY, Sites.ARMORY, Sites.BARRACKS);
        row(g, LAST_ROW, 12, Sites.TAVERN, Sites.MARKET, Sites.SHRINE, Sites.SHRINE);
        row(g, LAST_ROW, 34, Sites.HOME, Sites.DUMP);
        for (int left : new int[]{10, 20}) site(g, Sites.BARN, left, BARN_ROW);
        for (int left : new int[]{25, 38}) site(g, Sites.TOWER, left, 17);
        clear(g, 24, 13, 20, 1);
        placed(g.sites.buildWall(g, 24, 13, 43, 13) == 20, "wall");
    }

    /** Kapıları güneye bakan yapılar, aralarında bir karelik geçitle. */
    private static void row(Game g, int doorY, int left, int... types) {
        for (int type : types) {
            site(g, type, left, doorY);
            left += Plot.SIDE + 1;
        }
    }

    private static void site(Game g, int type, int left, int doorY) {
        int side = Sites.sideOf(type);
        clear(g, left, doorY - side, side, side + 2); // Ahırın arka çiti bir üst sıraya taşar
        placed(g.sites.build(g, type, Plot.doorX(left, side, Plot.SOUTH), doorY), Sites.NAMES[type]);
        Cheats.finishBuildings(g); // Bekleyen şantiyeler sonrakinin malzemesini ayırmasın
        Cheats.stock(g, BUILD_STOCK);
    }

    private static void placed(boolean ok, String what) {
        if (!ok) throw new IllegalStateException("Scenario: " + what);
    }

    private static void clear(Game g, int left, int top, int width, int height) {
        for (int y = top; y < top + height; y++) for (int x = left; x < left + width; x++)
            if (g.world.getSurfaceResourceTypeAt(x, y) != RESOURCE_NONE) g.world.setSurfaceResourceAt(x, y, RESOURCE_NONE, (short) 0);
    }

    /** Üçüncü seviye maden: kalaya kadar her cevher çıkar, her tünel başka cevher kazar. */
    private static int mine(Game g) {
        int cave = g.world.getChunk(0, 0).getCaveTileIndex(0);
        int m = g.mines.constructMineOnCave(g.world, cave & CHUNK_MASK, cave >> CHUNK_SHIFT, g.store);
        placed(m >= 0, "mine");
        g.mines.completeBuild(m);
        while (g.mines.getMineLevel(m) < OFFERINGS) g.mines.upgradeMineLevel(m, null);
        while (g.mines.unlockNewTunnel(m, null)) { }
        byte[] ores = {RESOURCE_COPPER, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_BASALT, RESOURCE_MARBLE};
        for (int k = 0; k < g.mines.getUnlockedTunnelCount(m); k++) g.mines.setTunnelResource(m, k, ores[k % ores.length]);
        return m;
    }

    /** Aynı türden ikinci yapı ayrı ürün yapar. */
    private static void products(Game g) {
        second(g, Sites.FOUNDRY, ITEM_BRONZE);
        second(g, Sites.STILL, ITEM_SALVE);
        second(g, Sites.WEAVER, ITEM_CLOTH);
        placed(g.sites.setBarnSpecies(g, last(g, Sites.BARN), Fauna.SPECIES_LIZARD), "barn");
        placed(g.sites.upgrade(g, last(g, Sites.FOUNDRY)), "upgrade");
        placed(g.sites.upgrade(g, last(g, Sites.SHRINE)), "upgrade");
        placed(g.sites.upgrade(g, last(g, Sites.HOME)), "upgrade");
        Cheats.stock(g, BUILD_STOCK);
    }

    private static void second(Game g, int type, byte product) {
        placed(g.sites.setProduct(g, last(g, type), product), Sites.NAMES[type]);
    }

    private static int last(Game g, int type) {
        int i = g.sites.size - 1;
        while (g.sites.type[i] != type) i--;
        return i;
    }

    private static void roads(Game g, int mine) {
        int railX = g.mines.getMineWorldX(mine), railY = g.mines.getMineWorldY(mine) + 1;
        clear(g, 33, railY, railX - 32, 1);
        g.roads.lay(g, Roads.RAIL, railX, railY, 33, railY);
        int[][] paths = {{13, BARN_ROW + 1, 34, BARN_ROW + 1}, {32, 35, 32, LAST_ROW + 1}, {13, UPPER_ROW + 1, 31, UPPER_ROW + 1},
                {13, LOWER_ROW + 1, 50, LOWER_ROW + 1}, {13, LAST_ROW + 1, 40, LAST_ROW + 1}, {29, 19, 29, BARN_ROW}};
        for (int[] p : paths) {
            clear(g, p[0], p[1], p[2] - p[0] + 1, p[3] - p[1] + 1);
            g.roads.lay(g, Roads.PATH, p[0], p[1], p[2], p[3]);
            Cheats.stock(g, BUILD_STOCK);
        }
        Cheats.finishBuildings(g);
        for (int k = 0; k < 2; k++) placed(g.wagons.buy(g, mine), "wagon");
    }

    private static void gardens(Game g) {
        int[] left = {31, 36, 41};
        for (int k = 0; k < Gardens.CROPS.length; k++) {
            clear(g, left[k], 21, 4, 5);
            placed(g.gardens.create(g, left[k], 21, 4, 5, Gardens.CROPS[k]) >= 0, "garden");
        }
    }

    private static void workers(Game g, int mine) {
        Cheats.addYuggs(g, YUGGS - 8 - g.people.getYuggCount());
        for (int k = 0; k < g.gardens.size; k++) for (int n = 0; n < 2; n++) g.people.assignFarmer(g, k);
        for (int k = 0; k < g.mines.getUnlockedTunnelCount(mine); k++) for (int n = 0; n < 2; n++) g.people.assignIdleWorkerToMineTunnel(g.mines, mine, k);
        assign(g, JOB_CRAFTER, 10);
        assign(g, JOB_GATHER_MUSHROOM, 3);
        assign(g, JOB_GATHER_MARBLE, 2);
        assign(g, JOB_GATHER_BASALT, 2);
        assign(g, JOB_MINE_HAULER, 2);
        assign(g, JOB_WAGONEER, 2);
        assign(g, JOB_HUNTER, 3);
        assign(g, JOB_DROVER, 2);
        for (byte species = 0; species < 2; species++) for (int n = 0; n < 4; n++) g.fauna.spawnTamedMount(species, 14.5f + 10 * species + n, BARN_ROW + 2.5f);
        Cheats.addSoldiers(g, Army.GUARD, 4);
        Cheats.addSoldiers(g, Army.THROWER, 4);
    }

    private static void assign(Game g, byte job, int n) {
        for (int k = 0; k < n; k++) g.people.assignIdleWorkerToJob(job);
    }
}
