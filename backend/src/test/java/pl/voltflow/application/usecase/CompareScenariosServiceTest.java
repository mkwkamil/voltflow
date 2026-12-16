package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.port.in.CompareScenariosCommand;
import pl.voltflow.domain.port.in.ScenarioVariant;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;
import pl.voltflow.domain.service.ScenarioComparator;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.voltflow.application.usecase.InMemoryPorts.DATE;

class CompareScenariosServiceTest {

    private final InMemoryPorts.Market market = new InMemoryPorts.Market();
    private final InMemoryPorts.Rates rates = new InMemoryPorts.Rates();
    private final InMemoryPorts.Solar solar = new InMemoryPorts.Solar();

    private final CompareScenariosService service = new CompareScenariosService(market, rates, solar,
            new EnergyPriceCalculator(), new PvProductionCalculator(), new NegativePriceAdvisor(),
            new ScheduleOptimizer(), new ScenarioComparator());

    private final HouseholdProfile withStorage = InMemoryPorts.fullProfile(UUID.randomUUID());
    private final HouseholdProfile withoutStorage = withStorage.withoutEnergyStorage();

    @Test
    void storageMakesTheSameHouseholdCheaper() {
        Either<DomainError, ScenarioComparison> result = service.compare(command(
                new ScenarioVariant("Bez magazynu", withoutStorage, OptimizationMode.LOWEST_COST),
                new ScenarioVariant("Z magazynem 10 kWh", withStorage, OptimizationMode.LOWEST_COST)));

        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        ScenarioComparison comparison = result.get();
        assertThat(comparison.baselineLabel()).isEqualTo("Bez magazynu");
        assertThat(comparison.alternativeLabel()).isEqualTo("Z magazynem 10 kWh");
        assertThat(comparison.savingsPln().amount()).isPositive();
        assertThat(comparison.savingsPln().amount()).isEqualByComparingTo(
                comparison.baselineNetCostPln().amount().subtract(comparison.alternativeNetCostPln().amount()));
        assertThat(comparison.savingsPercent()).isPositive();
        assertThat(comparison.gridImportDeltaKwh()).isNegative();
    }

    @Test
    void marketDataIsFetchedOnceForBothVariants() {
        service.compare(command(
                new ScenarioVariant("A", withoutStorage, OptimizationMode.LOWEST_COST),
                new ScenarioVariant("B", withStorage, OptimizationMode.LOWEST_COST))).get();

        assertThat(market.calls).isEqualTo(1);
        assertThat(rates.calls).isEqualTo(1);
        assertThat(solar.calls).isEqualTo(2);
    }

    @Test
    void sameHouseholdCanBeComparedAcrossModes() {
        ScenarioComparison comparison = service.compare(command(
                new ScenarioVariant("Autokonsumpcja", withStorage, OptimizationMode.MAX_SELF_CONSUMPTION),
                new ScenarioVariant("Najtaniej", withStorage, OptimizationMode.LOWEST_COST))).get();

        assertThat(comparison.savingsPln().amount()).isPositive();
        assertThat(comparison.selfConsumptionDelta()).isNotPositive();
    }

    @Test
    void identicalVariantsGiveZeroSavings() {
        ScenarioComparison comparison = service.compare(command(
                new ScenarioVariant("A", withStorage, OptimizationMode.GRID_RELIEF),
                new ScenarioVariant("B", withStorage, OptimizationMode.GRID_RELIEF))).get();

        assertThat(comparison.savingsPln().isZero()).isTrue();
        assertThat(comparison.peakHoursImportDeltaKwh()).isZero();
    }

    @Test
    void externalFailuresArePropagated() {
        CompareScenariosCommand command = command(
                new ScenarioVariant("A", withoutStorage, OptimizationMode.LOWEST_COST),
                new ScenarioVariant("B", withStorage, OptimizationMode.LOWEST_COST));

        market.failure = InMemoryPorts.externalError("PSE");
        assertExternalError(service.compare(command), "PSE");
        market.failure = null;
        rates.failure = InMemoryPorts.externalError("NBP");
        assertExternalError(service.compare(command), "NBP");
        rates.failure = null;
        solar.failure = InMemoryPorts.externalError("OPEN_METEO");
        assertExternalError(service.compare(command), "OPEN_METEO");
    }

    @Test
    void missingCommandGivesValidationError() {
        assertThat(service.compare(null).getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    private static CompareScenariosCommand command(ScenarioVariant baseline, ScenarioVariant alternative) {
        return new CompareScenariosCommand(DATE, baseline, alternative);
    }

    private static void assertExternalError(Either<DomainError, ScenarioComparison> result, String source) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOfSatisfying(DomainError.ExternalDataError.class,
                error -> assertThat(error.source()).isEqualTo(source));
    }
}
