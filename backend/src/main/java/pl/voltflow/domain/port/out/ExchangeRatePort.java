package pl.voltflow.domain.port.out;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.ExchangeRate;

import java.time.LocalDate;

/**
 * Outbound port for fetching EUR/PLN exchange rate for a given date (NBP).
 */
public interface ExchangeRatePort {

    Either<DomainError, ExchangeRate> fetchEurToPlnRate(LocalDate date);
}
