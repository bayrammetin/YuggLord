package com.yugglord.preview;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

import java.util.Arrays;
import java.util.Comparator;

/**
 * 16-bit nearest-neighbor opening descent & live animated Main Menu.
 * Logical canvas: 1000 x 562 (2x2 chunky pixel grid, zero extra text or watermarks).
 */
public final class IntroScreen extends ScreenAdapter {
    static final int ACTION_NONE = 0, ACTION_NEW_GAME = 1, ACTION_CONTINUE = 2;

    private static final int W = 1000, H = 562;
    private static final int RIDGE_H = 580;
    private static final int VALLEY_TOP = H + RIDGE_H; // 1142 -> once camY >= 562, 0% of sky/moon/stars is visible
    private static final float MENU_READY_TIME = 14.2f;
    private static final int FOCUS_PAD = 18;

    private static final int[][] TWINKLE_STARS = {
        {117, 56, 4}, {193, 250, 4}, {276, 325, 6}, {689, 51, 4},
        {888, 281, 6}, {891, 146, 4}, {168, 121, 4}, {58, 214, 4},
        {742, 168, 2}, {358, 86, 2}, {622, 206, 2}, {826, 86, 2}
    };
    private static final int[][] CHIMNEYS = {{396, 128}, {809, 222}};
    private static final int[][] FURNACES = {{408, 207, 12, 8}, {820, 302, 12, 8}};
    private static final int[][] ALTAR_BRAZIERS = {{577, 115}, {625, 136}, {670, 115}};
    private static final int[][] BUTTON_BOXES = {
        {390, 340, 220, 56}, // Yeni Oyun
        {390, 396, 220, 56}, // Devam Et
        {390, 452, 220, 56}  // Ayarlar
    };

    private static final Polyline TRACK_MAIN = new Polyline(new int[][]{
        {168, 224}, {208, 289}, {700, 289}, {710, 299}, {710, 363}, {722, 374}, {1045, 374}
    });
    private static final Polyline TRACK_LEFT = new Polyline(new int[][]{
        {246, 108}, {276, 138}, {276, 300}, {264, 313}, {218, 313}, {208, 324}, {208, 363}, {196, 374}, {-45, 374}
    });

    private static final ColonistPath[] COLONISTS = {
        new ColonistPath(24f, 0.0f, 1.6f, new int[][]{{386, 224}, {472, 256}, {620, 260}, {748, 286}, {774, 322}}),
        new ColonistPath(21f, 5.2f, 2.0f, new int[][]{{834, 326}, {762, 330}, {660, 324}, {556, 320}, {438, 256}, {418, 224}}),
        new ColonistPath(19f, 2.4f, 1.8f, new int[][]{{154, 344}, {244, 346}, {298, 272}, {358, 222}}),
        new ColonistPath(16f, 1.1f, 2.4f, new int[][]{{756, 318}, {795, 328}, {846, 322}}),
        new ColonistPath(20f, 3.7f, 1.5f, new int[][]{{296, 178}, {336, 206}, {392, 224}, {434, 218}})
    };

    private static final GroundAnimal[] GROUND_FAUNA = {
        new GroundAnimal(true,  462, 46f, 140f,  1, 0.78f),
        new GroundAnimal(false, 516, 34f, 680f, -1, 0.76f),
        new GroundAnimal(true,  534, 52f, 820f, -1, 0.72f),
        new GroundAnimal(false, 486, 29f, 310f,  1, 0.72f)
    };

    private static final DescentAnimal[] DESCENT_FG_FAUNA = {
        new DescentAnimal(true,  4.5f, 3.2f, 22f, -70f, 1060f, 1.18f),
        new DescentAnimal(false, 5.4f, 3.9f, 46f, 1050f, -80f, 1.15f),
        new DescentAnimal(true,  7.1f, 3.0f, 30f, 1060f, -90f, 1.12f),
        new DescentAnimal(false, 8.0f, 3.3f, 54f, -65f, 1050f, 1.08f)
    };

    interface Listener {
        void onTap();
        boolean isMuted();
        void setMuted(boolean muted);
        float getAmbientLevel();
        void setAmbientLevel(float level);
        float getSfxLevel();
        void setSfxLevel(float level);
        boolean isGridEnabled();
        void setGridEnabled(boolean enabled);
    }

    private final Art art;
    private final UiSkin skin;
    private final SpriteBatch batch;
    private final Listener listener;
    private final FitViewport viewport = new FitViewport(W, H);
    private final Vector2 pointer = new Vector2();

    private final Texture skyTex, ridgeTex, valleyTex, ledgeTex, spritesTex;
    private final Texture[] logoFocusTextures;
    private final TextureRegion sky, ridge, valley, fgLedge;
    private final TextureRegion[] buttons = new TextureRegion[3];
    private final TextureRegion[] cartSide = new TextureRegion[2], cartVert = new TextureRegion[2];
    private final TextureRegion[] lizard = new TextureRegion[4], beetle = new TextureRegion[4];
    private final TextureRegion upperTunnelMask, lowerTunnelMask;
    private final TextureRegion[] logoSteps;

    private final Music drums, melody;
    private final ColonistDraw[] colonistDraws = new ColonistDraw[COLONISTS.length];

    private float elapsed;
    private boolean paused, settingsOpen;
    private int hoverBtn = -1;
    private int pendingAction = ACTION_NONE;

    IntroScreen(Art art, UiSkin skin, SpriteBatch batch, boolean audioEnabled, Listener listener) {
        this.art = art;
        this.skin = skin;
        this.batch = batch;
        this.listener = listener;
        for (int i = 0; i < colonistDraws.length; i++) colonistDraws[i] = new ColonistDraw();

        skyTex = loadNearest("intro_sky");
        ridgeTex = loadNearest("intro_ridge");
        valleyTex = loadNearest("intro_valley");
        ledgeTex = loadNearest("intro_ledge");
        spritesTex = loadNearest("intro_sprites");

        sky = new TextureRegion(skyTex);
        ridge = new TextureRegion(ridgeTex);
        valley = new TextureRegion(valleyTex);
        fgLedge = new TextureRegion(ledgeTex);

        for (int i = 0; i < 3; i++) {
            buttons[i] = new TextureRegion(spritesTex, 0, i * 60, 220, 56);
        }
        for (int i = 0; i < 4; i++) {
            lizard[i] = new TextureRegion(spritesTex, 224 + i * 48, 0, 48, 48);
            beetle[i] = new TextureRegion(spritesTex, 224 + i * 48, 48, 48, 48);
        }
        cartSide[0] = new TextureRegion(spritesTex, 224, 100, 36, 36);
        cartSide[1] = new TextureRegion(spritesTex, 264, 100, 36, 36);
        cartVert[0] = new TextureRegion(spritesTex, 304, 100, 20, 28);
        cartVert[1] = new TextureRegion(spritesTex, 328, 100, 20, 28);
        upperTunnelMask = new TextureRegion(spritesTex, 224, 140, 48, 52);
        lowerTunnelMask = new TextureRegion(spritesTex, 276, 140, 48, 52);

        logoFocusTextures = buildLogoFocusTextures();
        logoSteps = new TextureRegion[logoFocusTextures.length];
        for (int i = 0; i < logoFocusTextures.length; i++) {
            logoSteps[i] = new TextureRegion(logoFocusTextures[i]);
        }

        drums = audioEnabled ? loadMusic("intro_drums") : null;
        melody = audioEnabled ? loadMusic("intro_melody") : null;
    }

    private static Texture loadNearest(String name) {
        Texture tex = new Texture(Gdx.files.internal("assets/textures/" + name + ".png"));
        tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        return tex;
    }

    private static Music loadMusic(String name) {
        Music m = Gdx.audio.newMusic(Gdx.files.internal("assets/sound/" + name + ".wav"));
        m.setLooping(true);
        return m;
    }

    private static Texture[] buildLogoFocusTextures() {
        Pixmap src = new Pixmap(Gdx.files.internal("assets/textures/logo_yugg_lord.png"));
        int lw = src.getWidth(), lh = src.getHeight();
        int[] radii = {0, 1, 2, 4, 7, 11, 16};
        Texture[] out = new Texture[radii.length];
        int pw = lw + FOCUS_PAD * 2, ph = lh + FOCUS_PAD * 2;

        for (int s = 0; s < radii.length; s++) {
            int r = radii[s];
            Pixmap dst = new Pixmap(pw, ph, Pixmap.Format.RGBA8888);
            dst.setBlending(Pixmap.Blending.None);
            if (r == 0) {
                dst.drawPixmap(src, FOCUS_PAD, FOCUS_PAD);
            } else {
                int step = Math.max(2, 1 + r / 2);
                int[][] taps = {{0, 0, 44}, {-r, 0, 14}, {r, 0, 14}, {0, -r, 14}, {0, r, 14}};
                for (int y = 0; y < ph; y += 2) {
                    for (int x = 0; x < pw; x += 2) {
                        long ar = 0, ag = 0, ab = 0, aa = 0;
                        for (int[] tap : taps) {
                            int sx = ((x - FOCUS_PAD - tap[0]) / step) * step + step / 2;
                            int sy = ((y - FOCUS_PAD - tap[1]) / step) * step + step / 2;
                            if (sx < 0 || sy < 0 || sx >= lw || sy >= lh) continue;
                            int rgba = src.getPixel(sx, sy);
                            int a = rgba & 255;
                            if (a == 0) continue;
                            int w = tap[2];
                            ar += ((rgba >>> 24) & 255) * w * a;
                            ag += ((rgba >>> 16) & 255) * w * a;
                            ab += ((rgba >>> 8) & 255) * w * a;
                            aa += (long) a * w;
                        }
                        if (aa > 400) {
                            int finalA = (int) Math.min(255, aa / 100);
                            int finalR = (int) Math.min(255, ar / aa);
                            int finalG = (int) Math.min(255, ag / aa);
                            int finalB = (int) Math.min(255, ab / aa);
                            int pixel = (finalR << 24) | (finalG << 16) | (finalB << 8) | finalA;
                            dst.drawPixel(x, y, pixel);
                            if (x + 1 < pw) dst.drawPixel(x + 1, y, pixel);
                            if (y + 1 < ph) dst.drawPixel(x, y + 1, pixel);
                            if (x + 1 < pw && y + 1 < ph) dst.drawPixel(x + 1, y + 1, pixel);
                        }
                    }
                }
            }
            Texture tex = new Texture(dst);
            tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            dst.dispose();
            out[s] = tex;
        }
        src.dispose();
        return out;
    }

    void openAtMenu() {
        elapsed = MENU_READY_TIME;
        pendingAction = ACTION_NONE;
        settingsOpen = false;
        paused = false;
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        if (drums != null) {
            mixMusic();
            if (!drums.isPlaying()) drums.play();
            if (!melody.isPlaying()) melody.play();
        }
    }

    @Override
    public void show() {
        elapsed = 0f;
        pendingAction = ACTION_NONE;
        settingsOpen = false;
        paused = false;
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        if (drums != null) {
            mixMusic();
            drums.play();
            melody.play();
        }
    }

    @Override
    public void resize(int width, int height) {
        if (width > 0 && height > 0) viewport.update(width, height, true);
    }

    int pollAction() {
        int act = pendingAction;
        pendingAction = ACTION_NONE;
        return act;
    }

    @Override
    public void render(float delta) {
        if (paused) {
            renderAt(elapsed);
            return;
        }
        elapsed += Math.max(0f, delta);
        handleInput();
        if (drums != null) mixMusic();
        renderAt(elapsed);
    }

    private void handleInput() {
        pointer.set(Gdx.input.getX(), Gdx.input.getY());
        viewport.unproject(pointer);
        float mx = pointer.x;
        float my = H - pointer.y;
        boolean leftClick = Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
        boolean rightClick = Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT);
        boolean skipKey = Gdx.input.isKeyJustPressed(Input.Keys.SPACE)
                || Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);

        // During opening descent, Space / Enter / Esc / Click jumps straight to settled Main Menu
        if (elapsed < 13.6f) {
            hoverBtn = -1;
            if (skipKey || leftClick) {
                elapsed = MENU_READY_TIME;
                listener.onTap();
            }
            return;
        }

        if (settingsOpen) {
            hoverBtn = -1;
            if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || rightClick) {
                settingsOpen = false;
                listener.onTap();
                return;
            }
            if (leftClick) {
                handleSettingsClick(mx, my);
            }
            return;
        }

        int found = -1;
        for (int i = 0; i < BUTTON_BOXES.length; i++) {
            int[] b = BUTTON_BOXES[i];
            if (mx >= b[0] + 8 && mx <= b[0] + b[2] - 8 && my >= b[1] + 4 && my <= b[1] + b[3] - 4) {
                found = i;
                break;
            }
        }
        if (found != hoverBtn) {
            hoverBtn = found;
            if (found >= 0) listener.onTap();
        }

        if (leftClick && hoverBtn >= 0) {
            listener.onTap();
            switch (hoverBtn) {
                case 0 -> pendingAction = ACTION_NEW_GAME;
                case 1 -> pendingAction = ACTION_CONTINUE;
                case 2 -> settingsOpen = true;
            }
        }
    }

    private void handleSettingsClick(float mx, float my) {
        int pw = 360, ph = 340;
        int px = (W - pw) / 2, py = (H - ph) / 2;
        if (mx < px || mx > px + pw || my < py || my > py + ph) {
            settingsOpen = false;
            listener.onTap();
            return;
        }
        int bx = px + 24, bw = pw - 48, bh = 32;
        if (inBox(mx, my, bx, py + 64, bw, bh)) {
            listener.setMuted(!listener.isMuted());
            listener.onTap();
        } else if (inBox(mx, my, bx, py + 102, bw, bh)) {
            float cur = listener.getAmbientLevel();
            float next = cur >= 0.99f ? 0f : Math.min(1f, Math.round((cur + 0.25f) * 4f) / 4f);
            listener.setAmbientLevel(next);
            listener.onTap();
        } else if (inBox(mx, my, bx, py + 140, bw, bh)) {
            float cur = listener.getSfxLevel();
            float next = cur >= 0.99f ? 0f : Math.min(1f, Math.round((cur + 0.25f) * 4f) / 4f);
            listener.setSfxLevel(next);
            listener.onTap();
        } else if (inBox(mx, my, bx, py + 178, bw, bh)) {
            if (Gdx.graphics.isFullscreen()) {
                Gdx.graphics.setWindowedMode(1280, 760);
            } else {
                Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
            }
            listener.onTap();
        } else if (inBox(mx, my, bx, py + 216, bw, bh)) {
            listener.setGridEnabled(!listener.isGridEnabled());
            listener.onTap();
        } else if (inBox(mx, my, bx, py + 270, 184, bh)) {
            settingsOpen = false;
            elapsed = 0f;
            listener.onTap();
        } else if (inBox(mx, my, bx + 194, py + 270, bw - 194, bh)) {
            settingsOpen = false;
            listener.onTap();
        }
    }

    private static boolean inBox(float mx, float my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void mixMusic() {
        float level = listener.getAmbientLevel();
        if (listener.isMuted() || level <= 0.001f) {
            drums.setVolume(0f);
            melody.setVolume(0f);
            return;
        }
        float descent = smoothstep(2.0f, 11.2f, elapsed);
        float distantVol = (0.74f - 0.34f * descent) * level;
        float fullVol = 0.84f * (float) Math.pow(descent, 1.25) * level;
        drums.setVolume(distantVol);
        melody.setVolume(fullVol);
    }

    @Override
    public void pause() {
        paused = true;
        if (drums != null) {
            drums.pause();
            melody.pause();
        }
    }

    @Override
    public void resume() {
        paused = false;
        if (drums != null) {
            drums.play();
            melody.play();
        }
    }

    @Override
    public void hide() {
        if (drums != null) {
            drums.stop();
            melody.stop();
        }
    }

    @Override
    public void dispose() {
        if (drums != null) {
            drums.dispose();
            melody.dispose();
        }
        skyTex.dispose();
        ridgeTex.dispose();
        valleyTex.dispose();
        ledgeTex.dispose();
        spritesTex.dispose();
        for (Texture t : logoFocusTextures) t.dispose();
    }

    /** Renders the entire 16-bit scene at a given timestamp (also used by --intro-check). */
    void renderAt(float t) {
        float rawDescent = smoothstep(1.8f, 11.4f, t);
        float descent = (float) Math.pow(rawDescent, 0.78); // Tilts past sky quickly so 0% sky is visible during descent
        float camY = snap2(VALLEY_TOP * descent);

        ScreenUtils.clear(0.035f, 0.051f, 0.086f, 1f);
        Gdx.gl.glColorMask(true, true, true, false);
        viewport.apply();
        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();

        // 1. Night Sky (completely above the frame once camY >= 562; zero sky/moon/stars visible during descent!)
        if (camY < H) {
            float skyY = -camY;
            draw(sky, 0, skyY, W, H, 0xffffff, 1f);
            drawStarTwinkles(t, skyY);
        }

        // 2. Dark Mountain Ridges & Stepped Basalt Cliff Transition
        float ridgeY = H - camY;
        if (ridgeY < H && ridgeY + RIDGE_H > 0) {
            draw(ridge, 0, ridgeY, W, RIDGE_H, 0xffffff, 1f);
        }

        // 3. Valley / Colony World Layer
        float valleyY = VALLEY_TOP - camY;
        if (valleyY < H) {
            draw(valley, 0, valleyY, W, H, 0xffffff, 1f);
            drawAltarShadowAndBraziers(t, valleyY);
            drawFurnaceGlows(t, valleyY);
            drawYuggColonists(t, valleyY);
            drawMinecartsAndTunnels(t, valleyY);
            drawFoundryChimneySmoke(t, valleyY);
            drawGroundFauna(t, valleyY);
        }

        // 4. Near-camera Foreground Parallax Rock Ledge & Scurrying Lizards/Beetles during descent
        if (t >= 3.8f && t <= 11.3f) {
            drawDescentForegroundFauna(t);
        }

        // 5. Settled Main Menu: Blur-to-sharp YUGG LORD Logo + 3 Obsidian Buttons
        if (t >= 11.3f) {
            drawMainMenuUI(t);
        }

        // 6. Optional Settings Modal (only when "Ayarlar" is clicked)
        if (settingsOpen) {
            drawSettingsModal();
        }

        // Stepped 16-bit opening fade-in from black (0.0s .. 0.85s)
        if (t < 0.85f) {
            float fade = (float) Math.ceil((1f - t / 0.85f) * 6f) / 6f;
            rect(0, 0, W, H, 0x000000, fade);
        }

        batch.setColor(1f, 1f, 1f, 1f);
        batch.end();
        Gdx.gl.glColorMask(true, true, true, true);
    }

    private void drawStarTwinkles(float t, float skyY) {
        for (int i = 0; i < TWINKLE_STARS.length; i++) {
            int sx = TWINKLE_STARS[i][0];
            float py = TWINKLE_STARS[i][1] + skyY;
            int sz = TWINKLE_STARS[i][2];
            if (py < -8 || py > H) continue;
            float wave = MathUtils.sin(t * 2.6f + i * 1.9f);
            if (wave > 0.35f) {
                rect(sx, py, 2, 2, wave > 0.78f ? 0xfff6dc : 0xb7d4ff, 1f);
                if (sz >= 4 && wave > 0.72f) {
                    rect(sx - 2, py, 2, 2, 0xc3deff, 0.45f);
                    rect(sx + 2, py, 2, 2, 0xc3deff, 0.45f);
                    rect(sx, py - 2, 2, 2, 0xc3deff, 0.45f);
                    rect(sx, py + 2, 2, 2, 0xc3deff, 0.45f);
                }
            } else if (wave < -0.65f) {
                rect(sx, py, 2, 2, 0x10172a, 0.55f);
            }
        }
    }

    private void drawAltarShadowAndBraziers(float t, float vy) {
        float shadowAlpha = 0.42f - 0.18f * smoothstep(9.0f, 12.0f, t);
        if (shadowAlpha > 0.01f) {
            draw(art.glow, 485, vy - 20, 280, 250, 0x05070c, shadowAlpha);
        }
        for (int i = 0; i < ALTAR_BRAZIERS.length; i++) {
            int bx = ALTAR_BRAZIERS[i][0], by = ALTAR_BRAZIERS[i][1];
            float flick = MathUtils.sin(t * 7.5f + i * 2.1f);
            draw(art.glow, bx - 10, vy + by - 10, 24, 24, 0xff9d2e, 0.16f + 0.06f * flick);
            rect(bx, vy + by, 4, 2, flick > 0f ? 0xffbe52 : 0xd97218, 1f);
            if (flick > 0.35f) {
                rect(bx + 1, vy + by - 2, 2, 2, 0xffe699, 1f);
            }
        }
    }

    private void drawFurnaceGlows(float t, float vy) {
        for (int i = 0; i < FURNACES.length; i++) {
            int fx = FURNACES[i][0], fy = FURNACES[i][1];
            float pulse = 0.5f + 0.5f * MathUtils.sin(t * 6.2f + i * 2.7f);
            draw(art.glow, fx - 22, vy + fy - 18, 56, 46, 0xff6e1a, 0.22f + 0.12f * pulse);
            rect(fx + 2, vy + fy + 2, 6, 4, pulse > 0.55f ? 0xffc85c : 0xe86a1c, 1f);
        }
    }

    private void drawFoundryChimneySmoke(float t, float vy) {
        for (int i = 0; i < CHIMNEYS.length; i++) {
            int cx = CHIMNEYS[i][0], cy = CHIMNEYS[i][1];
            for (int p = 0; p < 5; p++) {
                float age = (t * 0.24f + p * 0.2f + i * 0.37f) % 1f;
                float sx = snap2(cx + age * 22f + MathUtils.sin(age * 5f + i) * 3f);
                float sy = snap2(vy + cy - age * 46f);
                int size = age < 0.35f ? 6 : (age < 0.7f ? 8 : 10);
                float alpha = (1f - age) * 0.34f;
                rect(sx - size / 2f, sy - size / 2f, size, size - 2, 0x484c5c, alpha);
                rect(sx - size / 2f + 2, sy - size / 2f - 2, size - 4, size, 0x484c5c, alpha);
            }
            for (int e = 0; e < 3; e++) {
                float age = (t * 0.62f + e * 0.33f + i * 0.51f) % 1f;
                if (age < 0.75f) {
                    float ex = snap2(cx + (e - 1) * 3f + MathUtils.sin(t * 4f + e) * 3f + age * 8f);
                    float ey = snap2(vy + cy - age * 30f);
                    rect(ex, ey, 2, 2, age < 0.35f ? 0xffd06b : 0xff7b29, 1f);
                }
            }
        }
    }

    private void drawMinecartsAndTunnels(float t, float vy) {
        float mainCycle = 13.5f;
        float mainPhase = ((t + 4.8f) % mainCycle) / mainCycle;
        if (mainPhase < 0.86f) {
            drawCartAt(TRACK_MAIN, (mainPhase / 0.86f) * TRACK_MAIN.total, t, vy);
        }
        float mainPhase2 = ((t + 4.8f + mainCycle * 0.5f) % mainCycle) / mainCycle;
        if (mainPhase2 < 0.86f) {
            drawCartAt(TRACK_MAIN, (mainPhase2 / 0.86f) * TRACK_MAIN.total, t, vy);
        }

        float leftCycle = 13.5f;
        float leftPhase = ((t + 1.4f) % leftCycle) / leftCycle;
        if (leftPhase < 0.74f) {
            drawCartAt(TRACK_LEFT, (leftPhase / 0.74f) * TRACK_LEFT.total, t, vy);
        }

        draw(upperTunnelMask, 232, vy + 86, 48, 52, 0xffffff, 1f);
        draw(lowerTunnelMask, 152, vy + 206, 48, 52, 0xffffff, 1f);
    }

    private void drawCartAt(Polyline track, float dist, float t, float vy) {
        TrackSample pos = track.sample(dist);
        int wheelFrame = ((int) (t * 10f)) & 1;
        if (pos.vertical) {
            TextureRegion sp = cartVert[wheelFrame];
            int dx = Math.round(pos.x - sp.getRegionWidth() / 2f);
            int dy = Math.round(vy + pos.y - sp.getRegionHeight() + 6f);
            rect(dx + 3, dy + sp.getRegionHeight() - 4, sp.getRegionWidth() - 6, 4, 0x08080c, 0.45f);
            draw(sp, dx, dy, sp.getRegionWidth(), sp.getRegionHeight(), 0xffffff, 1f);
        } else {
            TextureRegion sp = cartSide[wheelFrame];
            int dx = Math.round(pos.x - sp.getRegionWidth() / 2f);
            int dy = Math.round(vy + pos.y - sp.getRegionHeight() + 6f);
            rect(dx + 5, dy + sp.getRegionHeight() - 3, sp.getRegionWidth() - 10, 3, 0x08080c, 0.42f);
            draw(sp, dx, dy, sp.getRegionWidth(), sp.getRegionHeight(), 0xffffff, 1f);
        }
    }

    private void drawYuggColonists(float t, float vy) {
        for (int i = 0; i < COLONISTS.length; i++) {
            ColonistPath c = COLONISTS[i];
            float walkDur = c.poly.total / c.speed;
            float halfCycle = walkDur + c.pause;
            float local = (t + c.phase) % (halfCycle * 2f);
            float dist;
            boolean moving = true, forward = true;
            if (local < walkDur) {
                dist = (local / walkDur) * c.poly.total;
            } else if (local < halfCycle) {
                dist = c.poly.total;
                moving = false;
                forward = false;
            } else if (local < halfCycle + walkDur) {
                dist = (1f - (local - halfCycle) / walkDur) * c.poly.total;
                forward = false;
            } else {
                dist = 0f;
                moving = false;
            }
            TrackSample pt = c.poly.sample(dist);
            ColonistDraw d = colonistDraws[i];
            d.x = pt.x;
            d.y = pt.y;
            d.facingRight = forward ? (pt.dirX >= 0) : (pt.dirX < 0);
            d.frame = moving ? (((int) ((t + i * 0.3f) * 6.5f)) & 3) : 1;
        }

        Arrays.sort(colonistDraws, Comparator.comparingDouble(a -> a.y));

        for (ColonistDraw u : colonistDraws) {
            int dw = 32, dh = 32;
            int dx = Math.round(u.x - dw / 2f);
            int dy = Math.round(vy + u.y - dh * Art.UNIT_BASELINE / (float) Art.UNIT_CELL);
            rect(dx + 9, Math.round(vy + u.y) - 3, dw - 18, 3, 0x07080c, 0.52f);
            drawFlipped(art.yugg[0][u.frame], dx, dy, dw, dh, !u.facingRight, 0xc7bdb8, 1f);
        }
    }

    private void drawGroundFauna(float t, float vy) {
        float span = W + 160f;
        for (int i = 0; i < GROUND_FAUNA.length; i++) {
            GroundAnimal f = GROUND_FAUNA[i];
            float burstClock = t * 0.85f + i * 1.7f;
            float burstMove = (float) Math.floor(burstClock) + Math.min(1f, (burstClock % 1f) * 1.35f);
            float dist = (burstMove * f.speed * 1.2f + f.offset) % span;
            boolean isMoving = (burstClock % 1f) < 0.74f;
            int x = Math.round(f.dir > 0 ? (dist - 80f) : (W + 80f - dist));
            int y = Math.round(vy + f.y + MathUtils.sin(x * 0.04f + i) * 2f);
            int frame = isMoving ? (((int) (t * 11f + i)) & 3) : 0;
            drawFaunaSprite(f.isLizard, frame, x, y, f.scale, f.dir > 0);
        }
    }

    private void drawDescentForegroundFauna(float t) {
        float enter = smoothstep(3.8f, 5.2f, t);
        float exit = smoothstep(9.5f, 11.2f, t);
        float vis = enter * (1f - exit);
        if (vis <= 0.01f) return;

        float ledgeY = snap2(H - 96f * vis);
        draw(fgLedge, 0, ledgeY, W, fgLedge.getRegionHeight(), 0xffffff, 1f);

        for (int i = 0; i < DESCENT_FG_FAUNA.length; i++) {
            DescentAnimal f = DESCENT_FG_FAUNA[i];
            if (t < f.startT || t > f.startT + f.dur) continue;
            float p = (t - f.startT) / f.dur;
            float x = snap2(f.fromX + (f.toX - f.fromX) * p);
            float y = snap2(ledgeY + f.yOff + MathUtils.sin(p * 18f + i) * 2f);
            int frame = ((int) (t * 13f + i)) & 3;
            drawFaunaSprite(f.isLizard, frame, x, y, f.scale, f.toX > f.fromX);
        }
    }

    private void drawFaunaSprite(boolean isLizard, int frame, float x, float footY, float scale, boolean facingRight) {
        TextureRegion sp = isLizard ? lizard[frame] : beetle[frame];
        boolean flip = facingRight != isLizard;
        int dw = Math.round(48 * scale);
        int dh = Math.round(48 * scale);
        int dx = Math.round(x - dw / 2f);
        int dy = Math.round(footY - dh + 6f);
        rect(dx + 8, footY - 3, dw - 16, 3, 0x05060a, 0.5f);
        drawFlipped(sp, dx, dy, dw, dh, flip, 0xffffff, 1f);
    }

    private void drawMainMenuUI(float t) {
        // 1. Stone & Bronze YUGG LORD Title: Blurry out-of-focus -> crisp nearest-neighbor pixel focus
        float focusProgress = smoothstep(11.4f, 13.5f, t);
        float logoAlpha = smoothstep(11.3f, 12.3f, t);
        if (logoAlpha > 0.01f) {
            int maxIdx = logoSteps.length - 1;
            int stepIdx = MathUtils.clamp(Math.round((1f - focusProgress) * maxIdx), 0, maxIdx);
            TextureRegion buf = logoSteps[stepIdx];
            if (stepIdx <= 2) {
                draw(buf, 311 - FOCUS_PAD, 92 - FOCUS_PAD + 4, buf.getRegionWidth(), buf.getRegionHeight(), 0x05060a, logoAlpha * 0.45f);
            }
            draw(buf, 311 - FOCUS_PAD, 92 - FOCUS_PAD, buf.getRegionWidth(), buf.getRegionHeight(), 0xffffff, logoAlpha);
        }

        // 2. Three centered bronze-framed obsidian buttons ("Yeni Oyun", "Devam Et", "Ayarlar")
        for (int i = 0; i < BUTTON_BOXES.length; i++) {
            float btnAppear = smoothstep(12.9f + i * 0.22f, 13.7f + i * 0.22f, t);
            if (btnAppear <= 0.01f) continue;
            int[] b = BUTTON_BOXES[i];
            float slideY = snap2((1f - btnAppear) * 8f);
            float bx = b[0], by = b[1] + slideY;

            rect(bx + 14, by + b[3] - 3, b[2] - 28, 4, 0x040508, 0.55f * btnAppear);
            int tint = (hoverBtn == i && !settingsOpen && btnAppear > 0.95f) ? 0xffffff : 0xf3efe8;
            draw(buttons[i], bx, by, b[2], b[3], tint, btnAppear);

            if (hoverBtn == i && !settingsOpen && btnAppear > 0.95f) {
                frame2px(Math.round(bx + 13), Math.round(by + 5), b[2] - 26, b[3] - 10, 0xe8ba70);
            }
        }
    }

    private void drawSettingsModal() {
        rect(0, 0, W, H, 0x04060c, 0.76f);
        int pw = 360, ph = 340;
        int px = (W - pw) / 2, py = (H - ph) / 2;
        skin.drawPanel(batch, H, px, py, pw, ph);
        skin.drawPanelHeader(batch, H, px, py, pw, "Ayarlar", art);

        int bx = px + 24, bw = pw - 48, bh = 32;
        int ambPct = Math.round(listener.getAmbientLevel() * 100f);
        int sfxPct = Math.round(listener.getSfxLevel() * 100f);
        drawModalButton("Tüm Sesler:   " + (listener.isMuted() ? "Kapalı" : "Açık"), bx, py + 64, bw, bh, !listener.isMuted());
        drawModalButton("Ortam / Müzik:   " + (ambPct == 0 ? "Kapalı" : "%" + ambPct), bx, py + 102, bw, bh, ambPct > 0);
        drawModalButton("Efekt Sesleri:   " + (sfxPct == 0 ? "Kapalı" : "%" + sfxPct), bx, py + 140, bw, bh, sfxPct > 0);
        drawModalButton("Görünüm:   " + (Gdx.graphics.isFullscreen() ? "Tam Ekran" : "Pencere (1280×760)"), bx, py + 178, bw, bh, false);
        drawModalButton("Harita Izgarası:   " + (listener.isGridEnabled() ? "Açık" : "Kapalı"), bx, py + 216, bw, bh, listener.isGridEnabled());
        skin.drawDivider(batch, H, bx, py + 258, bw);
        drawModalButton("Açılışı İzle", bx, py + 270, 184, bh, false);
        drawModalButton("Kapat", bx + 194, py + 270, bw - 194, bh, true);
    }

    private void drawModalButton(String text, int x, int y, int w, int h, boolean accent) {
        boolean hot = inBox(pointer.x, H - pointer.y, x, y, w, h);
        skin.drawButton(batch, H, x, y, w, h, hot, false, accent ? Playfield.GOLD : Playfield.TEXT);
        drawCenteredText(text, x + w / 2, y + 7, Art.SMALL, hot ? 0xfff5dc : (accent ? Playfield.GOLD : Playfield.TEXT));
    }

    private void drawCenteredText(String s, int cx, int y, int style, int rgb) {
        int total = 0;
        for (int i = 0; i < s.length(); i++) total += art.advances[style][s.charAt(i)];
        int x = cx - total / 2;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            TextureRegion g = art.glyphs[style][c];
            if (g != null) {
                draw(g, x - 2, y, g.getRegionWidth(), g.getRegionHeight(), rgb, 1f);
            }
            x += art.advances[style][c];
        }
    }

    private void frame2px(int x, int y, int w, int h, int rgb) {
        rect(x, y, w, 2, rgb, 1f);
        rect(x, y + h - 2, w, 2, rgb, 1f);
        rect(x, y, 2, h, rgb, 1f);
        rect(x + w - 2, y, 2, h, rgb, 1f);
    }

    private void rect(float x, float y, float width, float height, int rgb, float alpha) {
        draw(art.white, x, y, width, height, rgb, alpha);
    }

    private void draw(TextureRegion region, float x, float y, float width, float height, int rgb, float alpha) {
        batch.setColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, alpha);
        batch.draw(region, x, H - y - height, width, height);
    }

    private void drawFlipped(TextureRegion region, float x, float y, float width, float height, boolean flipX, int rgb, float alpha) {
        batch.setColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, alpha);
        if (flipX) {
            batch.draw(region, x + width, H - y - height, -width, height);
        } else {
            batch.draw(region, x, H - y - height, width, height);
        }
    }

    private static float snap2(float value) {
        return Math.round(value / 2f) * 2f;
    }

    private static float smoothstep(float from, float to, float time) {
        float x = MathUtils.clamp((time - from) / (to - from), 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    private record TrackSample(float x, float y, boolean vertical, int dirX) {}

    private static final class Polyline {
        final float[] x0, y0, dx, dy, len, start;
        final float total;

        Polyline(int[][] pts) {
            int n = pts.length - 1;
            x0 = new float[n]; y0 = new float[n];
            dx = new float[n]; dy = new float[n];
            len = new float[n]; start = new float[n];
            float sum = 0f;
            for (int i = 0; i < n; i++) {
                x0[i] = pts[i][0]; y0[i] = pts[i][1];
                dx[i] = pts[i + 1][0] - pts[i][0];
                dy[i] = pts[i + 1][1] - pts[i][1];
                len[i] = (float) Math.hypot(dx[i], dy[i]);
                start[i] = sum;
                sum += len[i];
            }
            total = sum;
        }

        TrackSample sample(float dist) {
            float d = MathUtils.clamp(dist, 0f, total);
            for (int i = 0; i < len.length; i++) {
                if (d <= start[i] + len[i] || i == len.length - 1) {
                    float t = len[i] > 0f ? (d - start[i]) / len[i] : 0f;
                    boolean vert = Math.abs(dy[i]) > Math.abs(dx[i]) * 1.15f;
                    return new TrackSample(x0[i] + dx[i] * t, y0[i] + dy[i] * t, vert, dx[i] >= 0f ? 1 : -1);
                }
            }
            return new TrackSample(0f, 0f, false, 1);
        }
    }

    private static final class ColonistPath {
        final float speed, phase, pause;
        final Polyline poly;
        ColonistPath(float speed, float phase, float pause, int[][] pts) {
            this.speed = speed; this.phase = phase; this.pause = pause;
            this.poly = new Polyline(pts);
        }
    }

    private static final class ColonistDraw {
        float x, y;
        int frame;
        boolean facingRight;
    }

    private record GroundAnimal(boolean isLizard, int y, float speed, float offset, int dir, float scale) {}
    private record DescentAnimal(boolean isLizard, float startT, float dur, float yOff, float fromX, float toX, float scale) {}
}
