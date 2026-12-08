package pl.voltflow.domain.service;

import io.vavr.control.Either;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ScheduleSummary;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Compares two optimized schedules for the same day, e.g. without vs with energy storage (FR-07).
 *
 * <pre>
 * savingsPln              = baseline.netCostPln - alternative.netCostPln
 * savingsEur              = baseline.netCostEur - alternative.netCostEur
 * savingsPercent          = savingsPln / baseline.netCostPln * 100   (0.00 when baseline <= 0)
 * selfConsumptionDelta    = alternative.selfConsumptionRatio - baseline.selfConsumptionRatio
 * gridImportDeltaKwh      = alternative.totalGridImportKwh - baseline.totalGridImportKwh
 * peakHoursImportDeltaKwh = alternative.peakHoursImportKwh - baseline.peakHoursImportKwh
 * </pre>
 *
 * Positive savings mean the alternative is cheaper. Stateless and thread-safe.
 */
public final class ScenarioComparator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public Either<DomainError, ScenarioComparison> compare(
            String baselineLabel,
            DailySchedule baseline,
            String alternativeLabel,
            DailySchedule alternative
    ) {
        if (baseline == null || alternative == null) {
            return Either.left(new DomainError.ScheduleError("Both schedules must be provided for comparison"));
        }
        if (!baseline.date().equals(alternative.date())) {
            return Either.left(new DomainError.ScheduleError(
                    "Cannot compare schedules for different days: %s vs %s"
                            .formatted(baseline.date(), alternative.date())));
        }
        ScheduleSummary base = baseline.summary();
        ScheduleSummary alt = alternative.summary();

        return base.netCostPln().subtract(alt.netCostPln()).flatMap(savingsPln ->
                base.netCostEur().subtract(alt.netCostEur()).flatMap(savingsEur ->
                        ScenarioComparison.of(
                                baselineLabel,
                                alternativeLabel,
                                base.netCostPln(),
                                alt.netCostPln(),
                                savingsPln,
                                savingsEur,
                                savingsPercent(savingsPln, base.netCostPln()),
                                alt.selfConsumptionRatio().subtract(base.selfConsumptionRatio()),
                                alt.totalGridImportKwh().subtract(base.totalGridImportKwh()),
                                alt.peakHoursImportKwh().subtract(base.peakHoursImportKwh()))));
    }

    private static BigDecimal savingsPercent(Money savings, Money baselineCost) {
        if (baselineCost.amount().signum() <= 0) {
            return BigDecimal.ZERO.setScale(ScenarioComparison.PERCENT_SCALE, RoundingMode.HALF_UP);
        }
        return savings.amount()
                .multiply(HUNDRED)
                .divide(baselineCost.amount(), ScenarioComparison.PERCENT_SCALE, RoundingMode.HALF_UP);
    }
}
