package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/**
 * Göç ve doğum. İkisi de her saniye biriken birer sayaçtır; böylece dakikada üç doğum bir anda değil,
 * yirmi saniyede bir gelir.
 */
public final class Growth implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int MIGRATION_OBEDIENCE = 70, EAGER_OBEDIENCE = 80, BIRTH_OBEDIENCE = 55;
    /** Bir dakikada bir doğum için gereken Yugg sayısı; besin çeşidi arttıkça düşer. */
    private static final int[] YUGGS_PER_BIRTH = {20, 20, 17, 15};
    private static final byte[] FOODS = {RESOURCE_WILD_MUSHROOM, ITEM_MEAT, ITEM_MUSHROOM_LIQUOR};
    /** Koloni bu sayının altına inerse itaate bakılmadan yardım gelir. */
    private static final int RESCUE = 4;
    public static final int VICTORY_MIGRANTS = 3;
    private static final int MINUTE = 60 * 100;

    private int migrantProgress, birthProgress;

    /** Likörün yalnızca sunudan artanı sofraya gider. */
    private static int stock(Game g, byte food) {
        int n = g.store.getTotalStoredAcrossAll(food);
        return food == ITEM_MUSHROOM_LIQUOR ? Math.max(0, n - g.demand.remaining(food)) : n;
    }

    public static int food(Game g) {
        return stock(g, RESOURCE_WILD_MUSHROOM) + stock(g, ITEM_MEAT);
    }

    /** Koloniye yetecek kadar bulunan besin çeşidi sayısı: 0..3. */
    public static int variety(Game g) {
        int enough = Math.max(5, g.people.getYuggCount() / 4), n = 0;
        for (byte f : FOODS) if (stock(g, f) >= enough) n++;
        return n;
    }

    public static int yuggsPerBirth(Game g) {
        return YUGGS_PER_BIRTH[variety(g)];
    }

    private static int haste(Game g) {
        return g.demand.hasBlessing(Blessings.BLOOD_FRENZY) ? 150 : 100;
    }

    private static boolean stopped(Game g) {
        return g.gameOver || g.people.getYuggCount() == 0 || g.obedience < Game.OBEDIENCE_COLLAPSE_THRESHOLD || g.underAttack()
                || g.people.getYuggCount() >= Math.min(g.beds(), YuggColonyManager.MAX_YUGGS);
    }

    /** Dakikadaki göçmen sayısı, yüzde olarak. */
    public static int migrationRate(Game g) {
        if (stopped(g)) return 0;
        if (g.people.getYuggCount() < RESCUE) return 200;
        return g.obedience < MIGRATION_OBEDIENCE ? 0 : haste(g) * (g.obedience >= EAGER_OBEDIENCE ? 150 : 100) / 100;
    }

    /** Dakikadaki doğum sayısı, yüzde olarak. Yugg başına bir öğün yoksa kıtlık oranında azalır. */
    public static int birthRate(Game g) {
        int n = g.people.getYuggCount(), food = food(g);
        if (stopped(g) || n < RESCUE || food < 2 || g.obedience < BIRTH_OBEDIENCE) return 0;
        int plenty = food > 3 * n ? 125 : food < n ? 100 * food / n : 100;
        return n * haste(g) * plenty / 100 / yuggsPerBirth(g);
    }

    /** Saniyede bir çağrılır. */
    void second(Game g) {
        migrantProgress += migrationRate(g);
        if (migrantProgress >= MINUTE) {
            migrantProgress -= MINUTE;
            arrive(g);
        }
        birthProgress += birthRate(g);
        if (birthProgress >= MINUTE) {
            birthProgress -= MINUTE;
            feast(g);
            g.people.spawnYugg(32, 33, JOB_IDLE);
            g.births++;
            g.emit(WorldEvents.EVT_YUGG_JOINED, 32.5f, 33.5f, RESOURCE_NONE, 1, 1);
        }
    }

    private static void arrive(Game g) {
        g.people.spawnYugg(32, 37, JOB_IDLE);
        g.migrants++;
        g.emit(WorldEvents.EVT_YUGG_JOINED, 32.5f, 37.5f, RESOURCE_NONE, 1, 0);
    }

    /** Doğum en az iki öğün yer; bulunan her çeşitten birer tane. */
    private static void feast(Game g) {
        int eaten = 0;
        for (byte f : FOODS) if (stock(g, f) > 0) eaten += g.store.withdrawNearest(32, 33, f, 1);
        for (byte f : FOODS) if (eaten < 2 && stock(g, f) > 0) eaten += g.store.withdrawNearest(32, 33, f, 2 - eaten);
    }

    /** Canavar yenilince ünü duyan göçmenler yatak elverdiğince birlikte gelir. */
    int celebrate(Game g) {
        int room = Math.min(g.beds(), YuggColonyManager.MAX_YUGGS) - g.people.getYuggCount(), n = Math.clamp(room, 0, VICTORY_MIGRANTS);
        for (int i = 0; i < n; i++) arrive(g);
        return n;
    }
}
