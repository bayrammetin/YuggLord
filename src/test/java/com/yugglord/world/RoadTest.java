package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;
import java.io.*;

/** Patikalar: çizim, döşeme, sökme, yol tercihi, hız ve askerlerin ayrı davranışı. */
public class RoadTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    /** Sunağın güneyi boş, bol malzemeli koloni. */
    static Game open(int offerings) {
        Game g = new Game(0, Game.DEFAULT_SEED, Game.PEACEFUL);
        for (int k = 0; k < offerings; k++) {
            g.world.getCentralAltar().completeCurrentCycle();
            g.demand.onCycleCompleted();
        }
        while (g.demand.hasPendingBlessingChoice()) g.demand.chooseBlessing(g.demand.pendingChoices[0]);
        for (int y = 34; y < 62; y++) for (int x = 2; x < 62; x++) {
            if (g.world.hasFlagAt(x, y, FLAG_CAVE_ENTRANCE)) continue;
            g.world.setSurfaceResourceAt(x, y, RESOURCE_NONE, (short) 0);
            g.world.getChunk(0, 0).setTerrain(x, y, TERRAIN_DIRT);
        }
        for (int k = 0; k < g.fauna.size; k++) g.fauna.respawn[k] = 100000;
        return g;
    }

    static Game reload(Game g) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ObjectOutputStream o = new ObjectOutputStream(out)) { o.writeObject(g); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(out.toByteArray()))) { return (Game) in.readObject(); }
    }

    /** Sıradaki kareleri beklemeden döşer. */
    static void finish(Game g) {
        for (int s = 0; s < Roads.QUEUE; s++) while (g.roads.workLeft(s) > 0) g.roads.work(g, s, 1);
    }

    private static void laying() throws Exception {
        int[] line = Roads.line(10, 40, 14, 38);
        check(line.length == 14 && line[8] == 14 && line[9] == 40 && line[13] == 38, "Hat tek köşelidir");
        for (int k = 2; k < line.length; k += 2) check(Math.abs(line[k] - line[k - 2]) + Math.abs(line[k + 1] - line[k - 1]) == 1, "Hat kesintisizdir");

        Game g = open(0);
        int basalt = g.store.getTotalStoredAcrossAll(RESOURCE_BASALT);
        check(g.roads.lay(g, Roads.PATH, 10, 40, 19, 40) == 10 && g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) == basalt - 10, "Kare başına bir bazalt");
        check(g.roads.lay(g, Roads.PATH, 10, 40, 19, 40) == 0, "Aynı yere ikinci kez döşenmez");
        check(g.roads.pathCount() == 0 && !Roads.has(g.world, 12, 40, Roads.PATH), "Döşenmeden patika sayılmaz");
        check(!g.sites.valid(g, Sites.HOME, 14, 41, Plot.SOUTH), "Çizilen yolun üstüne yapı kurulmaz");
        check(!g.gardens.valid(g, 12, 39, 3, 3), "Çizilen yolun üstüne bahçe açılmaz");
        for (int k = 0; k < 1200 && g.roads.waitingCount() > 0; k++) g.tick();
        check(g.roads.waitingCount() == 0 && g.roads.pathCount() == 10, "Boştaki Yugglar patikayı döşer");
        Game back = reload(g);
        check(back.roads.pathCount() == 10 && Roads.has(back.world, 12, 40, Roads.PATH), "Patika kayda girer");
        basalt = g.store.getTotalStoredAcrossAll(RESOURCE_BASALT);
        g.roads.lay(g, Roads.PATH, 10, 41, 13, 41);
        check(g.roads.remove(g, 10, 41, 13, 41) == 4 && g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) == basalt, "Döşenmemiş yol tam iade edilir");
        check(g.roads.remove(g, 10, 40, 19, 40) == 10 && g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) == basalt + 5 && g.roads.pathCount() == 0, "Döşenmiş yolun yarısı iade edilir");
        check(g.world.getRoadAt(12, 40) == 0 && g.sites.valid(g, Sites.HOME, 14, 41, Plot.SOUTH), "Sökülen yer boşalır");

        g.store.withdrawAcrossAll(RESOURCE_BASALT, g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) - 3);
        check(g.roads.lay(g, Roads.PATH, 10, 40, 19, 40) == 3, "Bazalt yettiği kadar döşenir");
        check(g.roads.lay(g, Roads.RAIL, 10, 45, 19, 45) == 0, "Ray iki sunudan önce kapalıdır");

        // Kapının önünden geçer, kapıya ve yapıya girmez
        g = open(0);
        check(g.sites.build(g, Sites.HOME, 30, 45, Plot.SOUTH), "Konut");
        check(g.roads.lay(g, Roads.PATH, 25, 46, 35, 46) == 11, "Patika kapının önünden geçer");
        check(g.roads.lay(g, Roads.PATH, 30, 45, 30, 44) == 0, "Patika yapının içine girmez");
        // Ulaşılamayan kare işçiyi kilitlemez
        g = open(0);
        for (int[] d : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) g.world.getChunk(0, 0).setTerrain(40 + d[0], 50 + d[1], TERRAIN_WATER);
        basalt = g.store.getTotalStoredAcrossAll(RESOURCE_BASALT);
        check(g.roads.lay(g, Roads.PATH, 40, 50, 40, 50) == 1, "Ada");
        for (int k = 0; k < 900 && g.roads.waitingCount() > 0; k++) g.tick();
        check(g.roads.waitingCount() == 0 && g.roads.pathCount() == 0 && g.store.getTotalStoredAcrossAll(RESOURCE_BASALT) == basalt, "Ulaşılamayan kare iade edilir");
    }

    private static int walk(Game g, int gx, int gy, boolean paths, short[] xs, short[] ys, int sx, int sy) {
        return paths ? new Pathfinder().findPath(g.world, g.roads, sx, sy, gx, gy, xs, ys, 0, 24)
                : new Pathfinder().findPath(g.world, sx, sy, gx, gy, xs, ys, 0, 24);
    }

    private static void preferring() {
        Game g = open(0);
        short[] xs = new short[24], ys = new short[24];
        check(walk(g, 40, 50, true, xs, ys, 10, 50) == 1, "Patika yokken düz yürünür");
        // Üç kare yukarıdan geçen, hedefe varmadan biten patika
        g.store.deposit(0, RESOURCE_BASALT, 200);
        g.roads.lay(g, Roads.PATH, 12, 47, 34, 47);
        finish(g);
        int n = walk(g, 40, 50, true, xs, ys, 10, 50);
        int onPath = 0;
        float x = 10, y = 50;
        for (int k = 0; k < n; k++) {
            if (ys[k] == 47 && y == 47) onPath += Math.abs(xs[k] - x);
            x = xs[k];
            y = ys[k];
        }
        check(n > 1 && onPath >= 18, "Patikaya çıkar, bitince kısa yoldan hedefe gider: " + onPath);
        check(xs[n - 1] == 40 && ys[n - 1] == 50, "Hedefe varır");
        check(walk(g, 40, 50, false, xs, ys, 10, 50) == 1, "Askerin yolu düzdür");
        check(walk(g, 12, 58, true, xs, ys, 10, 58) == 1, "Uzaktaki patika kısa yürüyüşü saptırmaz");

        // Köşeli patika kestirmeden kesilmez
        g = open(0);
        g.store.deposit(0, RESOURCE_BASALT, 200);
        g.roads.lay(g, Roads.PATH, 10, 40, 30, 40);
        g.roads.lay(g, Roads.PATH, 30, 40, 30, 55);
        finish(g);
        n = walk(g, 30, 55, true, xs, ys, 10, 40);
        x = 10;
        y = 40;
        for (int k = 0; k < n; k++) {
            check(xs[k] == x || ys[k] == y || Math.abs(xs[k] - x) <= 1, "Patikanın köşesi kesilmez");
            check(Roads.has(g.world, xs[k], ys[k], Roads.PATH), "Yol patikada kalır");
            x = xs[k];
            y = ys[k];
        }
    }

    /** 30 karelik yolun kaç adım sürdüğü. */
    private static int trip(boolean paths, boolean soldier) {
        Game g = open(0);
        if (paths) {
            g.store.deposit(0, RESOURCE_BASALT, 100);
            g.roads.lay(g, Roads.PATH, 10, 50, 45, 50);
            finish(g);
        }
        int i = 0;
        if (soldier) {
            Cheats.addSoldiers(g, Army.GUARD, 1);
            for (i = 0; !g.army.isReady(g, i); ) i++;
            g.people.placeForTest(i, 10.5f, 50.5f);
            g.army.postX[i] = 40;
            g.army.postY[i] = 50;
            g.army.marching[i] = true;
        } else {
            for (byte j = JOB_GATHER_COPPER; j < JOB_GATHER_COPPER + 1; j++) g.people.assignIdleWorkerToJob(j);
            while (g.people.getJobRole(i) != JOB_GATHER_COPPER) i++;
            for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) if (g.world.getSurfaceResourceTypeAt(x, y) == RESOURCE_COPPER) g.world.setSurfaceResourceAt(x, y, RESOURCE_NONE, (short) 0);
            g.world.setSurfaceResourceAt(40, 51, RESOURCE_COPPER, (short) 100);
            g.store.withdrawAcrossAll(RESOURCE_COPPER, 80);
            g.people.placeForTest(i, 10.5f, 50.5f);
        }
        for (int k = 1; k < 2000; k++) {
            g.tick();
            if (g.people.getTilePosX(i) > 39f) return k;
        }
        throw new AssertionError("Yürüyüş bitmedi");
    }

    private static void speed() {
        int bare = trip(false, false), path = trip(true, false);
        check(path * 1.4f < bare, "Patikada yürüyüş hızlanır: " + bare + " -> " + path);
        check(Math.abs(trip(false, true) - trip(true, true)) <= 1, "Patika askeri hızlandırmaz");
    }

    /** Önü açık, kurulu bir maden ve doğusunda depoya uzanan boş arazi; dönen değer madenin sırasıdır. */
    private static int mine(Game g) {
        for (int y = 8; y < 60; y++) for (int x = 4; x < 60; x++) if (g.world.hasFlagAt(x, y, FLAG_CAVE_ENTRANCE)) {
            for (int j = -6; j < 8; j++) for (int i = -30; i < 30; i++) {
                if (g.world.hasFlagAt(x + i, y + j, FLAG_CAVE_ENTRANCE) || g.world.getTerrainAt(x + i, y + j) == TERRAIN_VOID) continue;
                g.world.setSurfaceResourceAt(x + i, y + j, RESOURCE_NONE, (short) 0);
                g.world.getChunk(0, 0).setTerrain(x + i, y + j, TERRAIN_DIRT);
            }
            int m = g.mines.constructMineOnCave(g.world, x, y, g.store);
            g.mines.completeBuild(m);
            return m;
        }
        throw new AssertionError("Mağara yok");
    }

    private static void rich(Game g) {
        int n = 0;
        for (byte k : new byte[]{ITEM_BASALT_BLOCK, ITEM_REFINED_COPPER, ITEM_BRONZE, ITEM_STEEL, ITEM_STEEL_BEAM}) {
            int s = g.store.addStorageBuilding(g.world, 6 + 5 * n++, 62);
            g.store.deposit(s, k, 60);
        }
    }

    private static void needless(Game g) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            g.people.hunger[i] = 0;
            g.people.energy[i] = 100;
            g.people.fear[i] = 0;
        }
    }

    private static void wagons() throws Exception {
        Game g = open(2);
        int m = mine(g), fx = g.mines.getMineWorldX(m), fy = g.mines.getMineWorldY(m) + 1, d = fx < 32 ? 1 : -1;
        rich(g);
        check(g.roads.lay(g, Roads.RAIL, fx + 3 * d, fy + 3, fx + 6 * d, fy + 3) == 0, "Madenden gelmeyen ray döşenmez");
        check(!g.wagons.buy(g, m), "Raysız madene vagon yapılmaz");
        check(g.roads.lay(g, Roads.RAIL, fx + 14 * d, fy, fx, fy) == 15, "Ray iki uçtan da çizilebilir");
        check(!g.wagons.buy(g, m), "Döşenmemiş rayda vagon olmaz");
        finish(g);
        check(g.roads.railCount() == 15, "Ray döşendi");
        int copper = g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER), block = g.store.getTotalStoredAcrossAll(ITEM_BASALT_BLOCK);
        check(g.wagons.buy(g, m) && g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER) == copper - 8 && g.store.getTotalStoredAcrossAll(ITEM_BASALT_BLOCK) == block - 4, "Vagon ürün karşılığında yapılır");
        for (int k = 1; k < Wagons.PER_MINE; k++) check(g.wagons.buy(g, m), "Vagon " + (k + 1));
        check(!g.wagons.buy(g, m) && g.wagons.count(m) == Wagons.PER_MINE, "Madenin vagon sınırı var");

        // Sürücüsüz vagon durur; vagoncu cevheri önce atölyeye, sonra depoya götürür
        check(g.sites.build(g, Sites.FOUNDRY, fx + 6 * d, fy - 1), "Dökümhane");
        g.sites.completeBuild(0);
        g.sites.product[0] = ITEM_REFINED_COPPER;
        int depot = g.store.addStorageBuilding(g.world, fx + 12 * d, fy - 1);
        g.mines.addReserve(m, RESOURCE_COPPER, 200);
        for (int k = 0; k < 200; k++) g.tick();
        check(g.wagons.getCargo(0) == 0, "Vagoncu yokken vagon durur");
        g.people.assignIdleWorkerToJob(JOB_WAGONEER);
        int fullest = 0;
        for (int k = 0; k < 3000; k++) {
            needless(g);
            g.tick();
            for (int w = 0; w < g.wagons.size; w++) fullest = Math.max(fullest, g.wagons.getCargo(w));
        }
        check(fullest == Wagons.LOAD, "Vagon dolu yük alır: " + fullest);
        check(g.sites.inA[0] == Sites.INPUT_BUFFER_CAP, "Vagon önünden geçtiği dökümhaneyi besler");
        check(g.store.getStoredAmount(depot, RESOURCE_COPPER) >= 60, "Kalanı depoya bırakır");
        int busy = 0;
        for (int w = 0; w < g.wagons.size; w++) if (g.wagons.isDriven(g, w)) busy++;
        check(busy <= 1, "Her vagonu bir Yugg sürer");

        // Kayıt, sökülen ray ve yıkılan maden
        g.mines.addReserve(m, RESOURCE_COPPER, 200);
        for (int k = 0; k < 2000 && g.wagons.getCargo(0) + g.wagons.getCargo(1) + g.wagons.getCargo(2) + g.wagons.getCargo(3) == 0; k++) { needless(g); g.tick(); }
        for (int k = 0; k < 60; k++) g.tick();
        Game back = reload(g);
        for (int k = 0; k < 300; k++) { needless(g); needless(back); g.tick(); back.tick(); }
        for (int w = 0; w < 4; w++) check(back.wagons.getX(w) == g.wagons.getX(w) && back.wagons.getCargo(w) == g.wagons.getCargo(w), "Kayıttan aynı yerden sürer");
        g.roads.remove(g, fx + 3 * d, fy, fx + 14 * d, fy);
        for (int k = 0; k < 400; k++) g.tick();
        for (int w = 0; w < 4; w++) check(Math.abs(g.wagons.getX(w) - fx) < 4, "Rayı sökülen vagon madene döner");
        int need = g.mines.demolishSpaceNeeded(m) + g.wagons.refundSpace(m), all = g.store.getTotalStoredAcrossAll();
        check(g.wagons.refundSpace(m) > 0 && g.mines.demolishMine(g, m) && g.wagons.size == 0, "Maden yıkılınca vagonlar kalkar");
        check(g.store.getTotalStoredAcrossAll() == all + need, "Yük ve bedelin yarısı geri gelir");
        for (int k = 0; k < 100; k++) g.tick();
    }

    /** Bir işçinin 24 karelik yolda taşıdığı cevher: 0 taşıyıcı, 1 patikada taşıyıcı, 2 vagoncu, 3 patikada kervancı. */
    private static int hauled(int way) {
        Game g = open(2);
        int m = mine(g), fx = g.mines.getMineWorldX(m), fy = g.mines.getMineWorldY(m) + 1, dir = fx < 32 ? 1 : -1;
        while (g.store.getStorageCount() > 0 && g.store.demolishStorage(g, 0)) { }
        int depot = g.store.getStorageCount();
        depot = g.store.addStorageBuilding(g.world, fx + 24 * dir, fy - 1);
        rich(g);
        g.store.deposit(depot, RESOURCE_BASALT, 80);
        if (way > 0) g.roads.lay(g, way == 2 ? Roads.RAIL : Roads.PATH, fx, fy, fx + 24 * dir, fy);
        finish(g);
        if (way == 2) g.wagons.buy(g, m);
        g.people.assignIdleWorkerToJob(way == 2 ? JOB_WAGONEER : way == 3 ? JOB_DROVER : JOB_MINE_HAULER);
        if (way == 3) g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, fx + .5f, fy + 1.5f);
        int moved = 0;
        for (int k = 0; k < 6000; k++) {
            needless(g);
            int left = g.mines.getReserveAmount(m, RESOURCE_COPPER);
            if (left < 200) g.mines.addReserve(m, RESOURCE_COPPER, 200 - left);
            for (int s = 0; s < g.store.getStorageCount(); s++) moved += g.store.withdraw(s, RESOURCE_COPPER, 500);
            g.tick();
        }
        return moved;
    }

    /** Ray işçi başına çok daha verimli ama kurulumu pahalı; patika ucuz ve herkese yarar. */
    private static void balance() {
        int bare = hauled(0), path = hauled(1), rail = hauled(2), caravan = hauled(3);
        System.out.println("5 dakikada 24 kare: yaya " + bare + ", patika " + path + ", vagon " + rail + ", kervan " + caravan);
        check(path > bare * 5 / 4, "Patika taşımayı hızlandırır");
        check(rail > caravan && rail > path * 2 && rail < path * 5, "Vagon işçi başına daha çok taşır ama patikayı gereksiz kılmaz");
    }

    public static void main(String[] args) throws Exception {
        laying();
        preferring();
        speed();
        wagons();
        balance();
        System.out.println("RoadTest: " + tests + " checks passed");
    }
}
