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

    public static void main(String[] args) throws Exception {
        laying();
        preferring();
        speed();
        System.out.println("RoadTest: " + tests + " checks passed");
    }
}
