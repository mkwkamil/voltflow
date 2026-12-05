package pl.voltflow.domain.model.analytics;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Summary statistics (average, median, min, max) for a single historical metric.
 */
public record MetricStats(
        BigDecimal average,
        BigDecimal median,
        BigDecimal min,
        BigDecimal max
) {

    public MetricStats {
        Objects.requireNonNull(average, "average must not be null");
        Objects.requireNonNull(median, "median must not be null");
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");

        if (min.compareTo(max) > 0) {
            throw new IllegalArgumentException("min (%s) must be <= max (%s)".formatted(min, max));
        }
        if (median.compareTo(min) < 0 || median.compareTo(max) > 0) {
            throw new IllegalArgumentException("median (%s) must lie within [min, max]".formatted(median));
        }
        if (average.compareTo(min) < 0 || average.compareTo(max) > 0) {
            throw new IllegalArgumentException("average (%s) must lie within [min, max]".formatted(average));
        }
    }

    public static Either<DomainError, MetricStats> of(
            BigDecimal average,
            BigDecimal median,
            BigDecimal min,
            BigDecimal max
    ) {
        if (average == null || median == null || min == null || max == null) {
            return Either.left(new DomainError.StatisticsError("All MetricStats values must be non-null"));
        }
        if (min.compareTo(max) > 0) {
            return Either.left(new DomainError.StatisticsError(
                    "min (%s) must be <= max (%s)".formatted(min, max)
            ));
        }
        if (median.compareTo(min) < 0 || median.compareTo(max) > 0) {
            return Either.left(new DomainError.StatisticsError(
                    "median (%s) must lie within [%s, %s]".formatted(median, min, max)
            ));
        }
        if (average.compareTo(min) < 0 || average.compareTo(max) > 0) {
            return Either.left(new DomainError.StatisticsError(
                    "average (%s) must lie within [%s, %s]".formatted(average, min, max)
            ));
        }
        return Either.right(new MetricStats(average, median, min, max));
    }
}
