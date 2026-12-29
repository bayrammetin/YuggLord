package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Şenlik evi ve pazar: neşe yalnızca kazandırır, sunu likörü içilmez, takas dengeli ve depoya sığarsa yapılır. */
public class LifeTest {
    private static int tests;

    private static void check(boolean ok, String message) {
        tests++;
        if (!ok) throw new AssertionError(message);
    }

    private static int stock(Game g, byte item) { return g.store.getTotalStoredAcrossAll(item); }

    private static Game with(int type) {
        Game g = RoadTest.open(2);
        check(g.sites.build(g, type, 30, 45), "Yapı iki sunudan sonra kurulur");
        g.sites.completeBuild(0);
        return g;
    }

    private static void tavern() throws Exception {
        Game early = RoadTest.open(1);
        check(!early.sites.build(early, Sites.TAVERN, 30, 45), "Şenlik evi ikinci sunudan önce kapalı");
        Game g = with(Sites.TAVERN);
        for (int k = 0; k < 600; k++) g.tick();
        check(g.people.joyfulCount() == 0, "Likör yoksa kimse neşelenmez");
        g.store.deposit(0, ITEM_MUSHROOM_LIQUOR, 4);
        int most = 0;
        for (int k = 0; k < 1500; k++) {
            if (k % 100 == 0) Cheats.heal(g);
            g.tick();
            most = Math.max(most, g.people.guests(0));
        }
        check(g.people.joyfulCount() == 4 && stock(g, ITEM_MUSHROOM_LIQUOR) == 0, "Her konuk bir likör içer: " + g.people.joyfulCount());
        check(most <= Tavern.GUESTS, "Konuk sınırı aşılmaz");
        check(RoadTest.reload(g).people.joyfulCount() == 4, "Neşe kayda girer");
        int[] sum = new int[2], n = new int[2];
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            g.people.hunger[i] = 45;
            g.people.energy[i] = 60;
            g.people.fear[i] = 40;
        }
        g.people.needs(g);
        for (int i = 0; i < g.people.getYuggCount(); i++) {
            int j = g.people.isJoyful(i) ? 1 : 0;
            sum[j] += g.people.obedience[i];
            n[j]++;
        }
        check(sum[1] * n[0] > sum[0] * n[1], "Neşeli Yugg daha itaatkâr");

        g.demand.quota[ITEM_MUSHROOM_LIQUOR] = 20;
        g.store.deposit(0, ITEM_MUSHROOM_LIQUOR, 20);
        for (int k = 0; k < 800; k++) g.tick();
        check(stock(g, ITEM_MUSHROOM_LIQUOR) == 20, "Sunuya ayrılan likör içilmez");
        check(!Tavern.festival(g), "Sunu likörüyle şölen verilmez");
        g.demand.quota[ITEM_MUSHROOM_LIQUOR] = 0;
        g.store.deposit(0, RESOURCE_WILD_MUSHROOM, 60);
        check(Tavern.festival(g) && g.people.joyfulCount() == g.people.getYuggCount(), "Şölen herkesi neşelendirir");
        check(!Tavern.festival(g) && Tavern.restTicks(g) > 0, "Hemen ikinci şölen verilmez");
        check(g.sites.demolish(g, 0), "Şenlik evi yıkılır");
        for (int k = 0; k < 200; k++) g.tick();
    }

    private static void market() throws Exception {
        Game g = with(Sites.MARKET);
        check(!g.trade.isHere(), "Tüccar hemen gelmez");
        int visits = 0, trades = 0;
        for (int round = 0; round < 40; round++) {
            for (int k = 0; k < Trade.AWAY_TICKS + 10 && !g.trade.isHere(); k++) g.trade.tick(g);
            check(g.trade.isHere(), "Tüccar gelir");
            visits++;
            for (int k = 0; k < Trade.OFFERS; k++) {
                byte give = g.trade.giveItem(k), get = g.trade.getItem(k);
                check(g.trade.isOpen(k) && give != get && g.trade.giveAmount(k) > 0 && g.trade.getAmount(k) > 0, "Takas anlamlı");
                check(Trade.isTraded(give) && Trade.isTraded(get) && get != ITEM_RUNE_CORE && get != ITEM_GLOWING_MUSHROOM_EXTRACT, "Son aşama ürünleri satılmaz");
                for (int o = 0; o < k; o++) check(g.trade.getItem(o) != get || !g.trade.isOpen(o), "Öneriler farklı");
                g.store.withdrawAcrossAll(give, stock(g, give));
                check(!g.trade.accept(g, k), "Ürün yoksa takas olmaz");
                g.store.deposit(0, give, g.trade.giveAmount(k));
                int before = stock(g, get), amount = g.trade.getAmount(k);
                if (!g.trade.hasRoom(g, k)) continue;
                check(g.trade.accept(g, k) && stock(g, give) == 0 && stock(g, get) == before + amount, "Takas malı değiştirir");
                check(!g.trade.isOpen(k) && !g.trade.accept(g, k), "Öneri bir kez geçerli");
                trades++;
                g.store.withdrawAcrossAll(get, amount);
            }
            if (round == 0) check(RoadTest.reload(g).trade.isHere(), "Tüccar kayda girer");
            for (int k = 0; k < Trade.STAY_TICKS + 10 && g.trade.isHere(); k++) g.trade.tick(g);
            check(!g.trade.isHere(), "Tüccar gider");
        }
        check(visits == 40 && trades > 60, "Takaslar yapıldı: " + trades);
        g.sites.demolish(g, 0);
        for (int k = 0; k < Trade.AWAY_TICKS * 2; k++) g.trade.tick(g);
        check(!g.trade.isHere(), "Pazar yoksa tüccar gelmez");
    }

    /** v0.8 kaydında bu alanların hiçbiri yoktur. */
    private static void oldSave() throws Exception {
        Game g = RoadTest.open(0);
        g.roads = null;
        g.wagons = null;
        g.trade = null;
        var joy = YuggColonyManager.class.getDeclaredField("joy");
        joy.setAccessible(true);
        joy.set(g.people, null);
        Game back = RoadTest.reload(g);
        for (int k = 0; k < 200; k++) back.tick();
        check(back.roads.pathCount() == 0 && back.wagons.size == 0 && !back.trade.isHere() && back.people.joyfulCount() == 0, "Eski kayıt açılır ve ilerler");
        check(back.roads.lay(back, Roads.PATH, 10, 40, 14, 40) == 5, "Eski kayıtta da patika döşenir");
    }

    public static void main(String[] args) throws Exception {
        tavern();
        market();
        oldSave();
        System.out.println("LifeTest: " + tests + " checks passed");
    }
}
