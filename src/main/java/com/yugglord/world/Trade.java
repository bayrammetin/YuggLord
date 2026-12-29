package com.yugglord.world;

import static com.yugglord.core.Lang.t;
import static com.yugglord.world.TileConstants.*;

/**
 * Pazara uğrayan gezgin tüccar. Belirli aralıkla gelir, üç takas önerir, süresi dolunca gider. Kolonide para yoktur:
 * ürün verilir, ürün alınır. Tüccarın payı yüzünden üretmek hep takastan kârlıdır; takas eksik kalanı tamamlar.
 */
public final class Trade implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int OFFERS = 3, STAY_TICKS = 1800, AWAY_TICKS = 3000;
    private static final int FIRST_VISIT = 400, MARGIN_PERCENT = 140, SURPLUS = 10;
    /** Ürün numarasına göre değer; 0 olan alınıp satılmaz. */
    private static final int[] VALUE = {0, 1, 1, 1, 1, 3, 3, 0, 3, 0, 1, 2, 2, 5, 5, 4, 3, 2, 5, 6, 14, 6, 8, 12, 12, 0, 1, 2, 2, 0, 5, 4, 6, 9, 9, 5, 9, 12};
    private static final byte[] BASICS = {RESOURCE_MARBLE, RESOURCE_BASALT, RESOURCE_COPPER, RESOURCE_WILD_MUSHROOM};

    private boolean here;
    private int clock = FIRST_VISIT;
    /** Verilecek ve alınacak ürünler; yapılan takasın alınacağı 0'dır. */
    private final byte[] give = new byte[OFFERS], get = new byte[OFFERS];
    private final int[] giveAmount = new int[OFFERS], getAmount = new int[OFFERS];

    public boolean isHere() { return here; }
    /** Tüccarın gelmesine veya gitmesine kalan süre. */
    public int ticksLeft() { return clock; }
    public int ticksHere() { return here ? STAY_TICKS - clock : 0; }
    public boolean isOpen(int k) { return here && get[k] != RESOURCE_NONE; }
    public byte giveItem(int k) { return give[k]; }
    public byte getItem(int k) { return get[k]; }
    public int giveAmount(int k) { return giveAmount[k]; }
    public int getAmount(int k) { return getAmount[k]; }
    public static boolean isTraded(byte item) { return item < VALUE.length && VALUE[item] > 0; }

    /** Tüccarın uğradığı pazar: ilk kurulan; yoksa -1. */
    public static int market(Game g) {
        if (g.sites.count[Sites.MARKET] == 0) return -1;
        for (int i = 0; i < g.sites.size; i++) if (g.sites.built[i] && g.sites.type[i] == Sites.MARKET) return i;
        return -1;
    }

    void tick(Game g) {
        int m = market(g);
        if (m < 0) {
            here = false;
            clock = FIRST_VISIT;
            return;
        }
        if (g.underAttack() && !here) return; // Saldırı sürerken yola çıkmaz
        if (--clock > 0) return;
        here = !here;
        clock = here ? STAY_TICKS : AWAY_TICKS;
        if (!here) return;
        for (int k = 0; k < OFFERS; k++) offer(g, k);
        g.announce(t("game.tuccarGeldi"), Game.EVENT_TONE_GOLD, g.sites.frontX(m), g.sites.frontY(m));
    }

    private static int spare(Game g, byte item) { return g.store.getTotalStoredAcrossAll(item) - g.demand.remaining(item); }

    /** Tüccar sunuda eksik olanı ve depoda azalanı daha sık getirir; değerli ürünler ilerledikçe gelir. */
    private void offer(Game g, int k) {
        int richest = 2 + 2 * g.demand.level(), total = 0;
        int[] weight = new int[VALUE.length];
        for (byte i = 1; i < VALUE.length; i++) {
            if (VALUE[i] == 0 || VALUE[i] > richest) continue;
            weight[i] = spare(g, i) < 0 ? 8 : spare(g, i) < SURPLUS ? 3 : 1;
            for (int o = 0; o < k; o++) if (get[o] == i) weight[i] = 0;
            total += weight[i];
        }
        get[k] = pick(g, weight, total);
        weight = new int[VALUE.length];
        total = 0;
        int worth = 24 + 12 * g.demand.level();
        getAmount[k] = Math.max(1, worth / VALUE[get[k]]);
        int price = getAmount[k] * VALUE[get[k]] * MARGIN_PERCENT;
        for (byte i = 1; i < VALUE.length; i++) {
            if (VALUE[i] == 0 || i == get[k] || spare(g, i) < Math.max(SURPLUS, price / (100 * VALUE[i]) + 1)) continue;
            total += weight[i] = 2;
        }
        if (total == 0) for (byte i : BASICS) if (i != get[k]) total += weight[i] = 1; // Elde fazlası yoksa ham madde ister
        give[k] = pick(g, weight, total);
        giveAmount[k] = (price + 100 * VALUE[give[k]] - 1) / (100 * VALUE[give[k]]);
    }

    private static byte pick(Game g, int[] weight, int total) {
        int n = g.rng.nextInt(total);
        byte i = 0;
        while (n >= weight[i]) n -= weight[i++];
        return i;
    }

    public boolean canAfford(Game g, int k) { return isOpen(k) && g.store.hasEnoughAcrossAll(give[k], giveAmount[k]); }

    /** Verilen depodan çıkınca alınan sığmalı. */
    public boolean hasRoom(Game g, int k) {
        return g.store.getTotalRemainingSpaceAcrossAll() + giveAmount[k] >= getAmount[k] && g.store.getRemainingSpaceFor(get[k]) >= getAmount[k];
    }

    public boolean accept(Game g, int k) {
        int m = market(g);
        if (m < 0 || !canAfford(g, k) || !hasRoom(g, k)) return false;
        float x = g.sites.frontX(m) + .5f, y = g.sites.frontY(m) + .5f;
        g.store.withdrawAcrossAll(give[k], giveAmount[k]);
        g.store.depositNearest(g.sites.x[m], g.sites.y[m], get[k], getAmount[k]);
        g.emit(WorldEvents.EVT_SPEND, x, y, give[k], giveAmount[k], 0);
        g.emit(WorldEvents.EVT_DELIVERY, x, y, get[k], getAmount[k], 0);
        get[k] = RESOURCE_NONE;
        return true;
    }
}
