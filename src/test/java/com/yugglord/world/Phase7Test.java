package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import java.nio.file.*;

/** Aşama 7: depo filtreleri, yük hayvanları, atölye ve gelişmiş ürünler. */
public class Phase7Test {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static void run(Game g, int ticks) {
        for (int i = 0; i < ticks; i++) g.tick();
    }

    private static int depot(Game g, int dx) {
        for (int r = 0; r < 20; r++) for (int y = 32 - r; y <= 32 + r; y++) {
            if (g.store.canBuildStorage(g, 35 + dx, y)) return g.store.addStorageBuilding(g.world, 35 + dx, y);
        }
        throw new AssertionError("Depo yeri yok");
    }

    private static int stock(Game g, byte item) {
        return g.store.getTotalStoredAcrossAll(item);
    }

    private static Game reload(Game g) throws Exception {
        Path file = Files.createTempFile(Path.of("build"), "phase7-", ".dat");
        try {
            GameSave.write(g, file);
            return GameSave.read(file);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static void filters() throws Exception {
        Game g = new Game(0);
        StorageManager s = g.store;
        for (byte k = 1; k <= LAST_ITEM; k++) check(s.accepts(0, k), "Yeni depo her şeyi kabul eder");
        check(!s.setAccepts(0, RESOURCE_COPPER, false) && s.accepts(0, RESOURCE_COPPER), "Son depo kapatılamaz");
        check(s.applyPreset(0, StorageManager.PRESET_FOOD) > 0 && s.matchesPreset(0, StorageManager.PRESET_ALL),
                "Tek depoda hazır seçim hiçbir ürünü depossuz bırakmaz");

        int food = depot(g, 6);
        check(s.applyPreset(food, StorageManager.PRESET_FOOD) == 0 && s.matchesPreset(food, StorageManager.PRESET_FOOD), "Yiyecek deposu");
        check(s.accepts(food, ITEM_MEAT) && !s.accepts(food, RESOURCE_COPPER), "Yiyecek deposu bakır almaz");
        check(!s.setAccepts(0, RESOURCE_COPPER, false), "Bakırın tek deposu kaldı");
        check(s.setAccepts(0, RESOURCE_WILD_MUSHROOM, false), "Mantar için başka depo var");
        check(s.deposit(food, RESOURCE_COPPER, 5) == 5, "Yıkım ve iade gibi iç aktarımlar filtreye takılmaz");
        s.withdraw(food, RESOURCE_COPPER, 5);

        int wx = s.getStorageWorldX(food), wy = s.getStorageWorldY(food);
        check(s.findNearestStorageFor(wx, wy, RESOURCE_COPPER) == 0 && s.findNearestStorageFor(35, 32, RESOURCE_WILD_MUSHROOM) == food,
                "En yakın depo değil, ürünü kabul eden depo seçilir");
        check(s.getRemainingSpaceFor(RESOURCE_WILD_MUSHROOM) == s.getRemainingSpace(food), "Boş yer yalnızca kabul eden depolardan sayılır");
        int copper = stock(g, RESOURCE_COPPER), space = s.getRemainingSpace(0);
        check(s.depositNearest(wx, wy, RESOURCE_COPPER, space + 7) == space + 7 && s.getStoredAmount(food, RESOURCE_COPPER) == 7
                && stock(g, RESOURCE_COPPER) == copper + space + 7, "Kabul eden depo dolunca kalan malzeme kaybolmaz");
        check(s.getRemainingSpaceFor(RESOURCE_COPPER) == 0 && s.findDropSlot(wx, wy, RESOURCE_COPPER) == food, "Eldeki yük için yedek depo");
        g.people.assignIdleWorkerToJob(JOB_GATHER_COPPER);
        check(g.itemWithoutSpace() == RESOURCE_COPPER, "Yeri biten ürün söylenir");

        Game loaded = reload(g);
        check(!loaded.store.accepts(food, RESOURCE_COPPER) && loaded.store.accepts(food, ITEM_MEAT), "Filtre kayda girer");

        check(s.demolishStorage(g, 0) == false, "Stok sığmıyorsa yıkılmaz");
        s.withdraw(0, RESOURCE_COPPER, 400);
        int total = s.getTotalStoredAcrossAll();
        check(s.demolishStorage(g, 0) && s.getStorageCount() == 1, "Ana depo yıkılır");
        check(s.accepts(0, RESOURCE_COPPER) && s.getTotalStoredAcrossAll() >= total, "Kalan depo sahipsiz ürünleri kabul eder, stok korunur");
    }

    private static void misplacedStockMoves() {
        Game g = new Game(0);
        int other = depot(g, 5);
        g.store.applyPreset(other, StorageManager.PRESET_ORE);
        check(g.store.setAccepts(0, RESOURCE_COPPER, false), "Bakır artık cevher deposuna");
        int before = stock(g, RESOURCE_COPPER);
        check(g.store.misplacedItem(0) == RESOURCE_COPPER, "Eski bakır yanlış yerde");
        g.people.assignIdleWorkerToJob(JOB_MINE_HAULER);
        run(g, 1200);
        check(g.store.getStoredAmount(0, RESOURCE_COPPER) == 0 && stock(g, RESOURCE_COPPER) == before, "Taşıyıcı eski stoku kayıpsız taşır");
    }

    private static void workersFollowFilter() {
        Game g = new Game(0);
        int other = depot(g, 5);
        g.store.setAccepts(0, RESOURCE_MARBLE, false);
        int before = g.store.getStoredAmount(0, RESOURCE_MARBLE);
        g.people.assignIdleWorkerToJob(JOB_GATHER_MARBLE);
        run(g, 900);
        check(g.store.getStoredAmount(other, RESOURCE_MARBLE) > 0 && g.store.getStoredAmount(0, RESOURCE_MARBLE) <= before, "Toplayıcı filtreye uyar");
    }

    public static void main(String[] args) throws Exception {
        filters();
        misplacedStockMoves();
        workersFollowFilter();
        System.out.println("Phase7Test: " + tests + " checks passed");
    }
}
