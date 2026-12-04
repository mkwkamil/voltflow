package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Value Added Tax rate in range [0, 1].
 */
public record VatRate(BigDecimal rate) {

    public static final VatRate PL_STANDARD = new VatRate(new BigDecimal("0.23"));
    public static final VatRate ZERO = new VatRate(BigDecimal.ZERO);
    private static final int PRICE_SCALE = 4;

    public VatRate {
        Objects.requireNonNull(rate, "rate must not be null");
        if (rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("VAT rate must be in range [0, 1], got: " + rate);
        }
    }

    public static Either<DomainError, VatRate> of(BigDecimal rate) {
        if (rate == null) {
            return Either.left(new DomainError.ValidationError("rate", "VAT rate must not be null"));
        }
        if (rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "rate",
                    "VAT rate must be in range [0, 1], got: " + rate
            ));
        }
        return Either.right(new VatRate(rate));
    }

    public BigDecimal applyTo(BigDecimal netAmount) {
        Objects.requireNonNull(netAmount, "netAmount must not be null");
        return netAmount.multiply(BigDecimal.ONE.add(rate)).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }
}
