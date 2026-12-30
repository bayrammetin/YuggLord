package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Hazır deneme kolonisi her lordda eksiksiz kurulmalı ve kendi başına ayakta kalmalıdır. */
public class ScenarioTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static void colony(int lord) {
        Game g = Scenario.afterThirdOffering(lord);
        String who = DivineDemand.NAMES[lord] + ": ";
        check(g.demand.level() == 3 && !g.demand.hasPendingBlessingChoice() && g.demand.getChosenBlessingCount() == 3, who + "üç sunu ve üç lütuf");
        for (int t = 0; t < Sites.NAMES.length; t++) check(t == Sites.FARM || g.sites.count[t] > 0, who + "yapı eksik: " + Sites.NAMES[t]);
        for (int i = 0; i < g.sites.size; i++) check(g.sites.built[i], who + "şantiye kaldı");
        int doors = g.sites.size + g.store.getStorageCount() + g.mines.getMineCount();
        check(Plot.reachableDoors(g) == doors, who + "ulaşılamayan kapı var");
        check(g.roads.waitingCount() == 0 && g.roads.pathCount() > 100 && Wagons.railAt(g, 0) && g.wagons.size == 2, who + "yollar ve vagonlar");
        for (int i = 0; i < g.sites.size; i++) if (g.sites.type[i] == Sites.BARN) check(g.fauna.herd(i) >= 4, who + "ahır boş");
        for (byte job = JOB_GATHER_MARBLE; job < TOTAL_JOB_TYPES; job++) check(job == JOB_HAUL_TO_ALTAR || g.people.getJobCount(job) > 0, who + "görev boş: " + job);
        for (byte k = 1; k <= LAST_ITEM; k++) check(k == ITEM_SLAG || g.store.getTotalStoredAcrossAll(k) >= Scenario.STOCK, who + "stok eksik: " + k);
        check(g.siege.waitingForArmy(g) && g.siege.size == 0, who + "ilk canavarı oyuncu başlatır");
        int patience = g.demand.patienceTicks, visits = 0;
        for (int i = 0; i < 12000; i++) {
            g.tick();
            if (g.trade.isHere()) visits++;
        }
        check(!g.gameOver && g.people.getYuggCount() >= Scenario.YUGGS && g.obedience >= 50, who + "koloni on dakikada geriledi: " + g.people.getYuggCount() + " Yugg, itaat " + g.obedience);
        check(g.demand.level() == 3 && g.demand.patienceTicks == patience && visits > 0, who + "sunu bekler, tüccar gelir");
        System.out.println(who + g.people.getYuggCount() + " Yugg, itaat " + g.obedience + ", yatak " + g.beds());
    }

    public static void main(String[] args) {
        for (int lord = 0; lord < 3; lord++) colony(lord);
        System.out.println("ScenarioTest: " + tests + " checks passed");
    }
}
