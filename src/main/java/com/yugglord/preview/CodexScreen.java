package com.yugglord.preview;

import static com.yugglord.core.Lang.t;
import static com.yugglord.preview.Art.*;
import static com.yugglord.preview.Playfield.*;

import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.yugglord.world.Codex;
import com.yugglord.world.TileConstants;
import java.util.ArrayList;
import java.util.List;

/** Ansiklopedi ekranı: üstte bölümler, solda maddeler, sağda seçilen maddenin sayfası. */
final class CodexScreen {
    private static final int ROW = 34, LINE = 20, LIST_W = 236;

    /** Sayfanın genişliğine göre bölünmüş satır. */
    private record Row(String text, boolean header, byte item, int height) {}

    private final MapPreviewApp app;
    private int category, selected, listTop, pageTop;
    private List<Codex.Entry> entries = List.of();
    private final List<Row> rows = new ArrayList<>();
    private int rowsWidth;

    CodexScreen(MapPreviewApp app) {
        this.app = app;
    }

    /** Sayılar oyunun o anki durumundan okunduğu için her açılışta yenilenir; son bakılan madde açık kalır. */
    void show() {
        entries = Codex.entries(app.g, category);
        selected = Math.min(selected, entries.size() - 1);
        rowsWidth = 0;
    }

    void select(int newCategory, int entry) {
        category = newCategory;
        selected = entry;
        listTop = pageTop = 0;
        show();
    }

    /** Fare hangi sütundaysa o kayar. */
    void scroll(float amount) {
        int step = amount > 0 ? 1 : -1;
        if (app.mx < listRight()) listTop += 2 * step;
        else pageTop += 3 * step;
    }

    private int width() { return Math.min(app.w - 60, 1040); }
    private int height() { return Math.min(app.h - 60, 660); }
    private int left() { return app.w / 2 - width() / 2; }
    private int listRight() { return left() + 26 + LIST_W; }

    /** @return kapatılacaksa true */
    boolean draw() {
        int cw = width(), ch = height(), x = left(), y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center(t("menu.ansiklopedi"), app.w / 2, y + 14, HEADER, GOLD);
        boolean close = app.button("×", x + cw - 48, y + 14, 30, 28, RED);
        int tabs = Codex.CATEGORIES.length, tabW = (cw - 48 - (tabs - 1) * 6) / tabs;
        for (int k = 0; k < tabs; k++)
            if (app.button(Codex.CATEGORIES[k], x + 24 + k * (tabW + 6), y + 52, tabW, 30, k == category ? GOLD : TEXT, k == category)) select(k, 0);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 90, cw - 48);
        keys();
        int top = y + 102, bottom = y + ch - 24;
        list(x + 24, top, bottom);
        page(x + 24 + LIST_W + 24, top, x + cw - 28, bottom);
        return close || app.act(Settings.CODEX) && !app.escUsed();
    }

    private void keys() {
        if (app.key(Keys.DOWN) && selected < entries.size() - 1) pick(selected + 1);
        if (app.key(Keys.UP) && selected > 0) pick(selected - 1);
        if (app.key(Keys.RIGHT)) select((category + 1) % Codex.CATEGORIES.length, 0);
        if (app.key(Keys.LEFT)) select((category + Codex.CATEGORIES.length - 1) % Codex.CATEGORIES.length, 0);
        if (app.key(Keys.PAGE_DOWN)) pageTop += 12;
        if (app.key(Keys.PAGE_UP)) pageTop -= 12;
    }

    private void pick(int entry) {
        selected = entry;
        pageTop = 0;
        rowsWidth = 0;
        int shown = (height() - 126) / ROW;
        listTop = Math.clamp(listTop, Math.max(0, entry - shown + 1), entry);
    }

    private void list(int x, int top, int bottom) {
        int shown = (bottom - top) / ROW;
        listTop = Math.clamp(listTop, 0, Math.max(0, entries.size() - shown));
        for (int k = listTop; k < Math.min(entries.size(), listTop + shown); k++) {
            int ry = top + (k - listTop) * ROW;
            boolean active = k == selected, over = app.hover(x, ry, LIST_W - 12, ROW - 4);
            app.skin.drawInsetSlot(app.batch, app.h, x, ry, LIST_W - 12, ROW - 4);
            if (active) app.frame(x, ry, LIST_W - 12, ROW - 4, GOLD);
            Codex.Entry e = entries.get(k);
            app.icon(region(e.icon()), x + 6, ry + 3, 24);
            app.label(app.truncateToWidth(e.title(), SMALL, LIST_W - 58), x + 38, ry + 6, SMALL, active ? GOLD : over ? 0xfff5dc : TEXT);
            if (app.hit(x, ry, LIST_W - 12, ROW - 4)) pick(k);
        }
        thumb(x + LIST_W - 8, top, shown * ROW - 4, listTop, shown, entries.size());
    }

    private void page(int x, int top, int right, int bottom) {
        Codex.Entry e = entries.get(selected);
        app.skin.drawPortraitFrame(app.batch, app.h, x, top, 72, region(e.icon()));
        app.label(e.title(), x + 88, top + 22, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x, top + 84, right - x);
        int width = right - x - 18, y = top + 96;
        if (rowsWidth != width) split(e, width);
        int last = rows.size(), room = bottom - y;
        for (int used = 0; last > 0 && used + rows.get(last - 1).height() <= room; last--) used += rows.get(last - 1).height();
        pageTop = Math.clamp(pageTop, 0, last);
        int shown = 0;
        for (int k = pageTop; k < rows.size(); k++, shown++) {
            Row r = rows.get(k);
            if (y + r.height() > bottom) break;
            if (r.header()) app.label(r.text(), x, y + 10, BODY, GOLD);
            else {
                if (r.item() != TileConstants.RESOURCE_NONE) app.icon(app.art.goods[r.item()], x + 4, y, 22);
                app.label(r.text(), r.item() == TileConstants.RESOURCE_NONE ? x : x + 34, y + 2, SMALL, TEXT);
            }
            y += r.height();
        }
        thumb(right - 6, top + 96, bottom - top - 96, pageTop, shown, rows.size());
    }

    private void split(Codex.Entry e, int width) {
        rows.clear();
        rowsWidth = width;
        for (Codex.Line line : e.lines()) {
            if (line.header()) rows.add(new Row(line.text(), true, line.item(), 36));
            else if (line.item() != TileConstants.RESOURCE_NONE) rows.add(new Row(line.text(), false, line.item(), 26));
            else {
                String[] parts = app.wrapLines(line.text(), width);
                for (int k = 0; k < parts.length; k++) rows.add(new Row(parts[k], false, line.item(), k == parts.length - 1 ? LINE + 6 : LINE));
            }
        }
    }

    /** Kaydırma çubuğu; hepsi sığıyorsa çizilmez. */
    private void thumb(int x, int y, int height, int first, int shown, int total) {
        if (shown >= total) return;
        app.fill(x, y, 4, height, 0x1a2230, 1f);
        app.fill(x, y + height * first / total, 4, Math.max(12, height * shown / total), GOLD, .8f);
    }

    private TextureRegion region(Codex.Icon icon) {
        int k = icon.index();
        return switch (icon.art()) {
            case ALTAR -> app.art.altar;
            case YUGG -> app.art.yuggIcon;
            case LORD -> app.art.lords[k];
            case ITEM -> app.art.goods[k];
            case SITE -> k == com.yugglord.world.Sites.WALL ? app.art.walls[0] : app.art.sites[k];
            case STORE -> app.art.stores[k];
            case MINE -> app.art.mines[k];
            case ANIMAL -> k >= 2 ? app.art.beasts[k - 2][0][0] : k == com.yugglord.world.Fauna.SPECIES_BEETLE ? app.art.beetle[0][0] : app.art.lizard[0][0];
            case SOLDIER -> app.art.soldiers[k][0][1];
            case BEAST -> app.art.monsters[k][0][0];
            case CROP -> app.art.crops[k][2];
            case PATH -> app.art.paths[Art.WALL_LEFT|Art.WALL_RIGHT];
            case RAIL -> app.art.rails[Art.WALL_LEFT|Art.WALL_RIGHT];
        };
    }
}
