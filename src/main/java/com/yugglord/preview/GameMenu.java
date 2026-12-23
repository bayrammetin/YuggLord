package com.yugglord.preview;

import static com.yugglord.preview.Art.*;
import static com.yugglord.preview.Playfield.*;

import com.yugglord.world.DivineDemand;
import com.yugglord.world.SaveSlots;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Oyunun üstünde açılan ekranlar: duraklatma menüsü, kayıt yuvaları ve kaydedilmemiş ilerleme sorusu. */
final class GameMenu {
    static final int CLOSED = 0, PAUSE = 1, SAVE = 2, LOAD = 3, CONFIRM = 4;
    /** Yuva ekranı ana menüden açıldıysa geri dönülecek yer. */
    static final int INTRO = -1;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMMM yyyy  HH:mm", Locale.forLanguageTag("tr"));

    private final MapPreviewApp app;
    private final SaveSlots.Info[] infos = new SaveSlots.Info[SaveSlots.COUNT];
    private int screen = CLOSED, slotsBack, confirmBack;
    private int armed = SaveSlots.NONE;
    private Runnable pending;

    GameMenu(MapPreviewApp app) {
        this.app = app;
    }

    boolean isOpen() {
        return screen != CLOSED;
    }

    void close() {
        screen = CLOSED;
        pending = null;
        armed = SaveSlots.NONE;
    }

    void openPause() {
        close();
        screen = PAUSE;
    }

    void openSave(int back) {
        openSlots(SAVE, back);
    }

    void openLoad(int back) {
        openSlots(LOAD, back);
    }

    private void openSlots(int kind, int back) {
        screen = kind;
        slotsBack = back;
        armed = SaveSlots.NONE;
        for (int i = 0; i < infos.length; i++) infos[i] = app.slots.inspect(i);
    }

    /** Kaydedilmemiş ilerleme yoksa işi hemen yapar; varsa önce sorar. */
    void guard(Runnable action) {
        if (!app.hasUnsavedProgress()) {
            close();
            action.run();
            return;
        }
        // Soru zaten açıkken pencere yeniden kapatılırsa ilk açıldığı ekran unutulmasın
        if (pending == null) confirmBack = screen;
        pending = action;
        screen = CONFIRM;
    }

    private void runPending() {
        Runnable action = pending;
        close();
        action.run();
    }

    private void back() {
        switch (screen) {
            case SAVE, LOAD -> {
                if (slotsBack == INTRO) {
                    close();
                    app.returnToIntroMenu();
                } else {
                    screen = slotsBack;
                }
            }
            case CONFIRM -> {
                pending = null;
                // Yuva ekranı arada değişmiş olabilir; özetler tazelensin
                if (confirmBack == SAVE || confirmBack == LOAD) openSlots(confirmBack, slotsBack);
                else screen = confirmBack;
            }
            default -> close();
        }
    }

    void draw() {
        int shown = screen;
        app.fill(0, 0, app.w, app.h, 0x06080d, .80f);
        switch (screen) {
            case PAUSE -> pause();
            case SAVE, LOAD -> slots();
            case CONFIRM -> confirm();
        }
        if (screen == shown && app.escape()) back();
    }

    private void pause() {
        int cw = 340, ch = 366, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center("Oyun duraklatıldı", app.w / 2, y + 20, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 58, cw - 48);
        int bx = x + 40, bw = cw - 80, by = y + 74;
        if (app.menuButton("Oyuna dön", bx, by, bw, 40)) close();
        else if (app.menuButton("Kaydet", bx, by + 46, bw, 40)) openSave(PAUSE);
        else if (app.menuButton("Kayıt yükle", bx, by + 92, bw, 40)) openLoad(PAUSE);
        else if (app.menuButton("Yeni oyun", bx, by + 138, bw, 40)) {
            close();
            app.openLordSelection();
        } else if (app.menuButton("Ana menü", bx, by + 184, bw, 40)) guard(app::leaveToMainMenu);
        else if (app.menuButton("Oyundan çık", bx, by + 230, bw, 40)) guard(app::quit);
    }

    private void slots() {
        boolean saving = screen == SAVE;
        int rows = saving ? SaveSlots.MANUAL_COUNT : SaveSlots.COUNT;
        int cw = 640, ch = 128 + rows * 86, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center(saving ? "Koloniyi kaydet" : "Kayıt yükle", app.w / 2, y + 16, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 52, cw - 48);
        for (int row = 0; row < rows; row++) {
            // Yükleme ekranında otomatik kayıt en üstte durur
            int slot = saving ? row : (row == 0 ? SaveSlots.AUTO : row - 1);
            if (slotRow(slot, saving, x + 22, y + 64 + row * 86, cw - 44)) return;
        }
        if (app.button("Geri", app.w / 2 - 70, y + ch - 52, 140, 34, TEXT)) back();
    }

    /** @return ekran değiştiyse true; kalan satırlar bu karede çizilmez. */
    private boolean slotRow(int slot, boolean saving, int x, int y, int rw) {
        SaveSlots.Info info = infos[slot];
        boolean current = slot == app.currentSlot;
        app.skin.drawInsetSlot(app.batch, app.h, x, y, rw, 78);
        if (current) app.frame(x, y, rw, 78, GOLD);
        String name = slotName(slot) + (current ? "   •   oynanan kayıt" : "");
        int tx = x + 82;
        switch (info.state()) {
            case READY -> {
                app.skin.drawPortraitFrame(app.batch, app.h, x + 10, y + 10, 58, app.art.lords[info.lord()]);
                app.label(name, tx, y + 7, BODY, GOLD);
                app.label(DivineDemand.NAMES[info.lord()] + "   •   " + info.offerings() + " / " + DivineDemand.ASCENSION
                        + " sunu   •   " + info.population() + " Yugg   •   " + MapPreviewApp.formatTime((int) (info.ticks() / 20)),
                        tx, y + 32, SMALL, TEXT);
                app.label(date(info.savedAtMillis()), tx, y + 52, SMALL, MUTED);
            }
            case CORRUPT -> {
                app.label(name, tx, y + 7, BODY, RED);
                app.label("Dosya bozuk, açılamıyor", tx, y + 32, SMALL, RED);
                app.label(date(info.savedAtMillis()), tx, y + 52, SMALL, MUTED);
            }
            case EMPTY -> {
                app.label(name, tx, y + 7, BODY, MUTED);
                app.label("Boş", tx, y + 32, SMALL, MUTED);
            }
        }
        int bw = 128, bx = x + rw - bw - 12, by = y + 22;
        if (!saving) {
            if (info.state() != SaveSlots.State.READY || !app.button("Yükle", bx, by, bw, 34, MINT)) return false;
            guard(() -> app.load(slot));
            return true;
        }
        boolean overwrite = info.state() != SaveSlots.State.EMPTY && !current;
        if (!app.button(overwrite && armed == slot ? "Üzerine yaz?" : "Kaydet", bx, by, bw, 34, overwrite && armed == slot ? RED : MINT))
            return false;
        if (overwrite && armed != slot) {
            armed = slot;
            return false;
        }
        if (!app.saveTo(slot)) return false;
        if (pending != null) runPending();
        else if (slotsBack == INTRO) close();
        else screen = slotsBack;
        return true;
    }

    private void confirm() {
        int cw = 560, ch = 190, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center("Kaydedilmemiş ilerleme var", app.w / 2, y + 20, HEADER, GOLD);
        app.center("Son kayıttan beri " + MapPreviewApp.formatTime(app.unsavedSeconds()) + " oynandı. Kaydedilsin mi?",
                app.w / 2, y + 66, BODY, TEXT);
        int bw = 160, by = y + 122, bx = x + (cw - 3 * bw - 24) / 2;
        if (app.button("Kaydet", bx, by, bw, 40, MINT)) {
            if (app.currentSlot == SaveSlots.NONE) openSave(CONFIRM);
            else if (app.saveTo(app.currentSlot)) runPending();
        } else if (app.button("Kaydetme", bx + bw + 12, by, bw, 40, RED)) {
            app.discardProgress();
            runPending();
        } else if (app.button("Vazgeç", bx + 2 * (bw + 12), by, bw, 40, TEXT)) back();
    }

    static String slotName(int slot) {
        return slot == SaveSlots.AUTO ? "Otomatik kayıt" : "Yuva " + (slot + 1);
    }

    private static String date(long millis) {
        return DATE.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }
}
