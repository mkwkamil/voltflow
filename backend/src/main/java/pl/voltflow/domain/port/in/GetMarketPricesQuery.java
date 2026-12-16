package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.market.VatRate;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Inbound query port for fetching calculated 15-minute market prices and negative price windows.
 */
public interface GetMarketPricesQuery {

    Either<DomainError, MarketPricesView> getDailyPrices(
            LocalDate date,
            DistributionTariff tariff,
            VatRate vatRate
    );

    record MarketPricesView(
            LocalDate date,
            ExchangeRate exchangeRate,
            List<CalculatedPriceSlot> slots,
            List<NegativePriceWindow> negativePriceWindows
    ) {
        public MarketPricesView {
            Objects.requireNonNull(date, "date must not be null");
            Objects.requireNonNull(exchangeRate, "exchangeRate must not be null");
            Objects.requireNonNull(slots, "slots must not be null");
            Objects.requireNonNull(negativePriceWindows, "negativePriceWindows must not be null");
            slots = List.copyOf(slots);
            negativePriceWindows = List.copyOf(negativePriceWindows);
        }
    }
}
