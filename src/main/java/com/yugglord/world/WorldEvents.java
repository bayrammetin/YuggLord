package com.yugglord.world;

/**
 * Simülasyon -> Görsel katman için sabit kapasiteli, Zero-GC olay halka tamponu (Ring Buffer).
 * Kayıt/serileştirme (GameSave) kapsamı dışındadır; world/ sınıfında yalnızca ilkel diziler tutar.
 */
public final class WorldEvents {
    public static final int CAPACITY = 128;

    public static final byte EVT_DELIVERY = 1;
    public static final byte EVT_SPEND = 2;
    public static final byte EVT_CRAFT_DONE = 3;
    public static final byte EVT_HARVEST = 4;
    public static final byte EVT_MINE_PRODUCE = 5;
    public static final byte EVT_ALTAR_OFFER = 6;
    public static final byte EVT_CYCLE_COMPLETE = 7;
    public static final byte EVT_SACRIFICE = 8;
    public static final byte EVT_MINE_HAZARD = 9;
    public static final byte EVT_LORD_WRATH = 10;
    public static final byte EVT_BUILD_COMPLETE = 11;
    public static final byte EVT_FIGHT_OR_FLEE = 12;
    public static final byte EVT_RUIN_INSPECTED = 13;
    public static final byte EVT_VEIN_HAZARD = 14;
    public static final byte EVT_LAIR_RESOLVED = 15;
    /** extra 1 doğum, 0 göç. */
    public static final byte EVT_YUGG_JOINED = 16;
    /** extra asker türü. */
    public static final byte EVT_SOLDIER_READY = 17;
    /** Askerlere yürüme veya (extra 1) saldırı emri. */
    public static final byte EVT_ORDER = 18;
    /** Saldırı olayları; extra canavar türüdür (asker ölümünde asker türü). */
    public static final byte EVT_BEAST_ARRIVES = 19, EVT_BEAST_HIT = 20, EVT_BEAST_HURT = 21, EVT_BEAST_DIES = 22,
            EVT_QUAKE = 23, EVT_COLLAPSE = 24, EVT_SOLDIER_DIES = 25;
    public static final byte EVT_PATIENCE_WARNING = 26;

    private final byte[] kind = new byte[CAPACITY];
    private final float[] wx = new float[CAPACITY];
    private final float[] wy = new float[CAPACITY];
    private final byte[] item = new byte[CAPACITY];
    private final int[] amount = new int[CAPACITY];
    private final int[] extra = new int[CAPACITY];

    private int head;
    private int count;

    public void push(byte kind, float x, float y, byte item, int amount, int extra) {
        int slot;
        if (count < CAPACITY) {
            slot = (head + count) % CAPACITY;
            count++;
        } else {
            slot = head;
            head = (head + 1) % CAPACITY;
        }
        this.kind[slot] = kind;
        this.wx[slot] = x;
        this.wy[slot] = y;
        this.item[slot] = item;
        this.amount[slot] = amount;
        this.extra[slot] = extra;
    }

    public int size() {
        return count;
    }

    public boolean isEmpty() {
        return count == 0;
    }

    public void clear() {
        head = 0;
        count = 0;
    }

    private int idx(int i) {
        return (head + i) % CAPACITY;
    }

    public byte kind(int i) {
        return kind[idx(i)];
    }

    public float x(int i) {
        return wx[idx(i)];
    }

    public float y(int i) {
        return wy[idx(i)];
    }

    public byte item(int i) {
        return item[idx(i)];
    }

    public int amount(int i) {
        return amount[idx(i)];
    }

    public int extra(int i) {
        return extra[idx(i)];
    }
}
