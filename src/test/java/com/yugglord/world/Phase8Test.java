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
            g.sites.built[s] = true;
            g.sites.marbleNeed[s] = g.sites.basaltNeed[s] = 0;
            g.sites.workNeed[s] = 0;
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

    public static void main(String[] args) throws Exception {
        Files.createDirectories(Path.of("build"));
        shapes();
        growing();
        weaving();
        oldFarm();
        System.out.println("Phase8Test: " + tests + " kontrol geçti.");
    }
}
