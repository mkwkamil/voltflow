package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.port.in.CompareScenariosCommand;
import pl.voltflow.domain.port.in.CompareScenariosUseCase;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;
import pl.voltflow.domain.service.ScenarioComparator;

/**
 * Compares two what-if variants of a household on the same day, e.g. "without storage" vs "with storage" (FR-07).
 *
 * <p>PSE prices and the NBP rate are fetched <b>once</b>; each variant gets its own household prices (its own tariff
 * and VAT), PV forecast and optimized schedule. Nothing is persisted - the result is only the
 * {@link ScenarioComparison} from {@link ScenarioComparator}.
 */
public final class CompareScenariosService implements CompareScenariosUseCase {

    private final DayPlanner planner;
    private final ScenarioComparator comparator;

    public CompareScenariosService(
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            SolarForecastPort solarForecast,
            EnergyPriceCalculator priceCalculator,
            PvProductionCalculator pvCalculator,
            NegativePriceAdvisor negativePriceAdvisor,
            ScheduleOptimizer optimizer,
            ScenarioComparator comparator
    ) {
        this.planner = new DayPlanner(energyMarket, exchangeRates, solarForecast,
                priceCalculator, pvCalculator, negativePriceAdvisor, optimizer);
        this.comparator = comparator;
    }

    @Override
    public Either<DomainError, ScenarioComparison> compare(CompareScenariosCommand command) {
        if (command == null) {
            return Either.left(new DomainError.ValidationError("command", "Compare command must not be null"));
        }
        return planner.fetchMarketDay(command.date()).flatMap(market ->
                planner.plan(command.baseline().profile(), command.baseline().mode(), market).flatMap(baseline ->
                        planner.plan(command.alternative().profile(), command.alternative().mode(), market)
                                .flatMap(alternative -> comparator.compare(
                                        command.baseline().label(), baseline,
                                        command.alternative().label(), alternative))));
    }
}
