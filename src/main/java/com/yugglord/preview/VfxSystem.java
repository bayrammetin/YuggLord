package com.yugglord.preview;

import static com.yugglord.core.Lang.t;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.yugglord.world.*;
import static com.yugglord.preview.Art.*;
import static com.yugglord.world.TileConstants.*;

/**
 * Sabit kapasiteli, havuzlu (Zero-GC) parçacık efektleri, yüzen bildirimler ve kamera sarsıntısı yöneticisi.
 */
final class VfxSystem {
    static final int MAX_PARTICLES = 384;
    static final int BURST_RESERVE = 64;
    static final int MAX_FLOATS = 48;

    static final byte SHAPE_SMOKE = 0;
    static final byte SHAPE_SPARK = 1;
    static final byte SHAPE_GLOW = 2;
    /** Baca dumanı ve maden tozu; her birinin BuildingArt.PUFFS çeşidi vardır. */
    static final byte SHAPE_PLUME = 3;
    static final byte SHAPE_DUST = SHAPE_PLUME + BuildingArt.PUFFS;

    private static final int COLOR_SMOKE = 0x5c616b;
    private static final int COLOR_DARK_SMOKE = 0x2b2126;
    private static final int COLOR_CRIMSON_SMOKE = 0x7c202a;
    private static final int COLOR_EMBER = 0xff9a38;
    private static final int COLOR_SPARK_HOT = 0xffe28a;
    private static final int COLOR_RED_WARN = 0xff4640;
    private static final int COLOR_DUST_STONE = 0x9aa4b2;
    private static final int COLOR_DUST_DIRT = 0xa88b6d;
    private static final int COLOR_DUST_COPPER = 0xd98752;
    private static final int COLOR_DUST_MARBLE = 0xe2dfd5;
    private static final int COLOR_DUST_BASALT = 0x626b78;
    private static final int COLOR_DUST_MUSHROOM = 0x8dc99d;
    private static final int COLOR_GOLD_SHIMMER = 0xffd25a;
    private static final int COLOR_RITUAL = 0xd6a4ff;

    // SoA parçacık havuzu
    private final float[] px = new float[MAX_PARTICLES];
    private final float[] py = new float[MAX_PARTICLES];
    private final float[] vx = new float[MAX_PARTICLES];
    private final float[] vy = new float[MAX_PARTICLES];
    private final float[] ay = new float[MAX_PARTICLES];
    private final float[] age = new float[MAX_PARTICLES];
    private final float[] life = new float[MAX_PARTICLES];
    private final float[] size0 = new float[MAX_PARTICLES];
    private final float[] size1 = new float[MAX_PARTICLES];
    private final float[] alpha = new float[MAX_PARTICLES];
    private final int[] color = new int[MAX_PARTICLES];
    private final byte[] shape = new byte[MAX_PARTICLES];
    private int pCount;

    // SoA yüzen bildirim havuzu
    private final float[] fx = new float[MAX_FLOATS];
    private final float[] fy = new float[MAX_FLOATS];
    private final float[] fAge = new float[MAX_FLOATS];
    private final float[] fLife = new float[MAX_FLOATS];
    private final float[] fOffsetY = new float[MAX_FLOATS];
    private final int[] fColor = new int[MAX_FLOATS];
    private final String[] fText = new String[MAX_FLOATS];
    private int fCount;

    // Maden üretim bildirimi birleştirici (ekranı boğmamak için)
    private final int[] mineProdAccum = new int[MineManager.MAX_MINES];
    private final byte[] mineProdItem = new byte[MineManager.MAX_MINES];
    private final float[] mineProdCooldown = new float[MineManager.MAX_MINES];

    // Kamera sarsıntısı
    private float shakeTrauma;
    private float shakeClock;
    private float shakeX;
    private float shakeY;

    // Çevresel yayıcı zamanlayıcısı ve hızlı xorshift32 RNG (Zero-GC)
    /** Playfield doldurur: 0 duruyor, 1 açık, 2 çalışıyor. */
    byte[] siteActivity = new byte[Sites.LIMIT];
    private float ambientTimer;
    private int rngState = 0x5f3759df;

    private float rand01() {
        int x = rngState;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rngState = x;
        return ((x >>> 8) & 0xFFFFFF) / (float) 0x1000000;
    }

    private byte puff(byte shape) {
        return (byte) (shape + (int) (rand01() * BuildingArt.PUFFS));
    }

    private float range(float min, float max) {
        return min + (max - min) * rand01();
    }

    void clear() {
        pCount = 0;
        fCount = 0;
        for (int i = 0; i < MAX_FLOATS; i++) fText[i] = null;
        for (int i = 0; i < MineManager.MAX_MINES; i++) {
            mineProdAccum[i] = 0;
            mineProdItem[i] = RESOURCE_NONE;
            mineProdCooldown[i] = 0f;
        }
        shakeTrauma = 0f;
        shakeClock = 0f;
        shakeX = 0f;
        shakeY = 0f;
        ambientTimer = 0f;
    }

    float shakeX() {
        return shakeX;
    }

    float shakeY() {
        return shakeY;
    }

    void addShake(float amount) {
        if (amount > 0f) {
            shakeTrauma = Math.min(1f, shakeTrauma + amount);
        }
    }

    private void spawn(float x, float y, float velX, float velY, float accY,
                       float duration, float s0, float s1, float a, int col, byte shp, boolean ambient) {
        int limit = ambient ? (MAX_PARTICLES - BURST_RESERVE) : MAX_PARTICLES;
        if (pCount >= limit || duration <= 0f) return;
        int idx = pCount++;
        px[idx] = x;
        py[idx] = y;
        vx[idx] = velX;
        vy[idx] = velY;
        ay[idx] = accY;
        age[idx] = 0f;
        life[idx] = duration;
        size0[idx] = s0;
        size1[idx] = s1;
        alpha[idx] = a;
        color[idx] = col;
        shape[idx] = shp;
    }

    private void spawnFloat(float x, float y, String text, int col, float duration) {
        if (text == null || text.isEmpty()) return;
        int near = 0;
        for (int i = 0; i < fCount; i++) {
            if (fAge[i] < 0.45f && Math.abs(fx[i] - x) < 1.2f && Math.abs(fy[i] - y) < 1.2f) {
                near++;
            }
        }
        float stagger = Math.min(3, near) * 20f;
        int idx;
        if (fCount < MAX_FLOATS) {
            idx = fCount++;
        } else {
            idx = 0;
            float maxAge = fAge[0];
            for (int i = 1; i < MAX_FLOATS; i++) {
                if (fAge[i] > maxAge) {
                    maxAge = fAge[i];
                    idx = i;
                }
            }
        }
        fx[idx] = x;
        fy[idx] = y;
        fAge[idx] = 0f;
        fLife[idx] = duration;
        fOffsetY[idx] = stagger;
        fColor[idx] = col;
        fText[idx] = text;
    }

    private static int resourceDustColor(byte res) {
        return switch (res) {
            case RESOURCE_COPPER -> COLOR_DUST_COPPER;
            case RESOURCE_MARBLE -> COLOR_DUST_MARBLE;
            case RESOURCE_BASALT -> COLOR_DUST_BASALT;
            case RESOURCE_WILD_MUSHROOM -> COLOR_DUST_MUSHROOM;
            case RESOURCE_COAL -> COLOR_DARK_SMOKE;
            default -> COLOR_DUST_STONE;
        };
    }

    private void spawnDustBurst(float x, float y, int count, int col, boolean ambient) {
        for (int i = 0; i < count; i++) {
            spawn(x + range(-0.22f, 0.22f), y + range(-0.15f, 0.15f),
                    range(-0.65f, 0.65f), range(-0.75f, -0.15f), 0.35f,
                    range(0.45f, 0.85f), range(0.20f, 0.32f), range(0.48f, 0.68f),
                    0.72f, col, SHAPE_SMOKE, ambient);
        }
    }

    private void spawnSparkBurst(float x, float y, int count, int col, float speedMul, boolean ambient) {
        for (int i = 0; i < count; i++) {
            float ang = range(0f, (float) (Math.PI * 2.0));
            float spd = range(0.55f, 1.55f) * speedMul;
            spawn(x + range(-0.12f, 0.12f), y + range(-0.12f, 0.12f),
                    (float) Math.cos(ang) * spd, (float) Math.sin(ang) * spd - 0.65f * speedMul, 0.45f,
                    range(0.35f, 0.80f), range(0.16f, 0.28f), 0.04f,
                    0.95f, col, SHAPE_SPARK, ambient);
        }
    }

    private void spawnHazardBurst(float x, float y, int count, boolean ambient) {
        for (int i = 0; i < count; i++) {
            spawn(x + range(-0.3f, 0.3f), y + range(-0.2f, 0.2f),
                    range(-0.45f, 0.45f), range(-1.15f, -0.45f), -0.1f,
                    range(0.85f, 1.55f), range(0.32f, 0.50f), range(0.85f, 1.35f),
                    0.78f, (i & 1) == 0 ? COLOR_CRIMSON_SMOKE : COLOR_DARK_SMOKE, SHAPE_SMOKE, ambient);
        }
        spawnSparkBurst(x, y, Math.max(3, count), COLOR_RED_WARN, 1.0f, ambient);
    }

    private void spawnGoldenBurst(float x, float y, int sparks, float radius, boolean ambient) {
        spawn(x, y, 0f, -0.12f, 0f, 0.85f, radius * 0.5f, radius * 1.4f, 0.48f, COLOR_GOLD_SHIMMER, SHAPE_GLOW, ambient);
        for (int i = 0; i < sparks; i++) {
            float ang = range(0f, (float) (Math.PI * 2.0));
            float spd = range(0.4f, 1.45f) * (radius * 0.65f);
            spawn(x + range(-0.35f, 0.35f), y + range(-0.35f, 0.35f),
                    (float) Math.cos(ang) * spd, (float) Math.sin(ang) * spd - 0.8f, -0.25f,
                    range(0.55f, 1.15f), range(0.18f, 0.34f), 0.05f,
                    0.95f, (i % 3 == 0) ? COLOR_SPARK_HOT : COLOR_GOLD_SHIMMER, SHAPE_SPARK, ambient);
        }
    }

    private void spawnSpecks(float x, float y, int col) {
        for (int i = 0; i < 3; i++) {
            spawn(x + range(-0.18f, 0.18f), y + range(-0.18f, 0.18f),
                    range(-0.45f, 0.45f), range(-0.95f, -0.35f), 0.2f,
                    range(0.32f, 0.55f), 0.16f, 0.04f,
                    0.85f, col, SHAPE_SPARK, true);
        }
    }

    void consumeEvents(Game g, boolean allowEffects) {
        if (g == null) return;
        WorldEvents ev = g.events();
        int n = ev.size();
        if (n == 0) return;
        if (!allowEffects) {
            ev.clear();
            return;
        }
        for (int i = 0; i < n; i++) {
            byte kind = ev.kind(i);
            float x = ev.x(i);
            float y = ev.y(i);
            byte item = ev.item(i);
            int amt = ev.amount(i);
            int extra = ev.extra(i);
            switch (kind) {
                case WorldEvents.EVT_DELIVERY -> {
                    if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                        spawnFloat(x, y - 0.35f, "+" + amt + " " + getResourceDisplayName(item), Playfield.MINT, 1.4f);
                        spawnSpecks(x, y - 0.1f, Playfield.MINT);
                    }
                }
                case WorldEvents.EVT_SPEND -> {
                    if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                        spawnFloat(x, y - 0.35f, "-" + amt + " " + getResourceDisplayName(item), Playfield.RED, 1.35f);
                        spawnSpecks(x, y - 0.1f, Playfield.RED);
                    }
                }
                case WorldEvents.EVT_CRAFT_DONE -> {
                    if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                        spawnFloat(x, y - 0.45f, "+" + amt + " " + getResourceDisplayName(item), Playfield.GOLD, 1.55f);
                    }
                    if (extra == Sites.FOUNDRY || extra == Sites.WORKSHOP) {
                        spawnSparkBurst(x + 0.12f, y - 0.58f, 6, COLOR_EMBER, 0.9f, false);
                        spawn(x + 0.12f, y - 0.62f, range(-0.2f, 0.25f), range(-1.1f, -0.65f), -0.15f,
                                1.15f, 0.30f, 0.92f, 0.68f, COLOR_SMOKE, SHAPE_SMOKE, false);
                    } else if (extra == Sites.CUTTER) {
                        spawnDustBurst(x, y, 5, COLOR_DUST_BASALT, false);
                    } else {
                        spawnGoldenBurst(x, y - 0.15f, 4, 0.85f, false);
                    }
                }
                case WorldEvents.EVT_HARVEST -> {
                    // Yugg'un kaldırdığı toz impacts() içinde, alet indiği anda çıkar
                    if (extra == 1) spawnDustBurst(x, y, 6, resourceDustColor(item), false);
                    if (extra == 1 && amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                        spawnFloat(x, y - 0.35f, "+" + amt + " " + getResourceDisplayName(item), Playfield.MINT, 1.35f);
                        addShake(0.12f);
                    }
                }
                case WorldEvents.EVT_MINE_PRODUCE -> {
                    spawnDustBurst(x, y + 0.1f, 2, COLOR_DUST_STONE, true);
                    if (extra >= 0 && extra < MineManager.MAX_MINES && amt > 0 && item > RESOURCE_NONE) {
                        mineProdAccum[extra] += amt;
                        mineProdItem[extra] = item;
                    }
                }
                case WorldEvents.EVT_ALTAR_OFFER -> {
                    if (extra == 1) {
                        spawnGoldenBurst(x, y, 16, 2.2f, false);
                        addShake(0.28f);
                    } else {
                        spawnGoldenBurst(x, y, 9, 1.35f, false);
                        if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                            spawnFloat(x, y - 0.55f, "+" + amt + " " + getResourceDisplayName(item), Playfield.GOLD, 1.65f);
                        }
                        addShake(0.15f);
                    }
                }
                case WorldEvents.EVT_CYCLE_COMPLETE -> {
                    spawnGoldenBurst(x, y, 28, 3.2f, false);
                    spawnFloat(x, y - 1.15f, t("fx.sunuTamamlandi", amt), Playfield.GOLD, 2.4f);
                    addShake(0.55f);
                }
                case WorldEvents.EVT_SACRIFICE -> {
                    spawnHazardBurst(x, y, 10, false);
                    spawnSparkBurst(x, y, 10, COLOR_RED_WARN, 1.15f, false);
                    spawnFloat(x, y - 0.7f, t("fx.1Yugg"), Playfield.RED, 1.85f);
                    addShake(0.50f);
                }
                case WorldEvents.EVT_MINE_HAZARD -> {
                    spawnHazardBurst(x, y - 0.1f, 9, false);
                    String hName = (extra >= 1 && extra < Game.HAZARDS.length) ? Game.HAZARDS[extra] : t("fx.madenKazasi");
                    spawnFloat(x, y - 0.65f, hName + "!", Playfield.RED, 2.1f);
                    addShake(0.60f);
                }
                case WorldEvents.EVT_LORD_WRATH -> {
                    spawnHazardBurst(x, y, 14, false);
                    spawnSparkBurst(x, y, 16, COLOR_RED_WARN, 1.45f, false);
                    spawnFloat(x, y - 1.0f, t("fx.lordOfkesi"), Playfield.RED, 2.3f);
                    addShake(0.85f);
                }
                case WorldEvents.EVT_BUILD_COMPLETE -> {
                    if (amt == 1) { // Sur parçası
                        spawnDustBurst(x, y, 4, COLOR_DUST_BASALT, false);
                        continue;
                    }
                    spawnDustBurst(x, y, 6, COLOR_DUST_MARBLE, false);
                    spawnGoldenBurst(x, y - 0.1f, 6, 1.1f, false);
                    spawnFloat(x, y - 0.55f, t("fx.insaTamamlandi"), Playfield.MINT, 1.65f);
                    addShake(0.18f);
                }
                case WorldEvents.EVT_FIGHT_OR_FLEE -> {
                    spawnSparkBurst(x, y, 4, COLOR_RED_WARN, 0.7f, true);
                    if (extra == 1) {
                        spawnFloat(x, y - 0.45f, t("fx.terkEtti"), Playfield.RED, 1.75f);
                    }
                }
                case WorldEvents.EVT_RUIN_INSPECTED -> {
                    spawnGoldenBurst(x, y - 0.2f, 22, 2.4f, false);
                    spawnSparkBurst(x, y - 0.2f, 14, 0x70ead6, 1.15f, false);
                    if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                        spawnFloat(x, y - 0.65f, "+" + amt + " " + getResourceDisplayName(item), 0x70ead6, 2.0f);
                    }
                    spawnFloat(x, y - 1.05f, t("fx.kadimBilgi"), Playfield.GOLD, 2.1f);
                    addShake(0.32f);
                }
                case WorldEvents.EVT_VEIN_HAZARD -> {
                    int hCol = switch (extra) {
                        case VEIN_HAZARD_GAS -> 0x78c86a;
                        case VEIN_HAZARD_MAGMA -> COLOR_EMBER;
                        default -> COLOR_RED_WARN;
                    };
                    spawnHazardBurst(x, y, 6, false);
                    spawnSparkBurst(x, y, 6, hCol, 0.95f, false);
                    if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                        spawnFloat(x, y - 0.55f, "+" + amt + " " + getResourceDisplayName(item), Playfield.GOLD, 1.75f);
                    }
                    addShake(0.30f);
                }
                case WorldEvents.EVT_YUGG_JOINED -> {
                    spawnFloat(x, y - 0.6f, t(extra == 1 ? "fx.dogum" : "fx.goc"), Playfield.MINT, 2.0f);
                    spawnSparkBurst(x, y, 6, Playfield.MINT, 0.7f, false);
                }
                case WorldEvents.EVT_SOLDIER_READY -> {
                    spawnFloat(x, y - 0.7f, "+1 " + Army.NAMES[extra], Playfield.MINT, 2.0f);
                    spawnGoldenBurst(x, y, 8, 1.2f, false);
                }
                case WorldEvents.EVT_ORDER -> spawnSparkBurst(x, y, 7, extra == 1 ? Playfield.RED : Playfield.MINT, 0.6f, false);
                case WorldEvents.EVT_BEAST_ARRIVES -> addShake(0.9f);
                case WorldEvents.EVT_BEAST_HIT -> {
                    spawnDustBurst(x, y, extra == Siege.GOLEM ? 12 : 7, COLOR_DUST_BASALT, false);
                    if (extra == Siege.DENTRA) for (int k = 0; k < 4; k++) // Kırbacın yeri sıyırdığı izler
                        spawnDustBurst(x + (k - 1.5f) * .7f, y + .25f, 3, COLOR_DUST_BASALT, false);
                    addShake(extra == Siege.GOLEM ? 0.4f : 0.22f);
                }
                case WorldEvents.EVT_BEAST_HURT -> spawnSparkBurst(x, y - 0.9f, 3, extra == Siege.GOLEM ? 0xc9ced8 : extra == Siege.ANTALAGON ? COLOR_RED_WARN : 0x86b05a, 0.6f, false);
                case WorldEvents.EVT_BEAST_DIES -> {
                    spawnDustBurst(x, y, 16, COLOR_DUST_BASALT, false);
                    spawnGoldenBurst(x, y - 0.6f, 12, 1.8f, false);
                    addShake(0.6f);
                }
                case WorldEvents.EVT_QUAKE -> {
                    for (int k = 0; k < 14; k++) {
                        double a = k * Math.PI / 7, r = Siege.QUAKE_RADIUS * (k % 2 == 0 ? .9 : .5);
                        spawnDustBurst(x + (float) (Math.cos(a) * r), y + (float) (Math.sin(a) * r), 5, COLOR_DUST_BASALT, false);
                    }
                    addShake(1.6f);
                }
                case WorldEvents.EVT_COLLAPSE -> {
                    spawnDustBurst(x, y, 18, COLOR_DUST_STONE, false);
                    spawnFloat(x, y - 0.8f, t("fx.yikildi"), Playfield.RED, 2.0f);
                    addShake(0.7f);
                }
                case WorldEvents.EVT_SOLDIER_DIES -> {
                    spawnHazardBurst(x, y, 5, false);
                    spawnFloat(x, y - 0.6f, "-1 " + Army.NAMES[extra], Playfield.RED, 1.9f);
                }
                case WorldEvents.EVT_LAIR_RESOLVED -> {
                    if (extra == 1) {
                        spawnGoldenBurst(x, y, 18, 2.1f, false);
                        spawnSparkBurst(x, y, 12, Playfield.MINT, 1.0f, false);
                        spawnFloat(x, y - 0.7f, t("fx.yuvaYatistirildi"), Playfield.MINT, 2.1f);
                    } else {
                        spawnHazardBurst(x, y, 10, false);
                        if (amt > 0 && item > RESOURCE_NONE && item < MAX_ITEM_TYPES) {
                            spawnFloat(x, y - 0.65f, "+" + amt + " " + getResourceDisplayName(item), Playfield.GOLD, 1.9f);
                        }
                        spawnFloat(x, y - 1.05f, t("fx.yuvaTemizlendi"), Playfield.MINT, 1.9f);
                    }
                    addShake(0.42f);
                }
                default -> {
                }
            }
        }
        ev.clear();
    }

    void update(Game g, float dt, int left, int top, int endX, int endY, boolean emitAmbient) {
        if (dt <= 0f) return;

        // Parçacıkları ilerlet ve bitenleri swap-remove ile sil
        for (int i = pCount - 1; i >= 0; i--) {
            age[i] += dt;
            if (age[i] >= life[i]) {
                int last = --pCount;
                if (i < last) {
                    px[i] = px[last];
                    py[i] = py[last];
                    vx[i] = vx[last];
                    vy[i] = vy[last];
                    ay[i] = ay[last];
                    age[i] = age[last];
                    life[i] = life[last];
                    size0[i] = size0[last];
                    size1[i] = size1[last];
                    alpha[i] = alpha[last];
                    color[i] = color[last];
                    shape[i] = shape[last];
                }
                continue;
            }
            vy[i] += ay[i] * dt;
            px[i] += vx[i] * dt;
            py[i] += vy[i] * dt;
        }

        // Yüzen bildirimleri ilerlet ve bitenleri swap-remove ile sil
        for (int i = fCount - 1; i >= 0; i--) {
            fAge[i] += dt;
            if (fAge[i] >= fLife[i]) {
                int last = --fCount;
                if (i < last) {
                    fx[i] = fx[last];
                    fy[i] = fy[last];
                    fAge[i] = fAge[last];
                    fLife[i] = fLife[last];
                    fOffsetY[i] = fOffsetY[last];
                    fColor[i] = fColor[last];
                    fText[i] = fText[last];
                }
                fText[last] = null;
            }
        }

        // Biriktirilmiş maden üretim bildirimlerini en fazla 1.3 sn'de bir dök
        if (g != null) {
            int mineCount = g.mines.getMineCount();
            for (int m = 0; m < mineCount; m++) {
                if (mineProdCooldown[m] > 0f) {
                    mineProdCooldown[m] -= dt;
                }
                if (mineProdAccum[m] > 0 && mineProdCooldown[m] <= 0f) {
                    byte ore = mineProdItem[m];
                    int qty = mineProdAccum[m];
                    mineProdAccum[m] = 0;
                    mineProdItem[m] = RESOURCE_NONE;
                    mineProdCooldown[m] = 1.3f;
                    if (ore > RESOURCE_NONE && ore < MAX_ITEM_TYPES) {
                        spawnFloat(g.mines.getMineWorldX(m) + 0.5f, g.mines.getMineWorldY(m) - 0.15f,
                                "+" + qty + " " + getResourceDisplayName(ore), Playfield.GOLD, 1.45f);
                    }
                }
            }
        }

        // Çevresel (sürekli) efektler: sadece simülasyon akarken ve görünür alandaki varlıklarda
        if (emitAmbient && g != null) {
            ambientTimer += dt;
            if (ambientTimer >= 0.12f) {
                ambientTimer -= 0.12f;
                emitAmbientParticles(g, left - 1, top - 1, endX + 1, endY + 1);
            }
        }

        // Kamera sarsıntısı (quadratic trauma)
        if (shakeTrauma > 0f) {
            shakeClock += dt * 42f;
            float mag = shakeTrauma * shakeTrauma * 11f;
            shakeX = (float) (Math.sin(shakeClock * 1.13) * 0.65 + Math.cos(shakeClock * 2.41) * 0.35) * mag;
            shakeY = (float) (Math.cos(shakeClock * 1.37) * 0.65 + Math.sin(shakeClock * 2.17) * 0.35) * mag;
            shakeTrauma = Math.max(0f, shakeTrauma - dt * 1.65f);
        } else {
            shakeX = 0f;
            shakeY = 0f;
        }
    }

    private void emitAmbientParticles(Game g, int minX, int minY, int maxX, int maxY) {
        Sites sites = g.sites;
        for (int i = 0; i < sites.size; i++) {
            int kind = sites.type[i], act = siteActivity[i];
            if (!sites.built[i] || act == 0 || BuildingArt.VENTS[kind] == null) continue;
            float[] vent = BuildingArt.VENTS[kind][BuildingArt.view(sites.dir[i])];
            float cx = Playfield.partX(sites, i, vent[0]), cy = Playfield.partY(sites, i, vent[1]);
            if (cx < minX || cx > maxX + 1 || cy < minY || cy > maxY + 1) continue;
            if (kind == Sites.HOME) { // Ocak dumanı; içeride uyuyan varsa daha gür
                if (rand01() < (act == 2 ? 0.42f : 0.20f)) {
                    spawn(cx + range(-0.03f, 0.03f), cy, range(0.05f, 0.18f), range(-0.48f, -0.30f), -0.05f,
                            range(1.3f, 2.0f), 0.13f, range(0.38f, 0.56f), 0.40f, 0x9a9ea6, SHAPE_SMOKE, true);
                }
                continue;
            }
            if (kind == Sites.STILL) { // İmbik buharı
                if (rand01() < (act == 2 ? 0.60f : 0.25f)) {
                    int steam = sites.product[i] == ITEM_FUEL ? 0xe0c49a : 0xc8b4ea;
                    spawn(cx + range(-0.04f, 0.04f), cy, range(-0.05f, 0.12f), range(-0.58f, -0.34f), -0.05f,
                            range(0.7f, 1.2f), 0.11f, range(0.28f, 0.42f), 0.46f, steam, SHAPE_SMOKE, true);
                }
                continue;
            }
            // Dökümhane bacası: duman + yükselen kıvılcımlar
            if (rand01() < (act == 2 ? 0.42f : 0.28f)) {
                spawn(cx + range(-0.07f, 0.07f), cy,
                        range(0.14f, 0.30f), range(-0.72f, -0.52f), 0.05f,
                        range(2.4f, 3.4f), 0.38f, range(1.15f, 1.55f),
                        0.80f, rand01() < 0.5f ? 0x68666c : 0x7d7a7c, puff(SHAPE_PLUME), true);
            }
            if (rand01() < (act == 2 ? 0.60f : 0.22f)) {
                spawn(cx + range(-0.10f, 0.10f), cy + 0.05f,
                        range(-0.35f, 0.45f), range(-1.35f, -0.75f), 0.35f,
                        range(0.35f, 0.68f), 0.14f, 0.04f,
                        0.92f, rand01() < 0.5f ? COLOR_EMBER : COLOR_SPARK_HOT, SHAPE_SPARK, true);
            }
        }

        int mineCount = g.mines.getMineCount();
        for (int m = 0; m < mineCount; m++) {
            if (!g.mines.isMineBuilt(m)) continue;
            int mx = g.mines.getMineWorldX(m), my = g.mines.getMineWorldY(m);
            if (mx < minX || mx > maxX || my < minY || my > maxY) continue;
            if (g.hazard[m] != 0) {
                if (rand01() < 0.8f) {
                    spawn(mx + 0.5f + range(-0.28f, 0.28f), my + 0.25f,
                            range(-0.25f, 0.25f), range(-1.05f, -0.55f), -0.1f,
                            range(0.9f, 1.45f), 0.28f, 0.88f,
                            0.70f, rand01() < 0.55f ? COLOR_CRIMSON_SMOKE : COLOR_DARK_SMOKE, SHAPE_SMOKE, true);
                }
                if (rand01() < 0.65f) {
                    spawn(mx + 0.5f + range(-0.25f, 0.25f), my + 0.35f,
                            range(-0.6f, 0.6f), range(-1.2f, -0.5f), 0.4f,
                            range(0.35f, 0.65f), 0.16f, 0.05f,
                            0.95f, COLOR_RED_WARN, SHAPE_SPARK, true);
                }
            } else if (g.mines.getTotalInsideWorkersInMine(m) > 0 && rand01() < 0.30f) { // ağızdan yanlara yayılan toz
                float side = range(-0.42f, 0.42f);
                spawn(mx + 1f + side * 0.6f, my + 0.45f,
                        side, range(-0.98f, -0.68f), 0.08f,
                        range(2.6f, 3.6f), 0.50f, range(1.60f, 2.20f),
                        0.76f, rand01() < 0.5f ? 0xc2a57c : 0xa98d69, puff(SHAPE_DUST), true);
            }
        }

        // Merkezi Altın Sunak çevresinde hafif mistik/altın parıltı
        if (32 >= minX && 32 <= maxX && 31 >= minY && 31 <= maxY && rand01() < 0.38f) {
            boolean miracle = g.isMiracleActive();
            int col = miracle ? COLOR_RITUAL : (rand01() < 0.5f ? COLOR_GOLD_SHIMMER : COLOR_SPARK_HOT);
            spawn(32.5f + range(-0.95f, 0.95f), 31.05f + range(-0.45f, 0.45f),
                    range(-0.14f, 0.14f), range(-0.65f, -0.25f), -0.05f,
                    range(0.65f, 1.15f), 0.18f, 0.04f,
                    0.82f, col, SHAPE_SPARK, true);
        }

        // Keşif unsurları (Aşama 5.1): Kadim Harabe parıltısı, Zengin Damar dumanı/kıvılcımı, Fauna Yuvası sporu
        int cMinX = minX >> CHUNK_SHIFT, cMaxX = maxX >> CHUNK_SHIFT;
        int cMinY = minY >> CHUNK_SHIFT, cMaxY = maxY >> CHUNK_SHIFT;
        for (int cyPos = cMinY; cyPos <= cMaxY; cyPos++) {
            for (int cxPos = cMinX; cxPos <= cMaxX; cxPos++) {
                Chunk ch = g.world.getChunk(cxPos, cyPos);
                if (ch == null) continue;
                for (int r = 0; r < ch.getRuinCount(); r++) {
                    if (ch.isRuinInspected(r)) continue;
                    int cell = ch.getRuinTileIndex(r);
                    int rx = (cxPos << CHUNK_SHIFT) | (cell & CHUNK_MASK);
                    int ry = (cyPos << CHUNK_SHIFT) | (cell >> CHUNK_SHIFT);
                    if (rx >= minX && rx <= maxX && ry >= minY && ry <= maxY && rand01() < 0.35f) {
                        spawn(rx + 0.5f + range(-0.35f, 0.35f), ry + 0.3f + range(-0.25f, 0.25f),
                                range(-0.15f, 0.15f), range(-0.55f, -0.2f), -0.05f,
                                range(0.6f, 1.05f), 0.16f, 0.04f,
                                0.8f, rand01() < 0.6f ? 0x70ead6 : COLOR_GOLD_SHIMMER, SHAPE_SPARK, true);
                    }
                }
                for (int v = 0; v < ch.getRichVeinCount(); v++) {
                    int cell = ch.getRichVeinTileIndex(v);
                    if (cell < 0 || ch.surfaceResourceAmounts[cell] <= 0 || ch.isSurfaceBuried(cell)) continue;
                    int vx = (cxPos << CHUNK_SHIFT) | (cell & CHUNK_MASK);
                    int vy = (cyPos << CHUNK_SHIFT) | (cell >> CHUNK_SHIFT);
                    if (vx >= minX && vx <= maxX && vy >= minY && vy <= maxY && rand01() < 0.32f) {
                        byte hz = ch.getRichVeinHazard(v);
                        int col = hz == VEIN_HAZARD_GAS ? 0x78c86a : (hz == VEIN_HAZARD_MAGMA ? COLOR_EMBER : COLOR_RED_WARN);
                        spawn(vx + 0.5f + range(-0.25f, 0.25f), vy + 0.35f,
                                range(-0.18f, 0.18f), range(-0.6f, -0.25f), -0.08f,
                                range(0.55f, 0.95f), 0.16f, hz == VEIN_HAZARD_GAS ? 0.52f : 0.04f,
                                0.68f, col, hz == VEIN_HAZARD_GAS ? SHAPE_SMOKE : SHAPE_SPARK, true);
                    }
                }
            }
        }
        for (int l = 0; l < g.fauna.lairCount; l++) {
            if (g.fauna.lairState[l] != Fauna.LAIR_ACTIVE) continue;
            int lx = g.fauna.lairX[l], ly = g.fauna.lairY[l];
            if (lx >= minX && lx <= maxX && ly >= minY && ly <= maxY && rand01() < 0.38f) {
                spawn(lx + 0.5f + range(-0.35f, 0.35f), ly + 0.35f,
                        range(-0.22f, 0.22f), range(-0.55f, -0.22f), -0.06f,
                        range(0.75f, 1.25f), 0.22f, 0.58f,
                        0.55f, COLOR_CRIMSON_SMOKE, SHAPE_SMOKE, true);
            }
        }
    }

    /** Aletin indiği karede çıkan toz ve kıvılcım. */
    void impacts(UnitAnimator units, int left, int top, int endX, int endY) {
        for (int i = 0; i < units.impactCount; i++) {
            float x = units.impactX[i], y = units.impactY[i];
            if (x < left || x > endX || y < top || y > endY) continue;
            byte on = units.impactOn[i];
            switch (units.impactKind[i]) {
                case UnitAnimator.WORK_PICK -> {
                    spawnDustBurst(x, y, 3, resourceDustColor(on), true);
                    spawnSparkBurst(x, y - 0.05f, 3, COLOR_SPARK_HOT, 0.7f, true);
                }
                case UnitAnimator.WORK_HAMMER -> spawnDustBurst(x, y, 3, COLOR_DUST_MARBLE, true);
                case UnitAnimator.WORK_GATHER -> spawnDustBurst(x, y, 1, COLOR_DUST_DIRT, true);
                case UnitAnimator.WORK_SPEAR -> spawnDustBurst(x, y, 2, COLOR_DUST_DIRT, true);
                default -> {
                    if (on == Sites.FOUNDRY || on == Sites.WORKSHOP) spawnSparkBurst(x, y - 0.12f, 4, COLOR_EMBER, 0.75f, true);
                    else if (on == Sites.CUTTER) spawnDustBurst(x, y, 2, COLOR_DUST_BASALT, true);
                }
            }
        }
    }

    void renderParticles(Playfield p) {
        if (pCount == 0) return;
        Art art = p.art;
        float tile = p.tile;
        for (int i = 0; i < pCount; i++) {
            float t = age[i] / life[i];
            if (t < 0f || t >= 1f) continue;
            float sz = Math.max(2f, (size0[i] + (size1[i] - size0[i]) * t) * tile);
            float sx = p.sx(px[i]) - sz * 0.5f;
            float sy = p.sy(py[i]) - sz * 0.5f;
            if (sx + sz < -20f || sx > p.w + 20f || sy + sz < -20f || sy > p.h + 20f) continue;
            float fade = (t < 0.15f) ? (t / 0.15f) : (1f - (t - 0.15f) / 0.85f);
            float a = alpha[i] * fade * fade;
            TextureRegion r = switch (shape[i]) {
                case SHAPE_SPARK -> art.spark;
                case SHAPE_GLOW -> art.glow;
                case SHAPE_SMOKE -> art.smokePuff;
                default -> shape[i] < SHAPE_DUST ? art.smoke[shape[i] - SHAPE_PLUME] : art.dust[shape[i] - SHAPE_DUST];
            };
            int col = color[i];
            if (shape[i] >= SHAPE_PLUME) {
                a = alpha[i] * Math.min(1f, t / 0.12f) * (1f - t * t);
                if (p.mode == 0) col = p.sun.tint(col); // gece bulutlar parlamasın
            }
            p.sprite(r, sx, sy, sz, sz, col, a);
        }
    }

    void renderFloats(Playfield p) {
        if (fCount == 0 || p.tile < 14f) return;
        for (int i = 0; i < fCount; i++) {
            String text = fText[i];
            if (text == null) continue;
            float t = fAge[i] / fLife[i];
            if (t < 0f || t >= 1f) continue;
            float rise = 34f * (1f - (1f - t) * (1f - t));
            int cx = p.sx(fx[i]);
            int cy = Math.round(p.sy(fy[i]) - rise - fOffsetY[i]);
            if (cx < -140 || cx > p.w + 140 || cy < -30 || cy > p.h + 30) continue;
            float a = t < 0.12f ? (t / 0.12f) : (t > 0.62f ? (1f - (t - 0.62f) / 0.38f) : 1f);
            int half = p.width(text, SMALL) / 2 + 6;
            p.fill(cx - half, cy, half * 2, 19, Playfield.INK, 0.82f * a);
            p.centerAlpha(text, cx, cy + 1, SMALL, fColor[i], a);
        }
    }
}
