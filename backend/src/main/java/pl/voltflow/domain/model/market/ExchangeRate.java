package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Currency exchange rate (e.g. NBP Table A EUR/PLN where 1 EUR = rate PLN).
 */
public record ExchangeRate(
        Currency from,
        Currency to,
        BigDecimal rate,
        LocalDate effectiveDate
) {

    private static final int UNIT_PRICE_SCALE = 4;

    public ExchangeRate {
        Objects.requireNonNull(from, "from currency must not be null");
        Objects.requireNonNull(to, "to currency must not be null");
        if (from == to) {
            throw new IllegalArgumentException("Source and target currency must differ: " + from);
        }
        Objects.requireNonNull(rate, "rate must not be null");
        if (rate.signum() <= 0) {
            throw new IllegalArgumentException("Exchange rate must be positive, got: " + rate);
        }
        Objects.requireNonNull(effectiveDate, "effectiveDate must not be null");
    }

    public static Either<DomainError, ExchangeRate> of(
            Currency from,
            Currency to,
            BigDecimal rate,
            LocalDate effectiveDate
    ) {
        if (from == null) {
            return Either.left(new DomainError.ValidationError("from", "Source currency must not be null"));
        }
        if (to == null) {
            return Either.left(new DomainError.ValidationError("to", "Target currency must not be null"));
        }
        if (from == to) {
            return Either.left(new DomainError.ValidationError(
                    "currency",
                    "Source and target currency must differ"
            ));
        }
        if (rate == null || rate.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "rate",
                    "Exchange rate must be non-null and positive"
            ));
        }
        if (effectiveDate == null) {
            return Either.left(new DomainError.ValidationError("effectiveDate", "Effective date must not be null"));
        }
        return Either.right(new ExchangeRate(from, to, rate, effectiveDate));
    }

    public static Either<DomainError, ExchangeRate> eurToPln(BigDecimal rate, LocalDate effectiveDate) {
        return of(Currency.EUR, Currency.PLN, rate, effectiveDate);
    }

    public Either<DomainError, BigDecimal> convertUnitPrice(
            BigDecimal amount,
            Currency sourceCurrency,
            Currency targetCurrency
    ) {
        if (amount == null) {
            return Either.left(new DomainError.ValidationError("amount", "Unit price must not be null"));
        }
        if (sourceCurrency == null || targetCurrency == null) {
            return Either.left(new DomainError.ValidationError("currency", "Currencies must not be null"));
        }
        if (sourceCurrency == targetCurrency) {
            return Either.right(amount.setScale(UNIT_PRICE_SCALE, RoundingMode.HALF_UP));
        }
        if (sourceCurrency == from && targetCurrency == to) {
            return Either.right(amount.multiply(rate).setScale(UNIT_PRICE_SCALE, RoundingMode.HALF_UP));
        }
        if (sourceCurrency == to && targetCurrency == from) {
            return Either.right(amount.divide(rate, UNIT_PRICE_SCALE, RoundingMode.HALF_UP));
        }
        return Either.left(new DomainError.ValidationError(
                "currency",
                "Exchange rate %s/%s cannot convert %s to %s".formatted(from, to, sourceCurrency, targetCurrency)
        ));
    }

    public Either<DomainError, Money> convertMoney(Money money, Currency targetCurrency) {
        if (money == null) {
            return Either.left(new DomainError.ValidationError("money", "Money must not be null"));
        }
        if (targetCurrency == null) {
            return Either.left(new DomainError.ValidationError("targetCurrency", "Target currency must not be null"));
        }
        if (money.currency() == targetCurrency) {
            return Either.right(money);
        }
        if (money.currency() == from && targetCurrency == to) {
            return Either.right(new Money(money.amount().multiply(rate), targetCurrency));
        }
        if (money.currency() == to && targetCurrency == from) {
            return Either.right(new Money(money.amount().divide(rate, Money.SCALE, Money.ROUNDING), targetCurrency));
        }
        return Either.left(new DomainError.ValidationError(
                "currency",
                "Exchange rate %s/%s cannot convert %s to %s".formatted(from, to, money.currency(), targetCurrency)
        ));
    }
}
