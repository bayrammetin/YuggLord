package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Yıkım ve şantiye iptalinde malzeme kaybı olmamasını doğrular. */
public class RefundTest {
    private static int tests;
    private static final java.util.List<String> failures = new java.util.ArrayList<>();

    private static void equal(int expected, int actual, String message) {
        tests++;
        if (expected != actual) failures.add(message + " (beklenen " + expected + ", bulunan " + actual + ")");
    }

    private static int stock(Game g, byte item) { return g.store.getTotalStoredAcrossAll(item); }

    private static void pickPrefab(Game g) {
        g.demand.pendingChoices[0] = Blessings.PREFAB_MASONRY;
        g.demand.pendingChoiceCount = 1;
        if (!g.chooseBlessing(Blessings.PREFAB_MASONRY)) throw new AssertionError("Hızlı Taşçılık seçilemedi");
    }

    private static int[] freeTile(Game g) {
        for (int r = 3; r < 28; r++) for (int x = 35 - r; x <= 35 + r; x++) {
            if (g.sites.valid(g, Sites.HOME, x, 32 + r)) return new int[]{x, 32 + r};
        }
        throw new AssertionError("Boş kare yok");
    }

    private static int site(Game g, int type) {
        int[] t = freeTile(g);
        if (!g.sites.build(g, type, t[0], t[1])) throw new AssertionError("Yapı kurulamadı");
        return g.sites.size - 1;
    }

    private static int mine(Game g) {
        int a = g.world.getChunk(0, 0).getCaveTileIndex(0);
        return g.mines.constructMineOnCave(g.world, a & 63, a >> 6, g.store);
    }

    private static void blessingDuringConstruction() {
        Game g = new Game(0);
        int s = site(g, Sites.SHRINE);
        g.sites.marbleNeed[s] -= 5;
        g.sites.basaltNeed[s] -= 3;
        int progress = g.sites.buildProgressPercent(g, s);
        pickPrefab(g);
        equal(progress, g.sites.buildProgressPercent(g, s), "Lütuf yapı şantiyesinin ilerlemesini değiştirmemeli");
        int m = stock(g, RESOURCE_MARBLE), b = stock(g, RESOURCE_BASALT);
        g.sites.demolish(g, s);
        equal(m + 5, stock(g, RESOURCE_MARBLE), "Yapı şantiyesi teslim edilen mermeri tam iade etmeli");
        equal(b + 3, stock(g, RESOURCE_BASALT), "Yapı şantiyesi teslim edilen bazaltı tam iade etmeli");

        g = new Game(0);
        int[] t = freeTile(g);
        int d = g.store.buildStorage(g, t[0], t[1]);
        g.store.marbleNeed[d] -= 5;
        g.store.basaltNeed[d] -= 3;
        progress = g.store.buildProgressPercent(d);
        pickPrefab(g);
        equal(progress, g.store.buildProgressPercent(d), "Lütuf depo şantiyesinin ilerlemesini değiştirmemeli");
        m = stock(g, RESOURCE_MARBLE);
        b = stock(g, RESOURCE_BASALT);
        g.store.demolishStorage(g, d);
        equal(m + 5, stock(g, RESOURCE_MARBLE), "Depo şantiyesi teslim edilen mermeri tam iade etmeli");
        equal(b + 3, stock(g, RESOURCE_BASALT), "Depo şantiyesi teslim edilen bazaltı tam iade etmeli");

        g = new Game(0);
        int k = mine(g);
        g.mines.marbleNeed[k] -= 5;
        g.mines.basaltNeed[k] -= 3;
        progress = g.mines.buildProgressPercent(k);
        pickPrefab(g);
        equal(progress, g.mines.buildProgressPercent(k), "Lütuf maden şantiyesinin ilerlemesini değiştirmemeli");
        m = stock(g, RESOURCE_MARBLE);
        b = stock(g, RESOURCE_BASALT);
        g.mines.demolishMine(g, k);
        equal(m + 5, stock(g, RESOURCE_MARBLE), "Maden şantiyesi teslim edilen mermeri tam iade etmeli");
        equal(b + 3, stock(g, RESOURCE_BASALT), "Maden şantiyesi teslim edilen bazaltı tam iade etmeli");
    }

    /** Dökümhaneyi yalnızca verilen yakıtla çalıştırır; yıkımda yakıt kendi türüyle geri dönmeli. */
    private static void fuelKeepsItsKind(byte fuel, byte other) {
        Game g = new Game(0);
        while (g.demand.level() == 0) {
            g.demand.onCycleCompleted();
            g.world.getCentralAltar().completeCurrentCycle();
        }
        int f = site(g, Sites.FOUNDRY);
        g.sites.completeBuild(f);
        g.store.withdrawAcrossAll(RESOURCE_COAL, stock(g, RESOURCE_COAL));
        g.store.deposit(0, fuel, 8);
        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        for (int i = 0; i < 2000 && g.sites.fuelBuf[f] == 0; i++) g.tick();
        int buffered = g.sites.fuelBuf[f];
        if (buffered <= 0) throw new AssertionError("Dökümhaneye yakıt taşınmadı");
        int fuelBefore = stock(g, fuel), otherBefore = stock(g, other);
        g.sites.demolish(g, f);
        equal(fuelBefore + buffered, stock(g, fuel), "Tampondaki " + getResourceDisplayName(fuel) + " kendi türüyle dönmeli");
        equal(otherBefore, stock(g, other), "Yıkım " + getResourceDisplayName(other) + " üretmemeli");
    }

    private static int total(Game g) { return g.store.getTotalStoredAcrossAll(); }

    /** Depoda yalnızca verilen kadar boş yer bırakır. */
    private static void leaveSpace(Game g, int space) {
        g.store.depositNearest(32, 32, ITEM_SLAG, g.store.getTotalRemainingSpaceAcrossAll() - space);
        equal(space, g.store.getTotalRemainingSpaceAcrossAll(), "Boş yer ayarlanmalı");
    }

    private static void is(boolean expected, boolean actual, String message) { equal(expected ? 1 : 0, actual ? 1 : 0, message); }

    private static Game afterFirstOffering() {
        Game g = new Game(0);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        return g;
    }

    /** Dönen malzeme sığmıyorsa işlem reddedilmeli; tam sığdığında hepsi depoya girmeli. */
    private static void fullStorageLosesNothing() {
        Game g = afterFirstOffering();
        int f = site(g, Sites.FOUNDRY);
        g.sites.completeBuild(f);
        g.sites.inA[f] = 4;
        g.sites.fuelBuf[f] = 3;
        g.sites.outBuf[f] = 2;
        int need = g.sites.demolishSpaceNeeded(g, f);
        equal(2 * g.sites.demolishRefund(g, f) + 9, need, "Yapı yıkımının yer hesabı");
        leaveSpace(g, need - 1);
        int before = total(g);
        is(false, g.sites.demolish(g, f), "Sığmayan yapı yıkımı reddedilmeli");
        is(true, g.sites.built[f] && g.sites.size == 1 && total(g) == before, "Reddedilen yıkım hiçbir şeyi değiştirmemeli");
        g.store.withdrawAcrossAll(ITEM_SLAG, 1);
        is(true, g.sites.demolish(g, f), "Tam sığan yapı yıkılmalı");
        equal(before - 1 + need, total(g), "Yapı yıkımında malzeme kaybolmamalı");

        g = afterFirstOffering();
        int s = site(g, Sites.STILL);
        g.sites.completeBuild(s);
        g.sites.inA[s] = 4;
        g.sites.outBuf[s] = 6;
        leaveSpace(g, 9);
        before = total(g);
        is(false, g.sites.setProduct(g, s, ITEM_SALVE), "Sığmayan tarif değişimi reddedilmeli");
        is(true, g.sites.product[s] == ITEM_MUSHROOM_LIQUOR && g.sites.inA[s] == 4 && g.sites.outBuf[s] == 6, "Tampon korunmalı");
        g.store.withdrawAcrossAll(ITEM_SLAG, 1);
        is(true, g.sites.setProduct(g, s, ITEM_SALVE), "Tam sığan tarif değişmeli");
        equal(before - 1 + 10, total(g), "Tarif değişiminde malzeme kaybolmamalı");

        g = new Game(0);
        int m = mine(g);
        g.mines.completeBuild(m);
        g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0);
        for (int i = 0; i < 3000 && g.mines.getTotalReserveInMine(m) < 7; i++) g.tick();
        int reserve = g.mines.getTotalReserveInMine(m);
        is(true, reserve >= 7, "Madende rezerv birikmeli");
        need = g.mines.demolishSpaceNeeded(m);
        leaveSpace(g, need - 1);
        before = total(g);
        is(false, g.mines.demolishMine(g, m), "Sığmayan maden yıkımı reddedilmeli");
        is(true, g.mines.getMineCount() == 1 && g.mines.getTotalReserveInMine(m) == reserve, "Maden rezervi korunmalı");
        g.store.withdrawAcrossAll(ITEM_SLAG, 1);
        is(true, g.mines.demolishMine(g, m), "Tam sığan maden yıkılmalı");
        equal(before - 1 + need, total(g), "Maden yıkımında malzeme kaybolmamalı");

        g = new Game(0);
        int[] t = freeTile(g);
        int d = g.store.buildStorage(g, t[0], t[1]);
        g.store.completeBuild(d);
        g.store.deposit(d, ITEM_SLAG, 100);
        need = g.store.demolishSpaceNeeded(d);
        g.store.deposit(0, ITEM_SLAG, g.store.demolishSpaceAvailable(d) - need + 1);
        before = total(g);
        is(false, g.store.demolishStorage(g, d), "Stoku sığmayan depo yıkımı reddedilmeli");
        is(true, g.store.getStorageCount() == 2 && total(g) == before, "Depo stoku korunmalı");
        g.store.withdraw(0, ITEM_SLAG, 1);
        is(true, g.store.demolishStorage(g, d), "Stoku tam sığan depo yıkılmalı");
        equal(before - 1 + need - 100, total(g), "Depo yıkımında malzeme kaybolmamalı");
    }

    private static void ruinWaitsForSpace() {
        Game g = new Game(0);
        Chunk c = g.world.unlockRandomAdjacentChunk(g.rng);
        int cell = c.getRuinTileIndex(0), wx = c.chunkX * 64 + (cell & 63), wy = c.chunkY * 64 + (cell >> 6);
        int need = Game.ruinSpaceNeeded(c, 0);
        leaveSpace(g, need - 1);
        is(false, g.inspectRuin(wx, wy), "Ödülü sığmayan harabe incelenmemeli");
        is(false, c.isRuinInspected(0), "Harabe sonra yeniden incelenebilmeli");
        g.store.withdrawAcrossAll(ITEM_SLAG, 1);
        int before = total(g);
        is(true, g.inspectRuin(wx, wy), "Yer açılınca harabe incelenmeli");
        equal(before + need, total(g), "Harabe ödülü tam gelmeli");
    }

    public static void main(String[] args) {
        blessingDuringConstruction();
        fullStorageLosesNothing();
        ruinWaitsForSpace();
        fuelKeepsItsKind(ITEM_FUEL, RESOURCE_COAL);
        fuelKeepsItsKind(RESOURCE_COAL, ITEM_FUEL);
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n  ", failures));
        System.out.println("RefundTest: " + tests + " checks passed");
    }
}
