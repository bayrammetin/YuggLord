package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;
import java.io.*;

/** Büyük tabanlar, döndürme, kapı ve eski kayıttaki küçük yapıların büyümesi. */
public class PlotTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static Game rich() {
        Game g = new Game(0);
        while (g.demand.level() < 5) {
            g.demand.onCycleCompleted();
            g.world.getCentralAltar().completeCurrentCycle();
        }
        g.store.deposit(0, RESOURCE_MARBLE, 200);
        g.store.deposit(0, RESOURCE_BASALT, 200);
        return g;
    }

    private static Game reload(Game g) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ObjectOutputStream o = new ObjectOutputStream(out)) { o.writeObject(g); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(out.toByteArray()))) { return (Game) in.readObject(); }
    }

    /** Kapı her yönde tabanın kenarındadır; önündeki kare tabanın dışında kalır. */
    private static void geometry() {
        for (int side : new int[]{1, 4, 8}) for (int dir = 0; dir < 4; dir++) {
            int cells = 0;
            for (int y = 0; y < 40; y++) for (int x = 0; x < 40; x++) if (Plot.covers(20, 20, side, dir, x, y)) cells++;
            check(cells == side * side && Plot.covers(20, 20, side, dir, 20, 20), "Taban kare sayısı ve kapı");
            check(!Plot.covers(20, 20, side, dir, 20 + Plot.dx(dir), 20 + Plot.dy(dir)), "Kapının önü tabanın dışındadır");
            int left = Plot.left(20, side, dir), top = Plot.top(20, side, dir);
            check(Plot.doorX(left, side, dir) == 20 && Plot.doorY(top, side, dir) == 20, "Köşeden kapıya dönüş");
        }
    }

    private static int[] place(Game g, int type, byte dir) {
        for (int r = 4; r < 28; r++) for (int y = 32 - r; y <= 32 + r; y++) for (int x = 32 - r; x <= 32 + r; x++)
            if (g.sites.valid(g, type, x, y, dir)) return new int[]{x, y};
        throw new AssertionError("Yer yok: " + type + " yön " + dir);
    }

    private static void turning() throws Exception {
        for (byte dir = 0; dir < 4; dir++) for (int t : new int[]{Sites.HOME, Sites.BARN, Sites.TOWER}) {
            Game g = rich();
            int side = t == Sites.BARN ? 8 : 4;
            int[] p = place(g, t, dir);
            check(g.sites.build(g, t, p[0], p[1], dir), "Her yöne kurulur");
            int fx = p[0] + Plot.dx(dir), fy = p[1] + Plot.dy(dir);
            for (int y = p[1] - 9; y <= p[1] + 9; y++) for (int x = p[0] - 9; x <= p[0] + 9; x++)
                check((g.sites.at(x, y) == 0) == Plot.covers(p[0], p[1], side, dir, x, y), "Bütün taban yapınındır");
            check(!Pathfinder.isHardObstacle(g.world, fx, fy), "Kapının önü yürünür");
            for (byte d = 0; d < 4; d++) check(!g.sites.valid(g, Sites.HOME, fx, fy, d) && !g.store.canBuildStorage(g, fx, fy, d), "Kapının önüne kurulmaz");
            check(!g.sites.valid(g, Sites.WALL, fx, fy), "Kapının önüne sur kurulmaz");
            Game back = reload(g);
            check(back.sites.side[0] == side && back.sites.dir[0] == dir && back.sites.at(p[0], p[1]) == 0, "Yön ve boy kayda girer");
            check(back.sites.demolish(back, 0), "Yıkılır");
            for (int y = p[1] - 9; y <= p[1] + 9; y++) for (int x = p[0] - 9; x <= p[0] + 9; x++)
                if (Plot.covers(p[0], p[1], side, dir, x, y)) check(!back.world.hasFlagAt(x, y, FLAG_HAS_BUILDING), "Yıkılınca bütün taban açılır");
        }
        for (byte dir = 0; dir < 4; dir++) {
            Game g = rich();
            int[] p = place(g, Sites.HOME, dir);
            int s = g.store.buildStorage(g, p[0], p[1], dir);
            check(s == 1 && g.store.getDir(s) == dir && g.store.getSide(s) == 4 && reload(g).store.getDir(s) == dir, "Depo da döner ve yönü kayda girer");
        }
    }

    private static boolean walled(Game g, int k) {
        int x = (int) g.people.getTilePosX(k), y = (int) g.people.getTilePosY(k), at = g.sites.at(x, y), st = g.store.getStorageSlotAt(x, y);
        return at >= 0 && (x != g.sites.x[at] || y != g.sites.y[at])
                || st >= 0 && (x != g.store.getStorageWorldX(st) || y != g.store.getStorageWorldY(st));
    }

    /** Yugglar yapıya yalnızca kapıdan girer; tabanın başka karesine basmaz. */
    private static void doorsOnly() {
        for (byte dir = 0; dir < 4; dir++) {
            Game g = rich();
            int[] p = place(g, Sites.HOME, dir);
            check(g.sites.build(g, Sites.CUTTER, p[0], p[1], dir), "Taş atölyesi");
            for (int k = 0; k < 2; k++) g.people.assignIdleWorkerToJob(JOB_CRAFTER);
            for (byte j = JOB_GATHER_COPPER; j <= JOB_GATHER_MUSHROOM; j++) g.people.assignIdleWorkerToJob(j);
            boolean[] inside = new boolean[YuggColonyManager.MAX_YUGGS]; // Yapı kurulurken altında kalanlar çıkana dek içeridedir
            for (int k = 0; k < g.people.getYuggCount(); k++) inside[k] = walled(g, k);
            for (int i = 0; i < 3000; i++) {
                g.tick();
                for (int k = 0; k < g.people.getYuggCount(); k++) {
                    boolean now = walled(g, k);
                    check(!now || inside[k], "Yapıya yalnızca kapıdan girilir: yön " + dir + " tik " + i + " Yugg " + k + " durum " + g.people.getState(k) + " iş " + g.people.getJobRole(k) + " @" + g.people.getTilePosX(k) + "," + g.people.getTilePosY(k) + " kapı " + p[0] + "," + p[1]);
                    inside[k] = now;
                }
            }
            for (int k = 0; k < g.people.getYuggCount(); k++) check(!inside[k], "Altında kalan Yugg çıkar");
            check(g.sites.built[0], "Her yöne bakan şantiye tamamlanır: " + dir);
        }
    }

    /** Maden mağaranın üstüne 4 × 4 oturur; altındaki damar yıkılınca geri gelir, depoya bedava cevher düşmez. */
    private static void mineBuriesVein() {
        Game g = rich();
        Chunk c = g.world.getChunk(0, 0);
        int cell = c.getCaveTileIndex(0), x = cell & 63, y = cell >> 6;
        for (int d = 0; d < 4; d++) check(!g.sites.valid(g, Sites.HOME, x, y - 1, (byte) d), "Mağaranın çevresine yapı kurulmaz");
        c.setSurfaceResource(x, y - 2, RESOURCE_COPPER, (short) 90);
        int m = g.mines.constructMineOnCave(g.world, x, y, g.store);
        check(m == 0 && g.mines.getMineSlotAt(x, y - 2) == 0 && g.mines.getMineSlotAt(x + 2, y - 3) == 0, "Maden bütün tabanı kaplar");
        check(g.world.getSurfaceResourceTypeAt(x, y - 2) == RESOURCE_NONE && g.handMineTile(x, y - 2) == 0, "Gömülü damar kazılmaz");
        check(g.mines.getTotalReserveInMine(m) == 0, "Damar rezerve geçmez");
        check(g.mines.demolishMine(g, m) && g.world.getSurfaceResourceAmountAt(x, y - 2) == 90, "Yıkılınca damar geri gelir");
        check(g.mines.getMineSlotAt(x + 2, y - 3) < 0 && !g.world.hasFlagAt(x + 2, y - 3, FLAG_HAS_BUILDING), "Yıkılınca taban açılır");
    }

    /** Eski kayıttaki tek karelik yapı yer varsa büyür, yer yoksa eskisi gibi çalışır. */
    private static void oldBuildingsGrow() throws Exception {
        Game g = rich();
        int[] p = place(g, Sites.HOME, Plot.SOUTH);
        check(g.sites.build(g, Sites.HOME, p[0], p[1]), "Konut");
        shrink(g, 0);
        g.world.setSurfaceResourceAt(p[0], p[1] - 1, RESOURCE_COPPER, (short) 50);
        Game back = reload(g);
        back.migrateAfterLoad(0);
        check(back.sites.side[0] == 4 && back.sites.x[0] == p[0] && back.sites.y[0] == p[1], "Eski yapı yerinde büyür");
        check(back.world.getSurfaceResourceTypeAt(p[0], p[1] - 1) == RESOURCE_NONE && back.sites.demolish(back, 0)
                && back.world.getSurfaceResourceAmountAt(p[0], p[1] - 1) == 50, "Altta kalan damar yıkılınca geri gelir");
        back = reload(g);
        back.migrateAfterLoad(0);
        check(Plot.reachableDoors(back) == 2, "Büyüyen yapıya ve depoya ulaşılır");

        g = rich();
        check(g.sites.build(g, Sites.HOME, p[0], p[1]), "Konut");
        shrink(g, 0);
        for (int d = 0; d < 4; d++) g.world.getChunk(0, 0).addFlag(p[0] + (d % 2 == 0 ? 1 : -1), p[1] + (d < 2 ? 1 : -1), FLAG_RESERVED);
        back = reload(g);
        back.migrateAfterLoad(0);
        check(back.sites.side[0] == 1 && back.sites.at(p[0], p[1]) == 0 && back.sites.at(p[0], p[1] - 1) < 0, "Yer yoksa küçük kalır");
        for (int i = 0; i < 300; i++) back.tick();
        check(back.sites.demolish(back, 0), "Küçük yapı da yıkılır");
    }

    private static void shrink(Game g, int i) {
        Plot.mark(g.world, g.sites.x[i], g.sites.y[i], g.sites.side[i], g.sites.dir[i], NO_ENTITY, (byte) 0);
        g.sites.side[i] = 1;
        Plot.mark(g.world, g.sites.x[i], g.sites.y[i], 1, 0, 3000 + i, (byte) 0);
    }

    public static void main(String[] args) throws Exception {
        geometry();
        turning();
        doorsOnly();
        mineBuriesVein();
        oldBuildingsGrow();
        System.out.println("PlotTest: " + tests + " checks passed");
    }
}
