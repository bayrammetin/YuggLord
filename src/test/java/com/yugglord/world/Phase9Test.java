package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

import java.nio.file.*;

/** Aşama 9: zorluk modları, nüfus artışı, ordu, canavarlar ve savunma yapıları. */
public class Phase9Test {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static Game reload(Game g) throws Exception {
        Path file = Files.createTempFile(Path.of("build"), "phase9-", ".dat");
        try {
            GameSave.write(g, file);
            return GameSave.read(file);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static void content(Game g) {
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            g.people.hunger[i] = 0;
            g.people.energy[i] = 100;
            g.people.fear[i] = 0;
        }
    }

    private static void calmRun(Game g, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (i % 20 == 0) content(g);
            g.tick();
        }
    }

    private static Game colony(byte difficulty, int yuggs) {
        Game g = new Game(0, Game.DEFAULT_SEED, difficulty);
        while (g.people.getYuggCount() < yuggs) g.people.spawnYugg(32, 35, JOB_IDLE);
        g.sites.count[Sites.HOME] = 10; // Yatak sınırı denemeyi kesmesin
        return g;
    }

    private static void food(Game g, int mushroom, int meat, int liquor) {
        byte[] kinds = {RESOURCE_WILD_MUSHROOM, ITEM_MEAT, ITEM_MUSHROOM_LIQUOR};
        int[] wanted = {mushroom, meat, liquor};
        for (int k = 0; k < 3; k++) {
            g.store.withdrawAcrossAll(kinds[k], g.store.getTotalStoredAcrossAll(kinds[k]));
            if (wanted[k] > 0) g.store.deposit(0, kinds[k], wanted[k]);
        }
    }

    private static void growth() throws Exception {
        Game g = colony(Game.PEACEFUL, 60);
        g.obedience = 75;
        food(g, 100, 0, 0);
        check(Growth.birthRate(g) == 300 && Growth.yuggsPerBirth(g) == 20, "Tek besinle 60 Yugg'a dakikada 3 doğum");
        check(Growth.migrationRate(g) == 100, "İtaat 70'in üstünde dakikada bir göç");
        food(g, 60, 40, 0);
        check(Growth.variety(g) == 2 && Growth.yuggsPerBirth(g) == 17, "İki çeşit besin doğumu sıklaştırır");
        food(g, 60, 40, 20);
        check(Growth.birthRate(g) == 400 && Growth.yuggsPerBirth(g) == 15, "Üç çeşit besinle 15 Yugg'a bir doğum");
        food(g, 30, 0, 0);
        check(Growth.birthRate(g) == 150, "Kıtlıkta doğum azalır");
        food(g, 0, 0, 0);
        check(Growth.birthRate(g) == 0, "Besin yoksa doğum olmaz");
        food(g, 200, 0, 0);
        check(Growth.birthRate(g) == 375, "Bollukta doğum hızlanır");
        g.obedience = 69;
        check(Growth.migrationRate(g) == 0, "İtaat 70'in altındayken göç gelmez");
        g.obedience = 85;
        check(Growth.migrationRate(g) == 150, "Yüksek itaat göçü hızlandırır");

        g = colony(Game.PEACEFUL, 60);
        food(g, 150, 0, 0);
        int last = -1, shortest = 9999, before = 0;
        for (int i = 0; i < 1300; i++) {
            if (i % 20 == 0) content(g);
            g.tick();
            if (g.births == before) continue;
            check(g.births == before + 1, "Doğumlar tek tek gelir");
            if (last >= 0) shortest = Math.min(shortest, i - last);
            before = g.births;
            last = i;
        }
        check(before >= 3 && before <= 4 && shortest >= 300, "Doğumlar dakikaya yayılır: " + before + ", aralık " + shortest);
        Game back = reload(g);
        for (int i = 0; i < 400; i++) {
            g.tick();
            back.tick();
        }
        check(back.births == g.births && back.migrants == g.migrants, "Doğum sayacı kayıtta kalır");
    }

    private static void difficulty() throws Exception {
        Game normal = new Game(0), hard = new Game(0, 5, Game.HARD), calm = new Game(2, 5, Game.PEACEFUL);
        check(normal.difficulty == Game.NORMAL && normal.demand.quota[RESOURCE_COPPER] == 40, "Normal kota değişmez");
        check(hard.demand.quota[RESOURCE_COPPER] == 60, "Zor modda kota yarısı kadar artar");
        hard.world.getCentralAltar().completeCurrentCycle();
        hard.demand.refresh();
        check(hard.demand.quota[RESOURCE_BASALT] == 83, "Sonraki kotalar da artar");
        int patience = calm.demand.patienceTicks;
        calmRun(calm, 5000);
        check(calm.demand.patienceTicks == patience && calm.demand.wrath == 0 && !calm.gameOver, "Barışçıl modda süre işlemez");
        check(reload(hard).difficulty == Game.HARD && Game.random(1, Game.PEACEFUL).difficulty == Game.PEACEFUL, "Mod kayıtta ve yeni oyunda kalır");
    }

    private static int site(Game g, int type) {
        for (int r = 4; r < 24; r++) for (int y = 32 - r; y <= 32 + r; y++) for (int x = 32 - r; x <= 32 + r; x++) {
            if (!g.sites.valid(g, type, x, y)) continue;
            check(g.sites.build(g, type, x, y), "Yapı kurulur: " + type);
            int s = g.sites.at(x, y);
            g.sites.completeBuild(s);
            return s;
        }
        throw new AssertionError("Yapı yeri yok: " + type);
    }

    /** İlk sunusu bitmiş, deposu dolu, süresi durmuş koloni. */
    private static Game advanced(byte difficulty, int yuggs) {
        Game g = colony(difficulty, yuggs);
        g.sites.count[Sites.HOME] = 0;
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        g.store.setLevel(0, (byte) 3);
        g.store.deposit(0, RESOURCE_MARBLE, 600);
        g.store.deposit(0, RESOURCE_BASALT, 600);
        g.store.deposit(0, RESOURCE_WILD_MUSHROOM, 600);
        return g;
    }

    private static void gear(Game g, int guards, int throwers) {
        if (guards > 0) g.store.deposit(0, ITEM_WAR_AXE, guards);
        if (guards > 0) g.store.deposit(0, ITEM_PLATE_ARMOR, guards);
        if (throwers > 0) g.store.deposit(0, ITEM_CIDA, throwers);
        if (throwers > 0) g.store.deposit(0, ITEM_WOVEN_ARMOR, throwers);
    }

    private static void training() throws Exception {
        Game fresh = new Game(0);
        check(!fresh.sites.valid(fresh, Sites.BARRACKS, 28, 36), "Askeri yapılar ilk sunudan sonra açılır");
        Game g = advanced(Game.PEACEFUL, 20);
        int smithy = site(g, Sites.SMITHY), armory = site(g, Sites.ARMORY);
        g.store.deposit(0, ITEM_REFINED_COPPER, 60);
        g.store.deposit(0, ITEM_FIBER, 20);
        for (int k = 0; k < 4; k++) g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        calmRun(g, 2500);
        check(g.store.getTotalStoredAcrossAll(ITEM_WAR_AXE) >= 3 && g.store.getTotalStoredAcrossAll(ITEM_PLATE_ARMOR) >= 3, "Atölyeler balta ve zırh yapar");
        check(g.sites.setProduct(g, smithy, ITEM_CIDA) && g.sites.setProduct(g, armory, ITEM_WOVEN_ARMOR) && !g.sites.setProduct(g, armory, ITEM_CIDA), "Tarif değişir, başka atölyenin ürünü seçilemez");
        while (g.people.unassignWorkerFromJob(JOB_CRAFTER)) {}

        g = advanced(Game.PEACEFUL, 12);
        int b = site(g, Sites.BARRACKS);
        g.army.enqueue(Army.GUARD, 2);
        g.army.enqueue(Army.THROWER, 2);
        calmRun(g, 200);
        check(g.people.getJobCount(JOB_SOLDIER) == 0, "Donanım olmadan eğitim başlamaz");
        gear(g, 2, 2);
        calmRun(g, 100);
        check(g.people.recruitsAt(b) == Army.SLOTS && g.army.count(g, 0) == 0, "Kışla iki askeri birden yetiştirir, eğitim sürer");
        g = reload(g);
        calmRun(g, 1600);
        check(g.army.count(g, Army.GUARD) == 2 && g.army.count(g, Army.THROWER) == 2 && g.army.queued(1) + g.army.queued(2) == 0, "Süre dolunca asker olurlar");
        check(g.store.getTotalStoredAcrossAll(ITEM_WAR_AXE) + g.store.getTotalStoredAcrossAll(ITEM_WOVEN_ARMOR) == 0, "Donanım harcanır");
        check(!g.people.assignIdleWorkerToJob(JOB_SOLDIER) && !g.people.unassignWorkerFromJob(JOB_SOLDIER), "Askerlik işçi panelinden değişmez");

        check(g.army.selectedCount() == 0 && !g.army.march(g, 20, 40), "Seçim yoksa emir verilmez");
        g.army.selectAll(g);
        check(g.army.selectedCount() == 4 && g.army.march(g, 22, 42), "Bütün ordu seçilir ve yürür");
        calmRun(g, 400);
        java.util.Set<Integer> tiles = new java.util.HashSet<>();
        for (int i = 0; i < g.people.getYuggCount(); i++) if (g.army.isReady(g, i)) {
            float x = g.people.getTilePosX(i), y = g.people.getTilePosY(i);
            check(Math.abs(x - 22) < 4 && Math.abs(y - 42) < 4 && !g.army.isMarching(i), "Asker emredilen yere varır: " + x + ", " + y);
            tiles.add((int) x * 1000 + (int) y);
        }
        check(tiles.size() == 4, "Her asker ayrı karede durur");
        for (int i = 0; i < g.people.getYuggCount(); i++) g.people.hunger[i] = 80;
        for (int i = 0; i < 600; i++) g.tick();
        for (int i = 0; i < g.people.getYuggCount(); i++) if (g.army.isReady(g, i))
            check(g.people.hunger[i] < 60 && Math.abs(g.people.getTilePosX(i) - 22) < 14, "Aç asker yemek yiyip görevine döner");
        g.army.clearSelection();
        g.army.selectArea(g, 0, 0, 63, 63);
        check(g.army.dismiss(g) == 4 && g.people.getJobCount(JOB_SOLDIER) == 0 && g.store.getTotalStoredAcrossAll(ITEM_WAR_AXE) == 2, "Terhis donanımı geri verir");
    }

    public static void main(String[] args) throws Exception {
        training();
        growth();
        difficulty();
        System.out.println("Phase9Test: " + tests + " checks passed");
    }
}
