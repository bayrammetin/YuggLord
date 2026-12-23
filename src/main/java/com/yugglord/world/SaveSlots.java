package com.yugglord.world;

import java.io.IOException;
import java.nio.file.*;

/** Üç elle kayıt yuvası ve ayrı otomatik kayıt dosyası. */
public final class SaveSlots {
    public static final int MANUAL_COUNT = 3;
    public static final int AUTO = MANUAL_COUNT;
    public static final int COUNT = MANUAL_COUNT + 1;
    public static final int NONE = -1;
    /** Otomatik kayıt aralığı: 3 dakikalık oynanış. */
    public static final float AUTOSAVE_SECONDS = 180f;

    public enum State { EMPTY, READY, CORRUPT }

    /** Yuva ekranında gösterilen özet. Yuva boş veya bozuksa oyun alanları 0'dır. */
    public record Info(State state, int lord, int offerings, int population, long ticks, long savedAtMillis) {
        static final Info EMPTY = new Info(State.EMPTY, 0, 0, 0, 0L, 0L);
    }

    private final Path first;
    private float sinceAutosave;

    /** @param first 1. yuvanın dosyası; tek yuvalı sürümden kalan kayıt burada durur. */
    public SaveSlots(Path first) {
        this.first = first;
    }

    public Path file(int slot) {
        return switch (slot) {
            case 0 -> first;
            case 1, 2 -> first.resolveSibling("colony-" + (slot + 1) + ".dat");
            case AUTO -> first.resolveSibling("autosave.dat");
            default -> throw new IllegalArgumentException("Geçersiz kayıt yuvası: " + slot);
        };
    }

    public void save(Game game, int slot) throws IOException {
        Path target = file(slot);
        Files.createDirectories(target.toAbsolutePath().getParent());
        GameSave.write(game, target);
    }

    public Game load(int slot) throws IOException {
        return GameSave.read(file(slot));
    }

    public boolean hasAny() {
        for (int i = 0; i < COUNT; i++) if (Files.isRegularFile(file(i))) return true;
        return false;
    }

    /** Kaydı baştan sona okuyarak özetler; bozuk dosya hata fırlatmaz, CORRUPT döner. */
    public Info inspect(int slot) {
        Path f = file(slot);
        if (!Files.isRegularFile(f)) return Info.EMPTY;
        long modified = 0L;
        try {
            modified = Files.getLastModifiedTime(f).toMillis();
            Game g = GameSave.read(f);
            return new Info(State.READY, g.demand.lord, g.demand.level(), g.people.getYuggCount(), g.time, modified);
        } catch (IOException e) {
            return new Info(State.CORRUPT, 0, 0, 0, 0L, modified);
        }
    }

    public void resetAutosaveTimer() {
        sinceAutosave = 0f;
    }

    /** Oynanan süreyi ilerletir; otomatik kayıt vakti geldiyse true döner ve sayacı sıfırlar. */
    public boolean autosaveDue(float playedSeconds, boolean offeringCompleted) {
        sinceAutosave += playedSeconds;
        if (!offeringCompleted && sinceAutosave < AUTOSAVE_SECONDS) return false;
        sinceAutosave = 0f;
        return true;
    }
}
