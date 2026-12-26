package com.yugglord.preview;

import com.badlogic.gdx.utils.GdxNativesLoader;
import com.yugglord.core.Lang;
import com.yugglord.world.DivineDemand;
import com.yugglord.world.Game;
import com.yugglord.world.SaveSlots;
import org.lwjgl.glfw.GLFW;

import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Dağıtılan çalıştırıcının denetimi. Bütün çıktılar ayrı bir deneme dizinine yazılır. */
final class PackageCheck {
    private final Path output;

    PackageCheck(Path output) {
        this.output = output.toAbsolutePath();
    }

    Path file(String name) {
        return output.resolve(name);
    }

    void verify() throws IOException {
        Files.createDirectories(output);
        verifySaveLocation();
        GdxNativesLoader.load();
        require(GLFW.glfwGetVersionString() != null, "Bundled GLFW library did not load");

        requireResource("assets/textures/altar_golden_128.png");
        requireResource("assets/lang/tr.properties");
        requireResource("assets/lang/en.properties");
        requireResource("assets/fonts/" + Fonts.TEXT);
        requireResource("assets/fonts/" + Fonts.HEADING);
        for (String license : new String[]{"FiraSans-OFL.txt", "PT_Serif-OFL.txt"}) {
            String content = new String(requireResource("assets/fonts/" + license), StandardCharsets.UTF_8);
            require(content.contains("SIL OPEN FONT LICENSE"), "Bundled font license is missing: " + license);
        }
        verifyFonts();
        for (String language : Lang.CODES) verifySave(language);

        String arch = switch (System.getProperty("os.arch")) {
            case "amd64", "x86_64" -> "x64";
            case "aarch64", "arm64" -> "arm64";
            default -> throw new IOException("Unexpected runtime architecture: " + System.getProperty("os.arch"));
        };
        Files.writeString(file("package-check.txt"), "arch=" + arch + "\n");
    }

    private static byte[] requireResource(String resource) throws IOException {
        try (var in = PackageCheck.class.getResourceAsStream("/" + resource)) {
            if (in == null) throw new IOException("Missing packaged resource: " + resource);
            byte[] bytes = in.readAllBytes();
            require(bytes.length > 0, "Empty packaged resource: " + resource);
            return bytes;
        }
    }

    private static void verifySaveLocation() throws IOException {
        String launcher = System.getProperty("jpackage.app-path", "");
        require(!launcher.isBlank() && Files.isRegularFile(Path.of(launcher)), "Start the check with the packaged launcher");
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        Path expected;
        if (os.startsWith("windows")) {
            String appData = System.getenv("APPDATA");
            require(appData != null && !appData.isBlank(), "APPDATA is missing");
            expected = Path.of(appData, "YuggLord", "saves", "colony.dat");
        } else {
            expected = Path.of(System.getProperty("user.home"), "Library", "Application Support", "YuggLord", "saves", "colony.dat");
        }
        require(MapPreviewApp.resolveSavePath().equals(expected), "Unexpected installed save location");
    }

    private static void verifyFonts() throws IOException {
        Font text = Fonts.load(Fonts.TEXT).deriveFont(16f);
        Font heading = Fonts.load(Fonts.HEADING).deriveFont(23f);
        require(text.canDisplayUpTo(Fonts.glyphs()) == -1, "Missing UI glyph in bundled text font");
        for (char c : Fonts.glyphs().toCharArray()) {
            require(heading.canDisplay(c) || c == '→', "Missing UI glyph in bundled heading font: " + c);
        }
        for (String language : Lang.CODES) {
            Lang.use(language);
            String sample = Lang.t("lord.tasata") + "  " + Lang.t("hud.santiyeInsaEdiliyor", 75);
            BufferedImage image = new BufferedImage(480, 64, BufferedImage.TYPE_INT_ARGB);
            var pen = image.createGraphics();
            try {
                pen.setFont(text);
                pen.drawString(sample, 6, 30);
            } finally {
                pen.dispose();
            }
            int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
            require(java.util.Arrays.stream(pixels).anyMatch(pixel -> (pixel >>> 24) != 0), "Empty text rendering for " + language);
        }
    }

    private SaveSlots slots(String language) {
        return new SaveSlots(file("saves-" + language).resolve("colony.dat"));
    }

    private void verifySave(String language) throws IOException {
        Lang.use(language);
        Game game = new Game(DivineDemand.LORD_TASATA, 421337L);
        for (int i = 0; i < 30; i++) game.tick();
        slots(language).save(game, 0);
        Game loaded = loadColony(language);
        require(loaded.time == game.time && loaded.demand.lord == game.demand.lord
                && loaded.people.getYuggCount() == game.people.getYuggCount()
                && loaded.world.getLoadedChunkCount() == game.world.getLoadedChunkCount(), "Save round-trip mismatch");
    }

    Game loadColony(String language) throws IOException {
        return slots(language).load(0);
    }

    void finishGraphics() throws IOException {
        Files.writeString(file("graphics-check.txt"), "fullscreen and windowed rendering passed\n");
    }

    void recordFailure(Throwable failure) {
        try (var out = new PrintWriter(Files.newBufferedWriter(file("failure.log")))) {
            failure.printStackTrace(out);
        } catch (IOException ex) {
            failure.addSuppressed(ex);
        }
    }

    static void require(boolean condition, String message) throws IOException {
        if (!condition) throw new IOException(message);
    }
}
