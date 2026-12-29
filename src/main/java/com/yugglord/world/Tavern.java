package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Şenlik evi: Yugglar sırayla gelip likör içer ve bir süre neşeli kalır. Neşe yalnızca kazandırır; şenlik evi olmayan
 * koloni bir şey kaybetmez. Likörün sunuya ayrılan kısmına dokunulmaz.
 */
public final class Tavern {
    private Tavern() { }

    /** Bir evdeki en çok konuk, konuğun kalma süresi ve neşenin saniye olarak süresi. */
    public static final int GUESTS = 5, STAY_TICKS = 160, JOY_SECONDS = 300;
    public static final int OBEDIENCE = 10, SPEED_PERCENT = 10;
    public static final int FESTIVAL_LIQUOR = 6, FESTIVAL_FOOD = 12, FESTIVAL_REST_TICKS = 4800, FESTIVAL_CALM = 30;

    public static int liquor(Game g) { return Math.max(0, g.store.getTotalStoredAcrossAll(ITEM_MUSHROOM_LIQUOR) - g.demand.remaining(ITEM_MUSHROOM_LIQUOR)); }
    private static int food(Game g) { return Math.max(0, g.store.getTotalStoredAcrossAll(RESOURCE_WILD_MUSHROOM) - g.demand.remaining(RESOURCE_WILD_MUSHROOM)); }

    public static int restTicks(Game g) { return (int) Math.max(0, g.festivalReady - g.time); }
    public static boolean canAfford(Game g) { return liquor(g) >= FESTIVAL_LIQUOR && food(g) >= FESTIVAL_FOOD; }

    /** Bütün koloni birden neşelenir ve sakinleşir. */
    public static boolean festival(Game g) {
        if (g.sites.count[Sites.TAVERN] == 0 || restTicks(g) > 0 || g.underAttack() || !canAfford(g)) return false;
        g.store.withdrawAcrossAll(ITEM_MUSHROOM_LIQUOR, FESTIVAL_LIQUOR);
        g.store.withdrawAcrossAll(RESOURCE_WILD_MUSHROOM, FESTIVAL_FOOD);
        g.festivalReady = g.time + FESTIVAL_REST_TICKS;
        g.people.cheerAll();
        return true;
    }
}
