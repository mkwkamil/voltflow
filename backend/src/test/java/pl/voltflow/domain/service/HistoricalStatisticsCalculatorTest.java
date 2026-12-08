package pl.voltflow.domain.service;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.voltflow.domain.service.ScheduleFixtures.schedule;

class HistoricalStatisticsCalculatorTest {

    private static final LocalDate START = LocalDate.of(2026, 8, 1);

    private final HistoricalStatisticsCalculator calculator = new HistoricalStatisticsCalculator();

    @Test
    void oddNumberOfDaysUsesMiddleValueAsMedian() {
        List<DailySchedule> days = new ArrayList<>(List.of(
                schedule(START, "10", "5", "2", "1", "3.00", "0.70"),
                schedule(START.plusDays(1), "20", "4", "4", "1", "1.00", "0.24"),
                schedule(START.plusDays(2), "5", "8", "0", "2", "7.00", "1.65"),
                schedule(START.plusDays(3), "15", "6", "3", "1", "2.00", "0.47"),
                schedule(START.plusDays(4), "0", "10", "0", "3", "12.00", "2.83")));
        Collections.shuffle(days, new java.util.Random(3));

        HistoricalStatistics stats = calculateOk(days);

        assertThat(stats.daysCount()).isEqualTo(5);
        assertThat(stats.fromDate()).isEqualTo(START);
        assertThat(stats.toDate()).isEqualTo(START.plusDays(4));
        // net cost PLN sorted: 1, 2, 3, 7, 12 -> avg 25/5 = 5.00, median 3.00
        assertThat(stats.netCostPln().average()).isEqualByComparingTo("5.00");
        assertThat(stats.netCostPln().median()).isEqualByComparingTo("3.00");
        assertThat(stats.netCostPln().min()).isEqualByComparingTo("1.00");
        assertThat(stats.netCostPln().max()).isEqualByComparingTo("12.00");
        // net cost EUR sorted: 0.24, 0.47, 0.70, 1.65, 2.83 -> avg 5.89/5 = 1.178 -> 1.18
        assertThat(stats.netCostEur().average()).isEqualByComparingTo("1.18");
        assertThat(stats.netCostEur().median()).isEqualByComparingTo("0.70");
        // PV sorted: 0, 5, 10, 15, 20 -> avg 10, median 10
        assertThat(stats.pvProductionKwh().average()).isEqualByComparingTo("10.0000");
        assertThat(stats.pvProductionKwh().median()).isEqualByComparingTo("10.0000");
        assertThat(stats.pvProductionKwh().min()).isEqualByComparingTo("0");
        assertThat(stats.pvProductionKwh().max()).isEqualByComparingTo("20.0000");
        // grid import sorted: 4, 5, 6, 8, 10 -> avg 6.6, median 6
        assertThat(stats.gridImportKwh().average()).isEqualByComparingTo("6.6000");
        assertThat(stats.gridImportKwh().median()).isEqualByComparingTo("6.0000");
        // self-consumption: 0.8, 0.8, 1.0, 0.8, 0 -> sorted 0, 0.8, 0.8, 0.8, 1.0 -> avg 0.68, median 0.8
        assertThat(stats.selfConsumptionRatio().average()).isEqualByComparingTo("0.6800");
        assertThat(stats.selfConsumptionRatio().median()).isEqualByComparingTo("0.8000");
        assertThat(stats.selfConsumptionRatio().min()).isEqualByComparingTo("0");
        assertThat(stats.selfConsumptionRatio().max()).isEqualByComparingTo("1.0000");
    }

    @Test
    void evenNumberOfDaysUsesAverageOfTwoMiddleValuesAsMedian() {
        List<DailySchedule> days = List.of(
                schedule(START, "4.00", "0.90"),
                schedule(START.plusDays(1), "1.00", "0.25"),
                schedule(START.plusDays(2), "9.00", "2.10"),
                schedule(START.plusDays(3), "2.00", "0.45"));

        HistoricalStatistics stats = calculateOk(days);

        assertThat(stats.daysCount()).isEqualTo(4);
        // sorted 1, 2, 4, 9 -> median (2 + 4) / 2 = 3.00, avg 16/4 = 4.00
        assertThat(stats.netCostPln().median()).isEqualByComparingTo("3.00");
        assertThat(stats.netCostPln().average()).isEqualByComparingTo("4.00");
        // sorted 0.25, 0.45, 0.90, 2.10 -> median (0.45 + 0.90) / 2 = 0.675 -> 0.68 (HALF_UP)
        assertThat(stats.netCostEur().median()).isEqualByComparingTo("0.68");
    }

    @Test
    void singleDayHasAllStatisticsEqual() {
        HistoricalStatistics stats = calculateOk(List.of(schedule(START, "6.40", "1.51")));

        assertThat(stats.daysCount()).isEqualTo(1);
        assertThat(stats.fromDate()).isEqualTo(stats.toDate());
        assertThat(stats.netCostPln().average()).isEqualByComparingTo("6.40");
        assertThat(stats.netCostPln().median()).isEqualByComparingTo("6.40");
        assertThat(stats.netCostPln().min()).isEqualByComparingTo("6.40");
        assertThat(stats.netCostPln().max()).isEqualByComparingTo("6.40");
    }

    @Test
    void negativeNetCostsFromNetBillingAreHandled() {
        List<DailySchedule> days = List.of(
                schedule(START, "-3.00", "-0.70"),
                schedule(START.plusDays(1), "-1.00", "-0.24"),
                schedule(START.plusDays(2), "2.00", "0.47"));

        HistoricalStatistics stats = calculateOk(days);

        // sorted -3, -1, 2 -> avg -2/3 = -0.666.. -> -0.67, median -1.00
        assertThat(stats.netCostPln().average()).isEqualByComparingTo("-0.67");
        assertThat(stats.netCostPln().median()).isEqualByComparingTo("-1.00");
        assertThat(stats.netCostPln().min()).isEqualByComparingTo("-3.00");
        assertThat(stats.netCostPln().max()).isEqualByComparingTo("2.00");
    }

    @Test
    void emptyListIsRejectedWithStatisticsError() {
        assertStatisticsError(calculator.calculate(List.of()));
        assertStatisticsError(calculator.calculate(null));
    }

    @Test
    void nullEntryIsRejectedWithStatisticsError() {
        List<DailySchedule> days = new ArrayList<>();
        days.add(schedule(START, "1.00", "0.24"));
        days.add(null);

        assertStatisticsError(calculator.calculate(days));
    }

    private HistoricalStatistics calculateOk(List<DailySchedule> days) {
        Either<DomainError, HistoricalStatistics> result = calculator.calculate(days);
        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        return result.get();
    }

    private static void assertStatisticsError(Either<DomainError, ?> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.StatisticsError.class);
    }
}
