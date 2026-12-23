package com.yugglord.preview;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import java.awt.image.BufferedImage;

/**
 * Procedurally baked 16-bit carved obsidian & antique bronze pixel-art UI skin.
 * Shares the exact visual language of intro_sprites.png and logo_yugg_lord.png.
 */
final class UiSkin {
    // Obsidian / Carved Slate palette (sampled from intro_sprites.png & mockup)
    static final int STONE_DEEPEST = 0x111419;
    static final int STONE_DARK    = 0x1b2028;
    static final int STONE_MID     = 0x242a33;
    static final int STONE_SURFACE = 0x2d343e;
    static final int STONE_HI      = 0x3e4754;
    static final int STONE_CRACK   = 0x13171e;

    // Antique Bronze / Burnished Gold palette
    static final int BRONZE_OUTLINE = 0x0d0b0a;
    static final int BRONZE_SHADOW  = 0x4d3824;
    static final int BRONZE_DARK    = 0x6a4f33;
    static final int BRONZE_MID     = 0x93714a;
    static final int BRONZE_LIGHT   = 0xc29a66;
    static final int BRONZE_GOLD    = 0xe4be84;

    private static final int ATLAS_W = 512, ATLAS_H = 256;

    private static final int WHITE_X = 1, WHITE_Y = 1;
    private static final int STONE_X = 8, STONE_Y = 0, STONE_S = 64;
    private static final int CORNER_S = 18;
    private static final int CTL_X = 80, CTL_Y = 0;
    private static final int CTR_X = 102, CTR_Y = 0;
    private static final int CBL_X = 124, CBL_Y = 0;
    private static final int CBR_X = 146, CBR_Y = 0;
    private static final int ETOP_X = 80, ETOP_Y = 24, E_LEN = 32, E_THICK = 8;
    private static final int EBOT_X = 80, EBOT_Y = 36;
    private static final int ELEFT_X = 120, ELEFT_Y = 24;
    private static final int ERIGHT_X = 134, ERIGHT_Y = 24;
    private static final int FRIEZE_X = 172, FRIEZE_Y = 0, FRIEZE_S = 24;
    private static final int CREST_X = 204, CREST_Y = 0, CREST_W = 140, CREST_H = 42;
    private static final int DWING_L_X = 352, DWING_L_Y = 0, DWING_W = 30, DWING_H = 54;
    private static final int DWING_R_X = 390, DWING_R_Y = 0;
    private static final int MBTN_L_X = 8, MBTN_L_Y = 72, MBTN_CAP_W = 26, MBTN_H = 44;
    private static final int MBTN_M_X = 40, MBTN_M_Y = 72, MBTN_MID_W = 32;
    private static final int MBTN_R_X = 78, MBTN_R_Y = 72;

    static final int BOLGE_CREST_W = CREST_W;
    static final int BOLGE_CREST_H = CREST_H;

    private final Texture atlas;
    private final Texture logoTex;
    final TextureRegion white;
    final TextureRegion logo;
    private final TextureRegion cornerTL, cornerTR, cornerBL, cornerBR;
    private final TextureRegion bolgeCrest, dockWingLeft, dockWingRight;
    private final TextureRegion menuBtnLeft, menuBtnRight;

    private BufferedImage buf;

    UiSkin() {
        buf = new BufferedImage(ATLAS_W, ATLAS_H, BufferedImage.TYPE_INT_ARGB);

        // White 2x2 pixel swatch
        fillRect(0, 0, 4, 4, 0xFFFFFFFF);

        bakeStoneTile();
        bakeCorners();
        bakeEdges();
        bakeFrieze();
        bakeBolgeCrest();
        bakeDockWings();
        bakeMenuButtonCaps();

        Pixmap pix = new Pixmap(ATLAS_W, ATLAS_H, Pixmap.Format.RGBA8888);
        pix.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < ATLAS_H; y++) {
            for (int x = 0; x < ATLAS_W; x++) {
                int argb = buf.getRGB(x, y);
                if (argb != 0) {
                    pix.drawPixel(x, y, Integer.rotateLeft(argb, 8));
                }
            }
        }
        atlas = new Texture(pix);
        atlas.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        pix.dispose();
        buf = null;

        white = new TextureRegion(atlas, WHITE_X, WHITE_Y, 2, 2);
        cornerTL = new TextureRegion(atlas, CTL_X, CTL_Y, CORNER_S, CORNER_S);
        cornerTR = new TextureRegion(atlas, CTR_X, CTR_Y, CORNER_S, CORNER_S);
        cornerBL = new TextureRegion(atlas, CBL_X, CBL_Y, CORNER_S, CORNER_S);
        cornerBR = new TextureRegion(atlas, CBR_X, CBR_Y, CORNER_S, CORNER_S);
        bolgeCrest = new TextureRegion(atlas, CREST_X, CREST_Y, CREST_W, CREST_H);
        dockWingLeft = new TextureRegion(atlas, DWING_L_X, DWING_L_Y, DWING_W, DWING_H);
        dockWingRight = new TextureRegion(atlas, DWING_R_X, DWING_R_Y, DWING_W, DWING_H);
        menuBtnLeft = new TextureRegion(atlas, MBTN_L_X, MBTN_L_Y, MBTN_CAP_W, MBTN_H);
        menuBtnRight = new TextureRegion(atlas, MBTN_R_X, MBTN_R_Y, MBTN_CAP_W, MBTN_H);

        logoTex = new Texture(Gdx.files.internal("assets/textures/logo_yugg_lord.png"));
        logoTex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        logo = new TextureRegion(logoTex);
    }

    // --- Pixel raster helpers (ARGB) ---

    private static int opaque(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    private void px(int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < ATLAS_W && y < ATLAS_H) {
            buf.setRGB(x, y, opaque(rgb));
        }
    }

    private void fillRect(int x, int y, int w, int h, int argb) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                if (i >= 0 && j >= 0 && i < ATLAS_W && j < ATLAS_H) {
                    buf.setRGB(i, j, argb);
                }
            }
        }
    }

    private void solidRect(int x, int y, int w, int h, int rgb) {
        fillRect(x, y, w, h, opaque(rgb));
    }

    private static int hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0x7fffffff;
    }

    private void bakeStoneTile() {
        int[] tones = {0x191e26, 0x1c222b, 0x1d232c, 0x202731, 0x1a2028, 0x222933};
        // 2x2 chunky pixel mottling for authentic 16-bit carved slate feel
        for (int y = 0; y < STONE_S; y += 2) {
            for (int x = 0; x < STONE_S; x += 2) {
                int r = hash(x + 11, y + 29);
                int col = tones[r % tones.length];
                // Subtle seam-safe variation
                int roll = (r >>> 8) & 255;
                if (roll < 16) col = 0x262e3a;
                else if (roll > 240) col = 0x161b22;
                solidRect(STONE_X + x, STONE_Y + y, 2, 2, col);
            }
        }
        // Single-pixel subtle grain overlay
        for (int y = 0; y < STONE_S; y++) {
            for (int x = 0; x < STONE_S; x++) {
                int r = hash(x * 7 + 3, y * 13 + 5) & 255;
                if (r < 12) px(STONE_X + x, STONE_Y + y, 0x272f3b);
                else if (r > 246) px(STONE_X + x, STONE_Y + y, 0x151a21);
            }
        }
        // Subtle hairline stone cracks with 1px lit bevel lip underneath
        int[][] cracks = {
            {6, 10, 7, 10, 8, 11, 9, 11, 10, 12, 11, 13, 12, 13, 13, 12, 14, 12},
            {10, 12, 10, 13, 9, 14, 9, 15, 8, 16},
            {34, 24, 35, 24, 36, 25, 37, 25, 38, 26, 39, 26, 40, 25, 41, 25, 42, 24},
            {44, 48, 45, 48, 46, 47, 47, 47, 48, 48, 49, 49, 50, 49, 51, 50, 52, 50, 53, 51},
            {18, 44, 19, 45, 20, 45, 21, 46, 22, 46, 23, 47}
        };
        for (int[] c : cracks) {
            for (int i = 0; i < c.length; i += 2) {
                int cx = c[i] & 63, cy = c[i + 1] & 63;
                px(STONE_X + cx, STONE_Y + cy, 0x12161d);
                if (cy + 1 < STONE_S) px(STONE_X + cx, STONE_Y + cy + 1, 0x28303c);
            }
        }
    }

    private void bakeSingleCorner(int ox, int oy, boolean flipX, boolean flipY) {
        int[] pattern = new int[CORNER_S * CORNER_S];
        // Helper writes in top-left local coords (lx, ly)
        java.util.function.BiConsumer<int[], Integer> set = (pt, col) -> {
            int lx = pt[0], ly = pt[1];
            if (lx >= 0 && ly >= 0 && lx < CORNER_S && ly < CORNER_S) {
                pattern[ly * CORNER_S + lx] = opaque(col);
            }
        };
        // L-shaped frame extensions along top and left edges
        for (int i = 0; i < CORNER_S; i++) {
            set.accept(new int[]{i, 0}, BRONZE_OUTLINE);
            set.accept(new int[]{i, 1}, BRONZE_LIGHT);
            set.accept(new int[]{i, 2}, BRONZE_MID);
            set.accept(new int[]{i, 3}, BRONZE_SHADOW);
            set.accept(new int[]{i, 4}, BRONZE_DARK);
            set.accept(new int[]{i, 5}, BRONZE_MID);
            set.accept(new int[]{i, 6}, BRONZE_OUTLINE);
            set.accept(new int[]{i, 7}, STONE_DEEPEST);

            set.accept(new int[]{0, i}, BRONZE_OUTLINE);
            set.accept(new int[]{1, i}, BRONZE_LIGHT);
            set.accept(new int[]{2, i}, BRONZE_MID);
            set.accept(new int[]{3, i}, BRONZE_SHADOW);
            set.accept(new int[]{4, i}, BRONZE_DARK);
            set.accept(new int[]{5, i}, BRONZE_MID);
            set.accept(new int[]{6, i}, BRONZE_OUTLINE);
            set.accept(new int[]{7, i}, STONE_DEEPEST);
        }
        // Subtle stud dots on edge arms
        set.accept(new int[]{14, 3}, BRONZE_GOLD);
        set.accept(new int[]{3, 14}, BRONZE_GOLD);
        set.accept(new int[]{15, 3}, BRONZE_LIGHT);
        set.accept(new int[]{3, 15}, BRONZE_LIGHT);

        // Ornate 12x12 corner medallion plate
        for (int ly = 0; ly < 12; ly++) {
            for (int lx = 0; lx < 12; lx++) {
                if (lx == 0 && ly == 0) { pattern[ly * CORNER_S + lx] = 0; continue; }
                int col;
                if (lx == 0 || ly == 0 || lx == 11 || ly == 11) {
                    col = BRONZE_OUTLINE;
                } else if (lx == 1 || ly == 1) {
                    col = BRONZE_GOLD;
                } else if (lx == 10 || ly == 10) {
                    col = BRONZE_SHADOW;
                } else if (lx == 2 || ly == 2) {
                    col = BRONZE_LIGHT;
                } else if (lx == 9 || ly == 9) {
                    col = BRONZE_DARK;
                } else if (lx == 3 || ly == 3 || lx == 8 || ly == 8) {
                    col = BRONZE_SHADOW;
                } else {
                    col = STONE_DEEPEST;
                }
                set.accept(new int[]{lx, ly}, col);
            }
        }
        // Chamfer outer corner pixel cleanly
        set.accept(new int[]{1, 0}, BRONZE_OUTLINE);
        set.accept(new int[]{0, 1}, BRONZE_OUTLINE);
        set.accept(new int[]{1, 1}, BRONZE_OUTLINE);
        set.accept(new int[]{2, 1}, BRONZE_GOLD);
        set.accept(new int[]{1, 2}, BRONZE_GOLD);

        // Gleaming 3x3 diamond rivet at center of medallion (5..6, 5..6)
        set.accept(new int[]{5, 4}, BRONZE_GOLD);
        set.accept(new int[]{6, 4}, BRONZE_LIGHT);
        set.accept(new int[]{4, 5}, BRONZE_GOLD);
        set.accept(new int[]{5, 5}, 0xfff0be);
        set.accept(new int[]{6, 5}, BRONZE_GOLD);
        set.accept(new int[]{7, 5}, BRONZE_MID);
        set.accept(new int[]{4, 6}, BRONZE_LIGHT);
        set.accept(new int[]{5, 6}, BRONZE_GOLD);
        set.accept(new int[]{6, 6}, BRONZE_MID);
        set.accept(new int[]{7, 6}, BRONZE_DARK);
        set.accept(new int[]{5, 7}, BRONZE_LIGHT);
        set.accept(new int[]{6, 7}, BRONZE_SHADOW);

        // Copy with orientation flip
        for (int ly = 0; ly < CORNER_S; ly++) {
            for (int lx = 0; lx < CORNER_S; lx++) {
                int argb = pattern[ly * CORNER_S + lx];
                if (argb == 0) continue;
                int dx = flipX ? (CORNER_S - 1 - lx) : lx;
                int dy = flipY ? (CORNER_S - 1 - ly) : ly;
                buf.setRGB(ox + dx, oy + dy, argb);
            }
        }
    }

    private void bakeCorners() {
        bakeSingleCorner(CTL_X, CTL_Y, false, false);
        bakeSingleCorner(CTR_X, CTR_Y, true, false);
        bakeSingleCorner(CBL_X, CBL_Y, false, true);
        bakeSingleCorner(CBR_X, CBR_Y, true, true);
    }

    private void bakeEdges() {
        // Horizontal top edge (32x8): top=outer, bottom=inner
        int[] topRows = {
            BRONZE_OUTLINE, BRONZE_LIGHT, BRONZE_MID, BRONZE_SHADOW,
            BRONZE_DARK, BRONZE_MID, BRONZE_OUTLINE, STONE_DEEPEST
        };
        int[] botRows = {
            STONE_DEEPEST, BRONZE_OUTLINE, BRONZE_MID, BRONZE_DARK,
            BRONZE_SHADOW, BRONZE_MID, BRONZE_SHADOW, BRONZE_OUTLINE
        };
        for (int x = 0; x < E_LEN; x++) {
            boolean stud = (x % 8 == 3 || x % 8 == 4);
            for (int r = 0; r < E_THICK; r++) {
                int tc = topRows[r];
                int bc = botRows[r];
                if (r == 3 && stud) tc = (x % 8 == 3) ? BRONZE_GOLD : BRONZE_LIGHT;
                if (r == 4 && stud) bc = (x % 8 == 3) ? BRONZE_LIGHT : BRONZE_DARK;
                if (r == 1 && (x % 8 == 0)) tc = BRONZE_GOLD;
                px(ETOP_X + x, ETOP_Y + r, tc);
                px(EBOT_X + x, EBOT_Y + r, bc);
            }
        }
        // Vertical left & right edges (8x32)
        for (int y = 0; y < E_LEN; y++) {
            boolean stud = (y % 8 == 3 || y % 8 == 4);
            for (int c = 0; c < E_THICK; c++) {
                int lc = topRows[c];
                int rc = botRows[c];
                if (c == 3 && stud) lc = (y % 8 == 3) ? BRONZE_GOLD : BRONZE_LIGHT;
                if (c == 4 && stud) rc = (y % 8 == 3) ? BRONZE_LIGHT : BRONZE_DARK;
                if (c == 1 && (y % 8 == 0)) lc = BRONZE_GOLD;
                px(ELEFT_X + c, ELEFT_Y + y, lc);
                px(ERIGHT_X + c, ERIGHT_Y + y, rc);
            }
        }
    }

    private void bakeFrieze() {
        // 24x24 repeatable engraved geometric bronze frieze (< ◇ > chevron band)
        for (int y = 0; y < FRIEZE_S; y++) {
            for (int x = 0; x < FRIEZE_S; x++) {
                int col;
                if (y == 0 || y == FRIEZE_S - 1) col = BRONZE_OUTLINE;
                else if (y == 1) col = BRONZE_LIGHT;
                else if (y == 2) col = BRONZE_SHADOW;
                else if (y == FRIEZE_S - 2) col = BRONZE_DARK;
                else if (y == FRIEZE_S - 3) col = BRONZE_SHADOW;
                else col = 0x26211c;
                px(FRIEZE_X + x, FRIEZE_Y + y, col);
            }
        }
        // Subtle repeating diamond-chevron relief inside y=4..19
        int midY = 12;
        for (int x = 0; x < FRIEZE_S; x++) {
            // Outer diamond centered at x=12, y=12
            int dx = Math.abs(x - 12);
            for (int y = 4; y < FRIEZE_S - 4; y++) {
                int dy = Math.abs(y - midY);
                int man = dx + dy;
                if (man == 6 || man == 7) {
                    px(FRIEZE_X + x, FRIEZE_Y + y, (y < midY) ? BRONZE_MID : BRONZE_DARK);
                } else if (man == 5) {
                    px(FRIEZE_X + x, FRIEZE_Y + y, BRONZE_OUTLINE);
                } else if (man <= 2) {
                    px(FRIEZE_X + x, FRIEZE_Y + y, man == 0 ? BRONZE_GOLD : BRONZE_LIGHT);
                }
                // Side interlocking chevron tips at x=0..4 and x=20..23
                int sdx = Math.min(x, FRIEZE_S - x);
                int sman = sdx + dy;
                if (sman == 6 || sman == 7) {
                    px(FRIEZE_X + x, FRIEZE_Y + y, (y < midY) ? BRONZE_MID : BRONZE_DARK);
                } else if (sman == 0 || sman == 1) {
                    px(FRIEZE_X + x, FRIEZE_Y + y, BRONZE_LIGHT);
                }
            }
        }
    }

    private void bakeBolgeCrest() {
        // 140x42 pointed-wing bronze crest banner for "Bölge N"
        int cy = CREST_H / 2;
        for (int y = 0; y < CREST_H; y++) {
            int dy = Math.abs(y - cy);
            // Pointed diamond wing silhouette on left/right ends
            int minX = (dy <= 16) ? Math.max(0, dy - 1) : (dy - 1);
            int maxX = CREST_W - 1 - minX;
            if (dy > 18) {
                minX = 24;
                maxX = CREST_W - 1 - 24;
            }
            for (int x = minX; x <= maxX; x++) {
                boolean onWing = (x < 24 || x > CREST_W - 25);
                boolean isOuter = (x == minX || x == maxX || y == 0 || y == CREST_H - 1
                        || (dy == 19 && onWing) || (Math.abs(y - cy) == 18 && x < 24 && x == minX));
                int col;
                if (isOuter || y == 1 || y == CREST_H - 2) {
                    col = (y == 1 && !onWing) ? BRONZE_LIGHT : BRONZE_OUTLINE;
                } else if (onWing) {
                    int distFromTip = Math.min(x - minX, maxX - x);
                    int bevel = Math.abs(dy - 15);
                    if (distFromTip <= 2) col = BRONZE_MID;
                    else if (distFromTip <= 4) col = BRONZE_SHADOW;
                    else if (dy == 0 || dy == 1 || (distFromTip + dy) % 8 == 0) col = BRONZE_MID;
                    else if (bevel == 0) col = BRONZE_LIGHT;
                    else col = 0x2f251c;
                } else {
                    // Inner chamfered hexagonal obsidian plaque
                    if (y == 2 || y == 3) col = (y == 2) ? BRONZE_GOLD : BRONZE_MID;
                    else if (y == CREST_H - 3 || y == CREST_H - 4) col = (y == CREST_H - 3) ? BRONZE_SHADOW : BRONZE_DARK;
                    else if (y == 4 || y == CREST_H - 5) col = BRONZE_OUTLINE;
                    else if (x == 24 || x == CREST_W - 25) col = BRONZE_LIGHT;
                    else if (x == 25 || x == CREST_W - 26) col = BRONZE_SHADOW;
                    else {
                        int h = hash(x, y) & 3;
                        col = (h == 0) ? 0x212731 : (h == 1 ? 0x1a2028 : 0x1e242e);
                    }
                }
                px(CREST_X + x, CREST_Y + y, col);
            }
        }
        // Bright bronze chevrons & diamond studs on left and right wings
        int[] tipCenters = {11, CREST_W - 12};
        for (int tx : tipCenters) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    if (Math.abs(dx) + Math.abs(dy) <= 2) {
                        int c = (dx == 0 && dy == 0) ? 0xfff0be : (dy < 0 ? BRONZE_GOLD : BRONZE_LIGHT);
                        px(CREST_X + tx + dx, CREST_Y + cy + dy, c);
                    } else if (Math.abs(dx) + Math.abs(dy) == 3) {
                        px(CREST_X + tx + dx, CREST_Y + cy + dy, BRONZE_OUTLINE);
                    }
                }
            }
        }
        // Top/bottom inner border bevels clean
        for (int x = 22; x < CREST_W - 22; x++) {
            px(CREST_X + x, CREST_Y + 0, BRONZE_OUTLINE);
            px(CREST_X + x, CREST_Y + 1, BRONZE_LIGHT);
            px(CREST_X + x, CREST_Y + 2, BRONZE_GOLD);
            px(CREST_X + x, CREST_Y + 3, BRONZE_SHADOW);
            px(CREST_X + x, CREST_Y + CREST_H - 1, BRONZE_OUTLINE);
            px(CREST_X + x, CREST_Y + CREST_H - 2, BRONZE_SHADOW);
            px(CREST_X + x, CREST_Y + CREST_H - 3, BRONZE_MID);
            px(CREST_X + x, CREST_Y + CREST_H - 4, BRONZE_OUTLINE);
        }
    }

    private void bakeDockWing(int ox, int oy, boolean mirrorRight) {
        // 30x54 angled trapezoidal bronze-and-obsidian side buttress sloping outward downward
        for (int y = 0; y < DWING_H; y++) {
            int startLx = Math.max(0, DWING_W - 8 - (y * 22) / (DWING_H - 1));
            for (int lx = startLx; lx < DWING_W; lx++) {
                int distEdge = lx - startLx;
                int col;
                if (distEdge == 0 || y == 0) col = BRONZE_OUTLINE;
                else if (distEdge == 1 || y == 1) col = BRONZE_LIGHT;
                else if (distEdge == 2 || y == 2) col = BRONZE_MID;
                else if (distEdge == 3 || distEdge == 4) col = BRONZE_SHADOW;
                else if (distEdge == 5) col = BRONZE_DARK;
                else if (lx >= DWING_W - 2) col = BRONZE_OUTLINE;
                else {
                    // Angled obsidian panel interior with subtle diagonal bronze ribs
                    if ((y - distEdge) % 10 == 0) col = 0x332b22;
                    else if ((y + lx) % 5 == 0) col = 0x1d232c;
                    else col = 0x171c23;
                }
                int dx = mirrorRight ? (DWING_W - 1 - lx) : lx;
                px(ox + dx, oy + y, col);
            }
        }
    }

    private void bakeDockWings() {
        bakeDockWing(DWING_L_X, DWING_L_Y, false);
        bakeDockWing(DWING_R_X, DWING_R_Y, true);
    }

    private void bakeMenuButtonCap(int ox, int oy, boolean mirrorRight) {
        // 26x44 pointed diamond-medallion bronze end-cap matching intro_sprites.png
        int cy = MBTN_H / 2;
        for (int y = 0; y < MBTN_H; y++) {
            int dy = Math.abs(y - cy);
            int minLx = Math.max(0, (dy > 16 ? dy - 16 : 0));
            if (dy <= 16) {
                minLx = Math.max(0, (dy - 4));
                if (dy < 6) minLx = Math.max(0, (6 - (6 - dy)));
                minLx = (dy > 6) ? Math.min(12, dy - 6) : Math.max(0, 6 - dy);
                minLx = Math.max(0, Math.abs(dy - 0) * 12 / cy);
            }
            for (int lx = minLx; lx < MBTN_CAP_W; lx++) {
                int dTip = lx - minLx;
                int col;
                if (lx == minLx || y == 0 || y == MBTN_H - 1) col = BRONZE_OUTLINE;
                else if (y == 1) col = BRONZE_LIGHT;
                else if (y == 2) col = BRONZE_GOLD;
                else if (y == 3 || y == 4) col = BRONZE_SHADOW;
                else if (y == MBTN_H - 2) col = BRONZE_SHADOW;
                else if (y == MBTN_H - 3) col = BRONZE_DARK;
                else if (y == MBTN_H - 4) col = BRONZE_OUTLINE;
                else if (lx < 16) {
                    if (dTip <= 1) col = BRONZE_LIGHT;
                    else if (dTip <= 3) col = BRONZE_MID;
                    else if (dTip <= 5) col = BRONZE_SHADOW;
                    else col = 0x2c2219;
                } else {
                    if (lx == 16) col = BRONZE_OUTLINE;
                    else if (lx == 17) col = BRONZE_MID;
                    else col = (y < 9) ? 0x2b323d : (y > MBTN_H - 9 ? 0x191e26 : STONE_MID);
                }
                int dx = mirrorRight ? (MBTN_CAP_W - 1 - lx) : lx;
                px(ox + dx, oy + y, col);
            }
        }
        // Small gleaming diamond rivet centered inside the bronze cap
        int rx = mirrorRight ? (MBTN_CAP_W - 1 - 10) : 10;
        for (int dy = -3; dy <= 3; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                int m = Math.abs(dx) + Math.abs(dy);
                if (m == 3) px(ox + rx + dx, oy + cy + dy, BRONZE_OUTLINE);
                else if (m == 2) px(ox + rx + dx, oy + cy + dy, BRONZE_MID);
                else if (m == 1) px(ox + rx + dx, oy + cy + dy, BRONZE_GOLD);
                else if (m == 0) px(ox + rx + dx, oy + cy + dy, 0xfff3c8);
            }
        }
    }

    private void bakeMenuButtonCaps() {
        bakeMenuButtonCap(MBTN_L_X, MBTN_L_Y, false);
        bakeMenuButtonCap(MBTN_R_X, MBTN_R_Y, true);
        // Middle repeatable section (32x44)
        for (int x = 0; x < MBTN_MID_W; x++) {
            for (int y = 0; y < MBTN_H; y++) {
                int col;
                if (y == 0 || y == MBTN_H - 1) col = BRONZE_OUTLINE;
                else if (y == 1) col = BRONZE_LIGHT;
                else if (y == 2) col = BRONZE_GOLD;
                else if (y == 3) col = BRONZE_MID;
                else if (y == 4) col = BRONZE_SHADOW;
                else if (y == 5) col = BRONZE_OUTLINE;
                else if (y == MBTN_H - 2) col = BRONZE_SHADOW;
                else if (y == MBTN_H - 3) col = BRONZE_DARK;
                else if (y == MBTN_H - 4) col = BRONZE_MID;
                else if (y == MBTN_H - 5) col = BRONZE_SHADOW;
                else if (y == MBTN_H - 6) col = BRONZE_OUTLINE;
                else if (y == 6) col = STONE_HI;
                else if (y == MBTN_H - 7) col = STONE_DEEPEST;
                else {
                    int h = hash(x + 9, y + 3) & 7;
                    col = (h == 0) ? 0x282f39 : (h == 1 ? 0x1e242d : STONE_MID);
                }
                px(MBTN_M_X + x, MBTN_M_Y + y, col);
            }
        }
    }

    // --- Top-down drawing primitives (screenH - y - h) ---

    private void setCol(SpriteBatch batch, int rgb, float alpha) {
        batch.setColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, alpha);
    }

    private void rect(SpriteBatch batch, int screenH, float x, float y, float w, float h, int rgb, float alpha) {
        if (w <= 0 || h <= 0) return;
        setCol(batch, rgb, alpha);
        batch.draw(white, x, screenH - y - h, w, h);
    }

    private void sub(SpriteBatch batch, int screenH, int srcX, int srcY, int srcW, int srcH,
                     float x, float y, float w, float h, int rgb, float alpha) {
        if (w <= 0 || h <= 0 || srcW <= 0 || srcH <= 0) return;
        setCol(batch, rgb, alpha);
        batch.draw(atlas, x, screenH - y - h, w, h, srcX, srcY, srcW, srcH, false, false);
    }

    private void frame1px(SpriteBatch batch, int screenH, int x, int y, int w, int h, int rgb, float alpha) {
        rect(batch, screenH, x, y, w, 1, rgb, alpha);
        rect(batch, screenH, x, y + h - 1, w, 1, rgb, alpha);
        rect(batch, screenH, x, y, 1, h, rgb, alpha);
        rect(batch, screenH, x + w - 1, y, 1, h, rgb, alpha);
    }

    void drawTiledStone(SpriteBatch batch, int screenH, int x, int y, int w, int h, int tintRgb, float alpha) {
        for (int ty = 0; ty < h; ty += STONE_S) {
            int dh = Math.min(STONE_S, h - ty);
            for (int tx = 0; tx < w; tx += STONE_S) {
                int dw = Math.min(STONE_S, w - tx);
                sub(batch, screenH, STONE_X, STONE_Y, dw, dh, x + tx, y + ty, dw, dh, tintRgb, alpha);
            }
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    private void drawEdges(SpriteBatch batch, int screenH, int x, int y, int w, int h) {
        int hStart = x + CORNER_S, hEnd = x + w - CORNER_S;
        for (int cx = hStart; cx < hEnd; cx += E_LEN) {
            int dw = Math.min(E_LEN, hEnd - cx);
            sub(batch, screenH, ETOP_X, ETOP_Y, dw, E_THICK, cx, y, dw, E_THICK, 0xffffff, 1f);
            sub(batch, screenH, EBOT_X, EBOT_Y, dw, E_THICK, cx, y + h - E_THICK, dw, E_THICK, 0xffffff, 1f);
        }
        int vStart = y + CORNER_S, vEnd = y + h - CORNER_S;
        for (int cy = vStart; cy < vEnd; cy += E_LEN) {
            int dh = Math.min(E_LEN, vEnd - cy);
            sub(batch, screenH, ELEFT_X, ELEFT_Y, E_THICK, dh, x, cy, E_THICK, dh, 0xffffff, 1f);
            sub(batch, screenH, ERIGHT_X, ERIGHT_Y, E_THICK, dh, x + w - E_THICK, cy, E_THICK, dh, 0xffffff, 1f);
        }
    }

    void drawPanel(SpriteBatch batch, int screenH, int x, int y, int w, int h) {
        // Soft drop shadow
        rect(batch, screenH, x + 4, y + 6, w, h, 0x030407, 0.58f);
        // Carved obsidian tiled fill
        drawTiledStone(batch, screenH, x + 4, y + 4, w - 8, h - 8, 0xffffff, 0.985f);
        // Subtle inner bevel shade
        rect(batch, screenH, x + 7, y + 7, w - 14, 2, 0x0b0e13, 0.55f);
        rect(batch, screenH, x + 7, y + 7, 2, h - 14, 0x0b0e13, 0.45f);
        rect(batch, screenH, x + 7, y + h - 9, w - 14, 1, STONE_HI, 0.35f);
        // Antique bronze edges & ornate 4 corner medallions
        drawEdges(batch, screenH, x, y, w, h);
        setCol(batch, 0xffffff, 1f);
        batch.draw(cornerTL, x, screenH - y - CORNER_S, CORNER_S, CORNER_S);
        batch.draw(cornerTR, x + w - CORNER_S, screenH - y - CORNER_S, CORNER_S, CORNER_S);
        batch.draw(cornerBL, x, screenH - (y + h), CORNER_S, CORNER_S);
        batch.draw(cornerBR, x + w - CORNER_S, screenH - (y + h), CORNER_S, CORNER_S);
    }

    void drawPanelGlowFrame(SpriteBatch batch, int screenH, int x, int y, int w, int h, int rgb) {
        frame1px(batch, screenH, x, y, w, h, rgb, 0.95f);
        frame1px(batch, screenH, x + 1, y + 1, w - 2, h - 2, rgb, 0.85f);
        frame1px(batch, screenH, x - 1, y - 1, w + 2, h + 2, rgb, 0.32f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawPanelHeader(SpriteBatch batch, int screenH, int x, int y, int w, String title, Art art) {
        int bandY = y + 10, bandH = 38;
        int innerX = x + 10, innerW = w - 20;
        // Engraved repeating bronze frieze spanning the full header width
        for (int cx = 0; cx < innerW; cx += FRIEZE_S) {
            int dw = Math.min(FRIEZE_S, innerW - cx);
            sub(batch, screenH, FRIEZE_X, FRIEZE_Y, dw, FRIEZE_S,
                    innerX + cx, bandY + (bandH - FRIEZE_S) / 2f, dw, FRIEZE_S, 0xffffff, 1f);
        }
        // Dark obsidian top/bottom rail trim around frieze
        rect(batch, screenH, innerX, bandY + 4, innerW, 2, BRONZE_OUTLINE, 1f);
        rect(batch, screenH, innerX, bandY + 6, innerW, 1, BRONZE_MID, 0.9f);
        rect(batch, screenH, innerX, bandY + bandH - 7, innerW, 1, BRONZE_SHADOW, 0.9f);
        rect(batch, screenH, innerX, bandY + bandH - 6, innerW, 2, BRONZE_OUTLINE, 1f);

        // Measure title to size the centered chamfered obsidian cartouche
        int tw = 0;
        for (int i = 0; i < title.length(); i++) {
            tw += art.advances[Art.HEADER][title.charAt(i)];
        }
        int capW = Math.min(innerW - 24, Math.max(136, tw + 48));
        int capX = x + (w - capW) / 2;
        int capY = bandY + 1;
        int capH = bandH - 2;

        // Shadow & double bronze beveled cartouche
        rect(batch, screenH, capX + 2, capY + 3, capW, capH, 0x050608, 0.72f);
        rect(batch, screenH, capX, capY, capW, capH, BRONZE_OUTLINE, 1f);
        rect(batch, screenH, capX + 1, capY + 1, capW - 2, capH - 2, BRONZE_MID, 1f);
        rect(batch, screenH, capX + 1, capY + 1, capW - 2, 1, BRONZE_GOLD, 1f);
        rect(batch, screenH, capX + 1, capY + capH - 2, capW - 2, 1, BRONZE_SHADOW, 1f);
        rect(batch, screenH, capX + 3, capY + 3, capW - 6, capH - 6, BRONZE_OUTLINE, 1f);
        drawTiledStone(batch, screenH, capX + 4, capY + 4, capW - 8, capH - 8, 0xe8e4dc, 1f);
        rect(batch, screenH, capX + 4, capY + 4, capW - 8, 1, STONE_HI, 0.55f);

        // Corner diamond studs on cartouche
        rect(batch, screenH, capX + 6, capY + 6, 2, 2, BRONZE_GOLD, 1f);
        rect(batch, screenH, capX + capW - 8, capY + 6, 2, 2, BRONZE_GOLD, 1f);
        rect(batch, screenH, capX + 6, capY + capH - 8, 2, 2, BRONZE_MID, 1f);
        rect(batch, screenH, capX + capW - 8, capY + capH - 8, 2, 2, BRONZE_MID, 1f);

        // Title with 1px dark drop shadow
        int textX = x + (w - tw) / 2;
        int textY = capY + (capH - 26) / 2 - 2;
        for (int i = 0; i < title.length(); i++) {
            char c = title.charAt(i);
            TextureRegion g = art.glyphs[Art.HEADER][c];
            if (g != null) {
                setCol(batch, 0x07080a, 0.9f);
                batch.draw(g, textX - 1, screenH - (textY + 1) - g.getRegionHeight(), g.getRegionWidth(), g.getRegionHeight());
            }
            textX += art.advances[Art.HEADER][c];
        }
        textX = x + (w - tw) / 2;
        for (int i = 0; i < title.length(); i++) {
            char c = title.charAt(i);
            TextureRegion g = art.glyphs[Art.HEADER][c];
            if (g != null) {
                setCol(batch, Playfield.GOLD, 1f);
                batch.draw(g, textX - 2, screenH - textY - g.getRegionHeight(), g.getRegionWidth(), g.getRegionHeight());
            }
            textX += art.advances[Art.HEADER][c];
        }

        // Carved horizontal divider below header
        drawDivider(batch, screenH, x + 16, y + 53, w - 32);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawTopBar(SpriteBatch batch, int screenH, int w, int barH) {
        drawTiledStone(batch, screenH, 0, 0, w, barH, 0xffffff, 0.99f);
        rect(batch, screenH, 0, 0, w, 1, STONE_HI, 0.5f);
        // Bottom antique bronze molding
        rect(batch, screenH, 0, barH - 4, w, 1, BRONZE_LIGHT, 0.95f);
        rect(batch, screenH, 0, barH - 3, w, 1, BRONZE_MID, 1f);
        rect(batch, screenH, 0, barH - 2, w, 1, BRONZE_SHADOW, 1f);
        rect(batch, screenH, 0, barH - 1, w, 1, BRONZE_OUTLINE, 1f);
        // Subtle drop shadow cast onto world map
        rect(batch, screenH, 0, barH, w, 4, 0x030407, 0.36f);
        rect(batch, screenH, 0, barH + 4, w, 3, 0x030407, 0.14f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawInsetSlot(SpriteBatch batch, int screenH, int x, int y, int w, int h) {
        rect(batch, screenH, x, y, w, h, 0x151920, 0.94f);
        rect(batch, screenH, x + 1, y + 1, w - 2, 1, 0x0b0e13, 0.85f);
        rect(batch, screenH, x + 1, y + 1, 1, h - 2, 0x0b0e13, 0.65f);
        frame1px(batch, screenH, x, y, w, h, 0x4b4238, 0.9f);
        rect(batch, screenH, x + 1, y + h - 2, w - 2, 1, STONE_HI, 0.25f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawCounterWell(SpriteBatch batch, int screenH, int x, int y, int w, int h) {
        rect(batch, screenH, x, y, w, h, STONE_DEEPEST, 0.98f);
        rect(batch, screenH, x + 1, y + 1, w - 2, 2, 0x080a0e, 0.85f);
        rect(batch, screenH, x + 1, y + 1, 1, h - 2, 0x080a0e, 0.7f);
        frame1px(batch, screenH, x, y, w, h, 0x62503a, 1f);
        rect(batch, screenH, x + 1, y + h - 2, w - 2, 1, 0x2d3540, 0.5f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawDivider(SpriteBatch batch, int screenH, int x, int y, int w) {
        rect(batch, screenH, x, y, w, 1, BRONZE_OUTLINE, 0.95f);
        rect(batch, screenH, x, y + 1, w, 1, 0x5c462e, 0.8f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawPortraitFrame(SpriteBatch batch, int screenH, int x, int y, int size, TextureRegion portrait) {
        rect(batch, screenH, x + 2, y + 3, size, size, 0x040508, 0.65f);
        rect(batch, screenH, x - 4, y - 4, size + 8, size + 8, BRONZE_OUTLINE, 1f);
        rect(batch, screenH, x - 3, y - 3, size + 6, size + 6, BRONZE_MID, 1f);
        rect(batch, screenH, x - 3, y - 3, size + 6, 1, BRONZE_GOLD, 1f);
        rect(batch, screenH, x - 3, y + size + 2, size + 6, 1, BRONZE_SHADOW, 1f);
        rect(batch, screenH, x - 1, y - 1, size + 2, size + 2, BRONZE_OUTLINE, 1f);
        batch.setColor(1f, 1f, 1f, 1f);
        batch.draw(portrait, x, screenH - y - size, size, size);
        // Tiny antique gold corner rivets
        rect(batch, screenH, x - 3, y - 3, 3, 3, BRONZE_GOLD, 1f);
        rect(batch, screenH, x + size, y - 3, 3, 3, BRONZE_GOLD, 1f);
        rect(batch, screenH, x - 3, y + size, 3, 3, BRONZE_LIGHT, 1f);
        rect(batch, screenH, x + size, y + size, 3, 3, BRONZE_MID, 1f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawBar(SpriteBatch batch, int screenH, int x, int y, int w, int barH, int value, int max, int fillRgb) {
        rect(batch, screenH, x, y, w, barH, STONE_DEEPEST, 1f);
        frame1px(batch, screenH, x, y, w, barH, 0x624d36, 1f);
        int innerW = Math.max(0, w - 2);
        int innerH = Math.max(1, barH - 2);
        int fw = (int) ((long) innerW * Math.max(0, Math.min(value, max)) / Math.max(1, max));
        if (fw > 0) {
            rect(batch, screenH, x + 1, y + 1, fw, innerH, fillRgb, 1f);
            // Bright top bevel highlight + dark bottom shade
            int hi = brighten(fillRgb, 1.24f);
            int lo = darken(fillRgb, 0.72f);
            rect(batch, screenH, x + 1, y + 1, fw, Math.max(1, innerH / 3), hi, 0.9f);
            rect(batch, screenH, x + 1, y + barH - 2, fw, 1, lo, 0.95f);
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawButton(SpriteBatch batch, int screenH, int x, int y, int w, int h,
                    boolean hover, boolean active, int accentRgb) {
        boolean isMuted = (accentRgb == Playfield.MUTED);
        boolean isRed = (accentRgb == Playfield.RED);
        boolean isMint = (accentRgb == Playfield.MINT);
        boolean isRitual = (accentRgb == Playfield.RITUAL);

        int outerBorder = BRONZE_OUTLINE;
        int rimTop, rimMid, rimBot, fillBase, innerHi;

        if (hover || active) {
            rimTop = 0xfff0c2;
            rimMid = BRONZE_GOLD;
            rimBot = BRONZE_MID;
            fillBase = isRed ? 0x3b2421 : (isMint ? 0x20352d : (isRitual ? 0x32243f : 0x33302b));
            innerHi = 0x5c5347;
        } else if (isMuted) {
            rimTop = 0x5b6068;
            rimMid = 0x42464d;
            rimBot = 0x2c2f36;
            fillBase = 0x191d23;
            innerHi = 0x2b3038;
        } else {
            rimTop = BRONZE_LIGHT;
            rimMid = isRed ? 0x8a5244 : (isMint ? 0x5f7a62 : (isRitual ? 0x7b5c8a : BRONZE_MID));
            rimBot = BRONZE_SHADOW;
            fillBase = isRed ? 0x2d1f1e : (isMint ? 0x1d2825 : (isRitual ? 0x261f30 : STONE_MID));
            innerHi = STONE_HI;
        }

        // Shadow & outer outline
        rect(batch, screenH, x + 1, y + 2, w, h, 0x050608, 0.55f);
        rect(batch, screenH, x, y, w, h, outerBorder, 1f);
        // Bronze double bevel border
        rect(batch, screenH, x + 1, y + 1, w - 2, h - 2, rimMid, 1f);
        rect(batch, screenH, x + 1, y + 1, w - 2, 1, rimTop, 1f);
        rect(batch, screenH, x + 1, y + h - 2, w - 2, 1, rimBot, 1f);
        // Inner carved obsidian face
        rect(batch, screenH, x + 3, y + 3, w - 6, h - 6, outerBorder, 1f);
        drawTiledStone(batch, screenH, x + 4, y + 4, w - 8, h - 8, 0xd8d8d8, 0.96f);
        rect(batch, screenH, x + 4, y + 4, w - 8, h - 8, fillBase, 0.68f);
        rect(batch, screenH, x + 4, y + 4, w - 8, 1, innerHi, 0.55f);
        rect(batch, screenH, x + 4, y + h - 5, w - 8, 1, 0x0f1217, 0.7f);

        // Corner micro-rivets on buttons wide/tall enough
        if (w >= 48 && h >= 24) {
            int rivet = (hover || active) ? 0xfff0be : (isMuted ? 0x626770 : BRONZE_LIGHT);
            rect(batch, screenH, x + 2, y + 2, 1, 1, rivet, 1f);
            rect(batch, screenH, x + w - 3, y + 2, 1, 1, rivet, 1f);
            rect(batch, screenH, x + 2, y + h - 3, 1, 1, rivet, 1f);
            rect(batch, screenH, x + w - 3, y + h - 3, 1, 1, rivet, 1f);
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawMenuButton(SpriteBatch batch, int screenH, int x, int y, int w, int h, boolean hover) {
        drawMenuButton(batch, screenH, x, y, w, h, hover, 1f);
    }

    void drawMenuButton(SpriteBatch batch, int screenH, int x, int y, int w, int h, boolean hover, float alpha) {
        rect(batch, screenH, x + 12, y + h - 2, w - 24, 5, 0x040508, 0.58f * alpha);
        int tint = hover ? 0xffffff : 0xebe3d5;
        setCol(batch, tint, alpha);
        batch.draw(menuBtnLeft, x, screenH - y - h, MBTN_CAP_W, h);
        batch.draw(menuBtnRight, x + w - MBTN_CAP_W, screenH - y - h, MBTN_CAP_W, h);
        int midStart = x + MBTN_CAP_W;
        int midEnd = x + w - MBTN_CAP_W;
        for (int cx = midStart; cx < midEnd; cx += MBTN_MID_W) {
            int dw = Math.min(MBTN_MID_W, midEnd - cx);
            sub(batch, screenH, MBTN_M_X, MBTN_M_Y, dw, MBTN_H, cx, y, dw, h, tint, alpha);
        }
        if (hover) {
            frame1px(batch, screenH, x + 16, y + 4, w - 32, h - 8, BRONZE_GOLD, 0.95f);
            frame1px(batch, screenH, x + 17, y + 5, w - 34, h - 10, 0xfff0c2, 0.45f);
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    void drawBolgeCrest(SpriteBatch batch, int screenH, int x, int y) {
        setCol(batch, 0xffffff, 1f);
        batch.draw(bolgeCrest, x, screenH - y - CREST_H, CREST_W, CREST_H);
    }

    void drawBottomDock(SpriteBatch batch, int screenH, int x, int y, int w, int h) {
        // Sloped bronze-and-obsidian side buttress wings
        setCol(batch, 0xffffff, 1f);
        batch.draw(dockWingLeft, x - DWING_W + 4, screenH - y - h, DWING_W, h);
        batch.draw(dockWingRight, x + w - 4, screenH - y - h, DWING_W, h);

        // Main tiled carved obsidian body
        drawTiledStone(batch, screenH, x + 4, y + 4, w - 8, h - 4, 0xffffff, 0.99f);
        // Subtle inner top bevel
        rect(batch, screenH, x + 6, y + 8, w - 12, 2, 0x0b0e13, 0.5f);

        // Ornate bronze top border & left/right vertical trims
        int hStart = x + CORNER_S, hEnd = x + w - CORNER_S;
        for (int cx = hStart; cx < hEnd; cx += E_LEN) {
            int dw = Math.min(E_LEN, hEnd - cx);
            sub(batch, screenH, ETOP_X, ETOP_Y, dw, E_THICK, cx, y, dw, E_THICK, 0xffffff, 1f);
        }
        for (int cy = y + CORNER_S; cy < y + h; cy += E_LEN) {
            int dh = Math.min(E_LEN, y + h - cy);
            sub(batch, screenH, ELEFT_X, ELEFT_Y, E_THICK, dh, x, cy, E_THICK, dh, 0xffffff, 1f);
            sub(batch, screenH, ERIGHT_X, ERIGHT_Y, E_THICK, dh, x + w - E_THICK, cy, E_THICK, dh, 0xffffff, 1f);
        }
        // Bottom grounding outline
        rect(batch, screenH, x - DWING_W + 4, y + h - 1, w + DWING_W * 2 - 8, 1, BRONZE_OUTLINE, 1f);
        // Ornate top-left and top-right bronze corner medallions
        setCol(batch, 0xffffff, 1f);
        batch.draw(cornerTL, x, screenH - y - CORNER_S, CORNER_S, CORNER_S);
        batch.draw(cornerTR, x + w - CORNER_S, screenH - y - CORNER_S, CORNER_S, CORNER_S);
    }

    void drawTag(SpriteBatch batch, int screenH, int x, int y, int w, int h, int borderRgb) {
        rect(batch, screenH, x + 1, y + 2, w, h, 0x040508, 0.55f);
        rect(batch, screenH, x, y, w, h, 0x151921, 0.94f);
        frame1px(batch, screenH, x, y, w, h, borderRgb, 0.95f);
        rect(batch, screenH, x + 1, y + 1, w - 2, 1, 0x3b352c, 0.55f);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    private static int brighten(int rgb, float f) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 255) * f));
        int g = Math.min(255, Math.round(((rgb >> 8) & 255) * f));
        int b = Math.min(255, Math.round((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    private static int darken(int rgb, float f) {
        int r = Math.max(0, Math.round(((rgb >> 16) & 255) * f));
        int g = Math.max(0, Math.round(((rgb >> 8) & 255) * f));
        int b = Math.max(0, Math.round((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    void dispose() {
        atlas.dispose();
        logoTex.dispose();
    }
}
