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

    public static void main(String[] args) throws Exception {
        growth();
        difficulty();
        System.out.println("Phase9Test: " + tests + " checks passed");
    }
}
