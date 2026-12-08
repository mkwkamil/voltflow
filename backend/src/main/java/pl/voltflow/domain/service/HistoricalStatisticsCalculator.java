package pl.voltflow.domain.service;

import io.vavr.control.Either;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.analytics.MetricStats;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ScheduleSummary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Computes average, median, min and max over historical daily schedules (FR-09) for:
 * netCostPln, netCostEur (scale 2) and selfConsumptionRatio, pvProductionKwh, gridImportKwh (scale 4).
 *
 * <p>Median rule after ascending sort: {@code sorted[n / 2]} for odd n,
 * {@code (sorted[n/2 - 1] + sorted[n/2]) / 2} for even n. All rounding uses {@link RoundingMode#HALF_UP}.
 * {@code daysCount} is the number of schedules; {@code fromDate}/{@code toDate} are the earliest and
 * latest schedule dates. Stateless and thread-safe.
 */
public final class HistoricalStatisticsCalculator {

    private static final int MONEY_SCALE = Money.SCALE;
    private static final int ENERGY_SCALE = ScheduleSummary.SCALE;
    private static final BigDecimal TWO = new BigDecimal("2");

    public Either<DomainError, HistoricalStatistics> calculate(List<DailySchedule> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return Either.left(new DomainError.StatisticsError("Cannot compute statistics for an empty list of days"));
        }
        for (DailySchedule schedule : schedules) {
            if (schedule == null) {
                return Either.left(new DomainError.StatisticsError("Schedule entry must not be null"));
            }
        }
        List<ScheduleSummary> summaries = schedules.stream().map(DailySchedule::summary).toList();
        LocalDate from = schedules.stream().map(DailySchedule::date).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate to = schedules.stream().map(DailySchedule::date).max(Comparator.naturalOrder()).orElseThrow();

        return stats(summaries, s -> s.netCostPln().amount(), MONEY_SCALE).flatMap(netCostPln ->
                stats(summaries, s -> s.netCostEur().amount(), MONEY_SCALE).flatMap(netCostEur ->
                        stats(summaries, ScheduleSummary::selfConsumptionRatio, ENERGY_SCALE).flatMap(selfConsumption ->
                                stats(summaries, ScheduleSummary::totalPvProductionKwh, ENERGY_SCALE).flatMap(pv ->
                                        stats(summaries, ScheduleSummary::totalGridImportKwh, ENERGY_SCALE).flatMap(gridImport ->
                                                HistoricalStatistics.of(
                                                        schedules.size(),
                                                        from,
                                                        to,
                                                        netCostPln,
                                                        netCostEur,
                                                        selfConsumption,
                                                        pv,
                                                        gridImport))))));
    }

    private static Either<DomainError, MetricStats> stats(
            List<ScheduleSummary> summaries,
            Function<ScheduleSummary, BigDecimal> metric,
            int scale
    ) {
        List<BigDecimal> sorted = new ArrayList<>(summaries.size());
        for (ScheduleSummary summary : summaries) {
            sorted.add(metric.apply(summary));
        }
        sorted.sort(Comparator.naturalOrder());

        int n = sorted.size();
        BigDecimal sum = sorted.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = sum.divide(BigDecimal.valueOf(n), scale, RoundingMode.HALF_UP);
        BigDecimal median = n % 2 == 1
                ? sorted.get(n / 2).setScale(scale, RoundingMode.HALF_UP)
                : sorted.get(n / 2 - 1).add(sorted.get(n / 2)).divide(TWO, scale, RoundingMode.HALF_UP);
        BigDecimal min = sorted.getFirst().setScale(scale, RoundingMode.HALF_UP);
        BigDecimal max = sorted.getLast().setScale(scale, RoundingMode.HALF_UP);
        return MetricStats.of(average, median, min, max);
    }
}
