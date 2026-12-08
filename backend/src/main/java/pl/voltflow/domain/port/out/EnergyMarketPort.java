package pl.voltflow.domain.port.out;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.EnergyPriceSlot;

import java.time.LocalDate;
import java.util.List;

/**
 * Outbound port for fetching 96 15-minute market prices (RCE) and grid load statuses (PSE).
 */
public interface EnergyMarketPort {

    Either<DomainError, List<EnergyPriceSlot>> fetchDailyPrices(LocalDate date);
}
