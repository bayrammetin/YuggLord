package com.yugglord.preview;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.yugglord.world.Game;
import com.yugglord.world.MineManager;
import com.yugglord.world.Sites;
import com.yugglord.world.TileConstants;
import com.yugglord.world.WorldEvents;
import com.yugglord.world.YuggColonyManager;

/**
 * Sabit kapasiteli (Zero-GC) ortam sesi ve cooldown/polifoni sınırlı ses efekti yöneticisi.
 * Dünya olaylarını yalnızca okur; WorldEvents tamponunu VfxSystem temizler.
 */
final class SoundSystem {
    static final int SFX_TAP = 0;
    static final int SFX_STONE = 1;
    static final int SFX_OFFERING = 2;
    static final int SFX_ASCENT = 3;
    static final int SFX_PICKAXE = 4;
    static final int SFX_BUILD = 5;
    static final int SFX_FOUNDRY = 6;
    static final int SFX_MINECART = 7;
    static final int SFX_HAZARD = 8;
    static final int SFX_PANIC = 9;
    static final int SFX_COUNT = 10;

    private static final String[] SFX_NAMES = {
            "tap", "stone", "offering", "ascent",
            "pickaxe", "build", "foundry", "minecart", "hazard", "panic"
    };
    private static final float[] DEFAULT_COOLDOWN = {
            0.045f, 0.10f, 0.65f, 1.50f,
            0.26f, 0.28f, 0.65f, 0.95f, 0.90f, 1.10f
    };
    private static final float[] BASE_VOLUME = {
            0.28f, 0.36f, 0.42f, 0.50f,
            0.28f, 0.34f, 0.30f, 0.27f, 0.44f, 0.38f
    };
    private static final int[] PRIORITY = {
            1, 2, 3, 4,
            1, 2, 1, 1, 4, 3
    };

    private static final int MAX_ACTIVE_SLOTS = 6;
    private static final float ACTIVE_SLOT_DURATION = 0.38f;
    private static final float MAX_SFX_GAIN = 0.72f;
    private static final float MIN_AUDIBLE_GAIN = 0.03f;
    private static final float DEFAULT_AMBIENT_LEVEL = 0.50f;
    private static final float DEFAULT_SFX_LEVEL = 0.75f;

    private final Sound[] sounds = new Sound[SFX_COUNT];
    private Music ambient;
    private final float[] cooldowns = new float[SFX_COUNT];
    private final float[] activeSlots = new float[MAX_ACTIVE_SLOTS];

    private boolean audioEnabled;
    private boolean ambientMuted;
    private boolean sfxMuted;
    private float ambientLevel = DEFAULT_AMBIENT_LEVEL;
    private float sfxLevel = DEFAULT_SFX_LEVEL;
    private float currentAmbientGain;

    private int prevDanger;
    private int prevCollapse;
    private float ambientSfxTimer;
    private int rngState = 0x2c1b3c6d;

    void load(boolean enabled) {
        audioEnabled = enabled;
        for (int i = 0; i < SFX_COUNT; i++) {
            sounds[i] = Gdx.audio.newSound(Gdx.files.internal("assets/sound/" + SFX_NAMES[i] + ".wav"));
        }
        ambient = Gdx.audio.newMusic(Gdx.files.internal("assets/sound/ambient_mountain.wav"));
        ambient.setLooping(true);
        ambient.setVolume(0f);
        currentAmbientGain = 0f;
    }

    private float rand01() {
        int x = rngState;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rngState = x;
        return ((x >>> 8) & 0xFFFFFF) / (float) 0x1000000;
    }

    private float effectiveSfx() {
        return sfxMuted ? 0f : sfxLevel;
    }

    boolean isAmbientMuted() {
        return ambientMuted;
    }

    void setAmbientMuted(boolean muted) {
        ambientMuted = muted;
        if (!muted && ambientLevel <= 0.001f) {
            ambientLevel = DEFAULT_AMBIENT_LEVEL;
        }
    }

    void toggleAmbientMuted() {
        setAmbientMuted(!ambientMuted);
    }

    boolean isSfxMuted() {
        return sfxMuted;
    }

    void setSfxMuted(boolean muted) {
        sfxMuted = muted;
        if (!muted && sfxLevel <= 0.001f) {
            sfxLevel = DEFAULT_SFX_LEVEL;
        }
    }

    void toggleSfxMuted() {
        setSfxMuted(!sfxMuted);
    }

    boolean isAllMuted() {
        return (ambientMuted || ambientLevel <= 0.001f) && (sfxMuted || sfxLevel <= 0.001f);
    }

    void setAllMuted(boolean muted) {
        ambientMuted = muted;
        sfxMuted = muted;
        if (!muted) {
            if (ambientLevel <= 0.001f) ambientLevel = DEFAULT_AMBIENT_LEVEL;
            if (sfxLevel <= 0.001f) sfxLevel = DEFAULT_SFX_LEVEL;
        }
    }

    void toggleAllMuted() {
        setAllMuted(!isAllMuted());
    }

    float getAmbientLevel() {
        return ambientLevel;
    }

    void setAmbientLevel(float level) {
        float clamped = Math.max(0f, Math.min(1f, level));
        ambientLevel = clamped;
        ambientMuted = clamped <= 0.001f;
    }

    void stepAmbientLevel(float delta) {
        float current = ambientMuted ? 0f : ambientLevel;
        float snapped = Math.round((current + delta) * 4f) / 4f;
        setAmbientLevel(snapped);
    }

    float getSfxLevel() {
        return sfxLevel;
    }

    void setSfxLevel(float level) {
        float clamped = Math.max(0f, Math.min(1f, level));
        sfxLevel = clamped;
        sfxMuted = clamped <= 0.001f;
    }

    void stepSfxLevel(float delta) {
        float current = sfxMuted ? 0f : sfxLevel;
        float snapped = Math.round((current + delta) * 4f) / 4f;
        setSfxLevel(snapped);
    }

    int ambientPercent() {
        return ambientMuted ? 0 : Math.round(ambientLevel * 100f);
    }

    int sfxPercent() {
        return sfxMuted ? 0 : Math.round(sfxLevel * 100f);
    }

    void resetWorldState(Game g) {
        prevDanger = g != null ? g.danger : 0;
        prevCollapse = g != null ? g.collapseTicks : 0;
        ambientSfxTimer = 0f;
        for (int i = 0; i < SFX_COUNT; i++) cooldowns[i] = 0f;
        for (int i = 0; i < MAX_ACTIVE_SLOTS; i++) activeSlots[i] = 0f;
    }

    private int countActiveSlots() {
        int active = 0;
        for (int i = 0; i < MAX_ACTIVE_SLOTS; i++) {
            if (activeSlots[i] > 0f) active++;
        }
        return active;
    }

    private void occupyActiveSlot() {
        int victim = 0;
        float smallest = activeSlots[0];
        for (int i = 1; i < MAX_ACTIVE_SLOTS; i++) {
            if (activeSlots[i] <= 0f) {
                activeSlots[i] = ACTIVE_SLOT_DURATION;
                return;
            }
            if (activeSlots[i] < smallest) {
                smallest = activeSlots[i];
                victim = i;
            }
        }
        activeSlots[victim] = ACTIVE_SLOT_DURATION;
    }

    private boolean playInternal(int id, float volScale, float distFactor, float customCooldown,
                                 float pitch, float pan, boolean bypassLimits) {
        if (!audioEnabled || id < 0 || id >= SFX_COUNT || sounds[id] == null) return false;
        float sfxGain = effectiveSfx();
        if (sfxGain <= 0.001f) return false;

        if (!bypassLimits && cooldowns[id] > 0f) return false;

        int prio = PRIORITY[id];
        int activeCount = countActiveSlots();
        if (!bypassLimits) {
            if (activeCount >= 4 && prio < 3) return false;
            if (activeCount >= MAX_ACTIVE_SLOTS && prio < 4) return false;
        }

        float mixScale = 1f / (1f + 0.22f * activeCount);
        float finalVol = BASE_VOLUME[id] * volScale * distFactor * mixScale * sfxGain;
        if (finalVol < MIN_AUDIBLE_GAIN) return false;
        if (finalVol > MAX_SFX_GAIN) finalVol = MAX_SFX_GAIN;

        float cd = customCooldown > 0f ? customCooldown : DEFAULT_COOLDOWN[id];
        cooldowns[id] = cd;
        occupyActiveSlot();
        sounds[id].play(finalVol, pitch, pan);
        return true;
    }

    void playUi(int id) {
        playInternal(id, 1f, 1f, -1f, 1f, 0f, false);
    }

    void playCycleComplete(boolean ascension) {
        playInternal(ascension ? SFX_ASCENT : SFX_OFFERING, 1.08f, 1f, -1f, 1f, 0f, true);
    }

    private void playWorld(int id, float wx, float wy, float cx, float cy, float halfW, float halfH,
                           float volScale, float customCooldown, float minDistFactor, float pitchBase) {
        if (!audioEnabled || effectiveSfx() <= 0.001f) return;
        float dx = wx - cx;
        float dy = wy - cy;
        float hw = Math.max(8f, halfW);
        float hh = Math.max(6f, halfH);
        if (minDistFactor <= 0f && (Math.abs(dx) > hw + 4f || Math.abs(dy) > hh + 4f)) {
            return;
        }
        float normDist = (float) Math.hypot(dx / hw, dy / hh);
        float edgeFloor = Math.max(minDistFactor, 0.30f);
        float atten = 1f - Math.min(1f, normDist * 0.65f);
        float distFactor = Math.max(edgeFloor, atten);
        float pan = Math.max(-0.65f, Math.min(0.65f, dx / hw));
        float pitch = pitchBase * (0.94f + rand01() * 0.12f);
        playInternal(id, volScale, distFactor, customCooldown, pitch, pan, false);
    }

    /**
     * WorldEvents tamponunu YALNIZCA okur; asla temizlemez (VfxSystem ardından temizler).
     */
    void consumeEvents(Game g, boolean allowAudio, float cx, float cy, float halfW, float halfH) {
        if (!allowAudio || !audioEnabled || effectiveSfx() <= 0.001f || g == null) return;
        WorldEvents ev = g.events();
        int n = ev.size();
        for (int i = 0; i < n; i++) {
            byte kind = ev.kind(i);
            float x = ev.x(i);
            float y = ev.y(i);
            int extra = ev.extra(i);
            switch (kind) {
                case WorldEvents.EVT_HARVEST -> {
                    if (extra == 1) {
                        playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 1.0f, 0.10f, 0.85f, 1.0f);
                    } // Yugg'un kazması impacts() içinde, alet indiği anda duyulur
                }
                case WorldEvents.EVT_BUILD_COMPLETE ->
                        playWorld(SFX_BUILD, x, y, cx, cy, halfW, halfH, 0.95f, 0.25f, 0.65f, 1.0f);
                case WorldEvents.EVT_CRAFT_DONE -> {
                    if (extra == Sites.FOUNDRY) {
                        playWorld(SFX_FOUNDRY, x, y, cx, cy, halfW, halfH, 0.92f, 0.55f, 0f, 1.0f);
                    } else if (extra == Sites.CUTTER) {
                        playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 0.62f, 0.35f, 0f, 0.88f);
                    } else if (extra == Sites.WORKSHOP) {
                        playWorld(SFX_BUILD, x, y, cx, cy, halfW, halfH, 0.55f, 0.35f, 0f, 1.15f);
                    }
                }
                case WorldEvents.EVT_MINE_PRODUCE ->
                        playWorld(SFX_MINECART, x, y, cx, cy, halfW, halfH, 0.82f, 1.05f, 0f, 1.0f);
                case WorldEvents.EVT_ALTAR_OFFER ->
                        playWorld(SFX_OFFERING, x, y, cx, cy, halfW, halfH, 0.58f, 0.80f, 0.55f, 1.08f);
                case WorldEvents.EVT_MINE_HAZARD ->
                        playWorld(SFX_HAZARD, x, y, cx, cy, halfW, halfH, 1.0f, 0.85f, 0.78f, 1.0f);
                case WorldEvents.EVT_LORD_WRATH ->
                        playWorld(SFX_HAZARD, x, y, cx, cy, halfW, halfH, 1.0f, 0.95f, 0.85f, 0.82f);
                case WorldEvents.EVT_PATIENCE_WARNING ->
                        playInternal(SFX_HAZARD, 1f, 1f, -1f, 1.24f, 0f, true);
                case WorldEvents.EVT_SACRIFICE ->
                        playWorld(SFX_HAZARD, x, y, cx, cy, halfW, halfH, 0.88f, 0.70f, 0.75f, 0.90f);
                case WorldEvents.EVT_FIGHT_OR_FLEE ->
                        playWorld(SFX_PANIC, x, y, cx, cy, halfW, halfH, 0.95f, 1.15f, 0.65f, 1.0f);
                case WorldEvents.EVT_RUIN_INSPECTED ->
                        playWorld(SFX_ASCENT, x, y, cx, cy, halfW, halfH, 0.95f, 0.80f, 0.80f, 1.05f);
                case WorldEvents.EVT_VEIN_HAZARD ->
                        playWorld(SFX_HAZARD, x, y, cx, cy, halfW, halfH, 0.82f, 0.65f, 0.72f, 1.12f);
                case WorldEvents.EVT_SOLDIER_READY ->
                        playWorld(SFX_BUILD, x, y, cx, cy, halfW, halfH, 0.8f, 0.4f, 0.4f, 1.25f);
                case WorldEvents.EVT_BEAST_ARRIVES ->
                        playWorld(SFX_PANIC, x, y, cx, cy, halfW, halfH, 1.0f, 0.5f, 0.9f, 0.45f);
                case WorldEvents.EVT_BEAST_HIT ->
                        playWorld(SFX_STONE, x, y, cx, cy, halfW, halfH, 0.95f, 0.12f, 0.2f, 0.6f);
                case WorldEvents.EVT_BEAST_HURT ->
                        playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 0.42f, 0.12f, 0f, 1.25f);
                case WorldEvents.EVT_BEAST_DIES ->
                        playWorld(SFX_PANIC, x, y, cx, cy, halfW, halfH, 1.0f, 0.3f, 0.6f, 0.38f);
                case WorldEvents.EVT_QUAKE, WorldEvents.EVT_COLLAPSE ->
                        playWorld(SFX_HAZARD, x, y, cx, cy, halfW, halfH, 1.0f, 0.3f, 0.7f, 0.7f);
                case WorldEvents.EVT_SOLDIER_DIES ->
                        playWorld(SFX_PANIC, x, y, cx, cy, halfW, halfH, 0.6f, 0.3f, 0f, 1.2f);
                case WorldEvents.EVT_LAIR_RESOLVED ->
                        playWorld(extra == 1 ? SFX_OFFERING : SFX_BUILD, x, y, cx, cy, halfW, halfH, 0.95f, 0.60f, 0.75f, 1.0f);
                default -> {
                }
            }
        }
    }

    /** Aletin indiği karede çalan vuruş sesleri. Aynı anda vuran kalabalık tek bir gürültüye dönüşmesin diye aralıklıdır. */
    void impacts(UnitAnimator units, float cx, float cy, float halfW, float halfH) {
        if (!audioEnabled || effectiveSfx() <= 0.001f) return;
        for (int i = 0; i < units.impactCount; i++) {
            float x = units.impactX[i], y = units.impactY[i];
            switch (units.impactKind[i]) {
                case UnitAnimator.WORK_PICK -> playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 0.56f, 0.14f, 0f, 0.98f);
                case UnitAnimator.WORK_HAMMER -> playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 0.46f, 0.14f, 0f, 0.74f);
                case UnitAnimator.WORK_SPEAR -> playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 0.30f, 0.14f, 0f, 1.35f);
                case UnitAnimator.WORK_CRAFT -> {
                    if (units.impactOn[i] == Sites.FOUNDRY || units.impactOn[i] == Sites.CUTTER || units.impactOn[i] == Sites.WORKSHOP) {
                        playWorld(SFX_PICKAXE, x, y, cx, cy, halfW, halfH, 0.34f, 0.14f, 0f, units.impactOn[i] == Sites.FOUNDRY ? 1.18f : 0.88f);
                    }
                }
                default -> {
                }
            }
        }
    }

    void update(Game g, float dt, boolean inIntro, boolean inMenu, boolean simRunning,
                float cx, float cy, int left, int top, int endX, int endY) {
        if (dt > 0f) {
            for (int i = 0; i < SFX_COUNT; i++) {
                if (cooldowns[i] > 0f) cooldowns[i] = Math.max(0f, cooldowns[i] - dt);
            }
            for (int i = 0; i < MAX_ACTIVE_SLOTS; i++) {
                if (activeSlots[i] > 0f) activeSlots[i] = Math.max(0f, activeSlots[i] - dt);
            }
        }

        // Ortam sesi (dağ rüzgârı / derin uğultu) yumuşak geçişli seviye kontrolü
        if (ambient != null) {
            float target = 0f;
            if (audioEnabled && !inIntro && !ambientMuted && ambientLevel > 0.001f) {
                target = ambientLevel * 0.42f;
                if (inMenu) {
                    target *= 0.72f;
                } else if (g != null && (g.danger > 0 || g.demand.wrath > 0 || g.collapseTicks > 0)) {
                    target = Math.min(0.65f, target * 1.22f);
                }
            }
            float step = Math.max(0f, dt) * 1.4f;
            if (currentAmbientGain < target) {
                currentAmbientGain = Math.min(target, currentAmbientGain + step);
            } else if (currentAmbientGain > target) {
                currentAmbientGain = Math.max(target, currentAmbientGain - step);
            }
            if (currentAmbientGain > 0.002f) {
                if (!ambient.isPlaying()) ambient.play();
                ambient.setVolume(currentAmbientGain);
            } else if (ambient.isPlaying()) {
                ambient.pause();
            }
        }

        if (!simRunning || !audioEnabled || effectiveSfx() <= 0.001f || g == null) {
            return;
        }

        // Panik / çöküş geçiş uyarısı
        if ((g.collapseTicks > 0 && prevCollapse == 0) || (g.danger >= 3 && g.danger > prevDanger)) {
            playInternal(SFX_PANIC, 0.92f, 1f, 2.2f, 1f, 0f, false);
        }
        prevDanger = g.danger;
        prevCollapse = g.collapseTicks;

        // Görünür dünyadan seyrek ve organik çalışan bina / vagon / şantiye sesleri
        ambientSfxTimer += Math.max(0f, dt);
        if (ambientSfxTimer >= 0.85f) {
            ambientSfxTimer = 0f;
            float halfW = Math.max(8f, (endX - left) * 0.5f);
            float halfH = Math.max(6f, (endY - top) * 0.5f);
            emitLivingWorldSfx(g, cx, cy, halfW, halfH, left, top, endX, endY);
        }
    }

    private void emitLivingWorldSfx(Game g, float cx, float cy, float halfW, float halfH,
                                    int left, int top, int endX, int endY) {
        // 1. Görünür ve aktif çalışan dökümhane
        Sites sites = g.sites;
        int slagLimit = Sites.slagLimit(g);
        for (int i = 0; i < sites.size; i++) {
            if (!sites.built[i] || sites.type[i] != Sites.FOUNDRY || sites.paused[i]
                    || sites.noFuel[i] || sites.slag[i] >= slagLimit) {
                continue;
            }
            int x = sites.x[i], y = sites.y[i];
            if (x >= left && x <= endX && y >= top && y <= endY) {
                if (rand01() < 0.30f) {
                    playWorld(SFX_FOUNDRY, x + 0.5f, y + 0.5f, cx, cy, halfW, halfH,
                            0.52f, 2.3f, 0f, 0.96f);
                }
                break;
            }
        }

        // 2. Görünür aktif maden veya hareket hâlindeki maden taşıyıcısı (raylı vagon sesi)
        boolean triggeredCart = false;
        MineManager mines = g.mines;
        int mineCount = mines.getMineCount();
        for (int m = 0; m < mineCount; m++) {
            if (!mines.isMineBuilt(m) || mines.getTotalInsideWorkersInMine(m) <= 0) continue;
            int mx = mines.getMineWorldX(m), my = mines.getMineWorldY(m);
            if (mx >= left && mx <= endX && my >= top && my <= endY) {
                if (rand01() < 0.32f) {
                    playWorld(SFX_MINECART, mx + 0.5f, my + 0.5f, cx, cy, halfW, halfH,
                            0.50f, 2.5f, 0f, 1.0f);
                }
                triggeredCart = true;
                break;
            }
        }
        YuggColonyManager p = g.people;
        int yc = p.getYuggCount();
        if (!triggeredCart) {
            for (int i = 0; i < yc; i++) {
                if (p.getJobRole(i) != TileConstants.JOB_MINE_HAULER) continue;
                byte st = p.getState(i);
                if (st != YuggColonyManager.STATE_WALK_TO_MINE_PICKUP
                        && st != YuggColonyManager.STATE_WALK_TO_STORAGE_DROP) {
                    continue;
                }
                float wx = p.getTilePosX(i), wy = p.getTilePosY(i);
                if (wx >= left && wx <= endX && wy >= top && wy <= endY) {
                    if (rand01() < 0.32f) {
                        playWorld(SFX_MINECART, wx, wy, cx, cy, halfW, halfH,
                                0.50f, 2.5f, 0f, 1.0f);
                    }
                    break;
                }
            }
        }

        for (int k = 0; k < g.wagons.size && !triggeredCart; k++) {
            float wx = g.wagons.getX(k), wy = g.wagons.getY(k);
            if (!g.wagons.isMoving(g, k) || wx < left || wx > endX || wy < top || wy > endY) continue;
            triggeredCart = true;
            if (rand01() < 0.32f) playWorld(SFX_MINECART, wx, wy, cx, cy, halfW, halfH, 0.50f, 2.5f, 0f, 1.0f);
        }

        // 3. Görünür şantiyede inşa çalışanı
        for (int i = 0; i < yc; i++) {
            if (p.getState(i) != YuggColonyManager.STATE_BUILD_WORK) continue;
            float wx = p.getTilePosX(i), wy = p.getTilePosY(i);
            if (wx >= left && wx <= endX && wy >= top && wy <= endY) {
                if (rand01() < 0.36f) {
                    playWorld(SFX_BUILD, wx, wy, cx, cy, halfW, halfH,
                            0.46f, 1.5f, 0f, 1.02f);
                }
                break;
            }
        }
    }

    void pause() {
        if (ambient != null && ambient.isPlaying()) ambient.pause();
    }

    void resume() {
        if (ambient != null && audioEnabled && !ambientMuted && currentAmbientGain > 0.002f) {
            ambient.play();
        }
    }

    void dispose() {
        if (ambient != null) {
            ambient.stop();
            ambient.dispose();
            ambient = null;
        }
        for (int i = 0; i < SFX_COUNT; i++) {
            if (sounds[i] != null) {
                sounds[i].dispose();
                sounds[i] = null;
            }
        }
    }
}
