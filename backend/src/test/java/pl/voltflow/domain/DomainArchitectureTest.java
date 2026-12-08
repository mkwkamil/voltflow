package pl.voltflow.domain;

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
 * Guards the hexagonal architecture: the domain layer must stay pure Java + Vavr.
 */
class DomainArchitectureTest {

    private static final Path RELATIVE_DOMAIN_SOURCES =
            Path.of("src", "main", "java", "pl", "voltflow", "domain");

    private static final List<String> FORBIDDEN_PACKAGES = List.of(
            "org.springframework.",
            "jakarta.persistence.",
            "com.fasterxml.jackson.",
            "jakarta.validation."
    );

    @Test
    void domainLayerHasNoFrameworkImports() throws IOException, URISyntaxException {
        Path domainSources = resolveDomainSources();
        assertThat(domainSources).as("domain sources directory").isDirectory();

        List<String> violations = new ArrayList<>();
        List<Path> javaFiles;
        try (Stream<Path> paths = Files.walk(domainSources)) {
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

    private static Path resolveDomainSources() throws URISyntaxException {
        if (Files.isDirectory(RELATIVE_DOMAIN_SOURCES)) {
            return RELATIVE_DOMAIN_SOURCES;
        }
        Path fromRepoRoot = Path.of("backend").resolve(RELATIVE_DOMAIN_SOURCES);
        if (Files.isDirectory(fromRepoRoot)) {
            return fromRepoRoot;
        }
        Path current = Path.of(DomainArchitectureTest.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        while (current != null) {
            Path direct = current.resolve(RELATIVE_DOMAIN_SOURCES);
            if (Files.isDirectory(direct)) {
                return direct;
            }
            Path nested = current.resolve("backend").resolve(RELATIVE_DOMAIN_SOURCES);
            if (Files.isDirectory(nested)) {
                return nested;
            }
            current = current.getParent();
        }
        return RELATIVE_DOMAIN_SOURCES;
    }
}
