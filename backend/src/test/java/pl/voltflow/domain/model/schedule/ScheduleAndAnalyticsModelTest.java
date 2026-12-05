package pl.voltflow.domain.model.schedule;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.analytics.MetricStats;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScheduleAndAnalyticsModelTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 20);

    @Test
    void exportFormatAndExportedScheduleCloneBytesDefensively() {
        assertThat(ExportFormat.CSV.fileExtension()).isEqualTo("csv");
        assertThat(ExportFormat.CSV.mediaType()).isEqualTo("text/csv");
        assertThat(ExportFormat.JSON.fileExtension()).isEqualTo("json");
        assertThat(ExportFormat.JSON.mediaType()).isEqualTo("application/json");

        byte[] sourceBytes = "slot_index,net_cost_pln".getBytes(StandardCharsets.UTF_8);
        Either<DomainError, ExportedSchedule> exportedEither = ExportedSchedule.of(
                "voltflow-schedule.csv",
                ExportFormat.CSV,
                sourceBytes
        );
        assertThat(exportedEither.isRight()).isTrue();
        ExportedSchedule exported = exportedEither.get();

        // Mutating caller buffer and returned buffer must not affect the record's internal array
        sourceBytes[0] = 'X';
        byte[] firstRead = exported.content();
        firstRead[1] = 'Y';

        assertThat(new String(exported.content(), StandardCharsets.UTF_8)).isEqualTo("slot_index,net_cost_pln");
        assertThat(exported).isEqualTo(new ExportedSchedule(
                "voltflow-schedule.csv",
                ExportFormat.CSV,
                "slot_index,net_cost_pln".getBytes(StandardCharsets.UTF_8)
        ));
        assertThat(ExportedSchedule.of(" ", ExportFormat.CSV, sourceBytes).isLeft()).isTrue();
    }

    @Test
    void scheduleSlotSupportsNegativeNetCostAndRejectsInvalidCurrenciesOrSoc() {
        TimeSlot slot = new TimeSlot(DATE, 48);

        Either<DomainError, ScheduleSlot> validEither = ScheduleSlot.of(
                slot,
                new BigDecimal("1.5000"),
                new BigDecimal("0.1000"),
                new BigDecimal("0.4000"),
                BigDecimal.ZERO,
                new BigDecimal("0.5000"),
                BigDecimal.ZERO,
                new BigDecimal("55.0000"),
                BigDecimal.ZERO,
                new BigDecimal("0.5000"),
                Money.pln("0.00"),
                Money.pln("0.25"),
                Money.pln("-0.25"),
                Money.eur("-0.06"),
                GridLoadStatus.RECOMMENDED_USE,
                List.of("Dishwasher")
        );

        assertThat(validEither.isRight()).isTrue();
        assertThat(validEither.get().totalConsumptionKwh()).isEqualByComparingTo("0.5000");

        // Wrong currency on netCostEur (PLN instead of EUR)
        Either<DomainError, ScheduleSlot> wrongCurrency = ScheduleSlot.of(
                slot,
                BigDecimal.ZERO,
                new BigDecimal("0.10"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("50"),
                new BigDecimal("0.10"),
                BigDecimal.ZERO,
                Money.pln("0.10"),
                Money.pln("0.00"),
                Money.pln("0.10"),
                Money.pln("0.10"),
                GridLoadStatus.NORMAL,
                List.of()
        );
        assertThat(wrongCurrency.isLeft()).isTrue();

        // SoC > 100
        Either<DomainError, ScheduleSlot> invalidSoc = ScheduleSlot.of(
                slot,
                BigDecimal.ZERO,
                new BigDecimal("0.10"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("101"),
                new BigDecimal("0.10"),
                BigDecimal.ZERO,
                Money.pln("0.10"),
                Money.pln("0.00"),
                Money.pln("0.10"),
                Money.eur("0.02"),
                GridLoadStatus.NORMAL,
                List.of()
        );
        assertThat(invalidSoc.isLeft()).isTrue();
    }

    @Test
    void scheduleSummaryFromSlotsAggregatesPeakHoursAndHandlesZeroPv() {
        ScheduleSlot peakSlot = buildSlot(DATE, 70, BigDecimal.ZERO, new BigDecimal("0.5000"),
                new BigDecimal("0.5000"), BigDecimal.ZERO, Money.pln("0.60"), Money.pln("0.00"),
                Money.pln("0.60"), Money.eur("0.14"), GridLoadStatus.SAVING_REQUIRED);
        ScheduleSlot offPeakSlot = buildSlot(DATE, 10, BigDecimal.ZERO, new BigDecimal("0.2500"),
                new BigDecimal("0.2500"), BigDecimal.ZERO, Money.pln("0.20"), Money.pln("0.00"),
                Money.pln("0.20"), Money.eur("0.05"), GridLoadStatus.NORMAL);

        Either<DomainError, ScheduleSummary> zeroPvSummary = ScheduleSummary.fromSlots(List.of(peakSlot, offPeakSlot));
        assertThat(zeroPvSummary.isRight()).isTrue();
        ScheduleSummary summary = zeroPvSummary.get();
        assertThat(summary.totalPvProductionKwh()).isEqualByComparingTo("0.0000");
        assertThat(summary.selfConsumptionRatio()).isEqualByComparingTo("0.0000");
        assertThat(summary.peakHoursImportKwh()).isEqualByComparingTo("0.5000");
        assertThat(summary.totalGridImportKwh()).isEqualByComparingTo("0.7500");
        assertThat(summary.netCostPln()).isEqualTo(Money.pln("0.80"));
        assertThat(summary.netCostEur()).isEqualTo(Money.eur("0.19"));

        // With PV: 2.0000 produced, 0.5000 exported -> selfConsumptionRatio = 0.7500
        ScheduleSlot sunnySlot = buildSlot(DATE, 48, new BigDecimal("2.0000"), new BigDecimal("1.5000"),
                BigDecimal.ZERO, new BigDecimal("0.5000"), Money.pln("0.00"), Money.pln("0.30"),
                Money.pln("-0.30"), Money.eur("-0.07"), GridLoadStatus.RECOMMENDED_USE);
        Either<DomainError, ScheduleSummary> sunnySummary = ScheduleSummary.fromSlots(List.of(sunnySlot));
        assertThat(sunnySummary.isRight()).isTrue();
        assertThat(sunnySummary.get().selfConsumptionRatio()).isEqualByComparingTo("0.7500");

        Either<DomainError, ScheduleSummary> empty = ScheduleSummary.fromSlots(List.of());
        assertThat(empty.isLeft()).isTrue();
        assertThat(empty.getLeft()).isInstanceOf(DomainError.ScheduleError.class);
    }

    @Test
    void dailyScheduleValidatesExactly96SortedSlotsAndRejectsGapsOrDuplicates() {
        List<ScheduleSlot> slots = build96Slots(DATE);
        List<ScheduleSlot> shuffled = new ArrayList<>(slots);
        Collections.reverse(shuffled);

        UUID scheduleId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        Either<DomainError, DailySchedule> built = DailySchedule.of(
                scheduleId,
                profileId,
                DATE,
                OptimizationMode.LOWEST_COST,
                shuffled,
                List.of()
        );

        assertThat(built.isRight()).isTrue();
        DailySchedule schedule = built.get();
        assertThat(schedule.slots()).hasSize(96);
        assertThat(schedule.slots().getFirst().slot().index()).isZero();
        assertThat(schedule.slots().getLast().slot().index()).isEqualTo(95);

        // Fewer than 96 slots
        List<ScheduleSlot> tooFew = slots.subList(0, 95);
        Either<DomainError, DailySchedule> tooFewResult = DailySchedule.of(
                scheduleId,
                profileId,
                DATE,
                OptimizationMode.LOWEST_COST,
                tooFew,
                List.of()
        );
        assertThat(tooFewResult.isLeft()).isTrue();
        assertThat(tooFewResult.getLeft()).isInstanceOf(DomainError.ScheduleError.class);

        // Duplicate slot index (replace index 95 with duplicate index 0)
        List<ScheduleSlot> duplicateIndex = new ArrayList<>(slots);
        duplicateIndex.set(95, slots.getFirst());
        Either<DomainError, DailySchedule> duplicateResult = DailySchedule.of(
                scheduleId,
                profileId,
                DATE,
                OptimizationMode.LOWEST_COST,
                duplicateIndex,
                List.of()
        );
        assertThat(duplicateResult.isLeft()).isTrue();

        // Wrong date in one slot
        List<ScheduleSlot> wrongDate = new ArrayList<>(slots);
        wrongDate.set(0, buildSlot(DATE.plusDays(1), 0, BigDecimal.ZERO, new BigDecimal("0.1"),
                new BigDecimal("0.1"), BigDecimal.ZERO, Money.pln("0.10"), Money.pln("0.00"),
                Money.pln("0.10"), Money.eur("0.02"), GridLoadStatus.NORMAL));
        Either<DomainError, DailySchedule> wrongDateResult = DailySchedule.of(
                scheduleId,
                profileId,
                DATE,
                OptimizationMode.LOWEST_COST,
                wrongDate,
                List.of()
        );
        assertThat(wrongDateResult.isLeft()).isTrue();
    }

    @Test
    void analyticsModelsSupportNegativeSavingsAndValidateBounds() {
        Either<DomainError, ScenarioComparison> negativeSavings = ScenarioComparison.of(
                "No battery",
                "With battery",
                Money.pln("10.00"),
                Money.pln("12.00"),
                Money.pln("-2.00"),
                Money.eur("-0.46"),
                new BigDecimal("-20.00"),
                new BigDecimal("0.0500"),
                new BigDecimal("-1.2000"),
                new BigDecimal("-0.8000")
        );
        assertThat(negativeSavings.isRight()).isTrue();
        assertThat(negativeSavings.get().savingsPln().isNegative()).isTrue();

        Either<DomainError, MetricStats> statsEither = MetricStats.of(
                new BigDecimal("12.50"),
                new BigDecimal("11.00"),
                new BigDecimal("-5.00"),
                new BigDecimal("30.00")
        );
        assertThat(statsEither.isRight()).isTrue();
        MetricStats stats = statsEither.get();

        // min > max
        assertThat(MetricStats.of(
                new BigDecimal("5"),
                new BigDecimal("5"),
                new BigDecimal("10"),
                new BigDecimal("2")
        ).isLeft()).isTrue();

        Either<DomainError, HistoricalStatistics> historyEither = HistoricalStatistics.of(
                7,
                DATE.minusDays(6),
                DATE,
                stats,
                MetricStats.of(new BigDecimal("2.90"), new BigDecimal("2.55"),
                        new BigDecimal("-1.15"), new BigDecimal("7.00")).get(),
                MetricStats.of(new BigDecimal("0.6000"), new BigDecimal("0.6200"),
                        new BigDecimal("0.2000"), new BigDecimal("0.9500")).get(),
                MetricStats.of(new BigDecimal("18.0000"), new BigDecimal("19.0000"),
                        new BigDecimal("2.0000"), new BigDecimal("32.0000")).get(),
                MetricStats.of(new BigDecimal("8.0000"), new BigDecimal("7.5000"),
                        new BigDecimal("1.0000"), new BigDecimal("15.0000")).get()
        );
        assertThat(historyEither.isRight()).isTrue();

        assertThat(HistoricalStatistics.of(
                0,
                DATE,
                DATE,
                stats,
                stats,
                stats,
                stats,
                stats
        ).isLeft()).isTrue();

        assertThatThrownBy(() -> new HistoricalStatistics(
                3,
                DATE.plusDays(1),
                DATE,
                stats,
                stats,
                stats,
                stats,
                stats
        )).isInstanceOf(IllegalArgumentException.class);
    }

    private static List<ScheduleSlot> build96Slots(LocalDate date) {
        List<ScheduleSlot> result = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            result.add(buildSlot(
                    date,
                    i,
                    BigDecimal.ZERO,
                    new BigDecimal("0.1000"),
                    new BigDecimal("0.1000"),
                    BigDecimal.ZERO,
                    Money.pln("0.10"),
                    Money.pln("0.00"),
                    Money.pln("0.10"),
                    Money.eur("0.02"),
                    GridLoadStatus.NORMAL
            ));
        }
        return result;
    }

    private static ScheduleSlot buildSlot(
            LocalDate date,
            int index,
            BigDecimal pvKwh,
            BigDecimal baseLoadKwh,
            BigDecimal importKwh,
            BigDecimal exportKwh,
            Money importCostPln,
            Money exportRevenuePln,
            Money netCostPln,
            Money netCostEur,
            GridLoadStatus status
    ) {
        return new ScheduleSlot(
                new TimeSlot(date, index),
                pvKwh,
                baseLoadKwh,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("50.0000"),
                importKwh,
                exportKwh,
                importCostPln,
                exportRevenuePln,
                netCostPln,
                netCostEur,
                status,
                List.of()
        );
    }
}
