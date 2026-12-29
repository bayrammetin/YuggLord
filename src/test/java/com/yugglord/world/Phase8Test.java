package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import java.nio.file.*;

/** Aşama 8: bahçeler, dokuma, ahırlar, kervan ve iri vahşi hayvanlar. */
public class Phase8Test {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static void run(Game g, int ticks) {
        for (int i = 0; i < ticks; i++) g.tick();
    }

    private static int stock(Game g, byte item) {
        return g.store.getTotalStoredAcrossAll(item);
    }

    private static Game reload(Game g) throws Exception {
        Path file = Files.createTempFile(Path.of("build"), "phase8-", ".dat");
        try {
            GameSave.write(g, file);
            return GameSave.read(file);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /** İhtiyaçlar ve lord testi bozmasın. */
    private static void content(Game g) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            g.people.hunger[i] = 0;
            g.people.energy[i] = 100;
            g.people.fear[i] = 0;
            g.people.satisfaction[i] = 80;
            g.people.mood[i] = 0;
        }
    }

    private static void calmRun(Game g, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (i % 20 == 0) content(g);
            g.tick();
        }
    }

    private static int finishedSite(Game g, int type) {
        for (int r = 3; r < 24; r++) for (int y = 32 - r; y <= 32 + r; y++) for (int x = 32 - r; x <= 32 + r; x++) {
            if (!g.sites.valid(g, type, x, y)) continue;
            g.store.deposit(0, RESOURCE_MARBLE, 40);
            g.store.deposit(0, RESOURCE_BASALT, 40);
            check(g.sites.build(g, type, x, y), "Yapı kurulur");
            int s = g.sites.at(x, y);
            g.sites.completeBuild(s);
            return s;
        }
        throw new AssertionError("Yapı yeri yok: " + type);
    }

    private static void shapes() {
        Game g = new Game(0);
        Gardens f = g.gardens;
        int i = CampaignTest.garden(g, 5, 3, 0);
        int x = f.x[i], y = f.y[i];
        check(f.w[i] == 5 && f.h[i] == 3 && f.at(x + 4, y + 2) == i && f.at(x + 5, y) == -1, "Dikdörtgen bahçe istenen boyda açılır");
        check(!f.valid(g, x + 4, y + 2, 2, 2), "Bahçeler üst üste binmez");
        check(!g.sites.valid(g, Sites.HOME, x, y) && !g.store.canBuildStorage(g, x + 1, y + 1), "Bahçeye bina kurulmaz");
        check(!Pathfinder.isHardObstacle(g.world, x + 1, y + 1) || f.state(i, f.plotAt(i, x + 1, y + 1)) == Gardens.ROCK, "Bahçede yürünür");
        check(!f.valid(g, x, y - 9, 1, 4) && !f.valid(g, x, y - 9, 9, 2), "En küçük ve en büyük kenar");
        check(!f.valid(g, 31, 30, 3, 3), "Sunağın üstüne bahçe açılmaz");
        check(!g.sites.valid(g, Sites.FARM, x + 8, y), "Mantar bağı artık kurulamaz");

        int second = CampaignTest.garden(g, 2, 2, 1);
        int sx = f.x[second], sy = f.y[second];
        check(g.people.getFarmerCount(second) == 1, "Bahçıvan kendi bahçesine atanır");
        check(f.remove(g, i) && f.size == 1 && f.x[0] == sx && f.at(x, y) == -1, "Kaldırılan bahçenin yerine sonuncusu geçer");
        check(g.people.getFarmerCount(0) == 1, "Bahçıvan taşınan bahçesini izler");
        check(!g.world.hasFlagAt(x, y, FLAG_RESERVED) && g.world.hasFlagAt(sx, sy, FLAG_RESERVED), "Kaldırılan bahçenin yeri açılır");
        check(g.people.unassignFarmer(0) && g.people.getJobCount(JOB_FARMER) == 0 && !g.people.unassignFarmer(0), "Bahçıvan boşa çıkar");
    }

    private static void resizing() throws Exception {
        Game g = new Game(0);
        Gardens f = g.gardens;
        int i = -1, x = 0, y = 0;
        for (y = 36; y < 56 && i < 0; y++) for (x = 6; x < 50 && i < 0; x++) {
            boolean clear = f.valid(g, x, y, 8, 5);
            for (int b = 0; b < 5 && clear; b++) for (int a = 0; a < 8; a++) if (g.world.getSurfaceResourceTypeAt(x + a, y + b) != RESOURCE_NONE) clear = false;
            if (clear) i = f.create(g, x + 2, y + 1, 3, 3, ITEM_FIBER_MUSHROOM);
        }
        check(i == 0, "Boş alan bulunur");
        x = f.x[0] - 2;
        y = f.y[0] - 1;
        g.people.assignFarmer(g, 0);
        calmRun(g, 400);
        check(f.count(0, Gardens.GROWING) == 9, "Dokuz yatak ekilir");
        byte[] kept = new byte[9];
        float[] ripe = new float[9];
        for (int k = 0; k < 9; k++) {
            int p = f.plotAt(0, x + 2 + k % 3, y + 1 + k / 3);
            kept[k] = f.planted(0, p);
            ripe[k] = f.ripeness(0, p);
        }
        check(!f.resize(g, 0, x, y, 9, 5) && !f.resize(g, 0, x + 2, y + 1, 1, 3) && !f.resize(g, 0, x + 5, y + 1, 3, 3), "Sınır dışı boy ve ayrık alan reddedilir");
        check(f.resize(g, 0, x, y, 8, 5) && f.size == 1 && f.w[0] == 8 && f.h[0] == 5 && f.count(0, Gardens.EMPTY) == 31, "Bahçe her yöne genişler");
        for (int k = 0; k < 9; k++) {
            int p = f.plotAt(0, x + 2 + k % 3, y + 1 + k / 3);
            check(f.planted(0, p) == kept[k] && f.ripeness(0, p) == ripe[k], "Ekin yerinde kalır");
        }
        check(g.world.hasFlagAt(x + 7, y + 4, FLAG_RESERVED) && g.people.getFarmerCount(0) == 1, "Yeni kareler bahçenin, bahçıvan görevinde");
        calmRun(g, 400);
        check(f.count(0, Gardens.EMPTY) < 31, "Bahçıvan yeni yatakları eker");
        check(f.resize(g, 0, x + 3, y + 2, 2, 2) && f.w[0] == 2 && !g.world.hasFlagAt(x + 2, y + 1, FLAG_RESERVED) && !g.world.hasFlagAt(x + 7, y + 4, FLAG_RESERVED)
                && g.world.hasFlagAt(x + 4, y + 3, FLAG_RESERVED), "Daralan bahçe karelerini bırakır");
        check(f.create(g, x + 5, y + 2, 2, 2, ITEM_FIBER_MUSHROOM) == 1 && !f.resize(g, 0, x + 3, y + 2, 3, 2), "Komşu bahçenin üstüne genişlemez");
        calmRun(g, 1500);
        Game back = reload(g);
        check(back.gardens.w[0] == 2 && back.gardens.x[0] == x + 3 && stock(back, ITEM_FIBER_MUSHROOM) > 0, "Yeni boy kayda girer, hasat sürer");
    }

    /** Ahır hiçbir yerde kaynağın üstüne, çitiyle kaynağın önüne veya kapısı kapalı kurulmaz. */
    private static void barnClear() {
        Game g = advanced(0);
        int fits = 0;
        for (int y = 2; y < 62; y++) for (int x = 2; x < 61; x++) {
            if (!g.sites.valid(g, Sites.BARN, x, y)) continue;
            fits++;
            for (int j = -4; j <= 0; j++) for (int i = -1; i <= 2; i++) check(g.world.getSurfaceResourceTypeAt(x + i, y + j) == RESOURCE_NONE, "Ahır kaynağın üstüne kurulmaz");
            check(g.world.getSurfaceResourceTypeAt(x, y + 1) == RESOURCE_NONE, "Kapının önünde kaynak kalmaz");
        }
        check(fits > 200, "Ahıra yer kalır: " + fits);
    }

    private static void growing() throws Exception {
        Game g = new Game(0);
        int i = CampaignTest.garden(g, 3, 3, 0);
        g.gardens.setCrop(i, ITEM_FIBER_MUSHROOM);
        calmRun(g, 200);
        int open = g.gardens.count(i, Gardens.EMPTY);
        check(open > 0 && g.gardens.count(i, Gardens.GROWING) == 0, "Bahçıvansız bahçe ekilmez");
        g.people.assignFarmer(g, i);
        calmRun(g, 700);
        check(g.gardens.count(i, Gardens.GROWING) + g.gardens.count(i, Gardens.RIPE) == 9 - g.gardens.count(i, Gardens.ROCK), "Bütün yataklar ekilir");
        Game back = reload(g);
        check(back.gardens.size == 1 && back.gardens.w[0] == 3 && back.people.getFarmerCount(0) == 1
                && back.gardens.count(0, Gardens.GROWING) == g.gardens.count(0, Gardens.GROWING), "Bahçe kayda girer");
        int before = stock(back, ITEM_FIBER_MUSHROOM);
        calmRun(back, 1600);
        check(before == 0 && stock(back, ITEM_FIBER_MUSHROOM) >= 24, "Hasat depoya taşınır: " + stock(back, ITEM_FIBER_MUSHROOM));
        check(back.isProduced(ITEM_FIBER_MUSHROOM), "Bahçe üretim kaynağı sayılır");

        back.gardens.setCrop(0, ITEM_CALM_MUSHROOM);
        calmRun(back, 3000);
        check(stock(back, ITEM_CALM_MUSHROOM) > 0, "Tür değişince yeni mantar yetişir");
        check(!back.gardens.valid(back, 0, 0, 2, 0), "Boş alan geçersiz");

        // Sakin mantar korkuyu azaltır ama enerjiyi doldurmaz
        Game calm = new Game(0);
        calm.store.deposit(0, ITEM_CALM_MUSHROOM, 100);
        calm.store.deposit(0, ITEM_SALVE, 10);
        for (int k = 0; k < calm.people.getYuggCount(); k++) calm.people.fear[k] = 90;
        run(calm, 700);
        check(stock(calm, ITEM_CALM_MUSHROOM) < 100 && stock(calm, ITEM_SALVE) == 10, "Korkan Yugg önce sakin mantar kullanır");
    }

    private static void weaving() throws Exception {
        Game g = new Game(1);
        g.world.getCentralAltar().completeCurrentCycle();
        int s = finishedSite(g, Sites.WEAVER);
        g.store.deposit(0, ITEM_FIBER_MUSHROOM, 60);
        for (int k = 0; k < 3; k++) g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        calmRun(g, 3000);
        int fiber = stock(g, ITEM_FIBER), pulp = stock(g, ITEM_PULP);
        check(fiber >= 15 && pulp >= 16, "Lif ve posa birlikte çıkar: " + fiber + " / " + pulp);
        check(g.sites.setProduct(g, s, ITEM_CLOTH) && !g.sites.setProduct(g, s, ITEM_TOOLS), "Tezgâh yalnızca lif ve kumaş işler");
        calmRun(g, 2000);
        check(stock(g, ITEM_CLOTH) >= 4, "Liften kumaş dokunur: " + stock(g, ITEM_CLOTH));
        Game back = reload(g);
        check(back.sites.type[s] == Sites.WEAVER && back.sites.pulpAt(s) == g.sites.pulpAt(s), "Tezgâh kayda girer");
        int held = back.sites.pulpAt(s), was = stock(back, ITEM_PULP);
        check(back.sites.demolish(back, s) && stock(back, ITEM_PULP) == was + held, "Yıkılan tezgâhın posası kaybolmaz");
    }

    /** v0.6 kaydındaki mantar bağı bahçeye döner. */
    private static void oldFarm() throws Exception {
        Game g = new Game(0);
        int s = finishedSite(g, Sites.HOME), x = g.sites.x[s], y = g.sites.y[s];
        g.sites.type[s] = Sites.FARM;
        g.sites.count[Sites.HOME]--;
        g.sites.count[Sites.FARM]++;
        g.sites.product[s] = RESOURCE_WILD_MUSHROOM;
        Game back = reload(g);
        check(back.sites.size == 0 && back.sites.count[Sites.FARM] == 0, "Mantar bağı kalkar");
        check(back.gardens.size == 1 && back.gardens.at(x, y) == 0 && back.gardens.crop[0] == RESOURCE_WILD_MUSHROOM, "Yerine bahçe açılır");
        check(!back.world.hasFlagAt(x, y, FLAG_HAS_BUILDING), "Bağın yapı izi silinir");
        check(reload(back).gardens.size == 1, "Bahçe yeniden açılmaz");
    }

    private static Game advanced(int lord) {
        Game g = new Game(lord);
        g.world.getCentralAltar().completeCurrentCycle();
        return g;
    }

    private static void barnShape() throws Exception {
        Game g = advanced(0);
        g.store.withdrawAcrossAll(RESOURCE_COPPER, stock(g, RESOURCE_COPPER));
        int home = finishedSite(g, Sites.HOME);
        int b = finishedSite(g, Sites.BARN), x = g.sites.x[b], y = g.sites.y[b];
        for (int j = -7; j <= 0; j++) for (int i = -3; i <= 4; i++) {
            check(g.sites.at(x + i, y + j) == b && g.world.hasFlagAt(x + i, y + j, FLAG_HAS_BUILDING), "Ahır 8 × 8 kare kaplar");
        }
        check(g.sites.at(x + 5, y) != b && g.sites.at(x - 4, y) != b && g.sites.at(x, y + 1) != b && g.sites.at(x, y - 8) != b, "Ahır sekiz kareden taşmaz");
        check(!g.sites.valid(g, Sites.HOME, x, y + 1) && !g.store.canBuildStorage(g, x, y + 1), "Kapının önü açık kalır");
        check(!g.sites.valid(g, Sites.BARN, x + 2, y + 2), "Ahırlar üst üste binmez");
        check(g.sites.demolish(g, home) && g.sites.at(x + 2, y - 3) == 0 && g.world.getChunk(x >> 6, y >> 6).getBuildingEntity(x & 63, y & 63) == 3000, "Taşınan ahırın bütün kareleri yeni numarasını alır");
        int m = g.fauna.spawnTamedMount(Fauna.SPECIES_BEETLE, x + .5f, y + 2.5f);
        calmRun(g, 300);
        check(g.fauna.isPenned(m) && g.fauna.barnOf(m) == 0, "Böcek ahıra yürür");
        check(g.sites.demolish(g, 0), "Ahır yıkılır");
        check(g.fauna.barnOf(m) < 0 && !g.fauna.isPenned(m), "Ahır yıkılınca hayvan serbest kalır");
        check(!g.world.hasFlagAt(x + 2, y - 3, FLAG_HAS_BUILDING), "Yıkılan ahırın yeri açılır");
    }

    private static void herding() throws Exception {
        Game g = advanced(0);
        int b = finishedSite(g, Sites.BARN);
        float gx = g.sites.x[b] + .5f, gy = g.sites.y[b] + 1.5f;
        for (int k = 0; k < 8; k++) g.fauna.spawnTamedMount(Fauna.SPECIES_BEETLE, gx, gy);
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, gx, gy);
        g.sites.setCullAt(b, 0);
        calmRun(g, 200);
        check(g.fauna.herd(b) == 6 && g.fauna.adults(b) == 6 && g.fauna.homeless() == 3, "Birinci seviye ahır altı hayvan alır, kertenkele böcek ahırına girmez");
        for (int t = 0; t < 1500; t++) {
            g.tick();
            for (int m = 0; m < g.fauna.mounts; m++) if (g.fauna.isPenned(m)) {
                int dx = (int) Math.floor(g.fauna.mountX[m]) - g.sites.left(b), dy = (int) Math.floor(g.fauna.mountY[m]) - g.sites.top(b);
                check(dx >= 0 && dx <= 7 && dy >= 0 && dy <= 7 && !(dx > 0 && dx < 7 && dy > 0 && dy < 7), "Hayvan çit ile ahır arasında gezer: " + dx + "," + dy);
            }
        }
        int kept = 0;
        while (g.fauna.barnOf(kept) != b) kept++;
        check(g.fauna.isHungry(kept), "Yemsiz hayvan acıkır");

        // Yem değeri: bir mantar iki posanın yerini tutar
        check(g.people.assignIdleWorkerToJob(JOB_HUNTER), "Bakıcı");
        g.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, stock(g, RESOURCE_WILD_MUSHROOM));
        g.store.deposit(0, ITEM_PULP, 10);
        int fed = 0;
        for (int t = 0; t < 1500 && fed == 0; t++) {
            calmRun(g, 1);
            fed = g.sites.getFeed(b);
        }
        check(fed == 10 && stock(g, ITEM_PULP) == 0, "On posa on yem eder: " + fed);
        Game rich = reload(g);
        rich.sites.inA[b] = 0;
        rich.store.deposit(0, RESOURCE_WILD_MUSHROOM, 100);
        fed = 0;
        for (int t = 0; t < 1500 && fed == 0; t++) {
            calmRun(rich, 1);
            fed = rich.sites.getFeed(b);
        }
        check(fed == 20, "On mantar yirmi yem eder: " + fed);

        // Seviye atlayınca sığan sürü büyür, tok sürü yavrular ve yavrular büyür
        g.store.deposit(0, RESOURCE_MARBLE, 20);
        g.store.deposit(0, RESOURCE_BASALT, 20);
        check(!g.sites.upgrade(g, b), "Kumaşsız yükselmez");
        g.store.deposit(0, ITEM_CLOTH, 4);
        check(g.sites.upgrade(g, b) && g.sites.level[b] == 2, "Kumaşla yükselir");
        for (int t = 0; t < 4500; t++) {
            if (g.sites.inA[b] < 10) g.sites.inA[b] = 40;
            if (t % 20 == 0) content(g);
            g.tick();
        }
        int born = g.fauna.herd(b) - 8, young = 0;
        for (int m = 0; m < g.fauna.mounts; m++) if (g.fauna.barnOf(m) == b && !g.fauna.isAdult(m)) young++;
        check(born >= 2 && young > 0, "Sürü yavrular: " + born + " / " + young);
        check(g.fauna.barnOf(lizard) < 0, "Kertenkelenin ahırı yok");
        Game back = reload(g);
        check(back.fauna.herd(b) == g.fauna.herd(b) && back.sites.level[b] == 2, "Sürü kayda girer");
        check(!g.sites.setBarnSpecies(g, b, Fauna.SPECIES_LIZARD), "Dolu ahırın türü değişmez");
    }

    private static void slaughtering() {
        Game g = advanced(0);
        int b = finishedSite(g, Sites.BARN);
        for (int k = 0; k < 5; k++) g.fauna.spawnTamedMount(Fauna.SPECIES_BEETLE, g.sites.x[b] + .5f, g.sites.y[b] + 1.5f);
        g.sites.inA[b] = 20;
        for (int k = 0; k < 2; k++) g.people.assignIdleWorkerToJob(JOB_HUNTER);
        for (int a = 0; a < g.fauna.size; a++) g.fauna.respawn[a] = 100000; // Et yalnızca ahırdan gelsin
        calmRun(g, 700);
        check(g.fauna.adults(b) == 5 && !g.sites.isCulling(b) && stock(g, ITEM_CHITIN) == 0, "Eşiğin altında kesim olmaz");
        g.sites.setCullAt(b, 5);
        calmRun(g, 2500);
        check(g.fauna.adults(b) == Fauna.KEEP && !g.sites.isCulling(b), "Eşikte kesim başlar, damızlık kalır: " + g.fauna.adults(b));
        check(stock(g, ITEM_CHITIN) == 3 * Fauna.SLAUGHTER_CHITIN && stock(g, ITEM_MEAT) <= 3 * Fauna.SLAUGHTER_MEAT
                        && stock(g, ITEM_MEAT) + g.births >= 3 * Fauna.SLAUGHTER_MEAT, // Her doğum bir et yiyebilir
               
                "Et ve kitin depoya taşınır: " + stock(g, ITEM_MEAT) + " / " + stock(g, ITEM_CHITIN));
        g.sites.setCullAt(b, 1);
        check(g.sites.getTarget(b) == 0, "Damızlık sınırının altı kesimi kapatır");
        g.sites.setCullAt(b, 50);
        check(g.sites.getTarget(b) == Sites.herdCapacity((byte) 1), "Eşik kapasiteyi aşmaz");
    }

    private static void homeUpgrade() {
        Game g = new Game(0);
        int s = finishedSite(g, Sites.HOME), beds = g.beds();
        check(!g.sites.upgrade(g, s), "Kumaş yoksa konut yükselmez");
        g.store.deposit(0, ITEM_CLOTH, 8);
        check(g.sites.upgrade(g, s) && g.beds() == beds + 6 && stock(g, ITEM_CLOTH) == 0, "Kumaş konuta yatak ekler");
        g.store.deposit(0, ITEM_CLOTH, 12);
        check(!g.sites.upgrade(g, s) && stock(g, ITEM_CLOTH) == 12, "Son kat post da ister");
        g.store.deposit(0, ITEM_HIDE, 4);
        check(g.sites.upgrade(g, s) && g.beds() == beds + 12 && stock(g, ITEM_HIDE) == 0, "Post son katı açar");
    }

    private static int mineOf(Game g) {
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            if (!g.world.hasFlagAt(x, y, FLAG_CAVE_ENTRANCE)) continue;
            int m = g.mines.constructMineOnCave(g.world, x, y, null);
            if (m < 0) continue;
            g.mines.completeBuild(m);
            return m;
        }
        throw new AssertionError("Mağara yok");
    }

    private static int drover(Game g) {
        for (int i = 0; i < g.people.getYuggCount(); i++) if (g.people.getJobRole(i) == JOB_DROVER) return i;
        return -1;
    }

    /** Kervancı hayvanı ahırdan alır, iple götürür, işi bitince geri getirir. */
    private static void caravan() throws Exception {
        Game g = advanced(0);
        int b = finishedSite(g, Sites.BARN);
        check(g.sites.setBarnSpecies(g, b, Fauna.SPECIES_LIZARD) && !g.sites.setProduct(g, b, ITEM_MEAT), "Boş ahır kertenkeleye ayrılır");
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, g.sites.x[b] + .5f, g.sites.y[b] + 2.5f);
        calmRun(g, 200);
        check(g.fauna.isPenned(lizard) && g.fauna.barnOf(lizard) == b, "Kertenkele ahırda bekler");
        g.people.assignIdleWorkerToJob(JOB_DROVER);
        calmRun(g, 300);
        check(g.fauna.isPenned(lizard) && g.fauna.leaderOf(lizard) < 0, "İş yokken hayvan ahırdan çıkmaz");
        g.store.withdrawAcrossAll(RESOURCE_COAL, stock(g, RESOURCE_COAL));
        int m = mineOf(g), coal = 0;
        g.mines.addReserve(m, RESOURCE_COAL, 60);
        boolean roped = false, saved = false;
        for (int t = 0; t < 6000 && (stock(g, RESOURCE_COAL) < coal + 60 || !g.fauna.isPenned(lizard)); t++) {
            float x = g.fauna.mountX[lizard], y = g.fauna.mountY[lizard];
            calmRun(g, 1);
            check(Math.hypot(g.fauna.mountX[lizard] - x, g.fauna.mountY[lizard] - y) < .5, "Hayvan ışınlanmaz");
            check(stock(g, RESOURCE_COAL) + g.fauna.getCargoAmount(lizard) + g.mines.getReserveAmount(m, RESOURCE_COAL) == coal + 60, "Kervanda yük kaybolmaz");
            if (g.fauna.getCargoAmount(lizard) > 0) {
                check(g.fauna.isRoped(lizard) && g.people.getCarriedItemAmount(drover(g)) == 0, "Yükü hayvan taşır, kervancı ipi tutar");
                check(g.fauna.distanceToLeader(g, lizard) < 4, "İp kopmaz");
                if (!saved) {
                    saved = true;
                    Game back = reload(g);
                    check(back.fauna.isRoped(lizard) && back.fauna.leaderOf(lizard) == drover(back), "İp kayda girer");
                    back.people.unassignWorkerFromJob(JOB_DROVER);
                    calmRun(back, 1500);
                    check(back.fauna.getCargoAmount(lizard) == 0 && back.fauna.isPenned(lizard) && stock(back, RESOURCE_COAL) == coal + g.fauna.getCargoAmount(lizard),
                            "Bırakılan hayvan yükünü boşaltıp ahırına döner");
                }
            }
            roped |= g.fauna.isRoped(lizard);
        }
        check(roped && saved && stock(g, RESOURCE_COAL) == coal + 60 && g.fauna.isPenned(lizard), "İş bitince hayvan ahırına getirilir");

        // Hayvan yetmezse kervancı elde taşır
        for (int k = 0; k < 2; k++) g.people.assignIdleWorkerToJob(JOB_DROVER);
        g.store.withdrawAcrossAll(RESOURCE_COAL, 60);
        g.mines.addReserve(m, RESOURCE_COAL, 60);
        boolean byHand = false;
        for (int t = 0; t < 6000 && stock(g, RESOURCE_COAL) < coal + 60; t++) {
            calmRun(g, 1);
            for (int i = 0; i < g.people.getYuggCount(); i++) byHand |= g.people.getJobRole(i) == JOB_DROVER && g.people.getCarriedItemAmount(i) > 0;
        }
        check(byHand && stock(g, RESOURCE_COAL) == coal + 60, "Hayvansız kervancı elde taşır");
    }

    /** Önce en çok malzemesi olan yer, yalnızca izinli yerler. */
    private static void caravanPlaces() throws Exception {
        Game g = new Game(0);
        int other = -1;
        for (int r = 6; r < 20 && other < 0; r++) for (int y = 32 - r; y <= 32 + r && other < 0; y++) {
            if (g.store.canBuildStorage(g, 32 + r, y)) other = g.store.addStorageBuilding(g.world, 32 + r, y);
        }
        int m = mineOf(g);
        g.mines.addReserve(m, RESOURCE_COAL, 200);
        g.store.deposit(0, RESOURCE_BASALT, g.store.getRemainingSpace(0));
        int basalt = g.store.getStoredAmount(0, RESOURCE_BASALT), coal = stock(g, RESOURCE_COAL);
        check(basalt > 200, "Depo madenden kalabalık");
        g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, 34.5f, 35.5f);
        g.people.assignIdleWorkerToJob(JOB_DROVER);
        Game mineOnly = reload(g), none = reload(g);
        for (int t = 0; t < 1500 && g.fauna.getCargoAmount(0) == 0; t++) calmRun(g, 1);
        check(g.fauna.getCargoType(0) == RESOURCE_BASALT, "Kervan en çok malzeme olan yerden başlar");
        calmRun(g, 2500);
        check(g.store.getStoredAmount(other, RESOURCE_BASALT) > 0, "Fazla malzeme boş depoya gider");

        mineOnly.store.toggleCaravan(0);
        for (int t = 0; t < 2500; t++) {
            calmRun(mineOnly, 1);
            check(mineOnly.fauna.getCargoType(0) != RESOURCE_BASALT, "Kapatılan depodan yük alınmaz");
        }
        check(mineOnly.store.getStoredAmount(other, RESOURCE_COAL) > 0 && mineOnly.store.getStoredAmount(0, RESOURCE_COAL) <= coal, "Kapatılan depoya yük bırakılmaz");
        check(!reload(mineOnly).store.allowsCaravan(0), "Kervan izni kayda girer");

        none.store.toggleCaravan(0);
        none.mines.toggleCaravan(m);
        calmRun(none, 1200);
        check(none.fauna.getCargoAmount(0) == 0 && none.mines.getReserveAmount(m, RESOURCE_COAL) == 200, "Her yer kapalıysa kervan çıkmaz");
    }

    private static int find(Game g, byte species) {
        for (int a = 0; a < g.fauna.size; a++) if (g.fauna.animalSpecies(a) == species) return a;
        throw new AssertionError("İri hayvan yok: " + species);
    }

    /** İri hayvan evcilleşmez; takımsız avı uzun ve yorucudur, leşi parça parça depoya taşınır. */
    private static void beasts() throws Exception {
        Game g = new Game(0);
        int bull = find(g, Fauna.SPECIES_BULL), bear = find(g, Fauna.SPECIES_BEAR);
        for (int a : new int[]{bull, bear}) {
            check(!Pathfinder.isHardObstacle(g.world, g.fauna.x[a], g.fauna.y[a]), "Hayvan yürünebilir yerde");
            check(Math.max(Math.abs(g.fauna.x[a] - 32), Math.abs(g.fauna.y[a] - 32)) >= 14, "Hayvan sunaktan uzakta");
            check(!g.fauna.interact(g, a, true) && g.fauna.order[a] == Fauna.ORDER_NONE, "İri hayvan evcilleşmez");
        }
        check(new Game(0).fauna.x[bull] == g.fauna.x[bull], "Yeri rastgele değil");
        g.store.withdrawAcrossAll(ITEM_MEAT, stock(g, ITEM_MEAT));
        for (int k = 0; k < 2; k++) g.people.assignIdleWorkerToJob(JOB_HUNTER);
        for (int a = 0; a < g.fauna.size; a++) if (!g.fauna.isBeast(a)) g.fauna.respawn[a] = 100000;
        calmRun(g, 1500);
        check(!g.fauna.hasCarcass(bull) && !g.fauna.hasCarcass(bear) && stock(g, ITEM_MEAT) == 0, "Takım yokken iri hayvana kendiliğinden gidilmez");
        check(g.fauna.interact(g, bull, false), "Av emri verilir");
        int worked = 0;
        Game mid = null;
        for (int t = 0; t < 4000 && !g.fauna.hasCarcass(bull); t++) {
            calmRun(g, 1);
            if (g.fauna.engaged[bull]) worked++;
        }
        check(g.fauna.hasCarcass(bull) && worked >= YuggColonyManager.BEAST_HUNT_TICKS - 2, "Takımsız av uzun sürer: " + worked);
        mid = reload(g);
        for (Game each : new Game[]{g, mid}) {
            for (int t = 0; t < 6000 && (stock(each, ITEM_MEAT) < 45 || stock(each, ITEM_HIDE) < 8); t++) {
                calmRun(each, 1);
                int held = 0;
                for (int i = 0; i < each.people.getYuggCount(); i++) if (each.people.getCarriedItemType(i) == ITEM_MEAT) held += each.people.getCarriedItemAmount(i);
                check(stock(each, ITEM_MEAT) + held + each.fauna.getCarcassMeat(bull) == 45, "Av eti kaybolmaz");
            }
            check(stock(each, ITEM_MEAT) == 45 && stock(each, ITEM_HIDE) == 8 && !each.fauna.hasCarcass(bull), "Bütün av depoya gelir: " + stock(each, ITEM_MEAT) + " / " + stock(each, ITEM_HIDE));
        }
        for (int t = 0; t < Fauna.BEAST_RESPAWN + 10 && g.fauna.respawn[bull] != 0; t++) g.fauna.tick(g);
        check(g.fauna.respawn[bull] == 0, "Leş toplanınca yeni hayvan gelir");

        // v0.6 kaydında iri hayvan yoktur; açılınca bölgelere yerleşir
        Game old = new Game(0);
        old.fauna.size -= 2;
        for (String f : new String[]{"beast", "carcassMeat", "carcassHide"}) {
            java.lang.reflect.Field field = Fauna.class.getDeclaredField(f);
            field.setAccessible(true);
            field.set(old.fauna, null);
        }
        java.lang.reflect.Field placed = Fauna.class.getDeclaredField("beastsPlaced");
        placed.setAccessible(true);
        placed.setBoolean(old.fauna, false);
        Game opened = reload(old);
        int before = opened.fauna.size;
        opened.tick();
        opened.tick();
        check(opened.fauna.size == before + 2 && opened.fauna.isBeast(find(opened, Fauna.SPECIES_BEAR)), "Eski kayda iri hayvanlar bir kez eklenir");
    }

    private static void gearedHunt() {
        Game g = advanced(0);
        int bear = find(g, Fauna.SPECIES_BEAR), bull = find(g, Fauna.SPECIES_BULL);
        g.store.withdrawAcrossAll(RESOURCE_COPPER, stock(g, RESOURCE_COPPER));
        for (int a = 0; a < g.fauna.size; a++) if (a != bear) g.fauna.respawn[a] = 100000;
        g.store.deposit(0, ITEM_HUNT_GEAR, 2);
        g.people.assignIdleWorkerToJob(JOB_HUNTER);
        boolean fetched = false;
        for (int t = 0; t < 4000 && !fetched; t++) {
            calmRun(g, 1);
            for (int i = 0; i < g.people.getYuggCount(); i++) fetched |= g.people.getCarriedItemType(i) == ITEM_HUNT_GEAR;
        }
        check(fetched && stock(g, ITEM_HUNT_GEAR) == 1, "Avcı takımı depodan alır");
        g.people.unassignWorkerFromJob(JOB_HUNTER);
        calmRun(g, 600);
        check(stock(g, ITEM_HUNT_GEAR) == 2, "Vazgeçilen avın takımı depoya döner");
        g.people.assignIdleWorkerToJob(JOB_HUNTER);
        int worked = 0;
        for (int t = 0; t < 4000 && !g.fauna.hasCarcass(bear); t++) {
            calmRun(g, 1);
            if (g.fauna.engaged[bear]) worked++;
        }
        check(g.fauna.hasCarcass(bear) && worked <= YuggColonyManager.GEARED_HUNT_TICKS + 2 && stock(g, ITEM_HUNT_GEAR) == 1, "Takım avı kısaltır ve harcanır: " + worked);

        int s = finishedSite(g, Sites.WORKSHOP);
        check(g.sites.setProduct(g, s, ITEM_HUNT_GEAR) && Sites.inputA(Sites.WORKSHOP, ITEM_HUNT_GEAR) == ITEM_CHITIN
                && Sites.inputB(Sites.WORKSHOP, ITEM_HUNT_GEAR) == ITEM_HIDE, "Atölye av takımı yapar");
        g.store.deposit(0, ITEM_CHITIN, 4);
        g.store.deposit(0, ITEM_HIDE, 2);
        g.people.unassignWorkerFromJob(JOB_HUNTER);
        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        calmRun(g, 2500);
        check(stock(g, ITEM_HUNT_GEAR) == 3, "Kitin ve posttan takım yapılır: " + stock(g, ITEM_HUNT_GEAR));
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(Path.of("build"));
        shapes();
        growing();
        weaving();
        oldFarm();
        resizing();
        barnClear();
        barnShape();
        herding();
        slaughtering();
        homeUpgrade();
        caravan();
        caravanPlaces();
        beasts();
        gearedHunt();
        System.out.println("Phase8Test: " + tests + " kontrol geçti.");
    }
}
