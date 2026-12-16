package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.port.in.GetMarketPricesQuery.MarketPricesView;
import pl.voltflow.domain.port.in.OptimizeScheduleCommand;
import pl.voltflow.domain.port.out.ScheduleExportPort;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.HistoricalStatisticsCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.voltflow.application.usecase.InMemoryPorts.DATE;

/**
 * The smaller use cases of stage 3 (A4): profiles, statistics, export, schedule queries and market prices.
 */
class ApplicationServicesTest {

    private final UUID profileId = UUID.randomUUID();
    private final InMemoryPorts.Profiles profiles = new InMemoryPorts.Profiles().with(InMemoryPorts.fullProfile(profileId));
    private final InMemoryPorts.Schedules schedules = new InMemoryPorts.Schedules();
    private final InMemoryPorts.Market market = new InMemoryPorts.Market();
    private final InMemoryPorts.Rates rates = new InMemoryPorts.Rates();

    /** Stores a real optimized schedule for {@code date} and returns it. */
    private DailySchedule storedSchedule(LocalDate date, OptimizationMode mode) {
        return new OptimizeScheduleService(profiles, schedules, market, rates, new InMemoryPorts.Solar(),
                new EnergyPriceCalculator(), new PvProductionCalculator(), new NegativePriceAdvisor(),
                new ScheduleOptimizer())
                .optimize(new OptimizeScheduleCommand(profileId, date, mode))
                .get();
    }

    @Nested
    class ManageHouseholdProfile {

        private final ManageHouseholdProfileService service = new ManageHouseholdProfileService(profiles);

        @Test
        void savesAndReadsProfiles() {
            HouseholdProfile bare = InMemoryPorts.bareProfile(UUID.randomUUID());

            assertThat(service.save(bare).get()).isEqualTo(bare);
            assertThat(service.findById(bare.id()).get()).isEqualTo(Option.some(bare));
            assertThat(service.findAll().get()).extracting(HouseholdProfile::id).containsExactly(profileId, bare.id());
        }

        @Test
        void unknownIdGivesEmptyOption() {
            assertThat(service.findById(UUID.randomUUID()).get().isEmpty()).isTrue();
        }

        @Test
        void missingInputGivesValidationErrorAndRepositoryErrorsArePropagated() {
            assertThat(service.save(null).getLeft()).isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.findById(null).getLeft()).isInstanceOf(DomainError.ValidationError.class);

            profiles.failure = InMemoryPorts.externalError("POSTGRESQL");
            assertThat(service.findAll().getLeft()).isEqualTo(profiles.failure);
        }
    }

    @Nested
    class GetHistoricalStats {

        private final GetHistoricalStatsService service =
                new GetHistoricalStatsService(schedules, new HistoricalStatisticsCalculator());

        @Test
        void computesStatisticsOverStoredDaysInRange() {
            DailySchedule first = storedSchedule(DATE, OptimizationMode.LOWEST_COST);
            DailySchedule second = storedSchedule(DATE.plusDays(1), OptimizationMode.MAX_SELF_CONSUMPTION);
            storedSchedule(DATE.plusDays(5), OptimizationMode.GRID_RELIEF);

            HistoricalStatistics stats = service.getStatistics(profileId, DATE, DATE.plusDays(2)).get();

            assertThat(stats.daysCount()).isEqualTo(2);
            assertThat(stats.fromDate()).isEqualTo(DATE);
            assertThat(stats.toDate()).isEqualTo(DATE.plusDays(1));
            BigDecimal firstCost = first.summary().netCostPln().amount();
            BigDecimal secondCost = second.summary().netCostPln().amount();
            assertThat(stats.netCostPln().min()).isEqualByComparingTo(firstCost.min(secondCost));
            assertThat(stats.netCostPln().max()).isEqualByComparingTo(firstCost.max(secondCost));
        }

        @Test
        void emptyRangeGivesStatisticsError() {
            assertThat(service.getStatistics(profileId, DATE, DATE.plusDays(7)).getLeft())
                    .isInstanceOf(DomainError.StatisticsError.class);
        }

        @Test
        void invalidInputGivesValidationErrorAndRepositoryErrorsArePropagated() {
            assertThat(service.getStatistics(null, DATE, DATE).getLeft()).isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.getStatistics(profileId, DATE, null).getLeft()).isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.getStatistics(profileId, DATE.plusDays(1), DATE).getLeft())
                    .isInstanceOf(DomainError.ValidationError.class);

            schedules.failure = InMemoryPorts.externalError("POSTGRESQL");
            assertThat(service.getStatistics(profileId, DATE, DATE).getLeft()).isEqualTo(schedules.failure);
        }
    }

    @Nested
    class ExportSchedule {

        private final List<String> exportedIds = new java.util.ArrayList<>();
        private final ScheduleExportPort exporter = (schedule, format) -> {
            exportedIds.add(schedule.id().toString());
            return Either.right(new ExportedSchedule("schedule-" + schedule.date() + "." + format.name().toLowerCase(),
                    format, schedule.id().toString().getBytes(StandardCharsets.UTF_8)));
        };
        private final ExportScheduleService service = new ExportScheduleService(schedules, exporter);

        @Test
        void exportsStoredSchedule() {
            DailySchedule schedule = storedSchedule(DATE, OptimizationMode.LOWEST_COST);

            ExportedSchedule exported = service.export(schedule.id(), ExportFormat.CSV).get();

            assertThat(exported.format()).isEqualTo(ExportFormat.CSV);
            assertThat(exported.fileName()).isEqualTo("schedule-" + DATE + ".csv");
            assertThat(new String(exported.content(), StandardCharsets.UTF_8)).isEqualTo(schedule.id().toString());
        }

        @Test
        void unknownScheduleGivesNotFoundErrorWithoutCallingExporter() {
            UUID unknown = UUID.randomUUID();

            Either<DomainError, ExportedSchedule> result = service.export(unknown, ExportFormat.JSON);

            assertThat(result.getLeft()).isInstanceOfSatisfying(DomainError.NotFoundError.class, error -> {
                assertThat(error.resource()).isEqualTo("DailySchedule");
                assertThat(error.identifier()).isEqualTo(unknown.toString());
            });
            assertThat(exportedIds).isEmpty();
        }

        @Test
        void invalidInputGivesValidationErrorAndExporterErrorsArePropagated() {
            DailySchedule schedule = storedSchedule(DATE, OptimizationMode.LOWEST_COST);
            assertThat(service.export(null, ExportFormat.CSV).getLeft()).isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.export(schedule.id(), null).getLeft()).isInstanceOf(DomainError.ValidationError.class);

            DomainError broken = new DomainError.ScheduleError("CSV writer failed");
            ExportScheduleService failing = new ExportScheduleService(schedules, (s, f) -> Either.left(broken));
            assertThat(failing.export(schedule.id(), ExportFormat.CSV).getLeft()).isEqualTo(broken);
        }
    }

    @Nested
    class GetSchedule {

        private final GetScheduleService service = new GetScheduleService(schedules);

        @Test
        void readsStoredSchedulesByIdAndDateRange() {
            DailySchedule first = storedSchedule(DATE, OptimizationMode.LOWEST_COST);
            DailySchedule second = storedSchedule(DATE.plusDays(2), OptimizationMode.LOWEST_COST);
            storedSchedule(DATE.plusDays(9), OptimizationMode.LOWEST_COST);

            assertThat(service.findById(first.id()).get()).isEqualTo(Option.some(first));
            assertThat(service.findById(UUID.randomUUID()).get().isEmpty()).isTrue();
            assertThat(service.findByProfileAndDateRange(profileId, DATE, DATE.plusDays(3)).get())
                    .containsExactly(first, second);
        }

        @Test
        void invalidInputGivesValidationError() {
            assertThat(service.findById(null).getLeft()).isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.findByProfileAndDateRange(null, DATE, DATE).getLeft())
                    .isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.findByProfileAndDateRange(profileId, DATE.plusDays(1), DATE).getLeft())
                    .isInstanceOf(DomainError.ValidationError.class);
        }
    }

    @Nested
    class GetMarketPrices {

        private final GetMarketPricesService service = new GetMarketPricesService(
                market, rates, new EnergyPriceCalculator(), new NegativePriceAdvisor());
        private final FlatTariff g11 = new FlatTariff("G11", new BigDecimal("0.3500"));

        @Test
        void returnsCalculatedPricesForTariffAndNegativeWindows() {
            market.negativeMiddayPrices = true;

            MarketPricesView view = service.getDailyPrices(DATE, g11, VatRate.PL_STANDARD).get();

            assertThat(view.date()).isEqualTo(DATE);
            assertThat(view.exchangeRate().rate()).isEqualByComparingTo("4.25");
            assertThat(view.slots()).hasSize(96);
            assertThat(view.slots().get(0).distributionPlnPerKwh()).isEqualByComparingTo("0.35");
            assertThat(view.negativePriceWindows()).singleElement().satisfies(window -> {
                assertThat(window.startSlot()).isEqualTo(44);
                assertThat(window.endSlot()).isEqualTo(55);
            });
        }

        @Test
        void dayWithoutNegativePricesHasNoWindows() {
            assertThat(service.getDailyPrices(DATE, g11, VatRate.PL_STANDARD).get().negativePriceWindows()).isEmpty();
        }

        @Test
        void externalErrorsAndInvalidInputAreReturnedAsLeft() {
            assertThat(service.getDailyPrices(null, g11, VatRate.PL_STANDARD).getLeft())
                    .isInstanceOf(DomainError.ValidationError.class);
            assertThat(service.getDailyPrices(DATE, null, VatRate.PL_STANDARD).getLeft())
                    .isInstanceOf(DomainError.PricingError.class);

            rates.failure = InMemoryPorts.externalError("NBP");
            assertThat(service.getDailyPrices(DATE, g11, VatRate.PL_STANDARD).getLeft()).isEqualTo(rates.failure);
            market.failure = InMemoryPorts.externalError("PSE");
            assertThat(service.getDailyPrices(DATE, g11, VatRate.PL_STANDARD).getLeft()).isEqualTo(market.failure);
        }
    }
}
