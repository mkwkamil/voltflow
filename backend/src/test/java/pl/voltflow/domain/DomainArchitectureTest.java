package pl.voltflow.domain;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the hexagonal architecture: the domain layer must stay pure Java + Vavr.
 */
class DomainArchitectureTest {

    private static final Path DOMAIN_SOURCES = Path.of("src", "main", "java", "pl", "voltflow", "domain");

    private static final List<String> FORBIDDEN_PACKAGES = List.of(
            "org.springframework.",
            "jakarta.persistence.",
            "com.fasterxml.jackson.",
            "jakarta.validation."
    );

    @Test
    void domainLayerHasNoFrameworkImports() throws IOException {
        assertThat(DOMAIN_SOURCES).as("domain sources directory (run tests from backend/)").isDirectory();

        List<String> violations = new ArrayList<>();
        List<Path> javaFiles;
        try (Stream<Path> paths = Files.walk(DOMAIN_SOURCES)) {
            javaFiles = paths.filter(path -> path.toString().endsWith(".java")).toList();
        }
        for (Path file : javaFiles) {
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

        assertThat(javaFiles).as("domain should contain Java sources").isNotEmpty();
        assertThat(violations).as("forbidden framework imports in domain layer").isEmpty();
    }
}
