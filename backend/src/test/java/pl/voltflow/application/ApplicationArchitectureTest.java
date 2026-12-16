package pl.voltflow.application;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the hexagonal architecture: the application layer (use cases, {@code ScheduleOptimizer}) must stay
 * pure Java 21 + Vavr. Spring wiring belongs to {@code pl.voltflow.infrastructure.config}.
 */
class ApplicationArchitectureTest {

    private static final Path RELATIVE_APPLICATION_SOURCES =
            Path.of("src", "main", "java", "pl", "voltflow", "application");

    private static final List<String> FORBIDDEN_PACKAGES = List.of(
            "org.springframework.",
            "jakarta.persistence.",
            "jakarta.transaction.",
            "com.fasterxml.jackson.",
            "jakarta.validation."
    );

    @Test
    void applicationLayerHasNoFrameworkImports() throws IOException, URISyntaxException {
        Path applicationSources = resolveApplicationSources();
        assertThat(applicationSources).as("application sources directory").isDirectory();

        List<String> violations = new ArrayList<>();
        for (Path file : javaFilesIn(applicationSources)) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (!line.startsWith("import ")) {
                    continue;
                }
                String imported = line.substring("import ".length()).replaceFirst("^static\\s+", "");
                for (String forbidden : FORBIDDEN_PACKAGES) {
                    if (imported.startsWith(forbidden)) {
                        violations.add("%s:%d -> %s".formatted(file, i + 1, line));
                    }
                }
            }
        }

        assertThat(violations).as("forbidden framework imports in application layer").isEmpty();
    }

    private static List<Path> javaFilesIn(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    /**
     * Works whether tests run from {@code backend/} (Maven, CI), from the repository root or from an IDE.
     */
    private static Path resolveApplicationSources() throws URISyntaxException {
        if (Files.isDirectory(RELATIVE_APPLICATION_SOURCES)) {
            return RELATIVE_APPLICATION_SOURCES;
        }
        Path fromRepoRoot = Path.of("backend").resolve(RELATIVE_APPLICATION_SOURCES);
        if (Files.isDirectory(fromRepoRoot)) {
            return fromRepoRoot;
        }
        Path current = Path.of(ApplicationArchitectureTest.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        while (current != null) {
            Path direct = current.resolve(RELATIVE_APPLICATION_SOURCES);
            if (Files.isDirectory(direct)) {
                return direct;
            }
            Path nested = current.resolve("backend").resolve(RELATIVE_APPLICATION_SOURCES);
            if (Files.isDirectory(nested)) {
                return nested;
            }
            current = current.getParent();
        }
        return RELATIVE_APPLICATION_SOURCES;
    }
}
