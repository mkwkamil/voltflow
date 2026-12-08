package pl.voltflow.domain.model.analytics;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Aggregated statistics across multiple historical optimized schedules.
 */
public record HistoricalStatistics(
        int daysCount,
        LocalDate fromDate,
        LocalDate toDate,
        MetricStats netCostPln,
        MetricStats netCostEur,
        MetricStats selfConsumptionRatio,
        MetricStats pvProductionKwh,
        MetricStats gridImportKwh
) {

    public HistoricalStatistics {
        if (daysCount < 1) {
            throw new IllegalArgumentException("daysCount must be >= 1, got: " + daysCount);
        }
        Objects.requireNonNull(fromDate, "fromDate must not be null");
        Objects.requireNonNull(toDate, "toDate must not be null");
        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException(
                    "fromDate (%s) must not be after toDate (%s)".formatted(fromDate, toDate)
            );
        }
        Objects.requireNonNull(netCostPln, "netCostPln must not be null");
        Objects.requireNonNull(netCostEur, "netCostEur must not be null");
        Objects.requireNonNull(selfConsumptionRatio, "selfConsumptionRatio must not be null");
        Objects.requireNonNull(pvProductionKwh, "pvProductionKwh must not be null");
        Objects.requireNonNull(gridImportKwh, "gridImportKwh must not be null");
    }

    public static Either<DomainError, HistoricalStatistics> of(
            int daysCount,
            LocalDate fromDate,
            LocalDate toDate,
            MetricStats netCostPln,
            MetricStats netCostEur,
            MetricStats selfConsumptionRatio,
            MetricStats pvProductionKwh,
            MetricStats gridImportKwh
    ) {
        if (daysCount < 1) {
            return Either.left(new DomainError.StatisticsError("daysCount must be >= 1, got: " + daysCount));
        }
        if (fromDate == null || toDate == null) {
            return Either.left(new DomainError.StatisticsError("fromDate and toDate must not be null"));
        }
        if (fromDate.isAfter(toDate)) {
            return Either.left(new DomainError.StatisticsError(
                    "fromDate (%s) must not be after toDate (%s)".formatted(fromDate, toDate)
            ));
        }
        if (netCostPln == null || netCostEur == null || selfConsumptionRatio == null
                || pvProductionKwh == null || gridImportKwh == null) {
            return Either.left(new DomainError.StatisticsError("All MetricStats fields must be non-null"));
        }
        return Either.right(new HistoricalStatistics(
                daysCount,
                fromDate,
                toDate,
                netCostPln,
                netCostEur,
                selfConsumptionRatio,
                pvProductionKwh,
                gridImportKwh
        ));
    }
}
