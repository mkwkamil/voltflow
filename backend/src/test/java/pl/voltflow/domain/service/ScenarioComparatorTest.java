package pl.voltflow.domain.service;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.voltflow.domain.service.ScheduleFixtures.schedule;

class ScenarioComparatorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 7, 10);

    private final ScenarioComparator comparator = new ScenarioComparator();

    @Test
    void scenarioWithStorageIsCheaperThanBaseline() {
        // baseline: PV 20, import 12 (peak 4), export 8 -> self-consumption 0.6
        DailySchedule withoutStorage = schedule(DATE, "20", "12", "8", "4", "10.00", "2.40");
        // with storage: PV 20, import 6 (peak 1), export 2 -> self-consumption 0.9
        DailySchedule withStorage = schedule(DATE, "20", "6", "2", "1", "7.50", "1.80");

        ScenarioComparison result = compareOk(withoutStorage, withStorage);

        assertThat(result.baselineLabel()).isEqualTo("Without storage");
        assertThat(result.alternativeLabel()).isEqualTo("With storage");
        assertThat(result.baselineNetCostPln().amount()).isEqualByComparingTo("10.00");
        assertThat(result.alternativeNetCostPln().amount()).isEqualByComparingTo("7.50");
        assertThat(result.savingsPln().amount()).isEqualByComparingTo("2.50");
        assertThat(result.savingsEur().amount()).isEqualByComparingTo("0.60");
        assertThat(result.savingsPercent()).isEqualByComparingTo("25.00");
        assertThat(result.selfConsumptionDelta()).isEqualByComparingTo("0.3000");
        assertThat(result.gridImportDeltaKwh()).isEqualByComparingTo("-6.0000");
        assertThat(result.peakHoursImportDeltaKwh()).isEqualByComparingTo("-3.0000");
    }

    @Test
    void moreExpensiveAlternativeGivesNegativeSavingsAndPercent() {
        DailySchedule baseline = schedule(DATE, "8.00", "1.90");
        DailySchedule alternative = schedule(DATE, "10.00", "2.40");

        ScenarioComparison result = compareOk(baseline, alternative);

        assertThat(result.savingsPln().amount()).isEqualByComparingTo("-2.00");
        assertThat(result.savingsEur().amount()).isEqualByComparingTo("-0.50");
        assertThat(result.savingsPercent()).isEqualByComparingTo("-25.00");
    }

    @Test
    void savingsPercentIsRoundedHalfUpToTwoDecimals() {
        DailySchedule baseline = schedule(DATE, "3.00", "0.70");
        DailySchedule alternative = schedule(DATE, "2.00", "0.47");

        // 1 / 3 * 100 = 33.333... -> 33.33
        assertThat(compareOk(baseline, alternative).savingsPercent()).isEqualByComparingTo("33.33");
    }

    @Test
    void zeroBaselineCostGivesZeroPercentWithoutArithmeticException() {
        DailySchedule baseline = schedule(DATE, "0.00", "0.00");
        DailySchedule alternative = schedule(DATE, "-1.20", "-0.28");

        ScenarioComparison result = compareOk(baseline, alternative);

        assertThat(result.savingsPln().amount()).isEqualByComparingTo("1.20");
        assertThat(result.savingsPercent()).isEqualByComparingTo("0.00");
    }

    @Test
    void negativeBaselineCostFromNetBillingGivesZeroPercent() {
        DailySchedule baseline = schedule(DATE, "-2.00", "-0.47");
        DailySchedule alternative = schedule(DATE, "-3.50", "-0.82");

        ScenarioComparison result = compareOk(baseline, alternative);

        assertThat(result.savingsPln().amount()).isEqualByComparingTo("1.50");
        assertThat(result.savingsEur().amount()).isEqualByComparingTo("0.35");
        assertThat(result.savingsPercent()).isEqualByComparingTo("0.00");
    }

    @Test
    void identicalSchedulesGiveZeroDifferences() {
        DailySchedule baseline = schedule(DATE, "5.00", "1.20");

        ScenarioComparison result = compareOk(baseline, schedule(DATE, "5.00", "1.20"));

        assertThat(result.savingsPln().isZero()).isTrue();
        assertThat(result.savingsPercent()).isEqualByComparingTo("0");
        assertThat(result.selfConsumptionDelta()).isEqualByComparingTo("0");
        assertThat(result.gridImportDeltaKwh()).isEqualByComparingTo("0");
    }

    @Test
    void schedulesForDifferentDaysAreRejectedWithScheduleError() {
        Either<DomainError, ScenarioComparison> result = comparator.compare(
                "A", schedule(DATE, "5.00", "1.20"), "B", schedule(DATE.plusDays(1), "4.00", "0.95"));

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ScheduleError.class);
    }

    @Test
    void missingScheduleIsRejectedWithScheduleError() {
        Either<DomainError, ScenarioComparison> result = comparator.compare("A", schedule(DATE, "5.00", "1.20"), "B", null);

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ScheduleError.class);
    }

    @Test
    void blankLabelIsRejectedWithValidationError() {
        Either<DomainError, ScenarioComparison> result = comparator.compare(
                " ", schedule(DATE, "5.00", "1.20"), "B", schedule(DATE, "4.00", "0.95"));

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    private ScenarioComparison compareOk(DailySchedule baseline, DailySchedule alternative) {
        Either<DomainError, ScenarioComparison> result =
                comparator.compare("Without storage", baseline, "With storage", alternative);
        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        return result.get();
    }
}
