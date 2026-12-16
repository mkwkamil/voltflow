package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.port.in.GetMarketPricesQuery;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;

import java.time.LocalDate;

/**
 * Prices of one day for a given tariff (FR-01, FR-06, FR-08): PSE RCE + NBP rate -> {@link EnergyPriceCalculator}
 * -> negative price windows from {@link NegativePriceAdvisor}.
 */
public final class GetMarketPricesService implements GetMarketPricesQuery {

    private final EnergyMarketPort energyMarket;
    private final ExchangeRatePort exchangeRates;
    private final EnergyPriceCalculator priceCalculator;
    private final NegativePriceAdvisor negativePriceAdvisor;

    public GetMarketPricesService(
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            EnergyPriceCalculator priceCalculator,
            NegativePriceAdvisor negativePriceAdvisor
    ) {
        this.energyMarket = energyMarket;
        this.exchangeRates = exchangeRates;
        this.priceCalculator = priceCalculator;
        this.negativePriceAdvisor = negativePriceAdvisor;
    }

    @Override
    public Either<DomainError, MarketPricesView> getDailyPrices(LocalDate date, DistributionTariff tariff, VatRate vatRate) {
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Date must not be null"));
        }
        return energyMarket.fetchDailyPrices(date).flatMap(rawPrices ->
                exchangeRates.fetchEurToPlnRate(date).flatMap(rate ->
                        priceCalculator.calculate(rawPrices, tariff, vatRate, rate).flatMap(prices ->
                                negativePriceAdvisor.findNegativeWindows(prices).map(windows ->
                                        new MarketPricesView(date, rate, prices, windows)))));
    }
}
