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

    private static void check(boolean condition, String message) {
        equal(1, condition ? 1 : 0, message);
    }

    private static void leaveSpace(Game g, int slot, int space) {
        int toFill = g.store.getRemainingSpace(slot) - space;
        if (toFill < 0) throw new AssertionError("Test deposunda yeterli başlangıç alanı yok");
        g.store.deposit(slot, RESOURCE_COPPER, toFill);
        equal(space, g.store.getRemainingSpace(slot), "Testte hedeflenen depo alanı");
    }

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

    private static void fullStorageProtectsSiteAndBlueprint() {
        Game g = new Game(0);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        int workshop = site(g, Sites.FOUNDRY);
        g.sites.completeBuild(workshop);
        g.sites.inA[workshop] = 6;
        g.sites.outBuf[workshop] = 4;
        g.sites.addFuel(workshop, ITEM_FUEL, 2);
        g.sites.addFuel(workshop, RESOURCE_COAL, 1);
        int refund = Sites.COST[Sites.FOUNDRY] / 2;
        int returned = refund * 2 + 13;
        leaveSpace(g, 0, returned - 1);
        int stockBefore = g.store.getTotalStoredAcrossAll();
        check(!g.sites.demolish(g, workshop), "Bir birim eksikken dökümhane yıkılmamalı");
        check(g.news.contains("1 birim"), "Eksik alan oyuncuya gösterilmeli");
        equal(1, g.sites.size, "Dökümhane yerinde kalmalı");
        equal(4, g.sites.outBuf[workshop], "Tampondaki çıktı korunmalı");
        equal(stockBefore, g.store.getTotalStoredAcrossAll(), "Başarısız yıkım stoku değiştirmemeli");
        g.store.withdraw(0, RESOURCE_COPPER, 1);
        int biofuel = stock(g, ITEM_FUEL), coal = stock(g, RESOURCE_COAL);
        check(g.sites.demolish(g, workshop), "Yer tam yeterliyse yıkım başarılı olmalı");
        equal(0, g.store.getRemainingSpace(0), "Bütün iade tek depoya sığmalı");
        equal(stockBefore - 1 + returned, g.store.getTotalStoredAcrossAll(), "Tamponlar ve bedel tam iade edilmeli");
        equal(biofuel + 2, stock(g, ITEM_FUEL), "Biyoyakıt türü korunmalı");
        equal(coal + 1, stock(g, RESOURCE_COAL), "Kömür türü korunmalı");

        Game blueprint = new Game(0);
        int house = site(blueprint, Sites.HOME);
        blueprint.sites.marbleNeed[house] -= 3;
        leaveSpace(blueprint, 0, 0);
        check(!blueprint.sites.demolish(blueprint, house), "Depo doluyken şantiye iptal edilmemeli");
        equal(Sites.COST[Sites.HOME] - 3, blueprint.sites.marbleNeed[house], "Teslim edilen malzeme şantiyede kalmalı");
        blueprint.store.withdraw(0, RESOURCE_COPPER, 3);
        check(blueprint.sites.demolish(blueprint, house), "Şantiye iadesi sığdığında iptal edilmeli");
        equal(0, blueprint.store.getRemainingSpace(0), "Teslim edilmiş üç birim tam iade edilmeli");
    }

    private static void storageTransferExcludesRemovedCapacity() {
        Game g = new Game(0);
        int removed = g.store.addStorageBuilding(g.world, 37, 32);
        int other = g.store.addStorageBuilding(g.world, 39, 32);
        g.store.deposit(removed, RESOURCE_TIN, 10);
        int returned = (StorageManager.BUILD_STORAGE_COST / 2) * 2 + 10;
        leaveSpace(g, 0, 4);
        leaveSpace(g, other, returned - 5);
        check(!g.store.demolishStorage(g, removed), "Yıkılacak deponun boş yeri hesaba katılmamalı");
        equal(3, g.store.getStorageCount(), "Başarısız yıkım depo sayısını değiştirmemeli");
        equal(10, g.store.getStoredAmount(removed, RESOURCE_TIN), "Başarısız aktarım stoku korumalı");
        g.store.withdraw(other, RESOURCE_COPPER, 1);
        check(g.store.demolishStorage(g, removed), "İade kalan iki depoya sığabilmeli");
        equal(10, stock(g, RESOURCE_TIN), "Yıkılan deponun bütün stoku korunmalı");
        equal(0, g.store.getTotalRemainingSpaceAcrossAll(), "İade ve stok kalan kapasiteye tam sığmalı");
    }

    private static void mineReserveAndWorkerArePreserved() {
        Game g = new Game(0);
        int slot = mine(g);
        g.mines.completeBuild(slot);
        check(g.people.assignIdleWorkerToMineTunnel(g.mines, slot, 0), "Test için madenci atanmalı");
        for (int i = 0; i < 800 && g.mines.getTotalReserveInMine(slot) == 0; i++) g.tick();
        int reserve = g.mines.getReserveAmount(slot, RESOURCE_COPPER);
        check(reserve > 0, "Testte maden rezervi oluşmalı");
        int returned = (g.mineBuildCost() / 2) * 2 + reserve;
        leaveSpace(g, 0, returned - 1);
        check(!g.mines.demolishMine(g, slot), "Dolu depoda cevher rezervi hesaba katılmalı");
        equal(reserve, g.mines.getTotalReserveInMine(slot), "Maden cevheri korunmalı");
        equal(1, g.people.getJobCount(JOB_MINE_WORKER), "Başarısız yıkım işçi atamasını değiştirmemeli");
        g.store.withdraw(0, RESOURCE_COPPER, 1);
        int copper = stock(g, RESOURCE_COPPER);
        check(g.mines.demolishMine(g, slot), "Rezerv ve iade sığdığında maden yıkılabilmeli");
        equal(copper + reserve, stock(g, RESOURCE_COPPER), "Maden rezervi tam aktarılmalı");
        equal(0, g.store.getRemainingSpace(0), "Rezerv ve iade tam sığmalı");
    }

    private static void recipeChangePreservesIngredientsAndGoods() {
        Game g = new Game(DivineDemand.LORD_MORYA);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        int still = site(g, Sites.STILL);
        g.sites.completeBuild(still);
        g.sites.inA[still] = 4;
        g.sites.outBuf[still] = 3;
        leaveSpace(g, 0, 6);
        check(!g.sites.setProduct(g, still, ITEM_FUEL), "Reçete değişimi tampondaki ürünleri kaybettirmemeli");
        equal(4, g.sites.inA[still], "Reçete korunurken girdiler tamponda kalmalı");
        equal(ITEM_MUSHROOM_LIQUOR, g.sites.product[still], "Yetersiz alan reçeteyi değiştirmemeli");
        g.store.withdraw(0, RESOURCE_COPPER, 1);
        check(g.sites.setProduct(g, still, ITEM_FUEL), "Tamponlar sığdığında reçete değiştirilebilmeli");
        equal(3, stock(g, ITEM_MUSHROOM_LIQUOR), "Eski reçetenin ürünü depoya aktarılmalı");
        equal(0, g.store.getRemainingSpace(0), "Girdi ve çıktı tam sığmalı");
    }

    public static void main(String[] args) {
        blessingDuringConstruction();
        fuelKeepsItsKind(ITEM_FUEL, RESOURCE_COAL);
        fuelKeepsItsKind(RESOURCE_COAL, ITEM_FUEL);
        fullStorageProtectsSiteAndBlueprint();
        storageTransferExcludesRemovedCapacity();
        mineReserveAndWorkerArePreserved();
        recipeChangePreservesIngredientsAndGoods();
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n  ", failures));
        System.out.println("RefundTest: " + tests + " checks passed");
    }
}
