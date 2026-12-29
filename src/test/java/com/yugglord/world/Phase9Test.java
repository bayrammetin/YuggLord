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
        check(!g.army.enqueue(g, Army.GUARD, 2) && g.army.queued(Army.GUARD) == 0, "Donanım olmadan sıraya asker girmez");
        gear(g, 2, 2);
        check(!g.army.enqueue(g, Army.GUARD, 9) && g.army.queued(Army.GUARD) == 2, "Sıra depodaki donanımı aşmaz");
        check(g.army.enqueue(g, Army.THROWER, 2), "Donanım yetiyorsa istenen sayı sıraya girer");
        calmRun(g, 100);
        check(g.store.getTotalStoredAcrossAll(ITEM_WAR_AXE) + g.store.getTotalStoredAcrossAll(ITEM_CIDA) == 2, "Eğitime giren her askerin donanımı depodan o anda düşer");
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

    /** Kışla beklemeden hazır asker. */
    private static void soldiers(Game g, int guards, int throwers) {
        for (int n = 0; n < guards + throwers; n++) {
            int i = g.people.spawnYugg(32, 36, JOB_SOLDIER);
            byte k = n < guards ? Army.GUARD : Army.THROWER;
            g.army.kind[i] = k;
            g.army.hp[i] = (short) Army.MAX_HP[k];
            g.army.geared[i] = true;
            g.army.rally(g, i, 32, 36);
        }
    }

    /** Emirler: sabit duran yerinden ayrılmaz, savaşan asker geri dönmez, çizgiye dizilenler yayılır. */
    private static void orders() {
        Game g = new Game(0, Game.DEFAULT_SEED, Game.PEACEFUL);
        soldiers(g, 1, 0);
        int i = g.people.getYuggCount() - 1;
        calmRun(g, 60);
        g.army.selectAll(g);
        g.army.setStance(g, Army.HOLD);
        float x = g.people.getTilePosX(i), y = g.people.getTilePosY(i);
        g.siege.spawn(g, Siege.GOLEM);
        g.siege.x[0] = x + 5;
        g.siege.y[0] = y;
        g.people.updateGame(g);
        for (int t = 0; t < 20; t++) g.people.updateGame(g);
        check(Math.hypot(g.people.getTilePosX(i) - x, g.people.getTilePosY(i) - y) < 1f, "Sabit duran asker canavara yürümez");
        g.army.setStance(g, Army.ATTACK);
        g.siege.x[0] = x + 20;
        for (int t = 0; t < 60; t++) g.people.updateGame(g);
        float far = g.people.getTilePosX(i);
        check(far - x > 3f, "Saldırı emrindeki asker uzaktaki canavara gider: " + (far - x));
        g.siege.size = 0;
        for (int t = 0; t < 100; t++) g.people.updateGame(g);
        check(Math.abs(g.people.getTilePosX(i) - far) < 1.5f, "Savaş bitince eski yerine dönmez");

        soldiers(g, 3, 0);
        g.army.selectAll(g);
        Army.Formation f = g.army.formation(g, 24, 40, 33, 40);
        java.util.Set<Integer> columns = new java.util.HashSet<>();
        for (int n = 0; n < f.size; n++) columns.add(f.x[n]);
        check(f.size == 4 && columns.size() == 4, "Çizgi boyunca yayılırlar");
    }

    private static int[] battle(byte beast, int guards, int throwers, long seed) {
        Game g = new Game(0, seed, Game.PEACEFUL);
        soldiers(g, guards, throwers);
        calmRun(g, 60);
        g.siege.spawn(g, beast);
        int t = 0;
        for (; t < 6000 && g.siege.size > 0 && !g.gameOver; t++) {
            if (t % 20 == 0) content(g);
            // Oyuncu gibi: canavar yaklaşınca bütün orduyla üstüne gider
            if (t % 40 == 0) for (int b = 0; b < g.siege.size; b++) if (!g.siege.isFallen(b) && Math.hypot(g.siege.x[b] - 32.5, g.siege.y[b] - 31.5) < 11) {
                g.army.selectAll(g);
                g.army.charge(g, g.siege.id[b]);
                break;
            }
            g.tick();
        }
        return new int[]{g.siege.size == 0 && !g.gameOver ? 1 : 0, g.army.lost, g.siege.altarHp, t};
    }

    /** Az sayıda harita denge yerine şansı ölçer. */
    private static final int SAMPLE = 60;

    private static void balance() {
        for (byte k = 0; k < 3; k++) {
            int wins = 0, lost = 0, alone = 0;
            StringBuilder log = new StringBuilder();
            for (int seed = 1; seed <= SAMPLE; seed++) {
                int[] r = battle(k, 5, 5, seed), few = battle(k, 2, 0, seed);
                wins += r[0];
                lost += r[1];
                alone += few[0];
                log.append(" ").append(java.util.Arrays.toString(r));
            }
            System.out.println(Siege.NAMES[k] + ": " + wins + "/" + SAMPLE + ", kayıp " + lost + ", iki muhafız " + alone + "/" + SAMPLE + log);
            check(wins * 6 >= SAMPLE * 5 && lost * 2 >= SAMPLE && lost <= SAMPLE * 6, Siege.NAMES[k] + " on askerle yenilir ama kayıp verdirir");
            check(alone == 0, Siege.NAMES[k] + " iki askerle yenilmez");
        }
    }

    /** Açılan yedi bölgenin yeryüzü biçimi birbirinden farklıdır, ama hepsinde hem kaya hem toprak vardır. */
    private static void regions() {
        for (long seed = 1; seed <= 6; seed++) {
            Game g = new Game(0, seed, Game.PEACEFUL);
            java.util.Set<Integer> styles = new java.util.HashSet<>();
            for (int n = 0; n < 7; n++) {
                styles.add(Terrain.styleFor(n, seed));
                Chunk c = g.world.unlockRandomAdjacentChunk(g.rng);
                int stone = 0;
                for (byte t : c.terrainTypes) if (t == TERRAIN_STONE) stone++;
                int percent = 100 * stone / TILES_PER_CHUNK;
                check(percent >= 12 && percent <= 88, "Bölgede kaya ve toprak bulunur: %" + percent);
            }
            check(styles.size() == 7, "Yedi bölgenin yedisi de farklı biçimde");
        }
    }

    private static void siege() throws Exception {
        // Savunmasız koloninin sunağı yıkılır
        Game g = new Game(0, 5, Game.PEACEFUL);
        g.siege.spawn(g, Siege.ANTALAGON);
        check(g.underAttack() && !g.patienceRuns() && Growth.birthRate(g) == 0, "Canavar varken artış ve süre durur");
        calmRun(g, 200);
        g = reload(g);
        check(g.siege.size == 1, "Canavar kayıtta kalır");
        calmRun(g, 5000);
        check(g.gameOver && g.defeatReason == Game.DEFEAT_ALTAR && g.siege.altarHp == 0, "Sunak yıkılınca koloni kaybeder");

        // Yolundaki yapı yıkılır, harabe kalır; yerine yeniden kurulur
        g = advanced(Game.PEACEFUL, 12);
        int s = site(g, Sites.HOME), x = g.sites.x[s], y = g.sites.y[s], homes = g.sites.count[Sites.HOME];
        int b = g.siege.spawn(g, Siege.ANTALAGON);
        double d = Math.hypot(x + .5 - 32.5, y + .5 - 31.5);
        g.siege.x[b] = (float) (x + .5 + (x + .5 - 32.5) / d * 3);
        g.siege.y[b] = (float) (y + .5 + (y + .5 - 31.5) / d * 3);
        calmRun(g, 100);
        check(g.siege.damageAt(g, x, y) > 0 && g.sites.at(x, y) >= 0, "Yapı önce hasar alır");
        calmRun(g, 500);
        check(g.sites.at(x, y) < 0 && g.sites.count[Sites.HOME] == homes - 1 && g.siege.rubble == 8 && g.siege.rubbleX[0] >= x - 1 && g.siege.rubbleX[0] <= x + 2, "Yıkılan yapının yerinde harabe kalır");
        while (g.siege.size > 0) {
            g.siege.hurt(g, 0, 99999);
        }
        check(g.sites.build(g, Sites.HOME, x, y) && g.siege.rubble == 0, "Harabenin üstüne yapı kurulur");
        check(g.siege.victories == 1, "Zafer sayılır");

        // Son depo yıkılmaz, yağmalanır
        int stock = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        check(!g.store.collapse(g, 0) && g.store.getStorageCount() == 1 && g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == stock - stock / 4, "Son depo ayakta kalır");

        // Vurulan canavar yavaşlar ve parlar; asker de öyle
        g = new Game(0, 5, Game.PEACEFUL);
        g.siege.spawn(g, Siege.ANTALAGON);
        float x0 = g.siege.xOf(0), y0 = g.siege.yOf(0);
        g.siege.tick(g);
        double calm = Math.hypot(g.siege.xOf(0) - x0, g.siege.yOf(0) - y0);
        g.siege.hurt(g, 0, 1);
        x0 = g.siege.xOf(0);
        y0 = g.siege.yOf(0);
        check(g.siege.flashOf(0) == 1f, "Vurulan canavar parlar");
        g.siege.tick(g);
        double slowed = Math.hypot(g.siege.xOf(0) - x0, g.siege.yOf(0) - y0);
        check(slowed > 0 && slowed < calm * .8, "Vurulan canavar yavaşlar: " + slowed + " / " + calm);
        soldiers(g, 1, 0);
        int hurt = g.people.getYuggCount() - 1;
        g.army.hurtArea(g, g.people.getTilePosX(hurt), g.people.getTilePosY(hurt), .3f, 10);
        check(g.army.flashOf(hurt) == 1f && reload(g).army.flashOf(hurt) == 0f, "Yaralanan asker parlar, parlama kayda girmez");

        // Dentra-mûn'un kırbacı yakındaki askeri savurur, uzaktakine dokunmaz
        g = new Game(0, 5, Game.PEACEFUL);
        int near = g.people.spawnYugg(33, 38, JOB_SOLDIER), far = g.people.spawnYugg(38, 38, JOB_SOLDIER);
        g.army.enlist(g, near, Army.GUARD);
        g.army.enlist(g, far, Army.GUARD);
        g.siege.spawn(g, Siege.DENTRA);
        g.army.flingArea(g, 32.5f, 38.5f, Siege.REACH[Siege.DENTRA]);
        check(g.army.flingProgress(near) == 0f && g.army.flingProgress(far) == 1f, "Yalnızca menzildeki asker savrulur");
        float before = g.people.getTilePosX(near);
        for (int i = 0; i < Army.FLING; i++) g.people.updateGame(g);
        float moved = g.people.getTilePosX(near) - before;
        check(moved > .8f && moved < 2f && g.army.flingProgress(near) == 1f, "Asker dışarı doğru bir buçuk kare kadar uçar: " + moved);

        // Ölüm davranışları
        g = new Game(0, 5, Game.PEACEFUL);
        soldiers(g, 3, 0);
        calmRun(g, 20);
        g.siege.spawn(g, Siege.GOLEM);
        g.siege.x[0] = 32;
        g.siege.y[0] = 38;
        g.siege.hurt(g, 0, 99999);
        check(g.siege.size == 1 && g.siege.isFallen(0) && g.siege.nearest(32, 38, 5) < 0, "Golem yıkılınca hemen kaybolmaz");
        int hp = g.army.getHp(g.people.getYuggCount() - 1);
        for (int i = 0; i < Siege.QUAKE_DELAY - 1; i++) g.siege.tick(g);
        check(g.siege.size == 1 && g.army.getHp(g.people.getYuggCount() - 1) == hp, "Sarsıntı üç saniye bekler");
        g.siege.tick(g);
        check(g.siege.size == 0 && g.siege.victories == 1 && g.army.getHp(g.people.getYuggCount() - 1) < hp, "Sarsıntı yakındaki askeri yaralar");
        g.siege.spawn(g, Siege.DENTRA);
        g.siege.hurt(g, 0, 99999);
        check(g.siege.size == 2 && g.siege.typeOf(0) == Siege.SAPLING && g.siege.typeOf(1) == Siege.SAPLING && g.siege.fullHpOf(0) < Siege.MAX_HP[Siege.DENTRA] / 2, "Dentra-mûn ikiye bölünür");
        for (int k = 0; k < 4; k++) check(Siege.SPEED[k] < YuggColonyManager.MOVE_SPEED_TILES_PER_TICK, "Canavarlar Yugglardan yavaştır");
        check(Siege.SPEED[Siege.DENTRA] < Siege.SPEED[Siege.ANTALAGON] && Siege.SPEED[Siege.GOLEM] < Siege.SPEED[Siege.DENTRA], "Hız sırası");
    }

    private static void defenses() throws Exception {
        int[] line = Sites.wallLine(3, 3, 7, 5);
        check(line.length == 14 && line[12] == 7 && line[13] == 5, "Sur hattı köşeleri kapatır: " + line.length);
        for (int k = 2; k < line.length; k += 2) check(Math.abs(line[k] - line[k - 2]) + Math.abs(line[k + 1] - line[k - 1]) == 1, "Hat kesintisizdir");
        Game fresh = new Game(0);
        check(!fresh.sites.valid(fresh, Sites.WALL, 28, 36), "Sur ilk sunudan önce kapalı");
        Game g = advanced(Game.PEACEFUL, 16);
        check(!g.sites.valid(g, Sites.TOWER, 28, 36), "Kule ikinci sunudan önce kapalı");
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        int x = 0, y = 0;
        for (int yy = 35; yy < 55 && x == 0; yy++) for (int xx = 10; xx < 50 && x == 0; xx++) {
            boolean open = true;
            for (int k = 0; k < 5; k++) open &= g.sites.valid(g, Sites.WALL, xx + k, yy);
            if (open) {
                x = xx;
                y = yy;
            }
        }
        int score = g.sites.monumentScore(), marble = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        check(g.sites.buildWall(g, x, y, x + 4, y) == 5, "Beş kare sur kurulur");
        for (int k = 0; k < 3; k++) g.people.assignIdleWorkerToJob(JOB_GATHER_BASALT);
        calmRun(g, 1500);
        check(g.sites.count[Sites.WALL] == 5 && g.sites.monumentScore() == score, "Yugglar suru örer, sur anıt sayılmaz: " + g.sites.count[Sites.WALL]);
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) >= marble, "Sur mermer istemez");
        check(!Pathfinder.isHardObstacle(g.world, x, y) && !g.sites.valid(g, Sites.HOME, x, y) && g.sites.isWall(x, y), "Yugg geçer, yapı kurulmaz");
        g = reload(g);
        check(g.sites.isWall(x + 4, y) && g.sites.count[Sites.WALL] == 5, "Sur kayıtta kalır");
        check(g.sites.demolish(g, g.sites.at(x, y)) && !g.world.hasFlagAt(x, y, FLAG_RESERVED) && g.sites.at(x, y) < 0, "Yıkılan surun yeri açılır");

        // Canavar suru yıkmadan geçemez
        int b = g.siege.spawn(g, Siege.ANTALAGON), wx = x + 2;
        double d = Math.hypot(wx + .5 - 32.5, y + .5 - 31.5);
        g.siege.x[b] = (float) (wx + .5 + (wx - 32) / d * 2);
        g.siege.y[b] = (float) (y + .5 + (y - 31) / d * 2);
        calmRun(g, 60);
        check(g.siege.damageAt(g, wx, y) > 0 || g.siege.damageAt(g, wx - 1, y) > 0 || g.siege.damageAt(g, wx + 1, y) > 0, "Canavar sura vurur");
        calmRun(g, 400);
        check(g.sites.count[Sites.WALL] < 4 && g.siege.rubble > 0, "Sur yıkılıp harabe olur");

        // Kule cidayla ateş eder
        g = advanced(Game.PEACEFUL, 8);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        int t = site(g, Sites.TOWER);
        b = g.siege.spawn(g, Siege.GOLEM);
        g.siege.x[b] = g.sites.x[t] + 5;
        g.siege.y[b] = g.sites.y[t] + 5;
        int hp = g.siege.hpOf(b);
        for (int i = 0; i < 80; i++) g.siege.tick(g);
        check(g.siege.hpOf(b) == hp, "Cida yoksa kule susar");
        g.store.deposit(0, ITEM_CIDA, 3);
        for (int i = 0; i < 120; i++) {
            g.time++;
            g.siege.tick(g);
        }
        check(g.siege.hpOf(b) < hp && g.store.getTotalStoredAcrossAll(ITEM_CIDA) == 2, "Kule bir cidayla birkaç atış yapar");
    }

    private static void schedule() {
        // Normal: üçüncü sunudan sonra ordu istenir, süre durur; on askerle canavar gelir
        Game g = colony(Game.NORMAL, 8);
        for (int i = 0; i < 2; i++) g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        int patience = g.demand.patienceTicks;
        calmRun(g, 100);
        check(g.demand.patienceTicks == patience - 100 && g.siege.ticksToAttack(g) == 0, "Üçüncü sunuya kadar süre işler");
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        patience = g.demand.patienceTicks;
        calmRun(g, 3000);
        check(g.demand.patienceTicks == patience && g.siege.size == 0, "Ordu kurulana dek süre sınırsız");
        soldiers(g, 5, 5);
        calmRun(g, 40);
        check(g.siege.ticksToAttack(g) > 0 && g.siege.size == 0, "On asker olunca canavar haber verilir");
        calmRun(g, Siege.NORMAL_WARNING);
        check(g.siege.size == 1, "Süre dolunca canavar gelir");
        while (g.siege.size > 0) if (g.siege.isFallen(0)) calmRun(g, 1); else g.siege.hurt(g, 0, 99999);
        check(g.siege.ticksToAttack(g) == 0, "Zaferden sonra ara verilir");
        g.siege.onCycle(g);
        check(g.siege.ticksToAttack(g) == Siege.NORMAL_WARNING, "Sonraki sunu yeni canavar getirir");

        // Zor: süre dolunca canavar gelir
        g = colony(Game.HARD, 8);
        g.demand.patienceTicks = 5;
        calmRun(g, 20);
        check(g.siege.attacks == 0, "Zor modda kışla açılmadan canavar gelmez");
        g = colony(Game.HARD, 8);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        g.demand.patienceTicks = Game.IMPATIENCE_TICKS + 2;
        calmRun(g, 1);
        check(g.siege.ticksToAttack(g) == 0, "Uyarıdan önce haber yok");
        calmRun(g, 10);
        check(g.siege.ticksToAttack(g) > 0 && g.siege.size == 0, "Zor modda uyarıyla birlikte canavar haberi");
        calmRun(g, Game.IMPATIENCE_TICKS);
        check(g.siege.size == 1 && !g.patienceRuns(), "Zor modda süre dolunca canavar saldırır");

        g = colony(Game.PEACEFUL, 8);
        for (int i = 0; i < 4; i++) g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        soldiers(g, 6, 6);
        calmRun(g, 3000);
        check(g.siege.attacks == 0 && g.siege.ticksToAttack(g) == 0, "Barışçıl modda saldırı olmaz");
    }

    /** Geliştirici modunun kısayolları olağan kuralları kullanır. */
    private static void cheats() throws Exception {
        Game g = new Game(0, 5, Game.HARD);
        check(Cheats.skip(g, 200) == 200 && g.time == 200, "Süre atlanır");
        Cheats.stock(g, 100);
        for (byte k = 1; k <= LAST_ITEM; k++) check(k == ITEM_SLAG || g.store.getTotalStoredAcrossAll(k) >= 100, "Depo dolar: " + k);
        check(g.sites.build(g, Sites.HOME, 28, 36), "Konut şantiyesi");
        Cheats.finishBuildings(g);
        check(g.sites.count[Sites.HOME] == 1, "Şantiye biter");
        for (int lord = 0; lord < 3; lord++) {
            Game o = new Game(lord, 5, Game.NORMAL);
            for (int n = 1; n <= DivineDemand.ASCENSION; n++) {
                Cheats.finishOffering(o);
                o.tick();
                check(o.demand.level() == n && !o.gameOver, "Sunu tamamlanır: " + lord + ", " + n);
                if (o.demand.hasPendingBlessingChoice()) {
                    check(Cheats.skip(o, 50) == 0, "Lütuf seçimi süreyi durdurur");
                    o.demand.chooseBlessing(o.demand.getPendingChoice(0));
                }
            }
            int chunks = o.world.getLoadedChunkCount();
            calmRun(o, 400);
            o = reload(o);
            calmRun(o, 400);
            int asked = o.demand.sacrifices + o.demand.structureQuota;
            for (int q : o.demand.quota) asked += q;
            check(o.demand.finished() && o.demand.level() == DivineDemand.ASCENSION && asked == 0 && o.world.getLoadedChunkCount() == chunks && !o.gameOver
                    && !o.demand.hasPendingBlessingChoice() && o.siege.ticksToAttack(o) == 0, "Dokuzuncu sunudan sonra Lord bir şey istemez: " + lord);
        }
        Cheats.finishOffering(g);
        g.tick();
        while (g.demand.hasPendingBlessingChoice()) g.demand.chooseBlessing(g.demand.getPendingChoice(0));
        Cheats.addSoldiers(g, Army.GUARD, 5);
        Cheats.addSoldiers(g, Army.THROWER, 5);
        check(g.army.count(g, Army.GUARD) == 5 && g.army.count(g, Army.THROWER) == 5, "Hazır asker gelir");
        Cheats.endPatience(g);
        Cheats.skip(g, 5);
        check(g.siege.size == 1, "Süre bitince Zor modda canavar gelir");
        for (byte k = 0; k < 3; k++) Cheats.summon(g, k);
        check(g.siege.size == 4, "Canavar çağrılır");
        for (int i = 0; i < 4 && g.siege.size > 0; i++) {
            Cheats.slay(g);
            Cheats.skip(g, Siege.QUAKE_DELAY + 1);
        }
        check(g.siege.size == 0 && g.siege.victories == 1 && !g.gameOver, "Canavarlar yenilir");
        Cheats.heal(g);
        check(g.siege.altarHp == Siege.ALTAR_HP && reload(g).time == g.time, "Oyun kaydedilebilir kalır");
    }

    public static void main(String[] args) throws Exception {
        cheats();
        regions();
        siege();
        schedule();
        defenses();
        orders();
        balance();
        training();
        growth();
        difficulty();
        System.out.println("Phase9Test: " + tests + " checks passed");
    }
}
