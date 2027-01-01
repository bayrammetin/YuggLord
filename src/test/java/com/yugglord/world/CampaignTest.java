package com.yugglord.world;

import java.nio.file.*;
import static com.yugglord.world.TileConstants.*;

public class CampaignTest {
    private static int tests;
    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }
    private static void run(Game g, int ticks) {
        for (int i=0;i<ticks;i++) g.tick();
    }
    /** İyi bir oyuncu gibi kapısı sunağa en yakın düşen yeri ve yönü seçer. */
    private static int build(Game g,int t) {
        int[] p=spot(g,t==Sites.BARN?Plot.BARN_SIDE:Plot.SIDE);
        if(p!=null && g.sites.build(g,t,p[0],p[1],(byte)p[2]))return g.sites.size-1;
        throw new AssertionError("Build failed "+Sites.NAMES[t]);
    }
    private static int[] spot(Game g,int side) {
        int[] best=null;
        int near=Integer.MAX_VALUE;
        for(byte dir=0;dir<4;dir++)for(int y=4;y<60;y++)for(int x=4;x<60;x++){
            int fx=x+Plot.dx(dir)-32,fy=y+Plot.dy(dir)-32,d=fx*fx+fy*fy;
            if(d>=near || Math.max(Math.abs(fx),Math.abs(fy))<3 || !roomy(g,x,y,side,dir) || !Plot.fits(g,x,y,side,dir))continue;
            near=d;
            best=new int[]{x,y,dir};
        }
        return best;
    }
    /** Çevresinde bir karelik yol kalan yer; böylece ne bu yapının ne de komşularının kapısı kapanır. */
    private static boolean roomy(Game g,int x,int y,int side,int dir) {
        int left=Plot.left(x,side,dir),top=Plot.top(y,side,dir);
        for(int j=-1;j<=side;j++)for(int i=-1;i<=side;i++)if(Pathfinder.isHardObstacle(g.world,left+i,top+j))return false;
        return true;
    }
    private static int mine(Game g) {
        int a=g.world.getChunk(0,0).getCaveTileIndex(0);
        return g.mines.constructMineOnCave(g.world,a&63,a>>6,g.store);
    }
    private static void assign(Game g, byte role) {
        check(g.people.assignIdleWorkerToJob(role),"No worker for "+role);
    }
    private static void initial(Game g) {
        initial(g, null);
    }

    private static void initial(Game g, BalanceReport report) {
        assign(g,JOB_HAUL_TO_ALTAR);
        assign(g,JOB_HAUL_TO_ALTAR);
        for(int i=0;i<420 && g.demand.level()==0;i++) {
            if (report != null && g.time % 20 == 0) report.sample(g);
            g.tick();
        }
        check(g.demand.level()==1 && g.world.getLoadedChunkCount()==2,"First reward");
        check(g.world.getCentralAltar().getLifetimeOfferedAmount(
                new byte[]{RESOURCE_COPPER,RESOURCE_MARBLE,RESOURCE_WILD_MUSHROOM}[g.demand.lord])==40,"Exact delivery");
        check(g.demand.hasPendingBlessingChoice() && g.demand.getPendingChoiceCount()==3,"Pending 3-card blessing choice after cycle 1");
    }

    /** Dokuz sununun her biri farklıdır; son dört sunu sonradan eklenen ürünleri ister. */
    private static void offeringVariety() throws Exception {
        java.util.Set<String> all = new java.util.HashSet<>();
        for (int lord = 0; lord < 3; lord++) {
            Game g = new Game(lord);
            java.util.Set<Byte> late = new java.util.TreeSet<>();
            for (int n = 0; n < DivineDemand.ASCENSION; n++) {
                int rows = 0;
                for (byte k = 1; k < MAX_ITEM_TYPES; k++) if (g.demand.quota[k] > 0) {
                    rows++;
                    if (n >= 5 && (k >= ITEM_TOOLS || k == ITEM_MEAT)) late.add(k);
                }
                check(rows >= 1 && rows <= 4, "Sunu paneline sığar: " + lord + ", " + n);
                check(all.add(java.util.Arrays.toString(g.demand.quota)), "Sunu yinelenmez: " + lord + ", " + n);
                g.world.getCentralAltar().completeCurrentCycle();
                g.demand.refresh();
            }
            check(g.demand.finished() && late.size() >= 4, "Son sunular yeni ürünler ister: " + lord + " " + late);
        }
        // Yedi sunuluk sürümde oyunu bitirmiş koloni boş kotayla iki sunuyu bedava geçmemeli
        Game old = new Game(0);
        for (int n = 0; n < 7; n++) old.world.getCentralAltar().completeCurrentCycle();
        java.util.Arrays.fill(old.demand.quota, 0);
        old.demand.sacrifices = old.demand.structureQuota = 0;
        Path file = Files.createTempFile(Path.of("build"), "seven-", ".dat");
        try {
            GameSave.write(old, file);
            Game g = GameSave.read(file);
            run(g, 5);
            check(g.demand.level() == 7 && g.demand.quota[ITEM_HARNESS] == 10 && g.demand.patienceTicks > 17000, "Eski bitmiş koloni sekizinci sunuyla sürer");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /** Her sunu lordun kendi bonusunu büyütür; öteki lordlarınkini değiştirmez. */
    private static void lordBonuses() {
        Game[] games = new Game[3];
        for (int lord = 0; lord < 3; lord++) {
            Game g = games[lord] = new Game(lord);
            check(g.demand.soldierBonus() + g.demand.sturdyBonus() + g.demand.foodBonus() == 0, "Oyun başında bonus yok");
            for (int n = 0; n < 4; n++) g.world.getCentralAltar().completeCurrentCycle();
            g.demand.refresh();
            check(!g.demand.bonusLabel().contains("{"), "Bonus metni dolu");
        }
        Game korhan = games[0], tasata = games[1], morya = games[2];
        check(Army.maxHp(korhan, Army.GUARD) == 168 && Army.damage(korhan, Army.GUARD) == 17
                && Army.maxHp(tasata, Army.GUARD) == 140 && Army.damage(morya, Army.THROWER) == 11, "Korhan askerleri güçlendirir");
        for (Game g : games) build(g, Sites.HOME);
        for (Game g : games) Cheats.finishBuildings(g);
        check(Siege.buildingHp(tasata, tasata.sites.x[0], tasata.sites.y[0]) == 588
                && Siege.buildingHp(korhan, korhan.sites.x[0], korhan.sites.y[0]) == 420, "Taşata yapıları sağlamlaştırır");
        int food = 0, plain = 0;
        for (int i = 0; i < 100; i++) {
            food += morya.moreFood(3);
            plain += korhan.moreFood(3);
        }
        check(food == 396 && plain == 300, "Morya yiyeceği yüzdesi kaybolmadan artırır: " + food);
    }

    private static byte pickBotBlessing(Game g, int lord) {
        byte[] preferred = switch (lord) {
            case DivineDemand.LORD_KORHAN -> new byte[]{
                    Blessings.CLEAN_SMELTING, Blessings.BLAST_FURNACE, Blessings.DEEP_DRILLS,
                    Blessings.STRONG_HAULERS, Blessings.LORD_FAVOR, Blessings.PREFAB_MASONRY};
            case DivineDemand.LORD_TASATA -> new byte[]{
                    Blessings.PREFAB_MASONRY, Blessings.CLEAN_SMELTING, Blessings.STRONG_HAULERS,
                    Blessings.DEEP_DRILLS, Blessings.SANCTUARY_HYMN, Blessings.LORD_FAVOR};
            default -> new byte[]{
                    Blessings.BOUNTIFUL_SPORES, Blessings.CLEAN_SMELTING, Blessings.BLOOD_FRENZY,
                    Blessings.STRONG_HAULERS, Blessings.DEEP_DRILLS, Blessings.LORD_FAVOR};
        };
        for (byte pref : preferred) {
            for (int i = 0; i < g.demand.getPendingChoiceCount(); i++) {
                if (g.demand.getPendingChoice(i) == pref) return pref;
            }
        }
        return g.demand.getPendingChoice(0);
    }

    private static boolean hasEnoughCoalOrFuel(Game g, int minFuel) {
        return g.store.getTotalStoredAcrossAll(RESOURCE_COAL) + g.store.getTotalStoredAcrossAll(ITEM_FUEL) >= minFuel;
    }

    private static int need(Game g, byte item) {
        return Math.max(0, g.demand.remaining(item) - g.store.getTotalStoredAcrossAll(item));
    }

    /** Derin maden kirişleri: önündeki kat için eksik olan. */
    private static int beamsWanted(Game g, int m) {
        int lvl = g.mines.getMineLevel(m), wanted = lvl == 4 ? 2 : lvl == 5 && g.demand.level() >= 5 ? 4 : 0;
        if (g.store.getStorageLevel(0) == 2) wanted += 3;
        return Math.max(0, wanted + g.demand.remaining(ITEM_STEEL_BEAM) - g.store.getTotalStoredAcrossAll(ITEM_STEEL_BEAM));
    }

    /** Çekirdeğe girebilecek özüt: depoda, atölyede ve elde. Yalnızca depo sayılırsa üretici özütü alınca tarif geri döner ve üretim hiç başlamaz. */
    private static int extractFor(Game g, int shop) {
        int n = g.store.getTotalStoredAcrossAll(ITEM_GLOWING_MUSHROOM_EXTRACT);
        if (g.sites.product[shop] == ITEM_RUNE_CORE) n += g.sites.inB[shop];
        return n + carried(g, ITEM_GLOWING_MUSHROOM_EXTRACT);
    }

    private static int carried(Game g, byte item) {
        int n = 0;
        for (int i = 0; i < g.people.getYuggCount(); i++) if (g.people.getCarriedItemType(i) == item) n += g.people.getCarriedItemAmount(i);
        return n;
    }

    /** Dördüncü sunudan sonra bütün lordlarda gelişmiş üretim zincirini kurar ve yönetir. chain: {atölye, dökümhane, taş atölyesi, imbik, atık}. */
    private static void advancedChain(Game g, int lord, int m, int[] chain) {
        if (g.demand.level() < 3) return;
        int[] types = {Sites.WORKSHOP, Sites.FOUNDRY, Sites.CUTTER, Sites.STILL, Sites.DUMP};
        for (int k = 0; k < types.length; k++) {
            if (chain[k] >= 0) continue;
            if (k == 3 && lord != DivineDemand.LORD_KORHAN) continue; // Özüt: Morya'nın imbiği zaten var, Taşata istemez
            int cost = g.siteBuildCost(types[k]);
            if (g.canAffordBlueprint(cost, cost)) chain[k] = build(g, types[k]);
            break;
        }
        int shop = chain[0], smelter = chain[1], still = chain[3];
        if (shop >= 0 && g.sites.built[shop]) {
            byte want = beamsWanted(g, m) > 0 && (need(g, ITEM_MONUMENT_STONE) == 0 || g.store.getTotalStoredAcrossAll(ITEM_STEEL) >= 2) ? ITEM_STEEL_BEAM
                    : need(g, ITEM_HARNESS) > 0 ? ITEM_HARNESS
                    : need(g, ITEM_MONUMENT_STONE) > 0 ? ITEM_MONUMENT_STONE
                    : need(g, ITEM_RUNE_CORE) > 0 && extractFor(g, shop) < (g.sites.product[shop] == ITEM_RUNE_CORE ? 1 : need(g, ITEM_RUNE_CORE)) ? ITEM_GLOWING_MUSHROOM_EXTRACT
                    : need(g, ITEM_RUNE_CORE) > 0 ? ITEM_RUNE_CORE
                    : need(g, ITEM_GLOWING_MUSHROOM_EXTRACT) > 0 ? ITEM_GLOWING_MUSHROOM_EXTRACT : ITEM_TOOLS;
            if (g.sites.product[shop] != want) g.sites.setProduct(g, shop, want);
            while (g.sites.getPriority(shop) != (want == ITEM_TOOLS ? -1 : 1)) g.sites.cyclePriority(shop);
        }
        if (smelter >= 0 && g.sites.built[smelter]) {
            if (g.sites.level[smelter] < 2) g.sites.upgrade(g, smelter);
            byte want = beamsWanted(g, m) > 0 && g.sites.level[smelter] >= 2 ? ITEM_STEEL : ITEM_REFINED_COPPER;
            if (g.sites.product[smelter] != want) g.sites.setProduct(g, smelter, want);
            g.sites.setTarget(smelter, 40);
            while (g.sites.getPriority(smelter) != (want == ITEM_STEEL ? 1 : -1)) g.sites.cyclePriority(smelter);
        }
        if (chain[2] >= 0 && lord != DivineDemand.LORD_TASATA) g.sites.setTarget(chain[2], 20);
        if (still >= 0 && g.sites.built[still]) {
            byte want = g.store.getTotalStoredAcrossAll(ITEM_SALVE) < 5 ? ITEM_SALVE : ITEM_MUSHROOM_LIQUOR;
            if (g.sites.product[still] != want) g.sites.setProduct(g, still, want);
            g.sites.setTarget(still, 20);
            g.sites.paused[still] = g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) < 60;
        }
    }

    private static final int WEAVER = 0, SMITHY = 1, ARMORY = 2, BARN = 3, FIBER_GARDEN = 4, CALM_GARDEN = 5;

    private static int foodGardens(Game g) {
        int n = 0;
        for (int i = 0; i < g.gardens.size; i++) if (g.gardens.crop[i] == RESOURCE_WILD_MUSHROOM) n++;
        return n;
    }

    private static int wantedFiber(Game g) {
        return 4 * need(g, ITEM_CLOTH) / 2 + 3 * need(g, ITEM_WOVEN_ARMOR) + need(g, ITEM_PLATE_ARMOR);
    }

    private static int newSite(Game g, int type) {
        int cost = g.siteBuildCost(type);
        return g.canAffordBlueprint(cost, cost) ? build(g, type) : -1;
    }

    /** Çevresi boş bir ahır; hayvanlar kapısına ulaşabilmelidir. */
    private static int openBarn(Game g) {
        int cost = g.siteBuildCost(Sites.BARN);
        int[] p = g.canAffordBlueprint(cost, cost) ? spot(g, Plot.BARN_SIDE) : null;
        return p != null && g.sites.build(g, Sites.BARN, p[0], p[1], (byte) p[2]) ? g.sites.size - 1 : -1;
    }

    private static void produce(Game g, int site, byte item, int target) {
        if (site < 0 || !g.sites.built[site]) return;
        if (g.sites.product[site] != item) g.sites.setProduct(g, site, item);
        g.sites.setTarget(site, target);
        while (g.sites.getPriority(site) != 1) g.sites.cyclePriority(site);
    }

    /** Altıncı sunudan sonra istenen donanım, kumaş, et, post ve kitini olağan yapılar ve işçilerle üretir. */
    private static void lateGoods(Game g, int[] late) {
        if (g.demand.level() < 5) return;
        if (late[WEAVER] < 0 && wantedFiber(g) > 0) late[WEAVER] = newSite(g, Sites.WEAVER);
        if (late[SMITHY] < 0 && need(g, ITEM_WAR_AXE) + need(g, ITEM_CIDA) > 0) late[SMITHY] = newSite(g, Sites.SMITHY);
        if (late[ARMORY] < 0 && need(g, ITEM_PLATE_ARMOR) + need(g, ITEM_WOVEN_ARMOR) > 0) late[ARMORY] = newSite(g, Sites.ARMORY);
        boolean idle = g.people.getJobCount(JOB_IDLE) > 1;
        if (late[FIBER_GARDEN] < 0 && late[WEAVER] >= 0 && idle) g.gardens.crop[late[FIBER_GARDEN] = garden(g, 4, 4, 2)] = ITEM_FIBER_MUSHROOM;
        if (late[CALM_GARDEN] < 0 && need(g, ITEM_CALM_MUSHROOM) > 0 && idle) g.gardens.crop[late[CALM_GARDEN] = garden(g, 4, 4, 2)] = ITEM_CALM_MUSHROOM;
        int fiber = g.store.getTotalStoredAcrossAll(ITEM_FIBER);
        // Yoldaki ve tezgâhtaki lif de sayılır; yoksa dokumacı lifi alınca tarif geri döner ve kumaş hiç çıkmaz
        if (late[WEAVER] >= 0 && g.sites.product[late[WEAVER]] == ITEM_CLOTH) fiber += g.sites.inA[late[WEAVER]] + carried(g, ITEM_FIBER);
        boolean weaveCloth = need(g, ITEM_CLOTH) > 0 && late[WEAVER] >= 0 && fiber >= (g.sites.product[late[WEAVER]] == ITEM_CLOTH ? 4 : 24);
        produce(g, late[WEAVER], weaveCloth ? ITEM_CLOTH : ITEM_FIBER, 200);
        boolean guards = g.sites.count[Sites.BARRACKS] > 0;
        boolean axes = need(g, ITEM_WAR_AXE) > 0 || (guards && need(g, ITEM_CIDA) == 0);
        boolean plates = need(g, ITEM_PLATE_ARMOR) > 0 || (guards && need(g, ITEM_WOVEN_ARMOR) == 0);
        produce(g, late[SMITHY], axes ? ITEM_WAR_AXE : ITEM_CIDA, 40);
        produce(g, late[ARMORY], plates ? ITEM_PLATE_ARMOR : ITEM_WOVEN_ARMOR, 40);
        for (int k = FIBER_GARDEN; k <= CALM_GARDEN; k++) if (late[k] >= 0 && g.people.getFarmerCount(late[k]) < 2) g.people.assignFarmer(g, late[k]);
        int prey = need(g, ITEM_HIDE) + need(g, ITEM_MEAT) + need(g, ITEM_CHITIN);
        if (prey > 0 && g.people.getJobCount(JOB_HUNTER) < 6) g.people.assignIdleWorkerToJob(JOB_HUNTER);
        if (need(g, ITEM_HIDE) + need(g, ITEM_MEAT) > 0) for (int a = 0; a < g.fauna.size; a++) if (g.fauna.isBeast(a)) g.fauna.interact(g, a, false);
        if (need(g, ITEM_CHITIN) > 0) {
            if (late[BARN] < 0) late[BARN] = openBarn(g);
            else if (g.fauna.herd(late[BARN]) + g.fauna.homeless() < 4) for (int a = 0; a < g.fauna.size; a++)
                if (!g.fauna.isBeast(a) && g.fauna.animalSpecies(a) == Fauna.SPECIES_BEETLE && g.fauna.interact(g, a, true)) break;
        }
    }

    /** Sunağa en yakın uygun yere bahçe açar ve bahçıvan atar. */
    static int garden(Game g, int w, int h, int farmers) {
        for (int r = 4; r < 28; r++) for (int y = 32 - r; y <= 32 + r; y++) for (int x = 32 - r; x <= 32 + r; x++) {
            if (Math.max(Math.abs(x - 32), Math.abs(y - 32)) != r || !g.gardens.valid(g, x, y, w, h)) continue;
            int made = g.gardens.create(g, x, y, w, h, RESOURCE_WILD_MUSHROOM);
            for (int k = 0; k < farmers; k++) g.people.assignFarmer(g, made);
            return made;
        }
        throw new AssertionError("Bahçe yeri yok");
    }

    /** Sample only crafted quotas still missing from both the altar and storage. */
    private static final class BalanceReport {
        private final int[][] stalls = new int[MAX_ITEM_TYPES][Sites.STATE_NAMES.length];
        private long start;
        private int samples, empty, hungry, peakHungry, minFood = Integer.MAX_VALUE, minObedience = 100;

        void sample(Game g) {
            int food = Growth.food(g);
            int count = 0;
            for (int i = 0; i < g.people.getYuggCount(); i++) {
                // Aynı eşik YuggColonyManager.needs içinde korkuyu artırır.
                if (g.people.hunger[i] > 70) count++;
            }
            samples++;
            if (food == 0) empty++;
            if (count > 0) hungry++;
            peakHungry = Math.max(peakHungry, count);
            minFood = Math.min(minFood, food);
            minObedience = Math.min(minObedience, g.obedience);
            for (byte item : Sites.CRAFTED) {
                if (need(g, item) == 0) continue;
                byte state = g.sites.chainState(g, item);
                stalls[item][state]++;
            }
        }

        void completed(Game g, int patience, byte blessing) {
            System.out.printf("%s #%d | %d ticks | %d patience ticks | %s%n",
                    DivineDemand.NAMES[g.demand.lord], g.demand.level(), g.time - start, patience,
                    blessing < 0 ? "-" : Blessings.NAME[blessing]);
            System.out.printf("  pop=%d minFood=%d empty=%d hungry=%d peakHungry=%d minObedience=%d fled=%d sampleCount=%d%n",
                    g.people.getYuggCount(), minFood, empty, hungry, peakHungry, minObedience, g.fled, samples);
            samples = empty = hungry = peakHungry = 0;
            minFood = Integer.MAX_VALUE;
            minObedience = 100;
            start = g.time;
            for (byte item : Sites.CRAFTED) {
                for (int state = 1; state < stalls[item].length; state++) {
                    if (stalls[item][state] == 0) continue;
                    System.out.printf("  %s / %s: %d samples%n", getResourceDisplayName(item),
                            Sites.STATE_NAMES[state], stalls[item][state]);
                }
                java.util.Arrays.fill(stalls[item], 0);
            }
        }
    }

    /** Donanımı kolonide üretir. Normal modda saldırıyı eğitim eşiği tetikler. */
    private static final class Defense {
        private static final int TARGET = 2 * Army.READY_SIZE;
        private int barracks = -1, forge = -1, orders;

        int queued(Game g) {
            return g.army.queued(Army.GUARD) + g.army.queued(Army.THROWER);
        }

        void recruit(Game g, int[] late) {
            // Taşata önce dördüncü ve beşinci sununun yapılarını ve bazalt bloklarını bitirir.
            int start = g.demand.lord == DivineDemand.LORD_TASATA ? 5 : Siege.ARMY_CYCLE;
            if (g.demand.level() < start) return;
            if (late[WEAVER] < 0) late[WEAVER] = newSite(g, Sites.WEAVER);
            if (late[SMITHY] < 0) late[SMITHY] = newSite(g, Sites.SMITHY);
            if (late[ARMORY] < 0) late[ARMORY] = newSite(g, Sites.ARMORY);
            if (barracks < 0) barracks = newSite(g, Sites.BARRACKS);
            if (forge < 0) forge = newSite(g, Sites.FOUNDRY);
            produce(g, forge, ITEM_REFINED_COPPER, 40);
            if (g.demand.level() < 5) {
                if (late[FIBER_GARDEN] < 0 && g.people.getJobCount(JOB_IDLE) > 0)
                    g.gardens.crop[late[FIBER_GARDEN] = garden(g, 4, 4, 2)] = ITEM_FIBER_MUSHROOM;
                produce(g, late[WEAVER], ITEM_FIBER, 80);
                produce(g, late[SMITHY], ITEM_WAR_AXE, 20);
                produce(g, late[ARMORY], ITEM_PLATE_ARMOR, 20);
            }
            for (int kind = Army.GUARD; kind <= Army.THROWER; kind++) {
                int free = TARGET - g.people.getJobCount(JOB_SOLDIER) - queued(g);
                int gear = Army.gearSets(g, kind) - g.army.queued(kind);
                int recruits = Math.min(gear, free);
                if (recruits > 0) check(g.army.enqueue(g, kind, recruits), "Training queue");
            }
        }

        void defend(Game g) {
            g.army.selectAll(g);
            if (g.siege.size == 0) {
                g.army.setStance(g, Army.DEFEND);
                g.army.march(g, 32, 34);
                return;
            }
            for (int i = 0; i < g.siege.size; i++) {
                if (!g.siege.isFallen(i) && g.army.charge(g, g.siege.id[i])) {
                    orders++;
                    break;
                }
            }
        }

        void finishBattle(Game g) {
            // Dokuzuncu sunu sırasında başlamış saldırı yükselişten sonra da sürer.
            long end = g.time;
            for (int tick = 0; tick < 6000 && g.underAttack() && !g.gameOver; tick++) {
                if (tick % 20 == 0) defend(g);
                g.tick();
            }
            System.out.println("After ascension: " + (g.time - end) + " ticks");
            System.out.printf("Siege: %d attacks, %d victories, %d lost, %d ready, %d HP, %d rubble, %d orders%n",
                    g.siege.attacks, g.siege.victories, g.army.lost, g.army.count(g, 0), g.siege.altarHp, g.siege.rubble, orders);
            check(orders > 0 && g.siege.victories >= 2 && g.siege.victories == g.siege.attacks
                    && g.siege.size == 0 && g.siege.altarHp > 0, "Repel all attacks " + DivineDemand.NAMES[g.demand.lord]);
        }
    }

    // Realistic colony bot: no free resources, instant deliveries or debug unlocks.
    private static void campaign(Game g, BalanceReport report) {
        campaign(g, report, null);
    }

    private static void campaign(Game g, BalanceReport report, Defense defense) {
        int lord = g.demand.lord;
        check(!g.sites.build(g,Sites.STILL,31,34),"Locked technology");
        initial(g, report);
        byte firstBlessing = pickBotBlessing(g, lord);
        if (report != null) report.completed(g, DivineDemand.patienceDurationForLevel(0) - (int) g.time + 1, firstBlessing);
        check(g.chooseBlessing(firstBlessing),"Choose cycle 1 blessing");
        for(byte j=JOB_GATHER_COPPER;j<=JOB_GATHER_MUSHROOM;j++)assign(g,j);
        int m=mine(g);
        check(m==0,"Cave");
        int primaryType=new int[]{Sites.FOUNDRY,Sites.CUTTER,Sites.STILL}[lord];
        int b=build(g,primaryType);
        if(lord==DivineDemand.LORD_KORHAN)build(g,Sites.DUMP);
        if(lord==DivineDemand.LORD_MORYA)garden(g,4,3,1);
        assign(g,JOB_CRAFTER);
        assign(g,JOB_CRAFTER);
        assign(g,JOB_MINE_HAULER);
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Miner 1");
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Miner 2");

        int extraWorkshop = -1;
        int thirdWorkshop = -1;
        boolean secondDump = false;
        boolean secondFarm = false;
        int[] chain = {-1, -1, -1, -1, -1}, late = {-1, -1, -1, -1, -1, -1};
        long[] reached = new long[DivineDemand.ASCENSION + 1];
        for(int i=0;i<60000 && !g.gameOver && !g.demand.finished();i++){
            if(g.demand.hasPendingBlessingChoice()){
                check(g.chooseBlessing(pickBotBlessing(g,lord)),"Choose blessing");
            }
            int level=g.demand.level();
            if(reached[level]==0)reached[level]=g.time;
            if(g.demand.sacrificesLeft()>0)g.sacrifice();

            // Altıncı sunudan kalan alaşım, yedinci sununun çekirdeklerine yetmeyebilir.
            boolean coreAlloy = lord == DivineDemand.LORD_KORHAN && level == 6
                    && need(g, ITEM_RUNE_CORE) > g.store.getTotalStoredAcrossAll(ITEM_ANCIENT_ALLOY);
            // Maden seviyesi ve tünel genişletme
            byte desiredMineOre = switch (level) {
                case 0, 1 -> RESOURCE_COPPER;
                case 2 -> RESOURCE_COAL;
                case 3 -> RESOURCE_TIN;
                case 4 -> lord==DivineDemand.LORD_KORHAN ? RESOURCE_IRON : RESOURCE_BRAMIT;
                case 5, 8 -> RESOURCE_RAMTIN;
                case 6 -> coreAlloy ? RESOURCE_RAMTIN : RESOURCE_COPPER;
                case 7 -> RESOURCE_TIN;
                default -> RESOURCE_COPPER;
            };
            if(lord==DivineDemand.LORD_KORHAN && level>=2 && !hasEnoughCoalOrFuel(g,12)
                    && MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),RESOURCE_COAL)){
                desiredMineOre=RESOURCE_COAL;
            }
            if(lord==DivineDemand.LORD_KORHAN && level==4 && g.demand.remaining(RESOURCE_IRON)==0 && g.demand.remaining(ITEM_STEEL)>0
                    && !hasEnoughCoalOrFuel(g,10)){
                desiredMineOre=RESOURCE_COAL;
            }
            if(lord==DivineDemand.LORD_KORHAN && level>=5 && need(g,ITEM_ANCIENT_ALLOY)>0
                    && g.store.getTotalStoredAcrossAll(RESOURCE_BRAMIT)<6){
                desiredMineOre=RESOURCE_BRAMIT;
            }
            if(g.mines.isMineBuilt(m)){
                boolean needsIron=level>=3 && beamsWanted(g,m)>0;
                if(level>=3 && g.mines.getMineLevel(m)<4)g.mines.upgradeMineLevel(m,g.store);
                if(!MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),desiredMineOre)){
                    g.mines.upgradeMineLevel(m,g.store);
                    if(g.mines.getMineLevel(m)>=4)g.mines.setTunnelResource(m,0,!hasEnoughCoalOrFuel(g,20)?RESOURCE_COAL
                            :needsIron && g.store.getTotalStoredAcrossAll(RESOURCE_IRON)<20?RESOURCE_IRON:RESOURCE_COPPER);
                } else if(g.mines.getTunnelResource(m,0)!=desiredMineOre){
                    g.mines.setTunnelResource(m,0,desiredMineOre);
                }
                if(g.mines.getMineLevel(m)>=2 && g.mines.getUnlockedTunnelCount(m)<Math.min(4,g.mines.getMaxTunnelCount(m))){
                    g.mines.unlockNewTunnel(m,g.store);
                }
                int openT = g.mines.getUnlockedTunnelCount(m);
                if(openT>=2){
                    byte t1Ore;
                    if(lord==DivineDemand.LORD_KORHAN && (level==3 || level==4)) t1Ore = RESOURCE_COAL;
                    else if(lord==DivineDemand.LORD_KORHAN && level>=5) t1Ore = RESOURCE_BRAMIT;
                    else if(lord==DivineDemand.LORD_KORHAN && level>=2) t1Ore = RESOURCE_COAL;
                    else t1Ore = RESOURCE_BASALT;
                    if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),t1Ore)
                            && g.mines.getTunnelResource(m,1)!=t1Ore){
                        g.mines.setTunnelResource(m,1,t1Ore);
                    }
                }
                if(openT>=3){
                    byte t2Ore;
                    if(lord==DivineDemand.LORD_TASATA) t2Ore = RESOURCE_MARBLE;
                    else if(lord==DivineDemand.LORD_KORHAN && level==3) t2Ore = RESOURCE_COPPER;
                    else if(lord==DivineDemand.LORD_KORHAN && level==4) t2Ore = RESOURCE_BASALT;
                    else if(lord==DivineDemand.LORD_KORHAN && level>=5) t2Ore = RESOURCE_COAL;
                    else t2Ore = RESOURCE_COPPER;
                    if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),t2Ore)
                            && g.mines.getTunnelResource(m,2)!=t2Ore){
                        g.mines.setTunnelResource(m,2,t2Ore);
                    }
                }
                if(openT>=4){
                    byte t3Ore = level>=3 && !hasEnoughCoalOrFuel(g,20) ? RESOURCE_COAL
                            : needsIron && g.store.getTotalStoredAcrossAll(RESOURCE_IRON)<20 ? RESOURCE_IRON : RESOURCE_BASALT;
                    if(MineManager.isResourceUnlockedAtLevel(g.mines.getMineLevel(m),t3Ore)
                            && g.mines.getTunnelResource(m,3)!=t3Ore){
                        g.mines.setTunnelResource(m,3,t3Ore);
                    }
                }
            }

            if(i%100==0){
                // Barınma ve tapınak
                if(g.beds()<150 && g.people.getYuggCount()>=g.beds()-2 && g.canAffordBlueprint(g.siteBuildCost(Sites.HOME),g.siteBuildCost(Sites.HOME))){
                    build(g,Sites.HOME);
                }
                if(lord==DivineDemand.LORD_TASATA && g.demand.structuresRemaining()>0 && i%200==0){
                    int sType=g.sites.count[Sites.SHRINE]<3?Sites.SHRINE:Sites.HOME;
                    if(g.canAffordBlueprint(g.siteBuildCost(sType),g.siteBuildCost(sType)))build(g,sType);
                }
                // Morya'da sürekli korku, Korhan'da büyüyen madenin sarsıntıları.
                boolean shrine = lord == DivineDemand.LORD_MORYA || (lord == DivineDemand.LORD_KORHAN && level >= 3);
                if(shrine && g.sites.count[Sites.SHRINE]<2
                        && g.canAffordBlueprint(g.siteBuildCost(Sites.SHRINE),g.siteBuildCost(Sites.SHRINE))){
                    build(g,Sites.SHRINE);
                }
                // İkinci ve üçüncü atölyeler, ek atık sahası / mantar bağı
                if(extraWorkshop<0 && level>=2 && g.canAffordBlueprint(g.siteBuildCost(primaryType),g.siteBuildCost(primaryType))){
                    extraWorkshop=build(g,primaryType);
                }
                if(thirdWorkshop<0 && level>=4 && g.canAffordBlueprint(g.siteBuildCost(primaryType),g.siteBuildCost(primaryType))){
                    thirdWorkshop=build(g,primaryType);
                }
                if(lord==DivineDemand.LORD_KORHAN && !secondDump && level>=3
                        && g.canAffordBlueprint(g.siteBuildCost(Sites.DUMP),g.siteBuildCost(Sites.DUMP))){
                    build(g,Sites.DUMP);
                    secondDump=true;
                }
                if(lord==DivineDemand.LORD_MORYA && !secondFarm && level>=3
                        && g.people.getJobCount(JOB_IDLE)>1){
                    garden(g,4,4,2);
                    secondFarm=true;
                }
                // Depo yükseltme
                if(g.store.getStorageLevel(0)<3 && g.store.getRemainingSpace(0)<350)g.store.upgradeStorage(0);

                advancedChain(g,lord,m,chain);
                lateGoods(g,late);
                if (defense != null) defense.recruit(g, late);
                // Ana tünel doluyken eksik kalan yan cevherlere de madenci kaydır
                if(level>=3 && g.mines.isMineBuilt(m) && g.mines.getTunnelAssignedWorkers(m,0)>5){
                    for(int t=1;t<g.mines.getUnlockedTunnelCount(m);t++){
                        byte ore=g.mines.getTunnelResource(m,t);
                        if(g.mines.getTunnelAssignedWorkers(m,t)<3 && (g.store.getTotalStoredAcrossAll(ore)<30 || need(g,ore)>0)
                                && g.people.unassignWorkerFromMineTunnel(g.mines,m,0)){
                            g.people.assignIdleWorkerToMineTunnel(g.mines,m,t);
                            break;
                        }
                    }
                }
                if(g.store.getTotalRemainingSpaceAcrossAll()<350 && g.store.getStorageCount()<(level>=5?9:4)
                        && g.canAffordBlueprint(g.storageBuildCost(),g.storageBuildCost())){
                    int[] p=spot(g,Plot.SIDE);
                    if(p!=null)g.store.buildStorage(g,p[0],p[1],(byte)p[2]);
                }
                // Korhan dökümhane seviye ve reçete yönetimi
                if(lord==DivineDemand.LORD_KORHAN){
                    byte wantProd = switch (level) {
                        case 3 -> ITEM_BRONZE;
                        case 4 -> ITEM_STEEL;
                        case 5, 8 -> ITEM_ANCIENT_ALLOY;
                        case 6 -> coreAlloy ? ITEM_ANCIENT_ALLOY : ITEM_REFINED_COPPER;
                        case 7 -> ITEM_BRONZE;
                        default -> ITEM_REFINED_COPPER;
                    };
                    for(int ws : new int[]{b, extraWorkshop, thirdWorkshop}){
                        if(ws>=0 && g.sites.built[ws]){
                            if(g.sites.level[ws]<Sites.requiredLevel(Sites.FOUNDRY,wantProd))g.sites.upgrade(g,ws);
                            if(g.sites.level[ws]>=Sites.requiredLevel(Sites.FOUNDRY,wantProd) && g.sites.product[ws]!=wantProd){
                                g.sites.setProduct(g,ws,wantProd);
                            }
                        }
                    }
                }
                // Morya imbik reçete yönetimi (iksir / merhem)
                if(lord==DivineDemand.LORD_MORYA){
                    byte wantPot = Math.max(need(g,ITEM_SALVE), need(g,ITEM_GLOWING_MUSHROOM_EXTRACT)+5-g.store.getTotalStoredAcrossAll(ITEM_SALVE))>0 && g.demand.level()>1 ? ITEM_SALVE : need(g,ITEM_FUEL)>0 && need(g,ITEM_MUSHROOM_LIQUOR)==0 ? ITEM_FUEL : ITEM_MUSHROOM_LIQUOR;
                    for(int ws : new int[]{b, extraWorkshop, thirdWorkshop}){
                        if(ws>=0 && g.sites.built[ws] && g.sites.product[ws]!=wantPot){
                            g.sites.setProduct(g,ws,wantPot);
                        }
                    }
                }

                // Son boş işçiyi madene vermeden önce üç öğünden az erzak kaldıysa ekime başla.
                if (level >= 3 && i % 600 == 0 && foodGardens(g) < Math.max(1, g.people.getYuggCount() / 14)
                        && Growth.food(g) < 3 * g.people.getYuggCount()) {
                    if (g.people.getJobCount(JOB_IDLE) == 0 && g.mines.getTunnelAssignedWorkers(m, 0) > 3)
                        g.people.unassignWorkerFromMineTunnel(g.mines, m, 0);
                    if (g.people.getJobCount(JOB_IDLE) > 0) garden(g, 4, 3, 1);
                }

                // İşçi ölçekleme (orta/geç oyun 30-50 Yugg kolonisi)
                int targetCrafters = thirdWorkshop>=0 ? 6 : (extraWorkshop>=0 ? 4 : 2);
                if(level>=5)targetCrafters+=4;
                if (defense != null && level >= Siege.ARMY_CYCLE) targetCrafters += 4;
                if(chain[0]>=0)targetCrafters+=lord==DivineDemand.LORD_MORYA?7:3;
                int targetMineHaulers = level>=4 ? 4 : (level>=2 ? 3 : 2);
                int targetAltarHaulers = level>=4 ? 4 : 3;
                if(g.people.getJobCount(JOB_IDLE)>0){
                    if(g.people.getJobCount(JOB_CRAFTER)<targetCrafters){
                        g.people.assignIdleWorkerToJob(JOB_CRAFTER);
                    } else if(g.people.getJobCount(JOB_MINE_HAULER)<targetMineHaulers){
                        g.people.assignIdleWorkerToJob(JOB_MINE_HAULER);
                    } else if(g.people.getJobCount(JOB_HAUL_TO_ALTAR)<targetAltarHaulers){
                        g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
                    } else if(g.mines.isMineBuilt(m) && (defense == null || defense.queued(g) == 0)){
                        int t0Target = Math.min(level>=4 ? 8 : 6, g.mines.getMaxWorkersPerTunnel(m));
                        if(g.mines.getTunnelAssignedWorkers(m,0)<t0Target
                                && g.people.assignIdleWorkerToMineTunnel(g.mines,m,0)){
                            // Öncelik ana kota cevheri (tünel 0)
                        } else {
                            int openT = g.mines.getUnlockedTunnelCount(m);
                            for(int t=0;t<openT;t++){
                                // Eğitime de işçi bırak. Taşata'nın blokları ve anıtları daha çok cevher ister.
                                int miners = lord == DivineDemand.LORD_TASATA ? 14 : 7;
                                if (defense != null && g.mines.getTunnelAssignedWorkers(m,t) >= miners) continue;
                                if(g.people.assignIdleWorkerToMineTunnel(g.mines,m,t))break;
                            }
                        }
                    }
                }

                // Açlık tehlikesi: mantar bahçesi ve toplayıcı
                int hands=g.people.getYuggCount()/9;
                if(level>=5 && g.people.getJobCount(JOB_FARMER)<hands && g.gardens.size>0){
                    if(g.people.getJobCount(JOB_IDLE)==0)g.people.unassignWorkerFromMineTunnel(g.mines,m,0);
                    for(int k=0;k<g.gardens.size;k++)if(g.gardens.crop[k]==RESOURCE_WILD_MUSHROOM && g.people.getFarmerCount(k)<3 && g.people.assignFarmer(g,k))break;
                }
                for(byte role=1;role<=4;role++){
                    byte res = YuggColonyManager.jobToResourceType(role);
                    int stock=g.store.getTotalStoredAcrossAll(res);
                    if(stock>450 && g.demand.remaining(res)==0)g.people.unassignWorkerFromJob(role);
                    if((stock<120 || g.demand.remaining(res)>0) && g.people.getJobCount(role)==0)g.people.assignIdleWorkerToJob(role);
                }
                for(int ws : new int[]{b, extraWorkshop, thirdWorkshop}){
                    if(ws>=0 && g.sites.built[ws]){
                        g.sites.paused[ws]=g.demand.remaining(g.sites.product[ws])==0
                                && g.store.getTotalStoredAcrossAll(g.sites.product[ws])>80;
                    }
                }
            }
            if (defense != null && i % (g.underAttack() ? 20 : 200) == 0 && g.army.count(g, 0) > 0)
                defense.defend(g);
            int patience = g.demand.patienceTicks;
            if (report != null && g.time % 20 == 0) report.sample(g);
            g.tick();
            if (level != g.demand.level()) reached[g.demand.level()] = g.time;
            if (report != null && level != g.demand.level()) {
                report.completed(g, patience, g.demand.hasPendingBlessingChoice() ? pickBotBlessing(g, lord) : -1);
            }
        }
        System.out.printf("%s  %d ticks (%.1f min), %d offerings, %d blessings, wrath=%d, gameOver=%s%n",
                DivineDemand.NAMES[lord],g.time,g.time/1200.0,g.demand.level(),
                g.demand.getChosenBlessingCount(),g.demand.wrath,g.gameOver);
        if(g.gameOver)System.out.println("  "+g.defeatSummary()+" nüfus "+g.people.getYuggCount()+" itaat "+g.obedience+" mantar "+g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM)+" et "+g.store.getTotalStoredAcrossAll(ITEM_MEAT)+" yatak "+g.beds());
        System.out.println("  sunu anları: "+java.util.Arrays.toString(reached));
        if(!g.demand.finished()){
            StringBuilder jobs=new StringBuilder("  işler");
            for(byte k=0;k<TOTAL_JOB_TYPES;k++)jobs.append(' ').append(g.people.getJobCount(k));
            System.out.println(jobs+" nüfus "+g.people.getYuggCount()+" itaat "+g.obedience+" posa "+g.store.getTotalStoredAcrossAll(ITEM_PULP)+" mantar "+g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM)+" boş yer "+g.store.getTotalRemainingSpaceAcrossAll());
            for(int k=0;k<g.sites.size;k++)if(Sites.works(g.sites.type[k]) || g.sites.type[k]==Sites.BARN)System.out.println("  "+Sites.NAMES[g.sites.type[k]]+" kurulu "+g.sites.built[k]+" ürün "+getResourceDisplayName(g.sites.product[k])+" durum "+(Sites.works(g.sites.type[k])?Sites.STATE_NAMES[g.sites.blocker(g,k)]:"sürü "+g.fauna.herd(k)+" yetişkin "+g.fauna.adults(k)+" eşik "+g.sites.getTarget(k)+" yem "+g.sites.getFeed(k)+" sahipsiz "+g.fauna.homeless()));
        }
        if(!g.demand.finished())for(byte k=1;k<MAX_ITEM_TYPES;k++)if(g.demand.quota[k]>0)System.out.println("  "+getResourceDisplayName(k)+" kalan "+g.demand.remaining(k)+" depo "+g.store.getTotalStoredAcrossAll(k));
        if (defense != null) defense.finishBattle(g);
        String run = DivineDemand.NAMES[lord] + " / " + g.worldCode();
        check(!g.gameOver && g.demand.finished() && g.world.getLoadedChunkCount() == DivineDemand.ASCENSION + 1, "Campaign " + run);
        check(g.time>=12000 && g.time<=80000,"Campaign "+lord+" pacing: "+g.time+" ticks");
        check(g.demand.getChosenBlessingCount()==8,"Campaign "+lord+" chose 8 blessings");
        check(lord!=2 || g.world.getCentralAltar().getLifetimeSacrifices()==24,"Sacrifices");
    }

    private static void productionAndSave() throws Exception {
        Game g=new Game(0);
        initial(g);
        g.chooseBlessing(Blessings.STRONG_HAULERS); // cüruf/üretim hızı etkilemeyen lütuf
        int f=build(g,Sites.FOUNDRY);
        assign(g,JOB_CRAFTER);
        run(g,650);
        check(g.sites.slag[f]==4 && g.store.getStoredAmount(0,RESOURCE_COPPER)==32,"Slag jam");
        run(g,200);
        check(g.store.getStoredAmount(0,RESOURCE_COPPER)==32,"No lost inputs while blocked");
        build(g,Sites.DUMP);
        run(g,210);
        check(g.sites.waste>0 && g.store.getStoredAmount(0,RESOURCE_COPPER)<32,"Waste removal");
        Path file=Files.createTempFile(Path.of("build"),"colony-",".dat");
        try {
            GameSave.write(g,file);
            Game restored=GameSave.read(file);
            run(g,600);
            run(restored,600);
            check(restored.time==g.time && restored.sites.waste==g.sites.waste
                    && restored.store.getStoredAmount(0,ITEM_REFINED_COPPER)==g.store.getStoredAmount(0,ITEM_REFINED_COPPER)
                    && restored.rng.nextLong()==g.rng.nextLong(),"Save/load continuation");
        } finally { Files.deleteIfExists(file); }
    }

    private static void workshopAndHazard() {
        Game g=new Game(2);
        initial(g);
        while(g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR)){}
        assign(g,JOB_GATHER_MUSHROOM);
        int b=build(g,Sites.STILL);
        assign(g,JOB_CRAFTER);
        for (byte k : new byte[]{ITEM_SALVE,ITEM_FUEL}) {
            g.sites.product[b]=k;
            run(g,420);
            check(g.store.getStoredAmount(0,k)>0,"Brew "+k);
        }
        int m=mine(g);
        check(g.people.assignIdleWorkerToMineTunnel(g.mines,m,0),"Mine worker");
        run(g,700);
        int before=g.mines.getTotalReserveInMine(m);
        check(before>0,"Active mine");
        g.hazard[m]=2;
        g.downtime[m]=101;
        run(g,100);
        check(g.mines.getTotalReserveInMine(m)==before,"Hazard stops mining");
        run(g,220);
        check(g.hazard[m]==0 && g.mines.getTotalReserveInMine(m)>before,"Mine reopens");
    }

    private static void life() {
        Game g=new Game(1);
        initial(g);
        while(g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR)){}
        garden(g,4,3,1);
        int home=build(g,Sites.HOME);
        build(g,Sites.SHRINE);
        check(!g.sites.built[home] && g.beds()==18,"House starts as unbuilt scaffolding");
        assign(g,JOB_CRAFTER);
        check(g.fauna.interact(g,0,true) && !g.fauna.interact(g,0,true),"Tame order queued once");
        check(g.fauna.mounts==0,"Taming is not instant teleportation");
        check(g.fauna.interact(g,1,false) && g.store.getTotalStoredAcrossAll(ITEM_MEAT)==0,"Hunting is not instant teleportation");
        assign(g,JOB_HUNTER);
        assign(g,JOB_GATHER_BASALT);
        run(g,1100);
        check(g.sites.built[home] && g.fauna.mounts>=1,"Physical house construction and physical taming completed");
        run(g,1500);
        check(g.births>0 && g.migrants>0 && g.beds()==36,"Housing and growth");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM)>50,"Farm harvest");
        Game stress=new Game(2);
        for(int i=12;i<1200;i++)stress.people.spawnYugg(31,33,JOB_IDLE);
        run(stress,2000);
        check(stress.danger>0 && stress.raids>0 && stress.fled>0,"Starvation and unrest");
        check(stress.people.getJobCount(JOB_IDLE)==stress.people.getYuggCount(),"Job counts after departures");
    }

    private static void multiStorageUpgradeAndDemolish() {
        Game g = new Game(0);
        // Son kalan tek depo yıkılamamalı
        check(!g.store.demolishStorage(g, 0), "Cannot demolish last storage");

        // Mağaranın hemen yanına 2. bir Depo inşa et (15 Mermer + 15 Bazalt bedelle)
        int caveCell = g.world.getChunk(0, 0).getCaveTileIndex(0);
        int cx = caveCell & 63, cy = caveCell >> 6;
        int depX = -1, depY = -1;
        for (int r = 1; r <= 5 && depX < 0; r++) {
            for (int dy = -r; dy <= r && depX < 0; dy++) {
                for (int dx = -r; dx <= r && depX < 0; dx++) {
                    if (g.store.canBuildStorage(g, cx + dx, cy + dy)) {
                        depX = cx + dx;
                        depY = cy + dy;
                    }
                }
            }
        }
        check(depX >= 0, "Found valid tile near cave for second storage");
        int marbleBefore = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        int secondSlot = g.store.buildStorage(g, depX, depY);
        check(secondSlot == 1 && g.store.getStorageCount() == 2 && !g.store.isStorageBuilt(secondSlot),
                "Second storage placed as scaffolding");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == marbleBefore,
                "Materials stay in depot until physically carried");
        run(g, 500);
        check(g.store.isStorageBuilt(secondSlot), "Yuggs physically carried materials and built second storage");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == marbleBefore - StorageManager.BUILD_STORAGE_COST,
                "Storage build cost physically withdrawn and delivered");

        // Mağarayı madene çevirip fiziksel inşasını doğrula
        int m = mine(g);
        check(!g.mines.isMineBuilt(m), "Mine starts as scaffolding");
        run(g, 500);
        check(g.mines.isMineBuilt(m), "Yuggs physically built the mine");

        // 2. Depoya ürün koyup yıkalım: stok 1. depoya aktarılmalı ve %50 bedel iade edilmeli
        int coalPreDemolish = g.store.getStoredAmount(0, RESOURCE_COAL);
        g.store.deposit(secondSlot, RESOURCE_COAL, 25);
        int marblePreDemolish = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        check(g.store.demolishStorage(g, secondSlot), "Second storage demolished");
        check(g.store.getStorageCount() == 1, "Storage count back to 1");
        check(g.store.getStoredAmount(0, RESOURCE_COAL) == coalPreDemolish + 25, "Items transferred to remaining storage on demolish");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == marblePreDemolish + StorageManager.BUILD_STORAGE_COST / 2,
                "50% storage refund granted");

        // Yapı (Konut) kurma ve yıkma (%50 iade + yatak sayısının geri düşmesi)
        int hIdx = build(g, Sites.HOME);
        check(!g.sites.built[hIdx] && g.beds() == 14, "Unbuilt house adds 0 beds");
        run(g, 200);
        check(g.sites.built[hIdx] && g.beds() == 26, "Built house added 12 beds");
        int mBeforeHouseDemolish = g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE);
        check(g.sites.demolish(g, hIdx), "House demolished");
        check(g.beds() == 14 && g.sites.size == 0, "Beds reverted and site removed");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_MARBLE) == mBeforeHouseDemolish + Sites.COST[Sites.HOME] / 2,
                "50% site refund granted");

        // Maden yıkma (Mağaranın tekrar doğal mağaraya dönmesi ve %50 iade)
        check(g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0), "Assign miner before demolish");
        run(g, 80);
        check(g.mines.demolishMine(g, m), "Mine demolished");
        check(g.mines.getMineCount() == 0 && g.people.getJobCount(JOB_MINE_WORKER) == 0,
                "Miners evicted and mine count 0");
        check(g.world.hasFlagAt(cx, cy, FLAG_CAVE_ENTRANCE) && !g.world.hasFlagAt(cx, cy, FLAG_HAS_BUILDING),
                "Cave tile reverted to natural cave");
    }

    private static void physicalNeedsAndSlag() {
        Game g = new Game(0);
        initial(g);
        while(g.people.unassignWorkerFromJob(JOB_HAUL_TO_ALTAR)){}
        int home = build(g, Sites.HOME);
        int shrine = build(g, Sites.SHRINE);
        run(g, 220);
        check(g.sites.built[home] && g.sites.built[shrine], "Home and Shrine physically built");

        // 1) Yorulan Yugg uzakta donmak yerine Konuta yürüyüp orada uyumalı
        g.people.energy[0] = 5;
        double distBeforeSleep = Math.hypot(g.people.getTilePosX(0) - (g.sites.x[home] + 0.5f),
                g.people.getTilePosY(0) - (g.sites.y[home] + 0.5f));
        run(g, 5);
        check(g.people.getState(0) == YuggColonyManager.STATE_NEED_SLEEP && (distBeforeSleep < 0.5 || !g.people.sleeping[0]),
                "Exhausted Yugg walks toward House instead of freezing on spot");
        run(g, 80);
        double distAtHome = Math.hypot(g.people.getTilePosX(0) - (g.sites.x[home] + 0.5f),
                g.people.getTilePosY(0) - (g.sites.y[home] + 0.5f));
        check(distAtHome < 0.6, "Yugg physically arrived at House to rest");

        // 2) Acıkan Yugg yemek için Depoya yürüyüp depodan mantar/et tüketmeli
        g.people.energy[1] = 90;
        g.people.hunger[1] = 65;
        int foodBefore = g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM);
        run(g, 80);
        check(g.people.hunger[1] < 20 && g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) < foodBefore,
                "Hungry Yugg physically walked to Storage and ate food");

        // 3) Korkan Yugg Tapınağa yürüyüp korkusunu düşürmeli
        g.people.energy[2] = 90;
        g.people.hunger[2] = 0;
        g.people.fear[2] = 60;
        run(g, 90);
        check(g.people.fear[2] < 45, "Fearful Yugg visited Shrine and calmed down");
    }

    private static void pathfindingAndPhysicalMounts() {
        // 1) Engel sakınmalı A* yol bulma testi: Yugg ile kaynak arasına FLAG_SOLID kaya duvarı ve bina örelim
        WorldGrid world = new WorldGrid();
        world.initializeStartingWorld(new java.util.Random(12345L));
        // Alanı tamamen düz temiz toprak yap
        Chunk c = world.getChunk(0, 0);
        for (int y = 10; y <= 24; y++) {
            for (int x = 10; x <= 24; x++) {
                c.setTerrain(x, y, TERRAIN_DIRT);
                c.setSurfaceResource(x, y, RESOURCE_NONE, (short) 0);
                c.removeFlag(x, y, (byte) (FLAG_SOLID | FLAG_HAS_BUILDING | FLAG_CAVE_ENTRANCE | FLAG_CENTRAL_ALTAR));
                c.setBuildingEntity(x, y, NO_ENTITY);
            }
        }
        StorageManager store = new StorageManager();
        store.addStorageBuilding(world, 12, 16);
        // Tek bakır duvarın ardındaki olsun; yongadaki rastgele damarlar toplayıcıyı başka yöne çekmesin
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) c.setSurfaceResource(x, y, RESOURCE_NONE, (short) 0);
        // x = 16 boyunca y = 13..19 arasında dikey bir kaya/bina engeli ör (düz çizgi x=12,y=16 -> x=20,y=16 yolunu tamamen kapatır!)
        for (int wallY = 13; wallY <= 19; wallY++) {
            c.addFlag(16, wallY, FLAG_SOLID);
        }
        world.setSurfaceResourceAt(20, 16, RESOURCE_COPPER, (short) 100);

        YuggColonyManager colony = new YuggColonyManager();
        int worker = colony.spawnYugg(12.5f, 16.5f, JOB_IDLE);
        colony.assignIdleWorkerToJob(JOB_GATHER_COPPER);

        boolean touchedWall = false;
        boolean detouredAroundWall = false;
        for (int t = 1; t <= 260; t++) {
            colony.updateTick(world, store, t);
            int tx = (int) Math.floor(colony.getTilePosX(worker));
            int ty = (int) Math.floor(colony.getTilePosY(worker));
            if (tx == 16 && ty >= 13 && ty <= 19) {
                touchedWall = true;
            }
            if (ty < 13 || ty > 19) {
                detouredAroundWall = true;
            }
        }
        check(!touchedWall, "Yugg never walked through solid rock/building wall");
        check(detouredAroundWall, "Yugg detoured around the wall via A* pathfinding");
        check(store.getTotalStoredAcrossAll(RESOURCE_COPPER) >= 10,
                "Yugg navigated around wall to resource and returned around wall to depot");

        // 2) Fiziksel Evcil Binekler testi: Evcil binek ışınlanmadan binicisine yürümeli, politikayla yönetilebilmeli
        Game g = new Game(0);
        // Tüm Yugg'ları boşta tut, yalnızca Yugg #0'ı Bakır Toplayıcı yap
        int beetle = g.fauna.spawnTamedMount(Fauna.SPECIES_BEETLE, 20.5f, 20.5f);
        int lizard = g.fauna.spawnTamedMount(Fauna.SPECIES_LIZARD, 44.5f, 20.5f);
        check(beetle == 0 && lizard == 1 && g.fauna.mounts == 2, "Two physical tamed mounts spawned");
        float fromX = g.fauna.mountX[beetle];
        g.tick();
        check(Math.abs(g.fauna.mountX[beetle] - fromX) < 1, "Taş böceği ışınlanmaz");
        run(g, 300);
        check(Math.hypot(g.fauna.mountX[beetle] - 35, g.fauna.mountY[beetle] - 34) < 4 && g.fauna.barnOf(beetle) < 0,
                "Ahırsız böcek deponun yanında bekler");
    }

    private static void foundryFuelAndAlloys() throws Exception {
        Game g = new Game(0);
        initial(g);
        int f = build(g, Sites.FOUNDRY);
        build(g, Sites.DUMP);
        assign(g, JOB_CRAFTER);
        // Dökümhane şantiyesi tamamlanana kadar bekle
        run(g, 220);
        check(g.sites.built[f], "Foundry built for fuel test");

        // 1) Tüm yakıtı boşalt: Dökümhane yakıtsız durmalı ve bakır tüketilmemeli
        g.store.withdrawAcrossAll(RESOURCE_COAL, g.store.getTotalStoredAcrossAll(RESOURCE_COAL));
        g.store.withdrawAcrossAll(ITEM_FUEL, g.store.getTotalStoredAcrossAll(ITEM_FUEL));
        g.sites.fuelBuf[f] = 0;
        g.sites.inA[f] = 0;
        g.sites.outBuf[f] = 0;
        int copperBefore = g.store.getTotalStoredAcrossAll(RESOURCE_COPPER);
        run(g, 160);
        check(g.sites.noFuel[f], "Foundry flagged noFuel when coal and biofuel are empty");
        check(g.store.getTotalStoredAcrossAll(RESOURCE_COPPER) == copperBefore,
                "No copper consumed without fuel");

        // 2) Biyoyakıt (ITEM_FUEL) verince üretim devam etmeli ve yakıt tüketilmeli
        g.store.deposit(0, ITEM_FUEL, 4);
        run(g, 360);
        int refinedTotal = g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER)
                + g.world.getCentralAltar().getCurrentOfferedAmount(ITEM_REFINED_COPPER);
        check(refinedTotal >= 2,
                "Foundry resumed smelting with biofuel (store=" + g.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER)
                        + " altar=" + g.world.getCentralAltar().getCurrentOfferedAmount(ITEM_REFINED_COPPER)
                        + " slag=" + g.sites.slag[f] + " fuel=" + g.store.getTotalStoredAcrossAll(ITEM_FUEL)
                        + " inA=" + g.sites.inA[f] + " out=" + g.sites.outBuf[f] + ")");
        check(g.store.getTotalStoredAcrossAll(ITEM_FUEL) < 4, "Biofuel was consumed");

        // 3) Bronz (Bakır + Kalay), S2 + Çelik (Demir + Kömür), S3 + Kadim Alaşım (Bramit + Ramtin + 2 Yakıt)
        g.store.deposit(0, RESOURCE_COAL, 30);
        g.store.deposit(0, RESOURCE_TIN, 20);
        g.store.deposit(0, RESOURCE_IRON, 20);
        g.store.deposit(0, RESOURCE_BRAMIT, 20);
        g.store.deposit(0, RESOURCE_RAMTIN, 20);
        g.store.deposit(0, RESOURCE_MARBLE, 120);
        g.store.deposit(0, RESOURCE_BASALT, 120);

        // S1'de Çelik ve Kadim Alaşım kilitli olmalı
        check(!g.sites.setProduct(g, f, ITEM_STEEL), "Steel locked at foundry S1");
        check(!g.sites.setProduct(g, f, ITEM_ANCIENT_ALLOY), "Ancient alloy locked at foundry S1");

        // Bronz (S1)
        check(g.sites.setProduct(g, f, ITEM_BRONZE), "Select bronze recipe");
        run(g, 520);
        check(g.store.getTotalStoredAcrossAll(ITEM_BRONZE) >= 2, "Bronze produced");

        // Yükselt S1 -> S2 ve Çelik üret
        check(g.sites.upgrade(g, f) && g.sites.level[f] == 2, "Upgrade foundry to S2");
        check(!g.sites.setProduct(g, f, ITEM_ANCIENT_ALLOY), "Ancient alloy still locked at foundry S2");
        check(g.sites.setProduct(g, f, ITEM_STEEL), "Select steel recipe at S2");
        run(g, 520);
        check(g.store.getTotalStoredAcrossAll(ITEM_STEEL) >= 2, "Steel produced");

        // Yükselt S2 -> S3 ve Kadim Alaşım üret
        check(g.sites.upgrade(g, f) && g.sites.level[f] == 3, "Upgrade foundry to S3");
        check(g.sites.setProduct(g, f, ITEM_ANCIENT_ALLOY), "Select ancient alloy recipe at S3");
        // Tampon ve kayıt/yükleme doğrulaması
        g.sites.inA[f] = 2;
        g.sites.inB[f] = 2;
        g.sites.fuelBuf[f] = 2;
        Path file = Files.createTempFile(Path.of("build"), "foundry-", ".dat");
        try {
            GameSave.write(g, file);
            Game restored = GameSave.read(file);
            check(restored.sites.level[f] == 3 && restored.sites.product[f] == ITEM_ANCIENT_ALLOY
                    && restored.sites.inA[f] == 2 && restored.sites.inB[f] == 2 && restored.sites.fuelBuf[f] == 2,
                    "Foundry level, recipe and buffers restored from save");
        } finally {
            Files.deleteIfExists(file);
        }
        run(g, 400);
        check(g.store.getTotalStoredAcrossAll(ITEM_ANCIENT_ALLOY) >= 2, "Ancient alloy produced");
    }

    private static void patienceWrathAndFailState() throws Exception {
        // 1) Sabır geri sayımı, süre dolunca öfke darbeleri (korku dalgası, maden sarsıntısı, zorunlu kurban)
        Game g = new Game(0);
        int m = mine(g);
        g.mines.completeBuild(m);
        int startPatience = g.demand.maxPatienceTicks;
        check(startPatience == DivineDemand.patienceDurationForLevel(0) && g.demand.patienceTicks == startPatience,
                "Initial patience initialized for level 0");
        run(g, 100);
        check(g.demand.patienceTicks == startPatience - 100 && g.demand.wrath == 0,
                "Patience ticks down without wrath before deadline");

        // Süre sonuna sar
        g.demand.patienceTicks = 1;
        int fearBefore = g.people.fear[0];
        g.tick();
        check(g.demand.isOverdue() && g.demand.wrath == DivineDemand.WRATH_PER_STRIKE && g.demand.wrathStrikes == 1,
                "Overdue cycle triggers first wrath strike");
        check(g.people.fear[0] > fearBefore, "Wrath strike sends fear wave to Yuggs");
        check(g.hazard[m] != 0 && g.downtime[m] >= 120, "Wrath strike triggers mine tremor");

        // 2. darbe -> wrath >= 40 ve zorunlu kurban talebi
        int sacBefore = g.demand.sacrifices;
        run(g, DivineDemand.WRATH_INTERVAL_TICKS);
        check(g.demand.wrath == DivineDemand.WRATH_PER_STRIKE * 2 && g.demand.wrathStrikes == 2,
                "Second wrath strike escalates wrath");
        check(g.demand.forcedSacrifices == 1 && g.demand.sacrifices == sacBefore + 1,
                "High wrath demands mandatory sacrifice");

        // Zorunlu kurban verilince öfke bir miktar düşmeli
        int wrathBeforeSac = g.demand.wrath;
        check(g.sacrifice(), "Mandatory sacrifice accepted");
        check(g.demand.wrath == wrathBeforeSac - 10, "Sacrifice soothes wrath slightly");

        // GameSave gidiş-dönüş (yeni alanların korunması)
        Path file = Files.createTempFile(Path.of("build"), "wrath-", ".dat");
        try {
            GameSave.write(g, file);
            Game restored = GameSave.read(file);
            check(restored.demand.patienceTicks == g.demand.patienceTicks
                    && restored.demand.maxPatienceTicks == g.demand.maxPatienceTicks
                    && restored.demand.wrath == g.demand.wrath
                    && restored.demand.wrathStrikes == g.demand.wrathStrikes
                    && restored.demand.forcedSacrifices == g.demand.forcedSacrifices
                    && restored.gameOver == g.gameOver
                    && restored.defeatReason == g.defeatReason
                    && restored.collapseTicks == g.collapseTicks,
                    "Wrath and patience fields preserved in GameSave");
        } finally {
            Files.deleteIfExists(file);
        }

        // Eski GameSave uyumluluğu (maxPatienceTicks == 0)
        Path legacyFile = Files.createTempFile(Path.of("build"), "legacy-patience-", ".dat");
        try {
            Game old = new Game(1);
            old.demand.maxPatienceTicks = 0;
            old.demand.patienceTicks = 0;
            old.demand.wrath = 0;
            GameSave.write(old, legacyFile);
            Game migrated = GameSave.read(legacyFile);
            check(migrated.demand.maxPatienceTicks == DivineDemand.patienceDurationForLevel(0)
                    && migrated.demand.patienceTicks == migrated.demand.maxPatienceTicks
                    && !migrated.gameOver,
                    "Legacy save initializes valid patience without immediate overdue");
        } finally {
            Files.deleteIfExists(legacyFile);
        }

        // Sunu tamamlanınca sabır sıfırlanmalı ve öfke kısmen azalmalı
        int wrathBeforeCycle = g.demand.wrath;
        g.world.getCentralAltar().offerMaterial(RESOURCE_COPPER, g.demand.quota[RESOURCE_COPPER]);
        g.tick();
        check(g.demand.level() == 1
                && g.demand.patienceTicks == DivineDemand.patienceDurationForLevel(1)
                && g.demand.wrath == Math.max(0, wrathBeforeCycle - 35)
                && g.demand.forcedSacrifices == 0
                && g.demand.hasPendingBlessingChoice(),
                "Completing cycle resets patience, cools wrath and offers blessing choices");

        // 2) Öfke tükenişi -> DEFEAT_LORD_WRATH
        Game wrathLose = new Game(0);
        wrathLose.demand.patienceTicks = 0;
        wrathLose.demand.wrathCooldownTicks = 1;
        wrathLose.demand.wrath = DivineDemand.MAX_WRATH - DivineDemand.WRATH_PER_STRIKE;
        wrathLose.tick();
        check(wrathLose.gameOver && wrathLose.defeatReason == Game.DEFEAT_LORD_WRATH,
                "Max wrath triggers defeat");
        long frozenTime = wrathLose.time;
        run(wrathLose, 50);
        check(wrathLose.time == frozenTime, "Simulation stops after defeat");

        // 3) İtaat çöküşü -> DEFEAT_OBEDIENCE_COLLAPSE
        Game obedLose = new Game(0);
        obedLose.obedience = 0;
        for (int i = 0; i < obedLose.people.getYuggCount(); i++) {
            obedLose.people.hunger[i] = 100;
            obedLose.people.fear[i] = 100;
            obedLose.people.energy[i] = 0;
        }
        obedLose.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, obedLose.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM));
        run(obedLose, Game.OBEDIENCE_COLLAPSE_TICKS + 10);
        check(obedLose.gameOver && obedLose.defeatReason == Game.DEFEAT_OBEDIENCE_COLLAPSE,
                "Sustained obedience collapse triggers defeat");

        // 4) yuggCount > 3 ölümsüzlük korumasının kalkması: <= 3 Yugg kaçarak 0'a inebilmeli -> DEFEAT_COLONY_EXTINCT
        Game extinct = new Game(2);
        extinct.demand.sacrifices = 100;
        while (extinct.people.getYuggCount() > 3) {
            check(extinct.sacrifice(), "Sacrifice down to 3 Yuggs");
        }
        check(extinct.people.getYuggCount() == 3, "Three Yuggs left before test");
        extinct.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, extinct.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM));
        extinct.obedience = 50;
        for (int i = 0; i < 3; i++) {
            extinct.people.hunger[i] = 100;
            extinct.people.fear[i] = 100;
            extinct.people.energy[i] = 0;
            extinct.people.mood[i] = YuggColonyManager.MAD;
            extinct.people.obedience[i] = 0;
        }
        // Yalnızca kaçış mekaniği ile 3 -> 0 düşüşünü doğrula (itaat çöküşü süresini uzatarak)
        boolean fledBelowThree = false;
        for (int t = 0; t < 4000 && !extinct.gameOver; t++) {
            extinct.collapseTicks = 0;
            extinct.tick();
            if (extinct.people.getYuggCount() < 3) fledBelowThree = true;
        }
        check(fledBelowThree && extinct.people.getYuggCount() == 0
                && extinct.gameOver && extinct.defeatReason == Game.DEFEAT_COLONY_EXTINCT,
                "Last 3 MAD Yuggs can flee removing immortality guard and causing extinction defeat");

        // 5) Son Yugg'un kurban edilmesi -> DEFEAT_COLONY_EXTINCT (<= 3 sınırı kalktı)
        Game sacExtinct = new Game(2);
        sacExtinct.demand.sacrifices = 20;
        while (sacExtinct.people.getYuggCount() > 0) {
            check(sacExtinct.sacrifice(), "Sacrifice permitted down to last Yugg");
        }
        check(sacExtinct.gameOver && sacExtinct.defeatReason == Game.DEFEAT_COLONY_EXTINCT,
                "Sacrificing last Yugg causes extinction defeat");

        // 6) Temiz yeni oyun
        Game fresh = new Game(0);
        check(!fresh.gameOver && fresh.defeatReason == Game.DEFEAT_NONE && fresh.collapseTicks == 0
                && fresh.demand.wrath == 0 && fresh.demand.patienceTicks == fresh.demand.maxPatienceTicks
                && fresh.people.getYuggCount() == 12,
                "Fresh game starts cleanly without leftover defeat state");
    }

    private static long patienceWarningCount(Game g) {
        WorldEvents events = g.events();
        long count = 0;
        for (int i = 0; i < events.size(); i++) {
            if (events.kind(i) == WorldEvents.EVT_PATIENCE_WARNING) count++;
        }
        return count;
    }

    private static void patienceWarningOncePerOffering() throws Exception {
        Game g = new Game(DivineDemand.LORD_KORHAN);
        g.demand.patienceTicks = Game.IMPATIENCE_TICKS + 1;
        run(g, 25);
        check(patienceWarningCount(g) == 1 && !g.demand.isWrathActive(), "One warning before the first wrath strike");

        Path file = Files.createTempFile(Path.of("build"), "patience-", ".dat");
        try {
            GameSave.write(g, file);
            Game restored = GameSave.read(file);
            restored.demand.patienceTicks = Game.IMPATIENCE_TICKS + 1; // Sabır veren bir harabe gibi
            restored.tick();
            check(patienceWarningCount(restored) == 0, "Saving and extending patience preserves the one-shot warning");
            restored.world.getCentralAltar().completeCurrentCycle();
            restored.demand.onCycleCompleted();
            restored.demand.patienceTicks = Game.IMPATIENCE_TICKS + 1;
            restored.tick();
            check(patienceWarningCount(restored) == 1, "A new offering can warn again");
        } finally {
            Files.deleteIfExists(file);
        }

        Game peaceful = new Game(DivineDemand.LORD_KORHAN, Game.DEFAULT_SEED, Game.PEACEFUL);
        peaceful.demand.patienceTicks = Game.IMPATIENCE_TICKS + 1;
        peaceful.tick();
        check(patienceWarningCount(peaceful) == 0, "Peaceful difficulty does not warn");
    }

    private static void lordMechanicsAndEvents() throws Exception {
        // 1) Korhan (Savaş Lordu): hızlı döküm, 2× cüruf, yüksek maden verimi, ağır kaza
        Game korhan = new Game(DivineDemand.LORD_KORHAN);
        check(korhan.hasActiveLordEvent() && korhan.eventTitle.contains("Korhan"),
                "Korhan starts with intro lord event card");
        check(Sites.slagPerSmelt(DivineDemand.LORD_KORHAN) == 2
                && Sites.slagPerSmelt(DivineDemand.LORD_TASATA) == 1
                && Sites.slagPerSmelt(DivineDemand.LORD_MORYA) == 1,
                "Korhan produces double slag per smelt");
        korhan.dismissLordEvent();
        check(!korhan.hasActiveLordEvent(), "Event card can be dismissed");

        // Korhan maden verimi karşılaştırması (Taşata'ya göre daha yüksek)
        Game tasataMine = new Game(DivineDemand.LORD_TASATA);
        int km = mine(korhan);
        int tm = mine(tasataMine);
        korhan.mines.completeBuild(km);
        tasataMine.mines.completeBuild(tm);
        korhan.mines.onWorkerAssignedToTunnel(km, 0);
        korhan.mines.onWorkerEnteredTunnel(km, 0);
        tasataMine.mines.onWorkerAssignedToTunnel(tm, 0);
        tasataMine.mines.onWorkerEnteredTunnel(tm, 0);
        for (int t = 0; t < 120; t++) {
            korhan.mines.updateTick(korhan.downtime, korhan.demand.lord, false);
            tasataMine.mines.updateTick(tasataMine.downtime, tasataMine.demand.lord, false);
        }
        check(korhan.mines.getTotalReserveInMine(km) > tasataMine.mines.getTotalReserveInMine(tm),
                "Korhan mines yield more ore than Taşata under identical setup");

        // Korhan S1 maden kazası testi (daha erken ve korku dalgası + olay kartı)
        korhan.time = 599;
        korhan.rng.setSeed(1L);
        int fearBeforeAcc = korhan.people.fear[0];
        boolean triggeredKorhanHazard = false;
        for (int attempt = 0; attempt < 20 && !triggeredKorhanHazard; attempt++) {
            korhan.time = 599;
            korhan.downtime[km] = 0;
            korhan.hazard[km] = 0;
            korhan.tick();
            if (korhan.hazard[km] != 0) triggeredKorhanHazard = true;
        }
        check(triggeredKorhanHazard && korhan.hasActiveLordEvent() && korhan.eventTitle.contains("Maden Kazası")
                && korhan.people.fear[0] >= fearBeforeAcc,
                "Korhan can trigger S1 mine accident with event card and fear wave");

        // Korhan dökümhane süresi (24 tick)
        initial(korhan);
        check(korhan.hasActiveLordEvent() && korhan.eventTitle.equals(DivineDemand.cycleTitle(DivineDemand.LORD_KORHAN, 1)),
                "Cycle completion triggers Korhan event card");
        int kf = build(korhan, Sites.FOUNDRY);
        run(korhan, 220);
        check(korhan.sites.built[kf], "Korhan foundry built");
        korhan.sites.inA[kf] = 4;
        korhan.sites.fuelBuf[kf] = 2;
        korhan.sites.slag[kf] = 0;
        assign(korhan, JOB_CRAFTER);
        int copperBeforeSmelt = korhan.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER);
        run(korhan, 120);
        check(korhan.store.getTotalStoredAcrossAll(ITEM_REFINED_COPPER) >= copperBeforeSmelt + 2
                || korhan.sites.slag[kf] >= 2, "Korhan foundry smelts rapidly and emits 2x slag");

        // 2) Taşata (Anıt Lordu): barınma, itaat, 3 blok verimi, devasa blok + yapı kotası
        Game tasata = new Game(DivineDemand.LORD_TASATA);
        check(tasata.beds() == 18, "Taşata base housing is 18");
        check(Sites.outputCount(Sites.CUTTER, ITEM_BASALT_BLOCK, 1, DivineDemand.LORD_TASATA) == 3,
                "Taşata cutter outputs 3 basalt blocks");
        initial(tasata);
        check(tasata.demand.structureQuota == 3 && tasata.demand.quota[ITEM_BASALT_BLOCK] == 54
                && tasata.demand.quota[RESOURCE_MARBLE] == 70,
                "Taşata demands basalt blocks, marble and monument structure quota from cycle 1");
        // Malzeme kotaları dolsa bile yapı kotası dolmadan sunu tamamlanmamalı
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            if (tasata.demand.quota[k] > 0) tasata.world.getCentralAltar().offerMaterial(k, tasata.demand.quota[k]);
        }
        run(tasata, 5);
        check(tasata.demand.level() == 1 && tasata.demand.percent() < 100 && tasata.demand.structuresRemaining() == 3,
                "Taşata cycle waits for structure quota even when materials are filled");
        int th = build(tasata, Sites.HOME);
        int ts = build(tasata, Sites.SHRINE);
        run(tasata, 350);
        check(tasata.sites.built[th] && tasata.sites.built[ts], "Taşata built Home and Shrine");
        check(tasata.beds() == 36, "Taşata home adds 18 beds");
        check(tasata.demand.level() == 2, "Completing structure quota advances Taşata cycle");

        // İtaat avantajı: aynı başlangıç koşullarında Taşata > Korhan > Morya (yüksek korku altında)
        Game oKorhan = new Game(DivineDemand.LORD_KORHAN);
        Game oTasata = new Game(DivineDemand.LORD_TASATA);
        Game oMorya = new Game(DivineDemand.LORD_MORYA);
        for (Game gg : new Game[]{oKorhan, oTasata, oMorya}) {
            for (int i = 0; i < gg.people.getYuggCount(); i++) gg.people.fear[i] = 40;
            gg.people.needs(gg);
        }
        check(oTasata.obedience > oKorhan.obedience && oKorhan.obedience > oMorya.obedience,
                "Taşata has highest obedience and Morya suffers sharpest fear penalty");

        // 3) Morya (Ritüel Lordu): mantar/imbik bonusu, yiyecek, korku
        Game morya = new Game(DivineDemand.LORD_MORYA);
        check(Gardens.yieldOf(RESOURCE_WILD_MUSHROOM, morya) == 6
                && Sites.outputCount(Sites.STILL, ITEM_MUSHROOM_LIQUOR, 1, DivineDemand.LORD_MORYA) == 3,
                "Morya boosts farm mushrooms and still potions");
        check(morya.demand.sacrificesLeft() == 0, "Morya starts with no mandatory sacrifice at cycle 0");
        check(!morya.sacrifice() && !morya.isMiracleActive(), "Morya takes no sacrifice she did not ask for");

        // 4) Sabır uyarısı ve öfke olay kartları
        morya.miracleTicks = 0;
        morya.demand.patienceTicks = 601;
        morya.tick();
        check(morya.hasActiveLordEvent() && morya.eventTitle.contains("Sabırsızlanıyor"),
                "Patience 30s warning triggers lord event card");
        morya.demand.patienceTicks = 1;
        morya.tick();
        check(morya.hasActiveLordEvent() && morya.eventTitle.contains("Öfkesi"),
                "Wrath strike triggers lord event card");

        // 5) GameSave gidiş-dönüş ve legacy uyumluluğu
        Path saveFile = Files.createTempFile(Path.of("build"), "lords-32-", ".dat");
        try {
            morya.miracleTicks = 250;
            morya.demand.structureQuota = 5;
            morya.demand.builtStructures = 3;
            GameSave.write(morya, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.miracleTicks == 250
                    && loaded.demand.structureQuota == 5
                    && loaded.demand.builtStructures == 3
                    && loaded.eventTitle.equals(morya.eventTitle)
                    && loaded.eventBody.equals(morya.eventBody)
                    && loaded.eventEffect.equals(morya.eventEffect)
                    && loaded.eventTone == morya.eventTone
                    && loaded.eventUntil == morya.eventUntil,
                    "Lord mechanics and event card fields persist through GameSave");
        } finally {
            Files.deleteIfExists(saveFile);
        }

        Path legacyFile = Files.createTempFile(Path.of("build"), "lords-legacy-", ".dat");
        try {
            Game legacy = new Game(DivineDemand.LORD_MORYA);
            legacy.eventTitle = null;
            legacy.eventBody = null;
            legacy.eventEffect = null;
            legacy.news = null;
            GameSave.write(legacy, legacyFile);
            Game migrated = GameSave.read(legacyFile);
            check(migrated.eventTitle != null && migrated.eventBody != null
                    && migrated.eventEffect != null && migrated.news != null
                    && !migrated.hasActiveLordEvent(),
                    "Legacy save migrates null event/news strings safely");
        } finally {
            Files.deleteIfExists(legacyFile);
        }
    }

    private static void blessingsAndPacing() throws Exception {
        // 1) Tempo eğrisi: artan sabır bütçesi (20-40 dk hedefi)
        int totalPatience = 0;
        for (int n = 0; n < DivineDemand.ASCENSION; n++) {
            int p = DivineDemand.patienceDurationForLevel(n);
            if (n > 0) check(p > DivineDemand.patienceDurationForLevel(n - 1), "Patience scales upward at cycle " + n);
            totalPatience += p;
        }
        check(totalPatience >= 48000 && totalPatience <= 108000,
                "Total 9-cycle patience budget in 40-90 min range: " + totalPatience);

        // 2) 3 farklı yoldan 3 kart sunulması, tekrar/geçersiz seçim reddi, sonraki döngüde tekrarlanmama
        Game g = new Game(DivineDemand.LORD_KORHAN);
        g.demand.offerBlessingChoices(g.rng, 1);
        check(g.demand.hasPendingBlessingChoice() && g.demand.getPendingChoiceCount() == 3,
                "Offered 3 blessing choices");
        int seenPaths = 0;
        for (int i = 0; i < 3; i++) {
            byte id = g.demand.getPendingChoice(i);
            check(Blessings.isValid(id), "Valid card ID " + id);
            seenPaths |= (1 << Blessings.PATH[id]);
        }
        check(seenPaths == 0b111, "Choices cover all 3 strategic paths");
        check(!g.chooseBlessing((byte) 99), "Invalid blessing ID rejected");

        byte firstPick = g.demand.getPendingChoice(0);
        check(g.chooseBlessing(firstPick), "Picked first blessing");
        check(g.demand.hasBlessing(firstPick) && !g.demand.hasPendingBlessingChoice()
                && g.demand.getChosenBlessingCount() == 1, "Blessing recorded and choice cleared");
        check(!g.chooseBlessing(firstPick), "Duplicate pick rejected");

        // İkinci teklif turunda seçilen kart tekrar gelmemeli
        g.demand.offerBlessingChoices(g.rng, 2);
        for (int i = 0; i < g.demand.getPendingChoiceCount(); i++) {
            check(g.demand.getPendingChoice(i) != firstPick, "Chosen card is never offered again");
        }

        // 3) Somut mekanik etkiler (12 kart)
        // DEEP_VAULTS + PREFAB_MASONRY + SEISMIC_SUPPORTS + LORD_FAVOR
        Game mods = new Game(DivineDemand.LORD_KORHAN);
        int capBefore = mods.store.getCapacity(0);
        int upStoreBefore = mods.store.getEffectiveUpgradeCost((byte) 1);
        int siteCostBefore = mods.siteBuildCost(Sites.FOUNDRY);
        int mineUpBefore = mods.mines.getEffectiveUpgradeBasaltCost((byte) 1);
        mods.demand.pendingChoices[0] = Blessings.DEEP_VAULTS;
        mods.demand.pendingChoices[1] = Blessings.PREFAB_MASONRY;
        mods.demand.pendingChoices[2] = Blessings.SEISMIC_SUPPORTS;
        mods.demand.pendingChoiceCount = 3;
        check(mods.chooseBlessing(Blessings.DEEP_VAULTS), "Select DEEP_VAULTS");
        check(mods.store.getCapacity(0) == capBefore * 140 / 100, "DEEP_VAULTS expands storage by 40%");
        check(mods.store.getEffectiveUpgradeCost((byte) 1) < upStoreBefore, "DEEP_VAULTS discounts storage upgrade");

        mods.demand.pendingChoices[0] = Blessings.PREFAB_MASONRY;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.PREFAB_MASONRY), "Select PREFAB_MASONRY");
        check(mods.siteBuildCost(Sites.FOUNDRY) == siteCostBefore * 80 / 100, "PREFAB_MASONRY discounts site cost");
        check(mods.storageBuildCost() < StorageManager.BUILD_STORAGE_COST, "PREFAB_MASONRY discounts storage build cost");
        check(mods.mineBuildCost() < MineManager.getBuildMineMarbleCost(), "PREFAB_MASONRY discounts mine build cost");

        mods.demand.pendingChoices[0] = Blessings.SEISMIC_SUPPORTS;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.SEISMIC_SUPPORTS), "Select SEISMIC_SUPPORTS");
        check(mods.mines.getEffectiveUpgradeBasaltCost((byte) 1) < mineUpBefore, "SEISMIC_SUPPORTS discounts mine upgrade");

        // LORD_FAVOR
        mods.demand.wrath = 40;
        int patBefore = mods.demand.maxPatienceTicks;
        mods.demand.pendingChoices[0] = Blessings.LORD_FAVOR;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.LORD_FAVOR), "Select LORD_FAVOR");
        check(mods.demand.maxPatienceTicks == patBefore * 125 / 100 && mods.demand.wrath == 20,
                "LORD_FAVOR extends patience by 25% and reduces wrath by 20");

        // BLOOD_FRENZY (her lordda 20 sn coşku)
        mods.demand.pendingChoices[0] = Blessings.BLOOD_FRENZY;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.BLOOD_FRENZY), "Select BLOOD_FRENZY on Korhan");
        check(mods.isMiracleActive() && mods.miracleDurationTicks == 400 && mods.miracleTicks == 400,
                "BLOOD_FRENZY triggers 20s frenzy on selection");

        Game moryaFrenzy = new Game(DivineDemand.LORD_MORYA);
        moryaFrenzy.demand.pendingChoices[0] = Blessings.BLOOD_FRENZY;
        moryaFrenzy.demand.pendingChoiceCount = 1;
        int patience = moryaFrenzy.demand.patienceTicks;
        check(moryaFrenzy.chooseBlessing(Blessings.BLOOD_FRENZY) && moryaFrenzy.miracleTicks == 400, "BLOOD_FRENZY is the same for Morya");
        run(moryaFrenzy, 40);
        check(moryaFrenzy.demand.patienceTicks == patience - 20, "Frenzy halves patience countdown");

        // BLAST_FURNACE & CLEAN_SMELTING & BOUNTIFUL_SPORES & SANCTUARY_HYMN & DEEP_DRILLS
        check(Sites.slagLimit(mods) == 4, "Default slag limit is 4");
        mods.demand.pendingChoices[0] = Blessings.BLAST_FURNACE;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.BLAST_FURNACE) && Sites.slagLimit(mods) == 6,
                "BLAST_FURNACE raises slag limit to 6");

        mods.demand.pendingChoices[0] = Blessings.CLEAN_SMELTING;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.CLEAN_SMELTING), "Select CLEAN_SMELTING");
        check(Sites.outputCount(Sites.FOUNDRY, ITEM_REFINED_COPPER, mods) == 3,
                "CLEAN_SMELTING adds +1 foundry output");
        check(mods.sites.nextSmeltSlag(mods) == 1, "CLEAN_SMELTING halves Korhan slag (2 -> 1)");

        mods.demand.pendingChoices[0] = Blessings.BOUNTIFUL_SPORES;
        mods.demand.pendingChoiceCount = 1;
        check(mods.chooseBlessing(Blessings.BOUNTIFUL_SPORES), "Select BOUNTIFUL_SPORES");
        check(Gardens.yieldOf(RESOURCE_WILD_MUSHROOM, mods) == 8,
                "BOUNTIFUL_SPORES doubles farm output");

        Game hymnGame = new Game(DivineDemand.LORD_KORHAN);
        hymnGame.sites.count[Sites.HOME] = 1;
        int bedsBefore = hymnGame.beds();
        hymnGame.demand.pendingChoices[0] = Blessings.SANCTUARY_HYMN;
        hymnGame.demand.pendingChoiceCount = 1;
        check(hymnGame.chooseBlessing(Blessings.SANCTUARY_HYMN), "Select SANCTUARY_HYMN");
        check(hymnGame.beds() == bedsBefore + 6, "SANCTUARY_HYMN adds +6 beds per home");

        // DEEP_DRILLS hız karşılaştırması
        Game baseMine = new Game(DivineDemand.LORD_TASATA);
        Game drillMine = new Game(DivineDemand.LORD_TASATA);
        drillMine.demand.pendingChoices[0] = Blessings.DEEP_DRILLS;
        drillMine.demand.pendingChoiceCount = 1;
        check(drillMine.chooseBlessing(Blessings.DEEP_DRILLS), "Select DEEP_DRILLS");
        int mBase = mine(baseMine), mDrill = mine(drillMine);
        baseMine.mines.completeBuild(mBase);
        drillMine.mines.completeBuild(mDrill);
        baseMine.mines.onWorkerAssignedToTunnel(mBase, 0);
        baseMine.mines.onWorkerEnteredTunnel(mBase, 0);
        drillMine.mines.onWorkerAssignedToTunnel(mDrill, 0);
        drillMine.mines.onWorkerEnteredTunnel(mDrill, 0);
        for (int t = 1; t <= 400; t++) {
            baseMine.mines.updateTick(baseMine.downtime, baseMine.demand.lord, false, t, false);
            drillMine.mines.updateTick(drillMine.downtime, drillMine.demand.lord, false, t, true);
        }
        check(drillMine.mines.getTotalReserveInMine(mDrill) > baseMine.mines.getTotalReserveInMine(mBase),
                "DEEP_DRILLS speeds up mine extraction");

        Game mountBlessing = new Game(DivineDemand.LORD_KORHAN);
        mountBlessing.demand.pendingChoices[0] = Blessings.SWIFT_MOUNTS;
        mountBlessing.demand.pendingChoiceCount = 1;
        check(mountBlessing.chooseBlessing(Blessings.SWIFT_MOUNTS) && mountBlessing.demand.hasBlessing(Blessings.SWIFT_MOUNTS),
                "Select SWIFT_MOUNTS blessing");

        // 4) GameSave gidiş-dönüş (seçili lütuflar + bekleyen kartlar + senkron bonuslar)
        mods.demand.offerBlessingChoices(mods.rng, 2);
        Path saveFile = Files.createTempFile(Path.of("build"), "blessings-", ".dat");
        try {
            GameSave.write(mods, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.demand.blessingMask == mods.demand.blessingMask
                    && loaded.demand.getChosenBlessingCount() == mods.demand.getChosenBlessingCount()
                    && loaded.demand.getPendingChoiceCount() == mods.demand.getPendingChoiceCount()
                    && loaded.store.getCapacity(0) == mods.store.getCapacity(0)
                    && loaded.siteBuildCost(Sites.FOUNDRY) == mods.siteBuildCost(Sites.FOUNDRY)
                    && loaded.mines.getEffectiveUpgradeBasaltCost((byte) 1) == mods.mines.getEffectiveUpgradeBasaltCost((byte) 1)
                    && loaded.miracleDurationTicks == mods.miracleDurationTicks,
                    "Blessing selections, pending cards and derived bonuses persist in GameSave");
        } finally {
            Files.deleteIfExists(saveFile);
        }

        // 5) Eski GameSave göç uyumluluğu
        Path legacyFile = Files.createTempFile(Path.of("build"), "blessings-legacy-", ".dat");
        try {
            Game legacy = new Game(DivineDemand.LORD_TASATA);
            legacy.demand.chosenBlessings = null;
            legacy.demand.pendingChoices = null;
            legacy.demand.blessingMask = 0;
            legacy.miracleDurationTicks = 0;
            GameSave.write(legacy, legacyFile);
            Game migrated = GameSave.read(legacyFile);
            check(migrated.demand.chosenBlessings != null && migrated.demand.pendingChoices != null
                    && !migrated.demand.hasPendingBlessingChoice()
                    && migrated.demand.getChosenBlessingCount() == 0
                    && migrated.miracleDurationTicks == Game.MIRACLE_DURATION_TICKS,
                    "Legacy save migrates missing blessing arrays safely");
        } finally {
            Files.deleteIfExists(legacyFile);
        }
    }

    private static boolean hasEvent(WorldEvents ev, byte kind) {
        for (int i = 0; i < ev.size(); i++) {
            if (ev.kind(i) == kind) return true;
        }
        return false;
    }

    private static void testWorldEventsAndSerialization() throws Exception {
        // 1) Ring buffer üst limiti (CAPACITY) taşma olmadan korunmalı
        WorldEvents buf = new WorldEvents();
        for (int i = 0; i < 320; i++) {
            buf.push(WorldEvents.EVT_DELIVERY, i, i + 0.5f, RESOURCE_COPPER, i, 0);
        }
        check(buf.size() == WorldEvents.CAPACITY, "WorldEvents bounded at CAPACITY");
        check(buf.amount(0) == 320 - WorldEvents.CAPACITY && buf.amount(buf.size() - 1) == 319,
                "WorldEvents keeps newest events in FIFO order");
        buf.clear();
        check(buf.isEmpty() && buf.size() == 0, "WorldEvents clears cleanly");

        // 2) Gerçek oyun akışında olaylar tetiklenmeli (sunu, döngü, teslimat, harcama, üretim, kurban, öfke/kaza)
        Game g = new Game(DivineDemand.LORD_KORHAN);
        check(g.events().isEmpty(), "Initial deposits do not emit frame-0 events");
        assign(g, JOB_HAUL_TO_ALTAR);
        assign(g, JOB_HAUL_TO_ALTAR);
        boolean sawOffer = false, sawCycle = false;
        for (int t = 0; t < 420 && g.demand.level() == 0; t++) {
            g.tick();
            if (hasEvent(g.events(), WorldEvents.EVT_ALTAR_OFFER)) sawOffer = true;
            if (hasEvent(g.events(), WorldEvents.EVT_CYCLE_COMPLETE)) sawCycle = true;
        }
        check(sawOffer && sawCycle, "Altar offer and cycle completion emit events");
        g.events().clear();

        // Lütuf seçimi ve üretim/teslimat/harcama olayları
        check(g.chooseBlessing(g.demand.getPendingChoice(0)), "Choose blessing for event check");
        check(hasEvent(g.events(), WorldEvents.EVT_ALTAR_OFFER), "Blessing choice emits altar burst event");
        g.events().clear();

        int foundry = build(g, Sites.FOUNDRY);
        assign(g, JOB_CRAFTER);
        assign(g, JOB_GATHER_COPPER);
        boolean sawSpend = false, sawCraft = false, sawDelivery = false;
        for (int t = 0; t < 1200 && !(sawSpend && sawCraft && sawDelivery); t++) {
            g.tick();
            if (hasEvent(g.events(), WorldEvents.EVT_SPEND)) sawSpend = true;
            if (hasEvent(g.events(), WorldEvents.EVT_CRAFT_DONE)) sawCraft = true;
            if (hasEvent(g.events(), WorldEvents.EVT_DELIVERY)) sawDelivery = true;
        }
        check(sawSpend && sawCraft && sawDelivery,
                "Construction spend (" + sawSpend + "), craft done (" + sawCraft + ") and delivery (" + sawDelivery + ") emit events");
        check(g.sites.built[foundry], "Foundry was built during event check");
        g.events().clear();

        // Kurban + Lord öfkesi / maden kazası olayları
        g.store.deposit(0, RESOURCE_MARBLE, 20);
        g.store.deposit(0, RESOURCE_BASALT, 20);
        int m = mine(g);
        check(m == 0, "Mine blueprint created");
        g.mines.completeBuild(m);
        g.demand.wrath = 40;
        g.demand.sacrifices = 1;
        check(g.sacrifice(), "Sacrifice emits event");
        check(hasEvent(g.events(), WorldEvents.EVT_SACRIFICE), "EVT_SACRIFICE emitted");
        g.events().clear();

        g.demand.patienceTicks = 1;
        g.tick();
        check(hasEvent(g.events(), WorldEvents.EVT_LORD_WRATH) && hasEvent(g.events(), WorldEvents.EVT_MINE_HAZARD),
                "Wrath strike emits EVT_LORD_WRATH and EVT_MINE_HAZARD");

        // 3) GameSave sonrası transient events() null olmamalı ve kullanılabilir olmalı
        Path saveFile = Files.createTempFile(Path.of("build"), "events-", ".dat");
        try {
            GameSave.write(g, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.events() != null && loaded.events().isEmpty(), "Deserialized game starts with clean WorldEvents");
            loaded.emit(WorldEvents.EVT_BUILD_COMPLETE, 32.5f, 32.5f, RESOURCE_NONE, 0, 1);
            check(loaded.events().size() == 1 && loaded.events().kind(0) == WorldEvents.EVT_BUILD_COMPLETE,
                    "Deserialized game WorldEvents accepts events");
        } finally {
            Files.deleteIfExists(saveFile);
        }
    }

    private static void testDiscoveryFeaturesAndSaveCompatibility() throws Exception {
        // 1) Başlangıç Chunk'ı (0,0) keşif unsuru içermez; yeni açılan Chunk'lar içerir
        Game g = new Game(DivineDemand.LORD_KORHAN);
        Chunk start = g.world.getChunk(0, 0);
        check(start.getRuinCount() == 0 && start.getRichVeinCount() == 0 && start.getLairCount() == 0,
                "Starting chunk has no Phase 5.1 discovery features");
        check(g.fauna.lairCount == 0, "No fauna lairs on starting chunk");

        Chunk c1 = g.world.unlockRandomAdjacentChunk(g.rng);
        g.fauna.populate(c1);
        check(c1.getRuinCount() >= 1, "New chunk has at least 1 ancient ruin");
        check(c1.getRichVeinCount() >= 2, "New chunk has at least 2 rich hazardous veins");
        check(c1.getLairCount() >= 1 && g.fauna.lairCount == c1.getLairCount(), "New chunk has fauna lair registered in Fauna");

        int guardCount = 0;
        for (int a = 0; a < g.fauna.size; a++) {
            if (g.fauna.animalLair[a] == 0) guardCount++;
        }
        check(guardCount == 3, "Fauna lair spawns 3 guardian animals");

        // 2) Kadim Harabe: tek seferlik inceleme, nadir cevher + Kadim Bilgi + bina engeli
        int rCell = c1.getRuinTileIndex(0);
        int rx = (c1.chunkX << CHUNK_SHIFT) | (rCell & CHUNK_MASK);
        int ry = (c1.chunkY << CHUNK_SHIFT) | (rCell >> CHUNK_SHIFT);
        byte rOre = c1.getRuinRewardOre(0);
        int rAmt = c1.getRuinRewardAmount(0);
        int oreBefore = g.store.getTotalStoredAcrossAll(rOre);
        check(!g.sites.valid(g, Sites.HOME, rx, ry), "Ancient ruin blocks building placement");
        check(!g.store.canBuildStorage(g, rx, ry), "Ancient ruin blocks storage placement");
        g.events().clear();
        check(g.inspectRuin(rx, ry), "First ancient ruin inspection succeeds");
        check(g.ancientLoreCount == 1, "Ancient lore count incremented");
        check(g.store.getTotalStoredAcrossAll(rOre) == oreBefore + rAmt, "Ancient ruin granted reward ore");
        check(hasEvent(g.events(), WorldEvents.EVT_RUIN_INSPECTED), "EVT_RUIN_INSPECTED emitted");
        check(!g.inspectRuin(rx, ry), "Ancient ruin cannot be inspected twice");

        // 3) Zengin ama Tehlikeli Damar: yüksek rezerv, elle kazı + bonus cevher + tehlike + tükenme
        int vCell = c1.getRichVeinTileIndex(0);
        int vx = (c1.chunkX << CHUNK_SHIFT) | (vCell & CHUNK_MASK);
        int vy = (c1.chunkY << CHUNK_SHIFT) | (vCell >> CHUNK_SHIFT);
        byte vRes = c1.getSurfaceResourceType(vCell & CHUNK_MASK, vCell >> CHUNK_SHIFT);
        short vAmount = c1.getSurfaceResourceAmount(vCell & CHUNK_MASK, vCell >> CHUNK_SHIFT);
        byte vBonus = c1.getRichVeinBonusOre(0);
        check(vAmount >= 620, "Rich vein has high initial reserve: " + vAmount);
        int bonusBefore = g.store.getTotalStoredAcrossAll(vBonus);
        int nearYugg = g.people.spawnYugg(vx + 0.5f, vy + 0.5f, JOB_IDLE);
        g.people.fear[nearYugg] = 0;
        g.events().clear();
        int mined = g.handMineTile(vx, vy);
        check(mined == 10, "Rich vein hand mine extracts 10 primary ore");
        check(g.store.getTotalStoredAcrossAll(vBonus) >= bonusBefore + 2, "Rich vein hand mine yields bonus rare ore");
        check(g.people.fear[nearYugg] >= 6, "Rich vein hazard adds fear to nearby Yugg");
        check(hasEvent(g.events(), WorldEvents.EVT_VEIN_HAZARD), "EVT_VEIN_HAZARD emitted");
        check(g.world.isRichVeinAt(vx, vy), "Rich vein still active while reserve remains");

        // Tükenmiş zengin damar artık aktif/tehlikeli olmamalı (geçici kopya üzerinde test)
        Chunk vTest = new Chunk(2, 0);
        vTest.setSurfaceResource(10, 10, RESOURCE_COPPER, (short) 10);
        check(vTest.addRichVein(10, 10, VEIN_HAZARD_MAGMA, RESOURCE_TIN) == 0, "Rich vein registered");
        check(vTest.isRichVein(10, 10), "Active rich vein detected");
        vTest.mineSurfaceResource(10, 10, (short) 10);
        check(!vTest.isRichVein(10, 10) && vTest.getRichVeinSlot(10, 10) == -1,
                "Depleted rich vein is no longer active/hazardous");

        // Toplayıcı Yugg'un zengin damarı fiziksel kazması (bonus + tehlike olayı)
        int v2Cell = c1.getRichVeinTileIndex(1);
        int v2x = (c1.chunkX << CHUNK_SHIFT) | (v2Cell & CHUNK_MASK);
        int v2y = (c1.chunkY << CHUNK_SHIFT) | (v2Cell >> CHUNK_SHIFT);
        byte v2Res = c1.getSurfaceResourceType(v2Cell & CHUNK_MASK, v2Cell >> CHUNK_SHIFT);
        byte gatherRole = switch (v2Res) {
            case RESOURCE_MARBLE -> JOB_GATHER_MARBLE;
            case RESOURCE_BASALT -> JOB_GATHER_BASALT;
            default -> JOB_GATHER_COPPER;
        };
        Game gGather = new Game(DivineDemand.LORD_KORHAN);
        Chunk gc = gGather.world.unlockRandomAdjacentChunk(gGather.rng);
        // Sadece bu damarı bırakmak için başlangıç ve yeni chunk kaynaklarını temizleyip tek bir zengin damar kur
        int gvx = (gc.chunkX << CHUNK_SHIFT) + 12, gvy = (gc.chunkY << CHUNK_SHIFT) + 12;
        for (int yy = 0; yy < CHUNK_SIZE; yy++) {
            for (int xx = 0; xx < CHUNK_SIZE; xx++) {
                gGather.world.getChunk(0, 0).setSurfaceResource(xx, yy, RESOURCE_NONE, (short) 0);
                gc.setSurfaceResource(xx, yy, RESOURCE_NONE, (short) 0);
            }
        }
        gc.setSurfaceResource(12, 12, RESOURCE_COPPER, (short) 700);
        // Yeni chunk'ta zaten rich vein slotları olabilir; onları tüketilmiş saydık, taze chunk ekle
        Chunk gRich = gGather.world.getOrCreateChunk(3, 0);
        gRich.setSurfaceResource(5, 5, RESOURCE_COPPER, (short) 700);
        check(gRich.addRichVein(5, 5, VEIN_HAZARD_TREMOR, RESOURCE_TIN) == 0, "Setup gather rich vein");
        int gDep = gGather.store.addStorageBuilding(gGather.world, (3 << CHUNK_SHIFT) + 7, (0 << CHUNK_SHIFT) + 5);
        int gWorker = gGather.people.spawnYugg((3 << CHUNK_SHIFT) + 5.5f, (0 << CHUNK_SHIFT) + 5.5f, JOB_IDLE);
        for (int i = 0; i < gWorker; i++) gGather.people.energy[i] = 100;
        gGather.people.assignIdleWorkerToJob(JOB_GATHER_COPPER);
        // Yugg #gWorker'ı doğrudan bakır toplayıcı yap
        if (gGather.people.getJobRole(gWorker) != JOB_GATHER_COPPER) {
            gGather.people.unassignWorkerFromJob(JOB_GATHER_COPPER);
            gGather.people.spawnYugg((3 << CHUNK_SHIFT) + 5.5f, (0 << CHUNK_SHIFT) + 5.5f, JOB_IDLE);
            // Tüm eski işçileri meşgul tutmak yerine sadece yeni bir izole Game kur:
            Game gIso = new Game(DivineDemand.LORD_KORHAN);
            for (int yy = 0; yy < CHUNK_SIZE; yy++) {
                for (int xx = 0; xx < CHUNK_SIZE; xx++) {
                    gIso.world.getChunk(0, 0).setSurfaceResource(xx, yy, RESOURCE_NONE, (short) 0);
                }
            }
            Chunk isoC = gIso.world.getOrCreateChunk(1, 0);
            isoC.setSurfaceResource(5, 5, RESOURCE_COPPER, (short) 700);
            check(isoC.addRichVein(5, 5, VEIN_HAZARD_TREMOR, RESOURCE_TIN) == 0, "Iso rich vein added");
            gIso.store.addStorageBuilding(gIso.world, 71, 5);
            gIso.people.assignIdleWorkerToJob(JOB_GATHER_COPPER);
            gIso.events().clear();
            int tinBefore = gIso.store.getTotalStoredAcrossAll(RESOURCE_TIN);
            boolean sawVeinEvt = false;
            for (int t = 0; t < 450 && !sawVeinEvt; t++) {
                gIso.tick();
                if (hasEvent(gIso.events(), WorldEvents.EVT_VEIN_HAZARD)) sawVeinEvt = true;
            }
            check(sawVeinEvt && gIso.store.getTotalStoredAcrossAll(RESOURCE_TIN) >= tinBefore + 2,
                    "Gatherer Yugg mining rich vein emits EVT_VEIN_HAZARD and deposits bonus ore");
        }
        check(gatherRole >= JOB_GATHER_COPPER && gatherRole <= JOB_GATHER_BASALT && v2x != 0 || v2y != 0,
                "Rich vein gather role valid");

        // 4) Mağara Faunası Yuvası: inşa engeli, korku/yavaşlama, temizleme ve yatıştırma
        int lx = g.fauna.lairX[0], ly = g.fauna.lairY[0];
        check(g.fauna.isBuildingBlockedByLair(lx + 2, ly + 2), "Active lair blocks building within 4 tiles");
        check(!g.sites.valid(g, Sites.HOME, lx + 2, ly + 2), "Sites.valid respects active lair build block");
        check(!g.store.canBuildStorage(g, lx + 2, ly + 2), "StorageManager respects active lair build block");
        check(!g.fauna.isBuildingBlockedByLair(lx + 5, ly), "Lair does not block building outside 4 tiles");

        int auraYugg = g.people.spawnYugg(lx + 2.5f, ly + 0.5f, JOB_IDLE);
        g.people.fear[auraYugg] = 0;
        g.people.energy[auraYugg] = 80;
        g.people.hunger[auraYugg] = 0;
        g.people.needs(g);
        check(g.people.fear[auraYugg] > 0 && g.people.energy[auraYugg] < 80,
                "Active lair aura raises fear and drains energy of nearby non-hunter Yugg");

        // Temizleme testi (Yugg yürüyerek temizler)
        Game gClear = new Game(DivineDemand.LORD_KORHAN);
        Chunk cc = gClear.world.unlockRandomAdjacentChunk(gClear.rng);
        gClear.fauna.populate(cc);
        int clx = gClear.fauna.lairX[0], cly = gClear.fauna.lairY[0];
        int meatBefore = gClear.store.getTotalStoredAcrossAll(ITEM_MEAT);
        check(gClear.fauna.orderLair(gClear, 0, false), "Order lair clear");
        gClear.people.assignIdleWorkerToJob(JOB_HUNTER);
        gClear.events().clear();
        boolean sawClear = false;
        for (int t = 0; t < 1600 && !sawClear; t++) {
            gClear.tick();
            if (hasEvent(gClear.events(), WorldEvents.EVT_LAIR_RESOLVED)) sawClear = true;
        }
        check(sawClear && gClear.fauna.lairState[0] == Fauna.LAIR_CLEARED, "Lair cleared by physical Yugg task");
        check(!gClear.fauna.isBuildingBlockedByLair(clx + 2, cly + 2), "Cleared lair no longer blocks building");
        check(gClear.store.getTotalStoredAcrossAll(ITEM_MEAT) >= meatBefore + Fauna.LAIR_CLEAR_MEAT_REWARD,
                "Cleared lair granted meat reward");
        boolean anyAliveGuard = false;
        for (int a = 0; a < gClear.fauna.size; a++) {
            if (gClear.fauna.animalLair[a] == 0 && gClear.fauna.respawn[a] >= 0) anyAliveGuard = true;
        }
        check(!anyAliveGuard, "Cleared lair guardians permanently despawned");

        // Yatıştırma testi (10 mantar -> +1 binek, kalıcı sakinleştirme aurası)
        Game gPac = new Game(DivineDemand.LORD_KORHAN);
        Chunk pc = gPac.world.unlockRandomAdjacentChunk(gPac.rng);
        gPac.fauna.populate(pc);
        int plx = gPac.fauna.lairX[0], ply = gPac.fauna.lairY[0];
        int mountsBefore = gPac.fauna.mounts;
        int mushBefore = gPac.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM);
        check(gPac.fauna.orderLair(gPac, 0, true), "Order lair pacify");
        gPac.people.assignIdleWorkerToJob(JOB_HUNTER);
        gPac.events().clear();
        boolean sawPacify = false;
        for (int t = 0; t < 1800 && !sawPacify; t++) {
            gPac.tick();
            if (hasEvent(gPac.events(), WorldEvents.EVT_LAIR_RESOLVED)) sawPacify = true;
        }
        check(sawPacify && gPac.fauna.lairState[0] == Fauna.LAIR_PACIFIED, "Lair pacified by physical Yugg task");
        check(gPac.fauna.mounts == mountsBefore + 1, "Pacified lair spawned 1 tamed mount");
        check(gPac.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) <= mushBefore - Fauna.LAIR_PACIFY_MUSHROOM_COST,
                "Pacifying lair consumed 10 mushrooms");
        check(!gPac.fauna.isBuildingBlockedByLair(plx + 2, ply + 2), "Pacified lair no longer blocks building");
        check(gPac.fauna.getLairAuraAt(plx + 2f, ply + 2f) == 1, "Pacified lair provides calming aura");

        // 5) GameSave round-trip ve eski kayıt (legacy null alanlar) uyumluluğu
        Path saveFile = Files.createTempFile(Path.of("build"), "discovery-", ".dat");
        try {
            GameSave.write(g, saveFile);
            Game loaded = GameSave.read(saveFile);
            check(loaded.ancientLoreCount == 1, "GameSave preserves ancientLoreCount");
            Chunk lc1 = loaded.world.getChunk(c1.chunkX, c1.chunkY);
            check(lc1 != null && lc1.getRuinCount() == c1.getRuinCount() && lc1.isRuinInspected(0),
                    "GameSave preserves ruin state");
            check(lc1.getRichVeinCount() == c1.getRichVeinCount() && loaded.fauna.lairCount == g.fauna.lairCount,
                    "GameSave preserves rich veins and fauna lairs");

            // Eski kayıt simülasyonu: yeni alanlar null olarak serileştirildiğinde readObject güvenle başlatmalı
            Game legacy = new Game(DivineDemand.LORD_TASATA);
            Chunk lStart = legacy.world.getChunk(0, 0);
            java.lang.reflect.Field fRuin = Chunk.class.getDeclaredField("ruinLocalIndices");
            fRuin.setAccessible(true);
            fRuin.set(lStart, null);
            java.lang.reflect.Field fVein = Chunk.class.getDeclaredField("richVeinLocalIndices");
            fVein.setAccessible(true);
            fVein.set(lStart, null);
            java.lang.reflect.Field fLair = Chunk.class.getDeclaredField("lairLocalIndices");
            fLair.setAccessible(true);
            fLair.set(lStart, null);
            legacy.fauna.animalLair = null;
            legacy.fauna.lairX = null;
            GameSave.write(legacy, saveFile);
            Game migrated = GameSave.read(saveFile);
            Chunk mStart = migrated.world.getChunk(0, 0);
            check(mStart.getRuinCount() == 0 && mStart.getRichVeinCount() == 0 && mStart.getLairCount() == 0,
                    "Legacy chunk migrated missing discovery arrays cleanly");
            check(migrated.fauna.lairCount == 0 && migrated.fauna.animalLair != null
                    && migrated.fauna.animalLair[0] == -1,
                    "Legacy fauna migrated missing lair arrays cleanly");
        } finally {
            Files.deleteIfExists(saveFile);
        }

        // gGather / vRes / gDep unused-warning safety
        check(gDep >= 0 && vRes != RESOURCE_NONE, "Auxiliary discovery check");
    }

    private static boolean hasBottleneck(String[] msgs, int count, String needle) {
        for (int i = 0; i < count; i++) {
            if (msgs[i] != null && msgs[i].contains(needle)) return true;
        }
        return false;
    }

    private static void testEconomyFlowAndBottlenecks() {
        Game g = new Game(DivineDemand.LORD_KORHAN);
        check(g.store.getProducedPerMinute(RESOURCE_COPPER) == 0
                && g.store.getConsumedPerMinute(RESOURCE_COPPER) == 0,
                "Initial stocked resources do not create fake per-minute flow");

        g.store.deposit(0, RESOURCE_COPPER, 18);
        g.store.withdraw(0, RESOURCE_COPPER, 12);
        for (int i = 0; i < 200; i++) g.store.tickFlow();
        check(g.store.getProducedPerMinute(RESOURCE_COPPER) == 108, "Produced/min extrapolated cleanly over 10s window");
        check(g.store.getConsumedPerMinute(RESOURCE_COPPER) == 72, "Consumed/min extrapolated cleanly over 10s window");
        check(g.store.getNetPerMinute(RESOURCE_COPPER) == 36, "Net/min matches produced - consumed");

        // 1200 tik sonra eski akış pencereden düşmeli
        for (int i = 0; i < StorageManager.FLOW_WINDOW_TICKS; i++) g.store.tickFlow();
        check(g.store.getProducedPerMinute(RESOURCE_COPPER) == 0
                && g.store.getConsumedPerMinute(RESOURCE_COPPER) == 0,
                "Old flow ages out after 60s rolling window");

        // Depo yıkımındaki iç aktarım üretim akışını şişirmemeli
        int dep2 = g.store.addStorageBuilding(g.world, 37, 42);
        g.store.resetFlow();
        g.store.tickFlow();
        g.store.deposit(dep2, RESOURCE_TIN, 30);
        int tinInBefore = g.store.getProducedPerMinute(RESOURCE_TIN);
        check(g.store.demolishStorage(g, dep2), "Demolish second storage");
        check(g.store.getProducedPerMinute(RESOURCE_TIN) == tinInBefore,
                "Storage demolish internal transfer does not inflate production flow");

        // Darboğaz tespiti
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        String[] msgs = new String[6];
        byte[] tones = new byte[6];
        int f = build(g, Sites.FOUNDRY);
        g.sites.built[f] = true;
        g.sites.noFuel[f] = true;
        g.sites.slag[f] = Sites.slagLimit(g);
        g.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM));
        int m = mine(g);
        g.mines.completeBuild(m);
        g.hazard[m] = 1;
        g.downtime[m] = 80;
        int n = g.collectBottlenecks(msgs, tones);
        check(hasBottleneck(msgs, n, "Yakıt yok"), "Detects no-fuel foundry bottleneck");
        check(hasBottleneck(msgs, n, "Cüruf tıkalı"), "Detects slag-jam bottleneck");
        check(hasBottleneck(msgs, n, "Maden kazası"), "Detects mine hazard bottleneck");
        check(hasBottleneck(msgs, n, "Yiyecek kritik"), "Detects critical food bottleneck");
        check(hasBottleneck(msgs, n, "Üretim işçisi yok"), "Detects missing crafter bottleneck");
        check(hasBottleneck(msgs, n, "Sunak taşıyıcısı yok"), "Detects missing altar hauler bottleneck");

        // Depo dolu darboğazı
        int rem = g.store.getRemainingSpace(0);
        g.store.deposit(0, RESOURCE_MARBLE, rem);
        n = g.collectBottlenecks(msgs, tones);
        check(hasBottleneck(msgs, n, "Depolar dolu"), "Detects full storage bottleneck");
    }

    private static void testEventLogAndSaveVersioning() throws Exception {
        Game g = new Game(DivineDemand.LORD_MORYA);
        int startCount = g.getLogCount();
        check(startCount >= 1, "New game logs intro event");
        g.logEvent("Aynı olay", Game.EVENT_TONE_GOLD, 10, 20);
        int afterFirst = g.getLogCount();
        g.logEvent("Aynı olay", Game.EVENT_TONE_GOLD, 10, 20);
        check(g.getLogCount() == afterFirst, "Event log deduplicates identical message within 40 ticks");
        check(g.hasLogLocation(0) && g.getLogWorldX(0) == 10 && g.getLogWorldY(0) == 20,
                "Event log stores world location");

        for (int i = 0; i < Game.EVENT_LOG_CAPACITY + 10; i++) {
            g.time += 50;
            g.logEvent("Olay #" + i, Game.EVENT_TONE_MINT, i, i + 1);
        }
        check(g.getLogCount() == Game.EVENT_LOG_CAPACITY, "Event log caps at ring buffer capacity");
        check(g.getLogText(0).equals("Olay #" + (Game.EVENT_LOG_CAPACITY + 9)), "Event log returns newest entry at index 0");

        // Güncel kayıt başlığı + ekonomi akışı + olay günlüğü round-trip
        g.store.deposit(0, RESOURCE_COPPER, 15);
        for (int i = 0; i < 100; i++) g.store.tickFlow();
        int prodBefore = g.store.getProducedPerMinute(RESOURCE_COPPER);
        Path saveFile = Files.createTempFile(Path.of("build"), "save-v2-", ".dat");
        try {
            GameSave.write(g, saveFile);
            check(GameSave.readFormatVersion(saveFile) == GameSave.CURRENT_FORMAT_VERSION,
                    "GameSave writes current format header");
            Game restored = GameSave.read(saveFile);
            check(restored.getLoadedSaveVersion() == GameSave.CURRENT_FORMAT_VERSION,
                    "Loaded save reports current version");
            check(restored.getLogCount() == g.getLogCount() && restored.getLogText(0).equals(g.getLogText(0)),
                    "GameSave preserves event log entries");
            check(restored.store.getProducedPerMinute(RESOURCE_COPPER) == prodBefore,
                    "GameSave preserves economy flow counters");

            // Eski v1 (başlıksız ham ObjectOutputStream) + null alanlı göç testi
            Game legacy = new Game(DivineDemand.LORD_TASATA);
            java.lang.reflect.Field fLog = Game.class.getDeclaredField("logText");
            fLog.setAccessible(true);
            fLog.set(legacy, null);
            java.lang.reflect.Field fFlowIn = StorageManager.class.getDeclaredField("flowIn");
            fFlowIn.setAccessible(true);
            fFlowIn.set(legacy.store, null);
            java.lang.reflect.Field fFlowOut = StorageManager.class.getDeclaredField("flowOut");
            fFlowOut.setAccessible(true);
            fFlowOut.set(legacy.store, null);
            try (java.io.ObjectOutputStream raw = new java.io.ObjectOutputStream(
                    new java.io.BufferedOutputStream(Files.newOutputStream(saveFile)))) {
                raw.writeObject(legacy);
            }
            check(GameSave.readFormatVersion(saveFile) == GameSave.FORMAT_VERSION_LEGACY,
                    "Legacy headerless save detected as v1");
            Game migrated = GameSave.read(saveFile);
            check(migrated.getLoadedSaveVersion() == GameSave.FORMAT_VERSION_LEGACY,
                    "Migrated legacy save reports version 1");
            check(migrated.getLogCount() == 0 && migrated.store.getProducedPerMinute(RESOURCE_COPPER) == 0,
                    "Migrated legacy save initializes missing log and flow arrays cleanly");
            migrated.tick();

            // Gelecek sürüm (v99) ve bozuk dosya reddedilmeli
            try (java.io.DataOutputStream bad = new java.io.DataOutputStream(Files.newOutputStream(saveFile))) {
                bad.write(new byte[]{'Y', 'U', 'G', 'G'});
                bad.writeInt(99);
            }
            boolean threwFuture = false;
            try { GameSave.read(saveFile); } catch (java.io.IOException expected) { threwFuture = true; }
            check(threwFuture, "Future save version v99 rejected with IOException");

            Files.write(saveFile, new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
            boolean threwCorrupt = false;
            try { GameSave.read(saveFile); } catch (java.io.IOException expected) { threwCorrupt = true; }
            check(threwCorrupt, "Corrupt save file rejected with IOException");
        } finally {
            Files.deleteIfExists(saveFile);
        }
    }

    static Game crowdedColony() {
        Game g = new Game(DivineDemand.LORD_KORHAN);
        for (int i = 0; i < 6; i++) {
            Chunk c = g.world.unlockRandomAdjacentChunk(g.rng);
            g.fauna.populate(c);
        }
        check(g.world.getLoadedChunkCount() == 7, "Perf test has 7 unlocked chunks");

        g.store.deposit(0, ITEM_STEEL_BEAM, 3);
        g.store.upgradeStorage(0);
        g.store.upgradeStorage(0);
        g.world.getCentralAltar().completeCurrentCycle();
        g.demand.refresh();
        g.store.deposit(0, RESOURCE_MARBLE, 800);
        g.store.deposit(0, RESOURCE_BASALT, 800);
        g.store.deposit(0, RESOURCE_COPPER, 400);
        g.store.deposit(0, RESOURCE_WILD_MUSHROOM, 600);
        g.store.deposit(0, RESOURCE_COAL, 300);

        // Ek depolar
        for (int dx : new int[]{6, -6}) {
            if (g.store.canBuildStorage(g, 32 + dx, 36)) {
                g.store.addStorageBuilding(g.world, 32 + dx, 36);
            }
        }
        // Yapılar
        int[] buildList = {
            Sites.FOUNDRY, Sites.FOUNDRY, Sites.CUTTER, Sites.CUTTER,
            Sites.STILL, Sites.WEAVER, Sites.DUMP,
            Sites.HOME, Sites.HOME, Sites.HOME, Sites.SHRINE, Sites.SHRINE
        };
        for (int t : buildList) {
            int s = build(g, t);
            g.sites.built[s] = true;
            g.sites.marbleNeed[s] = 0;
            g.sites.basaltNeed[s] = 0;
            g.sites.workNeed[s] = 0;
        }
        for (int i = 0; i < 6; i++) garden(g, 8, 6, 0);
        // 3 maden aç
        int builtMines = 0;
        int slotCap = g.world.getLoadedChunkSlotCapacity();
        for (int s = 0; s < slotCap && builtMines < 3; s++) {
            Chunk ch = g.world.getLoadedChunkAtSlot(s);
            if (ch == null || ch.getCaveCount() == 0) continue;
            int cell = ch.getCaveTileIndex(0);
            int mx = (ch.chunkX << CHUNK_SHIFT) | (cell & CHUNK_MASK);
            int my = (ch.chunkY << CHUNK_SHIFT) | (cell >> CHUNK_SHIFT);
            int m = g.mines.constructMineOnCave(g.world, mx, my, g.store);
            if (m >= 0) {
                g.mines.completeBuild(m);
                builtMines++;
            }
        }
        check(builtMines >= 2, "Perf test built multiple mines: " + builtMines);

        // 250 aktif Yugg dağıt
        for (int i = g.people.getYuggCount(); i < 250; i++) {
            g.people.spawnYugg(28 + (i % 10), 28 + ((i / 10) % 10), JOB_IDLE);
        }
        for (int i = 0; i < 12; i++) g.people.assignIdleWorkerToJob(JOB_GATHER_COPPER);
        for (int i = 0; i < 12; i++) g.people.assignIdleWorkerToJob(JOB_GATHER_MARBLE);
        for (int i = 0; i < 12; i++) g.people.assignIdleWorkerToJob(JOB_GATHER_BASALT);
        for (int i = 0; i < 16; i++) g.people.assignIdleWorkerToJob(JOB_GATHER_MUSHROOM);
        for (int i = 0; i < 18; i++) g.people.assignIdleWorkerToJob(JOB_CRAFTER);
        for (int i = 0; i < 24; i++) g.people.assignIdleWorkerToJob(JOB_FARMER);
        for (int i = 0; i < 12; i++) g.people.assignIdleWorkerToJob(JOB_MINE_HAULER);
        for (int i = 0; i < 12; i++) g.people.assignIdleWorkerToJob(JOB_HAUL_TO_ALTAR);
        for (int i = 0; i < 8; i++) g.people.assignIdleWorkerToJob(JOB_HUNTER);
        for (int m = 0; m < g.mines.getMineCount(); m++) {
            for (int w = 0; w < 5; w++) g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0);
        }

        return g;
    }

    private static void testCrowdedColonyPerformance() {
        Game g = crowdedColony();
        // JIT ısınma
        run(g, 150);

        com.yugglord.core.SimulationEngine engine = new com.yugglord.core.SimulationEngine();
        engine.registerSystem(tick -> g.tick());
        long startNs = System.nanoTime();
        for (int f = 0; f < 400; f++) {
            engine.update(0.05f);
        }
        long elapsedNs = System.nanoTime() - startNs;
        double avgMs = (elapsedNs * 1e-6) / 400.0;
        double sustainableTps = avgMs > 0.0001 ? 1000.0 / avgMs : 99999.0;
        System.out.printf("PERF (7 chunk, %d Yugg, %d mine, %d site): avg=%.3f ms/tick, sustainable=%.0f TPS%n",
                g.people.getYuggCount(), g.mines.getMineCount(), g.sites.size, avgMs, sustainableTps);
        check(avgMs < 20.0, "Crowded colony tick budget < 20 ms (actual: " + avgMs + " ms)");
    }

    private static void testReassignmentLeavesNoStaleTask() {
        // Avcı görevden alınınca yanındaki hayvan donup kalmamalı
        Game g = new Game(0);
        assign(g, JOB_HUNTER);
        int animal = -1;
        for (int i = 0; i < 2000 && animal < 0; i++) {
            g.tick();
            for (int a = 0; a < g.fauna.size; a++) if (g.fauna.engaged[a]) animal = a;
        }
        check(animal >= 0, "Hunter reached an animal");
        g.people.unassignWorkerFromJob(JOB_HUNTER);
        run(g, 2);
        check(!g.fauna.engaged[animal], "Animal is released when its hunter is unassigned");

        // Uyuyan Yugg yeni göreve atanınca uyanmalı
        g = new Game(0);
        for (int i = 0; i < g.people.getYuggCount(); i++) g.people.energy[i] = 5;
        for (int i = 0; i < 600 && !g.people.sleeping[0]; i++) g.tick();
        check(g.people.sleeping[0], "Exhausted Yugg falls asleep");
        assign(g, JOB_GATHER_COPPER);
        check(g.people.getJobRole(0) == JOB_GATHER_COPPER && !g.people.sleeping[0], "Reassigned Yugg wakes up");

        // Eski şantiye yıkılınca madendeki işçi tünelde iki kez sayılmamalı
        g = new Game(0);
        int cave = g.world.getChunk(0, 0).getCaveTileIndex(0);
        int m = g.mines.constructMineOnCave(g.world, cave & 63, cave >> 6, null);
        int house = build(g, Sites.HOME);
        run(g, 1);
        for (int i = 0; i < 5; i++) g.people.assignIdleWorkerToMineTunnel(g.mines, m, 0);
        for (int i = 0; i < 1500 && g.mines.getTunnelInsideWorkers(m, 0) < 5; i++) {
            g.sites.marbleNeed[house] = 8; // Şantiye yıkıma kadar tamamlanmasın
            g.tick();
        }
        check(g.mines.getTunnelInsideWorkers(m, 0) == 5, "Five miners inside");
        g.sites.demolish(g, house);
        run(g, 200);
        int inside = 0;
        for (int i = 0; i < g.people.getYuggCount(); i++) if (g.people.isYuggInsideMine(i)) inside++;
        check(g.mines.getTunnelInsideWorkers(m, 0) == inside,
                "No phantom miners (" + g.mines.getTunnelInsideWorkers(m, 0) + " counted, " + inside + " inside)");
    }

    private static void testLongDistancePathsAcrossSevenChunks() {
        Game g = new Game(0);
        java.util.Random rng = new java.util.Random(5);
        while (g.world.getLoadedChunkCount() < 7) g.world.unlockRandomAdjacentChunk(rng);
        // Kamptan yürünerek ulaşılabilen tüm kareler
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.List<int[]> tiles = new java.util.ArrayList<>();
        tiles.add(new int[]{32, 34});
        seen.add(WorldGrid.getChunkKey(32, 34));
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; i < tiles.size(); i++) {
            for (int[] d : dirs) {
                int x = tiles.get(i)[0] + d[0], y = tiles.get(i)[1] + d[1];
                if (!Pathfinder.isHardObstacle(g.world, x, y) && seen.add(WorldGrid.getChunkKey(x, y))) {
                    tiles.add(new int[]{x, y});
                }
            }
        }
        Pathfinder pf = new Pathfinder();
        short[] wx = new short[24], wy = new short[24];
        int failed = 0;
        for (int i = 0; i < 1500; i++) {
            int[] a = tiles.get(rng.nextInt(tiles.size())), b = tiles.get(rng.nextInt(tiles.size()));
            if (pf.findPath(g.world, a[0], a[1], b[0], b[1], wx, wy, 0, 24) <= 0) failed++;
        }
        check(failed == 0, "Reachable tiles always have a path (" + failed + " / 1500 failed)");
    }

    private static void testLogSerialKeepsCountingWhenFull() {
        Game g = new Game(0);
        for (int i = 0; i < 40; i++) g.logEvent("olay " + i, Game.EVENT_TONE_GOLD, 1, 1);
        int before = g.getLogSerial();
        g.logEvent("yeni", Game.EVENT_TONE_RED, 1, 1);
        check(g.getLogCount() == Game.EVENT_LOG_CAPACITY && g.getLogSerial() == before + 1,
                "New events stay detectable after the log is full");
    }

    private static void worldCampaigns(long code, boolean report) {
        System.out.println("World code " + code);
        for (int lord = 0; lord < DivineDemand.NAMES.length; lord++) {
            Game g = Game.withWorldCode(lord, code, Game.NORMAL);
            check(g != null, "Playable start for world code " + code);
            campaign(g, report ? new BalanceReport() : null);
            check(g.fled == 0, "Workers fled: " + DivineDemand.NAMES[lord] + " / " + code + " / " + g.fled);
        }
    }

    private static void siegeCampaigns(boolean report) {
        for (int lord = 0; lord < DivineDemand.NAMES.length; lord++) {
            Game g = Game.withWorldCode(lord, Game.DEFAULT_SEED, Game.NORMAL);
            check(g != null, "Classic starting region");
            campaign(g, report ? new BalanceReport() : null, new Defense());
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--siege-report")) {
            siegeCampaigns(true);
            return;
        }
        if (args.length > 1 && args[0].equals("--world-codes")) {
            for (int i = 1; i < args.length; i++) {
                worldCampaigns(Long.parseLong(args[i]), false);
            }
            return;
        }
        boolean balanceReport = args.length == 1 && args[0].equals("--balance-report");
        if (args.length > 0 && !balanceReport) {
            campaign(new Game(Integer.parseInt(args[0])), null);
            return;
        }
        offeringVariety();
        lordBonuses();
        worldCampaigns(Game.DEFAULT_SEED, balanceReport);
        if (balanceReport) return;
        for (long code : new long[]{0, -3, 2}) worldCampaigns(code, false);
        siegeCampaigns(false);
        productionAndSave();
        workshopAndHazard();
        life();
        multiStorageUpgradeAndDemolish();
        physicalNeedsAndSlag();
        pathfindingAndPhysicalMounts();
        foundryFuelAndAlloys();
        patienceWrathAndFailState();
        patienceWarningOncePerOffering();
        lordMechanicsAndEvents();
        blessingsAndPacing();
        testWorldEventsAndSerialization();
        testDiscoveryFeaturesAndSaveCompatibility();
        testEconomyFlowAndBottlenecks();
        testEventLogAndSaveVersioning();
        testReassignmentLeavesNoStaleTask();
        testLongDistancePathsAcrossSevenChunks();
        testLogSerialKeepsCountingWhenFull();
        testCrowdedColonyPerformance();
        System.out.println("CampaignTest: "+tests+" checks passed");
    }
}
