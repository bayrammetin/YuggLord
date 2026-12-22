package com.yugglord.world;

import static com.yugglord.world.TileConstants.*;

/** Quotas use the altar's cycle counters. Excess cargo goes back into storage. */
public final class DivineDemand implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public static final int ASCENSION = 6;
    public static final String[] NAMES = {"Korhan", "Taşata", "Morya"};
    public static final String[] TITLES = {"Savaş Lordu", "Anıt Lordu", "Ritüel Lordu"};
    public static final String[] GIFTS = {"", "İşleme ve tarım", "Döküm kanalları",
            "Raylı vagonlar", "Çift hasat", "Güçlü taşıyıcılar", "Yükseliş"};
    private static final byte[][] GOODS = {
        {RESOURCE_COPPER, ITEM_REFINED_COPPER, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_IRON, RESOURCE_RAMTIN},
        {RESOURCE_MARBLE, ITEM_BASALT_BLOCK, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_BRAMIT, RESOURCE_RAMTIN},
        {RESOURCE_WILD_MUSHROOM, ITEM_MUSHROOM_LIQUOR, RESOURCE_COAL, RESOURCE_TIN, RESOURCE_BRAMIT, RESOURCE_RAMTIN}
    };
    private static final byte[] SPECIALTY = {ITEM_REFINED_COPPER, ITEM_BASALT_BLOCK, ITEM_MUSHROOM_LIQUOR};
    public final int lord;
    private final CentralAltar altar;
    public int[] quota = new int[MAX_ITEM_TYPES];
    public int sacrifices;

    private void readObject(java.io.ObjectInputStream in) throws java.io.IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (quota == null) {
            quota = new int[MAX_ITEM_TYPES];
        } else if (quota.length != MAX_ITEM_TYPES) {
            quota = java.util.Arrays.copyOf(quota, MAX_ITEM_TYPES);
        }
    }

    public DivineDemand(int lord, CentralAltar altar) {
        this.lord = lord;
        this.altar = altar;
        refresh();
    }

    public int level() { return altar.getCompletedDemandCycles(); }

    public void refresh() {
        int n = level();
        java.util.Arrays.fill(quota, 0);
        quota[GOODS[lord][Math.min(n, ASCENSION - 1)]] = n == 0 ? 20 : 4 + 2 * n;
        if (n >= 2) quota[SPECIALTY[lord]] = 4 * n;
        if (n >= 3) quota[lord == 1 ? RESOURCE_MARBLE : RESOURCE_BASALT] = 10 * n;
        sacrifices = lord == 2 && n >= 1 ? 1 + n / 3 : 0;
    }

    public int remaining(byte item) {
        return Math.max(0, quota[item] - altar.getCurrentOfferedAmount(item));
    }

    public int sacrificesLeft() { return Math.max(0, sacrifices - altar.getCurrentCycleSacrifices()); }

    public int percent() {
        int total = sacrifices, left = sacrificesLeft();
        for (byte k = 1; k < MAX_ITEM_TYPES; k++) {
            total += quota[k];
            left += remaining(k);
        }
        return 100 * (total - left) / total;
    }
}
