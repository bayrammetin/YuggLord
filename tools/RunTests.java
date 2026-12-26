import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Windows ve macOS'ta grafik penceresi açmadan bütün test sınıflarını çalıştırır. */
class RunTests {
    private static final boolean WINDOWS = File.separatorChar == '\\';
    private static final Path BUILD = Path.of("build");
    private static final Path LIB = BUILD.resolve("lib");
    private static final Path TEST_ROOT = Path.of("src/test/java");

    public static void main(String[] args) throws Exception {
        Files.createDirectories(LIB);
        var maven = new ArrayList<String>();
        if (WINDOWS) maven.addAll(List.of("cmd.exe", "/d", "/c"));
        maven.addAll(List.of("mvn", "-B", "-ntp",
                "org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies",
                "-DoutputDirectory=build/lib"));
        run(maven);
        Files.writeString(LIB.resolve("ready-1.13.1"), "ok\n");

        Path classes = Files.createTempDirectory(BUILD, "test-classes-");
        try {
            List<Path> tests = javaFiles(TEST_ROOT);
            String libraries = LIB + File.separator + "*";
            var compile = new ArrayList<>(List.of(jdkCommand("javac"), "-encoding", "UTF-8", "--release", "21",
                    "-cp", libraries, "-d", classes.toString()));
            for (Path file : javaFiles(Path.of("src/main/java"))) compile.add(file.toString());
            for (Path file : tests) compile.add(file.toString());
            run(compile);

            String classpath = classes + File.pathSeparator + libraries;
            int count = 0;
            for (Path file : tests) {
                String name = TEST_ROOT.relativize(file).toString();
                if (!name.endsWith("Test.java")) continue;
                String className = name.substring(0, name.length() - ".java".length()).replace(File.separatorChar, '.');
                System.out.println("Running " + className);
                run(List.of(jdkCommand("java"), "-Djava.awt.headless=true", "-cp", classpath, className));
                count++;
            }
            System.out.println(count + " test classes passed");
        } finally {
            List<Path> generated;
            try (var paths = Files.walk(classes)) {
                generated = paths.sorted(Comparator.reverseOrder()).toList();
            }
            for (Path path : generated) Files.delete(path);
        }
    }

    private static String jdkCommand(String name) {
        return Path.of(System.getProperty("java.home"), "bin", name + (WINDOWS ? ".exe" : "")).toString();
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static void run(List<String> command) throws IOException, InterruptedException {
        int code = new ProcessBuilder(command).inheritIO().start().waitFor();
        if (code != 0) throw new IOException("Exit status " + code + ": " + command.getFirst());
    }
}
