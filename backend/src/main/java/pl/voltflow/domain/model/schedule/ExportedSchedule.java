package pl.voltflow.domain.model.schedule;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable representation of an exported schedule file (CSV or JSON).
 */
public record ExportedSchedule(String fileName, ExportFormat format, byte[] content) {

    public ExportedSchedule {
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("fileName must not be blank");
        }
        Objects.requireNonNull(format, "format must not be null");
        Objects.requireNonNull(content, "content must not be null");
        content = content.clone();
    }

    public static Either<DomainError, ExportedSchedule> of(
            String fileName,
            ExportFormat format,
            byte[] content
    ) {
        if (fileName == null || fileName.isBlank()) {
            return Either.left(new DomainError.ValidationError("fileName", "Export file name must not be blank"));
        }
        if (format == null) {
            return Either.left(new DomainError.ValidationError("format", "ExportFormat must not be null"));
        }
        if (content == null) {
            return Either.left(new DomainError.ValidationError("content", "Export content must not be null"));
        }
        return Either.right(new ExportedSchedule(fileName, format, content));
    }

    @Override
    public byte[] content() {
        return content.clone();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ExportedSchedule other)) {
            return false;
        }
        return fileName.equals(other.fileName)
                && format == other.format
                && Arrays.equals(content, other.content);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(fileName, format);
        return 31 * result + Arrays.hashCode(content);
    }

    @Override
    public String toString() {
        return "ExportedSchedule[fileName=%s, format=%s, contentLength=%d]"
                .formatted(fileName, format, content.length);
    }
}
