package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import pl.voltflow.domain.port.in.OptimizeScheduleCommand;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.voltflow.application.usecase.InMemoryPorts.DATE;

class OptimizeScheduleServiceTest {

    private final UUID profileId = UUID.randomUUID();
    private final InMemoryPorts.Profiles profiles = new InMemoryPorts.Profiles().with(InMemoryPorts.fullProfile(profileId));
    private final InMemoryPorts.Schedules schedules = new InMemoryPorts.Schedules();
    private final InMemoryPorts.Market market = new InMemoryPorts.Market();
    private final InMemoryPorts.Rates rates = new InMemoryPorts.Rates();
    private final InMemoryPorts.Solar solar = new InMemoryPorts.Solar();

    private final OptimizeScheduleService service = new OptimizeScheduleService(profiles, schedules, market, rates,
            solar, new EnergyPriceCalculator(), new PvProductionCalculator(), new NegativePriceAdvisor(),
            new ScheduleOptimizer());

    @Test
    void optimizesAndStoresScheduleOfHouseholdWithPv() {
        Either<DomainError, DailySchedule> result =
                service.optimize(new OptimizeScheduleCommand(profileId, DATE, OptimizationMode.LOWEST_COST));

        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        DailySchedule schedule = result.get();
        assertThat(schedule.householdProfileId()).isEqualTo(profileId);
        assertThat(schedule.date()).isEqualTo(DATE);
        assertThat(schedule.mode()).isEqualTo(OptimizationMode.LOWEST_COST);
        assertThat(schedule.slots()).hasSize(96);
        assertThat(schedule.summary().totalPvProductionKwh()).isPositive();
        assertThat(schedules.saved).containsExactly(schedule);
        assertThat(market.calls).isEqualTo(1);
        assertThat(rates.calls).isEqualTo(1);
        assertThat(solar.calls).isEqualTo(1);
    }

    @Test
    void householdWithoutPvSkipsSolarForecastAndProducesNothing() {
        UUID bareId = UUID.randomUUID();
        profiles.with(InMemoryPorts.bareProfile(bareId));

        DailySchedule schedule = service.optimize(
                new OptimizeScheduleCommand(bareId, DATE, OptimizationMode.MAX_SELF_CONSUMPTION)).get();

        assertThat(solar.calls).isZero();
        assertThat(schedule.slots()).allSatisfy(slot -> assertThat(slot.pvProductionKwh()).isZero());
        assertThat(schedule.summary().selfConsumptionRatio()).isZero();
    }

    @Test
    void negativePricesProduceRecommendationsStoredWithSchedule() {
        market.negativeMiddayPrices = true;

        DailySchedule schedule = service.optimize(
                new OptimizeScheduleCommand(profileId, DATE, OptimizationMode.LOWEST_COST)).get();

        assertThat(schedule.recommendations()).isNotEmpty();
        assertThat(schedule.recommendations()).allSatisfy(recommendation ->
                assertThat(recommendation.window().startSlot()).isEqualTo(44));
        assertThat(schedule.recommendations())
                .anyMatch(recommendation -> recommendation instanceof NegativePriceRecommendation.ChargeStorage);
        assertThat(schedule.slots().stream().filter(slot -> slot.slot().index() >= 44 && slot.slot().index() < 56)
                .map(ScheduleSlot::batteryChargeKwh).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add))
                .isPositive();
    }

    @Test
    void unknownProfileGivesNotFoundErrorWithoutCallingExternalApis() {
        UUID unknown = UUID.randomUUID();

        Either<DomainError, DailySchedule> result =
                service.optimize(new OptimizeScheduleCommand(unknown, DATE, OptimizationMode.LOWEST_COST));

        assertThat(result.getLeft()).isInstanceOfSatisfying(DomainError.NotFoundError.class, error -> {
            assertThat(error.resource()).isEqualTo("HouseholdProfile");
            assertThat(error.identifier()).isEqualTo(unknown.toString());
        });
        assertThat(market.calls).isZero();
        assertThat(schedules.saved).isEmpty();
    }

    @Test
    void pseFailureIsPropagatedAndNothingIsStored() {
        market.failure = InMemoryPorts.externalError("PSE");

        assertExternalError(service.optimize(command()), "PSE");
        assertThat(rates.calls).isZero();
    }

    @Test
    void nbpFailureIsPropagatedAndNothingIsStored() {
        rates.failure = InMemoryPorts.externalError("NBP");

        assertExternalError(service.optimize(command()), "NBP");
    }

    @Test
    void openMeteoFailureIsPropagatedAndNothingIsStored() {
        solar.failure = InMemoryPorts.externalError("OPEN_METEO");

        assertExternalError(service.optimize(command()), "OPEN_METEO");
    }

    @Test
    void databaseFailuresArePropagated() {
        profiles.failure = InMemoryPorts.externalError("POSTGRESQL");
        assertExternalError(service.optimize(command()), "POSTGRESQL");

        profiles.failure = null;
        schedules.failure = InMemoryPorts.externalError("POSTGRESQL");
        assertExternalError(service.optimize(command()), "POSTGRESQL");
    }

    @Test
    void optimizeRespectsSelectedDevicesWithoutMutatingProfile() {
        OptimizeScheduleCommand cmd = new OptimizeScheduleCommand(
                profileId, DATE, OptimizationMode.LOWEST_COST, Option.some(Set.of()), false);

        Either<DomainError, DailySchedule> result = service.optimize(cmd);

        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        DailySchedule schedule = result.get();
        assertThat(schedule.slots()).allSatisfy(slot -> {
            assertThat(slot.appliancesLoadKwh()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(slot.evChargeKwh()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(slot.activeAppliances()).isEmpty();
        });
        assertThat(profiles.stored.get(profileId).appliances()).hasSize(1);
        assertThat(profiles.stored.get(profileId).evCharger().isDefined()).isTrue();
    }

    @Test
    void missingCommandGivesValidationError() {
        assertThat(service.optimize(null).getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    private OptimizeScheduleCommand command() {
        return new OptimizeScheduleCommand(profileId, DATE, OptimizationMode.GRID_RELIEF);
    }

    private void assertExternalError(Either<DomainError, DailySchedule> result, String source) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOfSatisfying(DomainError.ExternalDataError.class,
                error -> assertThat(error.source()).isEqualTo(source));
        if (!"POSTGRESQL".equals(source)) {
            assertThat(schedules.saved).isEmpty();
        }
    }
}
