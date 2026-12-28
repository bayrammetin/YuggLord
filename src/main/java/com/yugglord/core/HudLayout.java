package com.yugglord.core;

/**
 * Ekran ölçeği, duyarlı panel yerleşimi ve Küçük Harita koordinat dönüşümleri.
 * LibGDX bağımlılığı içermez; birim testlerinde doğrudan doğrulanabilir.
 */
public final class HudLayout {
    public static final int MIN_VIRTUAL_W = 1120;
    public static final int MIN_VIRTUAL_H = 720;

    public static final int TOP_BAR_H = 58;
    public static final int TOP_RES_X = 344;
    public static final int DOCK_H = 54;

    public static final int MINIMAP_X = 12;
    public static final int MINIMAP_W = 188;
    public static final int MINIMAP_H = 184;
    public static final int MINIMAP_COLLAPSED_H = 30;
    public static final int MINIMAP_PAD_X = 10;
    public static final int MINIMAP_TOP_OFFSET = 28;
    public static final int MINIMAP_MAP_W = 168;
    public static final int MINIMAP_MAP_H = 146;

    public static final int LOG_X = 12;
    public static final int LOG_Y = 66;
    public static final int LOG_W_EXPANDED = 276;
    public static final int LOG_W_COLLAPSED = 188;
    public static final int LOG_H_EXPANDED = 186;
    public static final int LOG_H_COLLAPSED = 30;

    public static final int DEMAND_W = 274;
    public static final int DEMAND_Y = 72;

    private HudLayout() {}

    public static float computeUiScale(int physW, int physH) {
        return computeUiScale(physW, physH, 1f);
    }

    /** @param wanted istenen arayüz ve yazı büyüklüğü; en küçük yerleşim pencereye sığmıyorsa sığan ölçeğe iner */
    public static float computeUiScale(int physW, int physH, float wanted) {
        if (physW <= 0 || physH <= 0) return 1f;
        float ui = Math.min(wanted, Math.min(physW / (float) MIN_VIRTUAL_W, physH / (float) MIN_VIRTUAL_H));
        return ui <= 0f ? 1f : ui;
    }

    public static int virtualWidth(int physW, int physH) {
        return Math.round(physW / computeUiScale(physW, physH));
    }

    public static int virtualHeight(int physW, int physH) {
        return Math.round(physH / computeUiScale(physW, physH));
    }

    public static int topCrestX(int w) {
        return w - 524;
    }

    public static int topResStep(int w, int resCount) {
        if (resCount <= 0) return 70;
        int avail = Math.max(76, topCrestX(w) - TOP_RES_X - 8);
        int maxStep = (avail - 12) / resCount;
        return Math.max(46, Math.min(70, maxStep));
    }

    public static int topResBoxWidth(int w, int resCount) {
        if (resCount <= 0) return 0;
        int avail = Math.max(76, topCrestX(w) - TOP_RES_X - 8);
        int desired = Math.max(76, resCount * topResStep(w, resCount) + 12);
        return Math.min(avail, desired);
    }

    public static int dockWidth(int w) {
        return w < 1220 ? 654 : 736;
    }

    public static int dockButtonWidth(int w) {
        return w < 1220 ? 86 : 96;
    }

    public static int dockButtonStep(int w) {
        return w < 1220 ? 90 : 102;
    }

    public static int dockX(int w) {
        return w / 2 - dockWidth(w) / 2;
    }

    public static int dockY(int h) {
        return h - DOCK_H;
    }

    public static int minimapHeight(boolean collapsed) {
        return collapsed ? MINIMAP_COLLAPSED_H : MINIMAP_H;
    }

    public static int minimapY(int h, boolean collapsed) {
        return h - 12 - minimapHeight(collapsed);
    }

    public static int minimapMapX() {
        return MINIMAP_X + MINIMAP_PAD_X;
    }

    public static int minimapMapY(int h) {
        return minimapY(h, false) + MINIMAP_TOP_OFFSET;
    }

    public static float worldToMinimapX(float wx, int minCx, int maxCx, int minCy, int maxCy, int mapX, int mapW, int mapH) {
        float worldMinX = minCx * 64f;
        float worldW = (maxCx - minCx + 1) * 64f;
        float worldH = (maxCy - minCy + 1) * 64f;
        float scale = Math.min(mapW / worldW, mapH / worldH);
        float offsetX = mapX + (mapW - worldW * scale) * 0.5f;
        return offsetX + (wx - worldMinX) * scale;
    }

    public static float worldToMinimapY(float wy, int minCx, int maxCx, int minCy, int maxCy, int mapY, int mapW, int mapH) {
        float worldMinY = minCy * 64f;
        float worldW = (maxCx - minCx + 1) * 64f;
        float worldH = (maxCy - minCy + 1) * 64f;
        float scale = Math.min(mapW / worldW, mapH / worldH);
        float offsetY = mapY + (mapH - worldH * scale) * 0.5f;
        return offsetY + (wy - worldMinY) * scale;
    }

    public static float minimapScale(int minCx, int maxCx, int minCy, int maxCy, int mapW, int mapH) {
        float worldW = (maxCx - minCx + 1) * 64f;
        float worldH = (maxCy - minCy + 1) * 64f;
        return Math.min(mapW / worldW, mapH / worldH);
    }

    public static float minimapToWorldX(float mx, int minCx, int maxCx, int minCy, int maxCy, int mapX, int mapW, int mapH) {
        float worldMinX = minCx * 64f;
        float worldMaxX = (maxCx + 1) * 64f;
        float worldW = worldMaxX - worldMinX;
        float worldH = (maxCy - minCy + 1) * 64f;
        float scale = Math.min(mapW / worldW, mapH / worldH);
        float offsetX = mapX + (mapW - worldW * scale) * 0.5f;
        float wx = worldMinX + (mx - offsetX) / scale;
        return Math.max(worldMinX, Math.min(worldMaxX, wx));
    }

    public static float minimapToWorldY(float my, int minCx, int maxCx, int minCy, int maxCy, int mapY, int mapW, int mapH) {
        float worldMinY = minCy * 64f;
        float worldMaxY = (maxCy + 1) * 64f;
        float worldW = (maxCx - minCx + 1) * 64f;
        float worldH = worldMaxY - worldMinY;
        float scale = Math.min(mapW / worldW, mapH / worldH);
        float offsetY = mapY + (mapH - worldH * scale) * 0.5f;
        float wy = worldMinY + (my - offsetY) / scale;
        return Math.max(worldMinY, Math.min(worldMaxY, wy));
    }

    public static int logWidth(boolean expanded) {
        return expanded ? LOG_W_EXPANDED : LOG_W_COLLAPSED;
    }

    public static int logHeight(boolean expanded) {
        return expanded ? LOG_H_EXPANDED : LOG_H_COLLAPSED;
    }

    public static int defaultPanelX(int w, int panelW, boolean logExpanded) {
        return clampPanelX(logExpanded ? 296 : 208, w, panelW);
    }

    public static int clampPanelX(int px, int w, int panelW) {
        int max = Math.max(6, w - panelW - 300);
        return Math.clamp(px, 6, max);
    }

    public static int clampPanelY(int py, int h, int panelH) {
        int max = Math.max(64, h - panelH - 62);
        return Math.clamp(py, 64, max);
    }

    public static int demandX(int w) {
        return w - 288;
    }

    public static int demandNormalHeight(int quotaRows, boolean miracle, boolean wrath, boolean structQuota, boolean sacBtn) {
        return 114 + 40 + (miracle ? 36 : 0) + (wrath ? 36 : 0) + quotaRows * 48
                + (structQuota ? 42 : 0) + (sacBtn ? 44 : 0) + 106;
    }

    public static int demandCompactHeight(int quotaRows, boolean miracle, boolean wrath, boolean structQuota, boolean sacBtn) {
        return 92 + 30 + (miracle ? 28 : 0) + (wrath ? 28 : 0) + quotaRows * 34
                + (structQuota ? 30 : 0) + (sacBtn ? 34 : 0) + 76;
    }

    public static int blessingsCardHeight(int rows, boolean compact) {
        if (rows <= 0) return 0;
        int shown = Math.min(rows, 8);
        return compact ? (36 + ((shown + 1) / 2) * 20) : (46 + shown * 24);
    }

    public static boolean useCompactDemand(int h, int quotaRows, boolean miracle, boolean wrath,
                                           boolean structQuota, boolean sacBtn, int blessingRows) {
        return useCompactDemand(h, quotaRows, miracle, wrath, structQuota, sacBtn, blessingRows, 0);
    }

    public static boolean useCompactDemand(int h, int quotaRows, boolean miracle, boolean wrath,
                                           boolean structQuota, boolean sacBtn, int blessingRows, int hintHeight) {
        int normalTotal = demandNormalHeight(quotaRows, miracle, wrath, structQuota, sacBtn) + hintHeight;
        if (blessingRows > 0) {
            normalTotal += 10 + blessingsCardHeight(blessingRows, false);
        }
        return normalTotal > (h - DEMAND_Y - 62);
    }
}
