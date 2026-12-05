package pl.voltflow.domain.model.common;

import io.vavr.control.Either;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Monetary value normalized to 2 decimal places (HALF_UP).
 * Supports positive, zero, and negative amounts (e.g. net-billing surplus or negative RCE).
 */
public record Money(BigDecimal amount, Currency currency) {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    public Money {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        amount = amount.setScale(SCALE, ROUNDING);
    }

    public static Either<DomainError, Money> of(BigDecimal amount, Currency currency) {
        if (amount == null) {
            return Either.left(new DomainError.ValidationError("amount", "Amount must not be null"));
        }
        if (currency == null) {
            return Either.left(new DomainError.ValidationError("currency", "Currency must not be null"));
        }
        return Either.right(new Money(amount, currency));
    }

    public static Money pln(BigDecimal amount) {
        return new Money(amount, Currency.PLN);
    }

    public static Money pln(String amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        return new Money(new BigDecimal(amount), Currency.PLN);
    }

    public static Money eur(BigDecimal amount) {
        return new Money(amount, Currency.EUR);
    }

    public static Money eur(String amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        return new Money(new BigDecimal(amount), Currency.EUR);
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Either<DomainError, Money> add(Money other) {
        if (other == null) {
            return Either.left(new DomainError.ValidationError("money", "Added money must not be null"));
        }
        if (this.currency != other.currency) {
            return Either.left(new DomainError.ValidationError(
                    "currency",
                    "Cannot add %s to %s".formatted(other.currency, this.currency)
            ));
        }
        return Either.right(new Money(this.amount.add(other.amount), this.currency));
    }

    public Either<DomainError, Money> subtract(Money other) {
        if (other == null) {
            return Either.left(new DomainError.ValidationError("money", "Subtracted money must not be null"));
        }
        if (this.currency != other.currency) {
            return Either.left(new DomainError.ValidationError(
                    "currency",
                    "Cannot subtract %s from %s".formatted(other.currency, this.currency)
            ));
        }
        return Either.right(new Money(this.amount.subtract(other.amount), this.currency));
    }

    public Money multiply(BigDecimal factor) {
        Objects.requireNonNull(factor, "factor must not be null");
        return new Money(this.amount.multiply(factor), this.currency);
    }

    public Money negate() {
        return new Money(this.amount.negate(), this.currency);
    }

    public boolean isZero() {
        return amount.compareTo(BigDecimal.ZERO) == 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public Either<DomainError, Money> convertTo(Currency target, BigDecimal eurToPlnRate) {
        if (target == null) {
            return Either.left(new DomainError.ValidationError("currency", "Target currency must not be null"));
        }
        if (eurToPlnRate == null || eurToPlnRate.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "eurToPlnRate",
                    "EUR/PLN exchange rate must be positive"
            ));
        }
        if (this.currency == target) {
            return Either.right(this);
        }
        BigDecimal converted = switch (this.currency) {
            case PLN -> this.amount.divide(eurToPlnRate, SCALE, ROUNDING);
            case EUR -> this.amount.multiply(eurToPlnRate).setScale(SCALE, ROUNDING);
        };
        return Either.right(new Money(converted, target));
    }
}
