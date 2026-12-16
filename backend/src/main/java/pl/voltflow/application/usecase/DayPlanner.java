package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.PvProductionSlot;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;

import java.time.LocalDate;
import java.util.List;

/**
 * Shared pipeline of the planning use cases: market data -> household prices -> PV forecast -> negative price
 * recommendations -> {@link ScheduleOptimizer}. Nothing here is persisted.
 */
final class DayPlanner {

    /** Raw PSE prices and the NBP rate of one day - fetched once, reusable for several households. */
    record MarketDay(LocalDate date, List<EnergyPriceSlot> rawPrices, ExchangeRate eurToPln) {
    }

    private final EnergyMarketPort energyMarket;
    private final ExchangeRatePort exchangeRates;
    private final SolarForecastPort solarForecast;
    private final EnergyPriceCalculator priceCalculator;
    private final PvProductionCalculator pvCalculator;
    private final NegativePriceAdvisor negativePriceAdvisor;
    private final ScheduleOptimizer optimizer;

    DayPlanner(
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            SolarForecastPort solarForecast,
            EnergyPriceCalculator priceCalculator,
            PvProductionCalculator pvCalculator,
            NegativePriceAdvisor negativePriceAdvisor,
            ScheduleOptimizer optimizer
    ) {
        this.energyMarket = energyMarket;
        this.exchangeRates = exchangeRates;
        this.solarForecast = solarForecast;
        this.priceCalculator = priceCalculator;
        this.pvCalculator = pvCalculator;
        this.negativePriceAdvisor = negativePriceAdvisor;
        this.optimizer = optimizer;
    }

    Either<DomainError, MarketDay> fetchMarketDay(LocalDate date) {
        return energyMarket.fetchDailyPrices(date).flatMap(rawPrices ->
                exchangeRates.fetchEurToPlnRate(date).map(rate -> new MarketDay(date, rawPrices, rate)));
    }

    Either<DomainError, DailySchedule> plan(HouseholdProfile profile, OptimizationMode mode, MarketDay market) {
        return priceCalculator.calculate(market.rawPrices(), profile, market.eurToPln()).flatMap(prices ->
                pvProduction(profile, market.date()).flatMap(pv ->
                        negativePriceAdvisor.recommend(prices, profile).flatMap(recommendations ->
                                optimizer.optimize(profile, market.date(), mode, prices, pv,
                                        market.eurToPln(), recommendations))));
    }

    private Either<DomainError, List<PvProductionSlot>> pvProduction(HouseholdProfile profile, LocalDate date) {
        if (profile.pvInstallation().isEmpty()) {
            return Either.right(ScheduleOptimizer.noPvProduction(date));
        }
        PvInstallation pv = profile.pvInstallation().get();
        return solarForecast.fetchDailyIrradiance(profile.location(), pv, date)
                .flatMap(irradiance -> pvCalculator.calculate(irradiance, pv));
    }
}
