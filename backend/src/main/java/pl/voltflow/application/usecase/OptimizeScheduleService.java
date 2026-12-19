package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.port.in.OptimizeScheduleCommand;
import pl.voltflow.domain.port.in.OptimizeScheduleUseCase;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;

import java.util.UUID;

/**
 * Optimizes and stores the 24h schedule of one household (FR-04):
 * profile -> PSE prices -> NBP rate -> Open-Meteo forecast + PV production (zeros without PV) -> household prices
 * -> negative price recommendations -> {@link ScheduleOptimizer} -> {@link ScheduleRepositoryPort#save}.
 * The first failing step is returned as-is (e.g. {@code ExternalDataError} from PSE / NBP / Open-Meteo).
 */
public final class OptimizeScheduleService implements OptimizeScheduleUseCase {

    private final HouseholdProfileRepositoryPort profiles;
    private final ScheduleRepositoryPort schedules;
    private final DayPlanner planner;

    public OptimizeScheduleService(
            HouseholdProfileRepositoryPort profiles,
            ScheduleRepositoryPort schedules,
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            SolarForecastPort solarForecast,
            EnergyPriceCalculator priceCalculator,
            PvProductionCalculator pvCalculator,
            NegativePriceAdvisor negativePriceAdvisor,
            ScheduleOptimizer optimizer
    ) {
        this.profiles = profiles;
        this.schedules = schedules;
        this.planner = new DayPlanner(energyMarket, exchangeRates, solarForecast,
                priceCalculator, pvCalculator, negativePriceAdvisor, optimizer);
    }

    @Override
    public Either<DomainError, DailySchedule> optimize(OptimizeScheduleCommand command) {
        if (command == null) {
            return Either.left(new DomainError.ValidationError("command", "Optimize command must not be null"));
        }
        return findProfile(command.householdProfileId())
                .map(profile -> profile.withSelectedDevices(
                        command.enabledApplianceIds(), command.includeEvCharger()))
                .flatMap(profile -> planner.fetchMarketDay(command.date())
                        .flatMap(market -> planner.plan(profile, command.mode(), market)))
                .flatMap(schedules::save);
    }

    private Either<DomainError, HouseholdProfile> findProfile(UUID id) {
        return profiles.findById(id).flatMap(found -> found
                .map(Either::<DomainError, HouseholdProfile>right)
                .getOrElse(() -> Either.left(notFound(id))));
    }

    static DomainError notFound(UUID profileId) {
        return new DomainError.NotFoundError(
                "HouseholdProfile", String.valueOf(profileId), "Household profile %s not found".formatted(profileId));
    }
}
