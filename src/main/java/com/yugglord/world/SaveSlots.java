package com.yugglord.world;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/** Üç elle kayıt yuvası, otomatik kayıt ve bir önceki koloninin otomatik kaydı. */
public final class SaveSlots {
    public static final int MANUAL_COUNT = 3;
    public static final int AUTO = MANUAL_COUNT;
    /** Başka bir koloni otomatik kaydedilince eskisi buraya taşınır. */
    public static final int PREVIOUS = AUTO + 1;
    public static final int COUNT = PREVIOUS + 1;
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
    /** Otomatik kayıt dosyası bu oturumdaki koloniye ait. */
    private boolean autoOwned;

    /** @param first 1. yuvanın dosyası; tek yuvalı sürümden kalan kayıt burada durur. */
    public SaveSlots(Path first) {
        this.first = first;
    }

    public Path file(int slot) {
        return switch (slot) {
            case 0 -> first;
            case 1, 2 -> first.resolveSibling("colony-" + (slot + 1) + ".dat");
            case AUTO -> first.resolveSibling("autosave.dat");
            case PREVIOUS -> first.resolveSibling("autosave-prev.dat");
            default -> throw new IllegalArgumentException("Geçersiz kayıt yuvası: " + slot);
        };
    }

    public void save(Game game, int slot) throws IOException {
        Path target = file(slot);
        Files.createDirectories(target.toAbsolutePath().getParent());
        GameSave.write(game, target);
    }

    /** Otomatik kaydeder. Dosyada başka bir koloni varsa üzerine yazmadan önce onu PREVIOUS yuvasına taşır. */
    public void autosave(Game game) throws IOException {
        if (!autoOwned) {
            Path auto = file(AUTO);
            if (Files.isRegularFile(auto) && !holdsSameColony(auto, game)) {
                Files.move(auto, file(PREVIOUS), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        save(game, AUTO);
        autoOwned = true;
    }

    /** Bozuk dosya korunmaya değmez; sağlam önceki kaydı silmesin diye aynı koloni sayılır. */
    private static boolean holdsSameColony(Path file, Game game) {
        try {
            Game old = GameSave.read(file);
            if (old.colonyId != null || game.colonyId != null) {
                return old.colonyId != null && old.colonyId.equals(game.colonyId);
            }
            // Tohumu olmayan eski kayıtlarda koloni ancak Lord ve süreden tahmin edilir
            return old.seed == game.seed && old.demand.lord == game.demand.lord && (game.seed != 0 || old.time <= game.time);
        } catch (IOException | RuntimeException e) { // Sağlaması olmayan eski biçimde bozuk nesne okunmuş olabilir
            return true;
        }
    }

    /**
     * Eski sürümün klasöründeki kayıt ve ayarları yeni klasöre kopyalar. Yeni klasörde bulunan dosyaya dokunmaz,
     * eski dosyaları silmez.
     */
    public static void importFrom(Path oldDir, Path newDir) throws IOException {
        if (!Files.isDirectory(oldDir) || oldDir.toAbsolutePath().normalize().equals(newDir.toAbsolutePath().normalize())) return;
        for (String name : List.of("colony.dat", "colony-2.dat", "colony-3.dat", "autosave.dat", "autosave-prev.dat", "settings.properties")) {
            Path from = oldDir.resolve(name), to = newDir.resolve(name);
            if (!Files.isRegularFile(from) || Files.exists(to)) continue;
            Files.createDirectories(newDir);
            Path tmp = newDir.resolve(name + ".tmp");
            Files.copy(from, tmp, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            Files.move(tmp, to);
        }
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
        } catch (IOException | RuntimeException e) { // Sağlaması olmayan eski biçimde bozuk nesne okunmuş olabilir
            return new Info(State.CORRUPT, 0, 0, 0, 0L, modified);
        }
    }

    /** Yeni oyun başlayınca veya kayıt açılınca çağrılır. */
    public void beginSession() {
        autoOwned = false;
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
