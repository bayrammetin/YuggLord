package com.yugglord.preview;

import static com.yugglord.core.Lang.t;
import com.badlogic.gdx.Gdx;
import com.yugglord.core.Lang;
import static com.yugglord.preview.Art.*;
import static com.yugglord.preview.Playfield.*;

import com.yugglord.world.DivineDemand;
import com.yugglord.world.SaveSlots;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Oyunun üstünde açılan ekranlar: duraklatma menüsü, kayıt yuvaları ve kaydedilmemiş ilerleme sorusu. */
final class GameMenu {
    static final int CLOSED = 0, PAUSE = 1, SAVE = 2, LOAD = 3, CONFIRM = 4, SETTINGS = 5, KEYS = 6, CODEX = 7;
    /** Yuva veya ayar ekranı ana menüden açıldıysa geri dönülecek yer. */
    static final int INTRO = -1;

    /** Paketlenen Java Türkçe ay adlarını içermez; adlar bu yüzden dil dosyasındadır. */
    private static final String[] MONTHS = Lang.list("menu.ay1", "menu.ay2", "menu.ay3", "menu.ay4", "menu.ay5", "menu.ay6",
            "menu.ay7", "menu.ay8", "menu.ay9", "menu.ay10", "menu.ay11", "menu.ay12");
    private static final String[] ACTION_NAMES = Lang.list("menu.kameraYukari", "menu.kameraAsagi", "menu.kameraSola", "menu.kameraSaga", "menu.duraklat", "menu.kaydet",
            "menu.isciler", "menu.insa", "menu.depo", "menu.binekler", "menu.ilkMagara", "menu.sonBolgeninMagarasi", "menu.sunagaDon", "menu.makroGorunum",
            "menu.haritaKatmani", "menu.izgara", "menu.olayGunlugu", "menu.sesAcKapat", "menu.yardim", "menu.orduSec", "menu.ansiklopedi");

    private final MapPreviewApp app;
    private final SaveSlots.Info[] infos = new SaveSlots.Info[SaveSlots.COUNT];
    private int screen = CLOSED, slotsBack, confirmBack, settingsBack, codexBack;
    private final CodexScreen codex;
    /** Yeni tuşu beklenen işlev; yoksa -1. */
    private int binding = -1;
    private String keyNote = "";
    private int armed = SaveSlots.NONE;
    private Runnable pending;
    private boolean worldCodeCopied;

    GameMenu(MapPreviewApp app) {
        this.app = app;
        codex = new CodexScreen(app);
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
        worldCodeCopied = false;
        screen = PAUSE;
    }

    void openSave(int back) {
        openSlots(SAVE, back);
    }

    void openLoad(int back) {
        openSlots(LOAD, back);
    }

    void openSettings(int back) {
        screen = SETTINGS;
        settingsBack = back;
    }

    /** Oyundan açılınca oyuna, duraklatma menüsünden açılınca menüye döner. */
    void openCodex(int back) {
        codexBack = back;
        codex.show();
        screen = CODEX;
    }

    /** Ekran görüntüsü kipi için. */
    void codexPage(int category, int entry) { codex.select(category, entry); }

    void scroll(float amount) {
        if (screen == CODEX) codex.scroll(amount);
    }

    void openKeys() {
        screen = KEYS;
        binding = -1;
        keyNote = "";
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
            case SETTINGS -> {
                if (settingsBack == INTRO) {
                    close();
                    app.returnToIntroMenu();
                } else {
                    screen = settingsBack;
                }
            }
            case KEYS -> {
                if (binding >= 0) binding = -1;
                else screen = SETTINGS;
            }
            case CODEX -> screen = codexBack;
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
            case SETTINGS -> settings();
            case KEYS -> keys();
            case CODEX -> {
                if (codex.draw()) back();
            }
        }
        if (screen == shown && app.escape()) back();
    }

    private void pause() {
        String code = app.g.worldCode();
        int cw = 340, ch = code == null ? 458 : 516, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center(t("menu.oyunDuraklatildi"), app.w / 2, y + 20, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 58, cw - 48);
        int bx = x + 40, bw = cw - 80, by = y + 74;
        if (app.menuButton(t("menu.oyunaDon"), bx, by, bw, 40)) close();
        else if (app.menuButton(t("menu.kaydet"), bx, by + 46, bw, 40)) openSave(PAUSE);
        else if (app.menuButton(t("menu.kayitYukle"), bx, by + 92, bw, 40)) openLoad(PAUSE);
        else if (app.menuButton(t("menu.ansiklopedi"), bx, by + 138, bw, 40)) openCodex(PAUSE);
        else if (app.menuButton(t("menu.ayarlar"), bx, by + 184, bw, 40)) openSettings(PAUSE);
        else if (app.menuButton(t("menu.yeniOyun"), bx, by + 230, bw, 40)) {
            close();
            app.openLordSelection();
        } else if (app.menuButton(t("menu.anaMenu"), bx, by + 276, bw, 40)) guard(app::leaveToMainMenu);
        else if (app.menuButton(t("menu.oyundanCik"), bx, by + 322, bw, 40)) guard(app::quit);
        if (code != null) {
            int row = y + 452;
            app.skin.drawInsetSlot(app.batch, app.h, x + 18, row, cw - 36, 46);
            app.label(t("menu.dunyaKodu"), x + 30, row + 5, SMALL, MUTED);
            app.label(code, x + 30, row + 23, SMALL, TEXT);
            if (app.button(t(worldCodeCopied ? "menu.kodKopyalandi" : "menu.kodKopyala"), x + 222, row + 7, 90, 32, MINT)) {
                Gdx.app.getClipboard().setContents(code);
                worldCodeCopied = true;
            }
        }
    }

    private void settings() {
        Settings s = app.settings;
        boolean intro = settingsBack == INTRO;
        int cw = 560, ch = 514, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center(t("menu.ayarlar"), app.w / 2, y + 16, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 52, cw - 48);
        int row = y + 66, lx = x + 30, rx = x + cw - 30;
        volume(t("menu.ortamVeMuzik"), app.audio.ambientPercent(), lx, rx, row, app.audio::stepAmbientLevel);
        volume(t("menu.efektSesleri"), app.audio.sfxPercent(), lx, rx, row + 42, app.audio::stepSfxLevel);
        if (toggle(t("menu.tamEkran"), s.fullscreen, lx, rx, row + 84)) app.showFullscreen(!s.fullscreen);
        if (toggle(t("menu.haritaIzgarasi"), app.grid, lx, rx, row + 126)) app.grid = !app.grid;
        int applied = Math.round(app.ui * 100);
        if (choice(t("menu.arayuzVeYaziBoyutu"), t("menu.text", s.textScale, (applied < s.textScale ? t("menu.ekranaSigan", applied) : "")),
                lx, rx, row + 168)) {
            s.nextTextScale();
            app.fitWindow();
        }
        if (toggle(t("menu.renkKorluguPaleti"), s.colorBlind, lx, rx, row + 210)) {
            s.colorBlind = !s.colorBlind;
            palette(s.colorBlind);
        }
        // İki dilde de yazar: yanlış dilde açan oyuncu da satırı bulabilsin
        if (choice("Dil / Language", Lang.LABELS[s.language.equals("tr") ? 0 : 1], lx, rx, row + 252)) {
            s.language = Lang.next(s.language);
            Lang.use(s.language);
        }
        if (choice(t("menu.tuslar"), t("menu.tuslariDegistir"), lx, rx, row + 294)) openKeys();
        if (toggle(t("menu.gelistiriciModu"), s.developer, lx, rx, row + 336)) app.setDeveloper(!s.developer);
        int by = y + ch - 54;
        if (intro && app.button(t("menu.acilisiIzle"), lx, by, 150, 34, TEXT)) {
            close();
            app.replayIntro();
        } else if (app.button(t("menu.geri"), intro ? rx - 150 : app.w / 2 - 75, by, 150, 34, GOLD)) back();
    }

    private interface Step {
        void by(float delta);
    }

    private void volume(String name, int percent, int lx, int rx, int y, Step step) {
        app.label(name, lx, y + 6, BODY, TEXT);
        if (app.button("–", rx - 250, y, 34, 30, TEXT)) step.by(-.25f);
        app.skin.drawBar(app.batch, app.h, rx - 206, y + 11, 110, 8, percent, 100, BAR_GOLD);
        String value = percent == 0 ? t("menu.kapali") : t("menu.text2", percent);
        app.center(value, rx - 66, y + 7, SMALL, percent == 0 ? MUTED : GOLD);
        if (app.button("+", rx - 34, y, 34, 30, TEXT)) step.by(.25f);
    }

    private boolean toggle(String name, boolean on, int lx, int rx, int y) {
        app.label(name, lx, y + 6, BODY, TEXT);
        return app.button(on ? t("menu.acik") : t("menu.kapali"), rx - 250, y, 250, 30, on ? MINT : MUTED);
    }

    private boolean choice(String name, String value, int lx, int rx, int y) {
        app.label(name, lx, y + 6, BODY, TEXT);
        return app.button(value, rx - 250, y, 250, 30, GOLD);
    }

    private void keys() {
        Settings s = app.settings;
        int rows = (Settings.ACTIONS + 1) / 2, cw = 700, ch = 150 + rows * 36, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center(t("menu.tuslar"), app.w / 2, y + 16, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 52, cw - 48);
        for (int a = 0; a < Settings.ACTIONS; a++) {
            int kx = x + 26 + a / rows * 330, ky = y + 64 + a % rows * 36;
            app.label(ACTION_NAMES[a], kx, ky + 6, SMALL, TEXT);
            if (app.button(binding == a ? t("menu.tusaBas") : s.keyName(a), kx + 178, ky, 140, 28, binding == a ? MINT : GOLD)) {
                binding = a;
                keyNote = "";
                return; // Tıklamayla aynı karede basılan tuş atanmasın
            }
        }
        if (binding >= 0) capture(s);
        String note = keyNote.isEmpty() ? t("menu.doluBirTusSecersen") : keyNote;
        app.center(note, app.w / 2, y + ch - 78, SMALL, MUTED);
        if (app.button(t("menu.varsayilanaDon"), x + 26, y + ch - 52, 170, 34, TEXT)) {
            s.resetKeys();
            binding = -1;
        } else if (app.button(t("menu.geri"), x + cw - 176, y + ch - 52, 150, 34, GOLD)) {
            binding = -1;
            back();
        }
    }

    private void capture(Settings s) {
        for (int code = 1; code < 256; code++) {
            if (!app.key(code) || code == com.badlogic.gdx.Input.Keys.ESCAPE) continue;
            if (s.bind(binding, code)) keyNote = "";
            else keyNote = t("menu.buTusSabitBaska");
            binding = -1;
            return;
        }
    }

    private void slots() {
        boolean saving = screen == SAVE;
        int rows = saving ? SaveSlots.MANUAL_COUNT : SaveSlots.COUNT;
        int cw = 640, ch = 128 + rows * 86, x = app.w / 2 - cw / 2, y = app.h / 2 - ch / 2;
        app.card(x, y, cw, ch);
        app.center(saving ? t("menu.koloniyiKaydet") : t("menu.kayitYukle"), app.w / 2, y + 16, HEADER, GOLD);
        app.skin.drawDivider(app.batch, app.h, x + 24, y + 52, cw - 48);
        for (int row = 0; row < rows; row++) {
            // Yükleme ekranında otomatik kayıtlar en üstte durur
            int slot = saving ? row : (row == 0 ? SaveSlots.AUTO : row == 1 ? SaveSlots.PREVIOUS : row - 2);
            if (slotRow(slot, saving, x + 22, y + 64 + row * 86, cw - 44)) return;
        }
        if (app.button(t("menu.geri"), app.w / 2 - 70, y + ch - 52, 140, 34, TEXT)) back();
    }

    /** @return ekran değiştiyse true; kalan satırlar bu karede çizilmez. */
    private boolean slotRow(int slot, boolean saving, int x, int y, int rw) {
        SaveSlots.Info info = infos[slot];
        boolean current = slot == app.currentSlot;
        app.skin.drawInsetSlot(app.batch, app.h, x, y, rw, 78);
        if (current) app.frame(x, y, rw, 78, GOLD);
        String name = slotName(slot) + (current ? t("menu.oynananKayit") : "");
        int tx = x + 82;
        switch (info.state()) {
            case READY -> {
                app.skin.drawPortraitFrame(app.batch, app.h, x + 10, y + 10, 58, app.art.lords[info.lord()]);
                app.label(name, tx, y + 7, BODY, GOLD);
                app.label(t("menu.sunuYugg", DivineDemand.NAMES[info.lord()], info.offerings(), DivineDemand.ASCENSION, info.population(), MapPreviewApp.formatTime((int) (info.ticks() / 20))),
                        tx, y + 32, SMALL, TEXT);
                app.label(date(info.savedAtMillis()), tx, y + 52, SMALL, MUTED);
            }
            case CORRUPT -> {
                app.label(name, tx, y + 7, BODY, RED);
                app.label(t("menu.dosyaBozukAcilamiyor"), tx, y + 32, SMALL, RED);
                app.label(date(info.savedAtMillis()), tx, y + 52, SMALL, MUTED);
            }
            case EMPTY -> {
                app.label(name, tx, y + 7, BODY, MUTED);
                app.label(t("menu.bos"), tx, y + 32, SMALL, MUTED);
            }
        }
        int bw = 128, bx = x + rw - bw - 12, by = y + 22;
        if (!saving) {
            if (info.state() != SaveSlots.State.READY || !app.button(t("menu.yukle"), bx, by, bw, 34, MINT)) return false;
            guard(() -> app.load(slot));
            return true;
        }
        boolean overwrite = info.state() != SaveSlots.State.EMPTY && !current;
        if (!app.button(overwrite && armed == slot ? t("menu.uzerineYaz") : t("menu.kaydet"), bx, by, bw, 34, overwrite && armed == slot ? RED : MINT))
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
        app.center(t("menu.kaydedilmemisIlerlemeVar"), app.w / 2, y + 20, HEADER, GOLD);
        app.center(t("menu.sonKayittanBeriOynandi", MapPreviewApp.formatTime(app.unsavedSeconds())),
                app.w / 2, y + 66, BODY, TEXT);
        int bw = 160, by = y + 122, bx = x + (cw - 3 * bw - 24) / 2;
        if (app.button(t("menu.kaydet"), bx, by, bw, 40, MINT)) {
            if (app.currentSlot == SaveSlots.NONE) openSave(CONFIRM);
            else if (app.saveTo(app.currentSlot)) runPending();
        } else if (app.button(t("menu.kaydetme"), bx + bw + 12, by, bw, 40, RED)) {
            app.discardProgress();
            runPending();
        } else if (app.button(t("menu.vazgec"), bx + 2 * (bw + 12), by, bw, 40, TEXT)) back();
    }

    static String slotName(int slot) {
        return slot == SaveSlots.AUTO ? t("menu.otomatikKayit") : slot == SaveSlots.PREVIOUS ? t("menu.oncekiOtomatikKayit") : t("menu.yuva", (slot + 1));
    }

    private static String date(long millis) {
        ZonedDateTime when = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
        return when.getDayOfMonth() + " " + MONTHS[when.getMonthValue() - 1] + when.format(DateTimeFormatter.ofPattern(" yyyy  HH:mm", Locale.ROOT));
    }
}
