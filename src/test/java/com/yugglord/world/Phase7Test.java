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

    private static int minedCave(Game g) {
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            if (!g.world.hasFlagAt(x, y, FLAG_CAVE_ENTRANCE)) continue;
            int m = g.mines.constructMineOnCave(g.world, x, y, null);
            if (m < 0) continue;
            g.mines.completeBuild(m);
            return m;
        }
        throw new AssertionError("Mağara yok");
    }

    private static void packLizards() throws Exception {
        Game g = new Game(0);
        int m = minedCave(g);
        g.mines.addReserve(m, RESOURCE_COAL, 30);
        int coal = stock(g, RESOURCE_COAL);
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, 34.5f, 34.5f);
        check(g.fauna.isPackAnimal(lizard) && !g.fauna.assignMountToYugg(g, lizard, 0), "Kertenkeleye binilemez");
        g.people.assignIdleWorkerToJob(JOB_GATHER_COPPER);
        boolean carried = false, saved = false;
        for (int i = 0; i < 4000 && stock(g, RESOURCE_COAL) < coal + 30; i++) {
            g.tick();
            check(g.fauna.mountRider[lizard] < 0, "Kertenkelenin binicisi olmaz");
            int cargo = g.fauna.getCargoAmount(lizard);
            check(stock(g, RESOURCE_COAL) + cargo + g.mines.getReserveAmount(m, RESOURCE_COAL) == coal + 30, "Kömür kaybolmaz");
            if (cargo == 0) continue;
            carried = true;
            check(cargo <= Fauna.LIZARD_LOAD, "Yük sınırı");
            if (saved) continue;
            saved = true;
            Game loaded = reload(g);
            check(loaded.fauna.getCargoAmount(lizard) == cargo && loaded.fauna.getCargoType(lizard) == RESOURCE_COAL, "Yük kayda girer");
        }
        check(carried && stock(g, RESOURCE_COAL) == coal + 30, "Kertenkele madeni tek başına boşaltır");

        g.fauna.cycleMountPolicy(g, lizard);
        check(g.fauna.mountPolicy[lizard] == Fauna.TASK_DEPOTS, "Depolar arası görevi");
        int other = depot(g, 6);
        g.store.deposit(0, RESOURCE_BASALT, g.store.getRemainingSpace(0));
        int basalt = stock(g, RESOURCE_BASALT);
        run(g, 3000);
        check(g.store.getStoredAmount(other, RESOURCE_BASALT) > 0
                && g.store.getTotalStoredInSlot(0) * 4 < g.store.getCapacity(0) * 3 + 100, "Dolu depo boş depoya aktarılır");
        check(stock(g, RESOURCE_BASALT) + (g.fauna.getCargoType(lizard) == RESOURCE_BASALT ? g.fauna.getCargoAmount(lizard) : 0) == basalt,
                "Depolar arası taşımada stok korunur");
        g.fauna.cycleMountPolicy(g, lizard);
        check(g.fauna.mountPolicy[lizard] == Fauna.POLICY_PEN, "Dinlen görevi");
        run(g, 400);
        check(g.fauna.getCargoAmount(lizard) == 0, "Dinlenmeden önce yükünü bırakır");
        g.fauna.cycleMountPolicy(g, lizard);
        check(g.fauna.mountPolicy[lizard] == Fauna.TASK_MINE, "Görevler döner");
    }

    private static int site(Game g, int type) {
        for (int r = 3; r < 28; r++) for (int x = 35 - r; x <= 35 + r; x++) {
            if (!g.sites.valid(g, type, x, 32 + r)) continue;
            g.store.deposit(0, RESOURCE_MARBLE, 30);
            g.store.deposit(0, RESOURCE_BASALT, 30);
            if (!g.sites.build(g, type, x, 32 + r)) continue;
            g.sites.completeBuild(g.sites.size - 1);
            return g.sites.size - 1;
        }
        throw new AssertionError("Yapı yeri yok");
    }

    private static Game advanced() {
        Game g = new Game(DivineDemand.LORD_KORHAN);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        return g;
    }

    /** Yapının iki girdisini verip ürünün gerçekten çıktığını doğrular. */
    private static void workshop() throws Exception {
        check(!new Game(0).sites.valid(new Game(0), Sites.WORKSHOP, 36, 36), "Atölye ilk sunudan sonra açılır");
        for (byte item : Sites.WORKSHOP_RECIPES) {
            Game g = advanced();
            int w = site(g, Sites.WORKSHOP);
            check(g.sites.setProduct(g, w, item) && g.sites.product[w] == item, "Tarif seçilir");
            g.people.assignIdleWorkerToJob(JOB_CRAFTER);
            byte a = Sites.inputA(Sites.WORKSHOP, item), b = Sites.inputB(Sites.WORKSHOP, item);
            int na = Sites.inputACount(Sites.WORKSHOP, item), nb = Sites.inputBCount(Sites.WORKSHOP, item);
            check(a != b && na > 0 && nb > 0 && Sites.producerOf(item) == Sites.WORKSHOP, "İki ayrı girdi");
            g.store.withdraw(0, a, 400);
            g.store.withdraw(0, b, 400);
            check(g.sites.blocker(g, w) == Sites.NO_INPUT && g.sites.chainState(g, item) == Sites.NO_INPUT, "Malzeme yoksa zincir tıkalı");
            g.store.deposit(0, a, na);
            g.store.deposit(0, b, nb);
            check(g.sites.chainState(g, item) == Sites.RUNNING, "Zincir akar");
            int before = stock(g, item);
            run(g, 500);
            check(stock(g, item) == before + Sites.outputCount(Sites.WORKSHOP, item, g), getResourceDisplayName(item) + " üretilir");
        }
        Game g = advanced();
        check(!g.sites.setProduct(g, site(g, Sites.WORKSHOP), ITEM_BRONZE), "Atölyede külçe dökülmez");
        check(g.sites.chainState(g, ITEM_BRONZE) == Sites.NO_BUILDING, "Yapı yoksa söylenir");
    }

    private static void targetsAndPriority() throws Exception {
        Game g = advanced();
        int first = site(g, Sites.CUTTER), second = site(g, Sites.CUTTER);
        g.store.deposit(0, RESOURCE_BASALT, 200);
        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        g.sites.setTarget(first, 10);
        g.sites.setTarget(second, 10);
        run(g, 4000);
        int blocks = stock(g, ITEM_BASALT_BLOCK);
        check(blocks >= 10 && blocks < 14, "Üretim hedefte durur: " + blocks);
        check(g.sites.blocker(g, first) == Sites.TARGET_MET, "Hedef tamam");

        g.sites.setTarget(first, 0);
        g.sites.setTarget(second, 100);
        g.sites.cyclePriority(second);
        check(g.sites.getPriority(second) == 1, "Yüksek öncelik");
        g.store.withdraw(0, ITEM_BASALT_BLOCK, 400);
        run(g, 200); // Yoldaki işini bitirsin
        int waiting = g.sites.inA[first];
        for (int i = 0; i < 600; i++) {
            g.tick();
            check(g.sites.inA[first] == waiting, "İşçi önce öncelikli yapıya gider");
        }
        Game loaded = reload(g);
        check(loaded.sites.getTarget(second) == 100 && loaded.sites.getPriority(second) == 1, "Hedef ve öncelik kayda girer");
        check(g.sites.demolish(g, first) && g.sites.getTarget(first) == 100 && g.sites.getPriority(first) == 1, "Yıkımda kurallar doğru yapıda kalır");
    }

    private static void toolsSpeedUpWork() {
        int[] gathered = new int[2], mined = new int[2];
        for (int k = 0; k < 2; k++) {
            Game g = new Game(DivineDemand.LORD_TASATA);
            int m = minedCave(g);
            g.store.deposit(0, ITEM_TOOLS, k * 2);
            g.people.assignIdleWorkerToJob(JOB_GATHER_BASALT);
            check(g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0), "Madenci");
            int before = stock(g, RESOURCE_BASALT);
            for (int i = 0; i < 1500; i++) {
                g.tick();
                for (int y = 0; y < g.people.getYuggCount(); y++) { // İhtiyaç molaları ölçümü bozmasın
                    g.people.hunger[y] = 0;
                    g.people.energy[y] = 100;
                }
            }
            gathered[k] = stock(g, RESOURCE_BASALT) - before;
            mined[k] = g.mines.getReserveAmount(m, RESOURCE_COPPER);
            check(stock(g, ITEM_TOOLS) == 0, "Aletler ele alınır");
        }
        check(gathered[1] > gathered[0], "Aletli toplayıcı daha çok getirir: " + gathered[0] + " → " + gathered[1]);
        check(mined[1] * 100 >= mined[0] * 120, "Aletli madenci daha hızlı: " + mined[0] + " → " + mined[1]);
        Game g = new Game(0);
        g.store.deposit(0, ITEM_TOOLS, 1);
        g.people.assignIdleWorkerToJob(JOB_GATHER_MARBLE);
        run(g, 100);
        int owner = -1, worn = 0;
        for (int i = 0; i < g.people.getYuggCount(); i++) if (g.people.hasTool(i)) owner = i;
        check(owner >= 0, "Toplayıcı aleti depodan alır");
        while (g.people.hasTool(owner) && worn++ < 30000) {
            g.tick();
            g.people.hunger[owner] = 0;
            g.people.energy[owner] = 100;
            if (stock(g, RESOURCE_MARBLE) > 60) g.store.withdraw(0, RESOURCE_MARBLE, 40);
        }
        check(!g.people.hasTool(owner), "Alet zamanla eskir");
    }

    private static void harnessAndBeams() throws Exception {
        Game g = new Game(DivineDemand.LORD_KORHAN);
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, 34.5f, 34.5f);
        int plain = g.fauna.packCapacity(g, lizard);
        g.store.deposit(0, ITEM_HARNESS, 2);
        run(g, 300);
        check(g.fauna.isHarnessed(lizard) && stock(g, ITEM_HARNESS) == 1, "Kertenkele tek koşum takar");
        check(g.fauna.packCapacity(g, lizard) == plain + Fauna.HARNESS_LOAD, "Koşum yükü artırır");
        check(reload(g).fauna.isHarnessed(lizard), "Koşum kayda girer");

        int m = minedCave(g);
        g.store.deposit(0, ITEM_STEEL_BEAM, 9);
        for (int lvl = 1; lvl < 4; lvl++) g.mines.upgradeMineLevel(m, null);
        for (int lvl = 1; lvl < 3; lvl++) check(upgradeDepot(g), "Depo yükselir");
        check(stock(g, ITEM_STEEL_BEAM) == 6, "Deponun son katı 3 kiriş ister");
        g.store.deposit(0, RESOURCE_BASALT, 900);
        g.store.deposit(0, RESOURCE_COPPER, 900);
        check(g.mines.upgradeMineLevel(m, g.store) && stock(g, ITEM_STEEL_BEAM) == 4, "S5 iki kiriş ister");
        check(g.mines.upgradeMineLevel(m, g.store) && stock(g, ITEM_STEEL_BEAM) == 0, "S6 dört kiriş ister");
        int other = minedCave(g);
        for (int lvl = 1; lvl < 4; lvl++) g.mines.upgradeMineLevel(other, null);
        int basalt = stock(g, RESOURCE_BASALT);
        check(!g.mines.upgradeMineLevel(other, g.store) && stock(g, RESOURCE_BASALT) == basalt, "Kiriş yoksa malzeme harcanmaz");
    }

    private static boolean upgradeDepot(Game g) {
        g.store.deposit(0, RESOURCE_MARBLE, 60);
        g.store.deposit(0, RESOURCE_BASALT, 60);
        return g.store.upgradeStorage(0);
    }

    private static void templeAndExtract() {
        Game g = advanced();
        int shrine = site(g, Sites.SHRINE), score = g.sites.monumentScore();
        check(!g.sites.upgrade(g, shrine), "Anıt taşı yoksa tapınak yükselmez");
        g.store.deposit(0, ITEM_MONUMENT_STONE, 12);
        check(g.sites.upgrade(g, shrine) && stock(g, ITEM_MONUMENT_STONE) == 8 && g.sites.upgrade(g, shrine)
                && stock(g, ITEM_MONUMENT_STONE) == 0 && !g.sites.upgrade(g, shrine), "Tapınak S3'e çıkar");
        check(g.sites.shrineUpgrades() == 2 && g.sites.monumentScore() == score + 4, "Kat anıt puanı verir");

        Game calm = new Game(DivineDemand.LORD_KORHAN);
        calm.store.withdraw(0, ITEM_SALVE, 400);
        calm.store.deposit(0, ITEM_GLOWING_MUSHROOM_EXTRACT, 1);
        calm.people.fear[0] = 80;
        run(calm, 200);
        check(stock(calm, ITEM_GLOWING_MUSHROOM_EXTRACT) == 0 && calm.people.fear[0] < 40, "Özüt korkuyu alır");
        Game owed = new Game(DivineDemand.LORD_MORYA);
        owed.demand.quota[ITEM_GLOWING_MUSHROOM_EXTRACT] = 5;
        owed.store.deposit(0, ITEM_GLOWING_MUSHROOM_EXTRACT, 5);
        owed.people.fear[0] = 80;
        run(owed, 200);
        check(stock(owed, ITEM_GLOWING_MUSHROOM_EXTRACT) == 5, "Sunuya ayrılan özüt harcanmaz");
    }

    private static void scarceOreComesFirst() {
        Game g = new Game(DivineDemand.LORD_KORHAN);
        int m = minedCave(g);
        g.mines.addReserve(m, RESOURCE_BASALT, 90);
        g.mines.addReserve(m, RESOURCE_BRAMIT, 5);
        check(stock(g, RESOURCE_BASALT) >= 30 && g.nextOre(m) == RESOURCE_BRAMIT, "Depoda olmayan cevher, çok biriken cevherden önce taşınır");
        g.store.deposit(0, RESOURCE_BRAMIT, 40);
        check(g.nextOre(m) == RESOURCE_BASALT, "Kıtlık yoksa çok biriken taşınır");
    }

    /** Dört yanına bina kurulan Yugg çıkış bulur. */
    private static void enclosedYuggEscapes() {
        Game g = new Game(0);
        int x = 0, y = 0;
        search:
        for (y = 36; y < 56; y++) for (x = 24; x < 44; x++) {
            boolean free = true;
            for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) free &= g.sites.valid(g, Sites.HOME, x + i, y + j);
            if (free) break search;
        }
        int[][] around = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        g.store.deposit(0, RESOURCE_MARBLE, 100);
        g.store.deposit(0, RESOURCE_BASALT, 100);
        for (int[] d : around) {
            check(g.sites.build(g, Sites.HOME, x + d[0], y + d[1]), "Bina kurulur");
            g.sites.completeBuild(g.sites.size - 1);
        }
        g.people.assignIdleWorkerToJob(JOB_GATHER_MARBLE);
        g.people.placeForTest(0, x + 0.5f, y + 0.5f);
        run(g, 200);
        check(Math.hypot(g.people.getTilePosX(0) - x, g.people.getTilePosY(0) - y) > 2, "Kapalı kalan Yugg çıkar");
    }

    /** Aşama 7'den önceki kaydı taklit eder: yeni alanlar yok, yapı sayacı yedi elemanlı. */
    private static void oldSave() throws Exception {
        Game g = advanced();
        int home = site(g, Sites.HOME);
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, 34.5f, 34.5f);
        g.sites.count = java.util.Arrays.copyOf(g.sites.count, 7);
        for (Object[] f : new Object[][]{{g.sites, "target"}, {g.sites, "priority"}, {g.store, "closedItems"}, {g.fauna, "cargoType"}, {g.fauna, "cargoAmount"}, {g.fauna, "harnessed"}, {g.people, "toolLife"}}) {
            java.lang.reflect.Field field = f[0].getClass().getDeclaredField((String) f[1]);
            field.setAccessible(true);
            field.set(f[0], null);
        }
        g.fauna.mountRider[lizard] = 0;
        g.fauna.mountBoarded[lizard] = true;
        g.people.setAssignedMount(0, lizard);
        Game loaded = reload(g);
        check(loaded.sites.count.length == Sites.NAMES.length && loaded.sites.count[Sites.HOME] == 1 && loaded.sites.built[home], "Yapı sayacı büyür");
        run(loaded, 40);
        check(loaded.fauna.mountRider[lizard] < 0 && loaded.people.getAssignedMount(0) < 0 && !loaded.people.mounted[0], "Binici kertenkeleden iner");
        check(loaded.store.accepts(0, ITEM_RUNE_CORE), "Eski depo her şeyi kabul eder");
        site(loaded, Sites.WORKSHOP);
        check(loaded.sites.count[Sites.WORKSHOP] == 1, "Eski kayıtta Atölye kurulur");
    }

    public static void main(String[] args) throws Exception {
        filters();
        misplacedStockMoves();
        workersFollowFilter();
        packLizards();
        workshop();
        targetsAndPriority();
        oldSave();
        enclosedYuggEscapes();
        scarceOreComesFirst();
        toolsSpeedUpWork();
        harnessAndBeams();
        templeAndExtract();
        System.out.println("Phase7Test: " + tests + " checks passed");
    }
}
