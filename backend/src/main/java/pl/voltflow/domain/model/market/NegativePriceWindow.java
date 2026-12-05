package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Contiguous window of 15-minute slots where RCE energy price is negative.
 */
public record NegativePriceWindow(
        LocalDate date,
        int startSlot,
        int endSlot,
        BigDecimal minRcePlnPerKwh,
        BigDecimal avgRcePlnPerKwh,
        int slotCount
) {

    private static final int PRICE_SCALE = CalculatedPriceSlot.PRICE_SCALE;

    public NegativePriceWindow {
        Objects.requireNonNull(date, "date must not be null");
        if (startSlot < 0 || startSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException("startSlot must be in range [0, 95], got: " + startSlot);
        }
        if (endSlot < startSlot || endSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "endSlot must be in range [%d, 95], got: %d".formatted(startSlot, endSlot)
            );
        }
        int expectedCount = endSlot - startSlot + 1;
        if (slotCount != expectedCount) {
            throw new IllegalArgumentException(
                    "slotCount must equal %d, got: %d".formatted(expectedCount, slotCount)
            );
        }
        Objects.requireNonNull(minRcePlnPerKwh, "minRcePlnPerKwh must not be null");
        Objects.requireNonNull(avgRcePlnPerKwh, "avgRcePlnPerKwh must not be null");

        minRcePlnPerKwh = minRcePlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        avgRcePlnPerKwh = avgRcePlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);

        if (minRcePlnPerKwh.signum() >= 0 || avgRcePlnPerKwh.signum() >= 0) {
            throw new IllegalArgumentException("NegativePriceWindow requires negative RCE prices");
        }
        if (minRcePlnPerKwh.compareTo(avgRcePlnPerKwh) > 0) {
            throw new IllegalArgumentException("minRcePlnPerKwh must be <= avgRcePlnPerKwh");
        }
    }

    public static Either<DomainError, NegativePriceWindow> of(
            LocalDate date,
            int startSlot,
            int endSlot,
            BigDecimal minRcePlnPerKwh,
            BigDecimal avgRcePlnPerKwh
    ) {
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Date must not be null"));
        }
        if (startSlot < 0 || startSlot >= TimeSlot.SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "startSlot",
                    "startSlot must be in range [0, 95], got: " + startSlot
            ));
        }
        if (endSlot < startSlot || endSlot >= TimeSlot.SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "endSlot",
                    "endSlot must be in range [%d, 95], got: %d".formatted(startSlot, endSlot)
            ));
        }
        if (minRcePlnPerKwh == null || avgRcePlnPerKwh == null) {
            return Either.left(new DomainError.ValidationError("rce", "RCE prices must not be null"));
        }
        BigDecimal scaledMin = minRcePlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal scaledAvg = avgRcePlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        if (scaledMin.signum() >= 0 || scaledAvg.signum() >= 0) {
            return Either.left(new DomainError.ValidationError(
                    "rce",
                    "NegativePriceWindow requires strictly negative RCE prices"
            ));
        }
        if (scaledMin.compareTo(scaledAvg) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "minRcePlnPerKwh",
                    "Minimum RCE price cannot exceed average RCE price"
            ));
        }
        int count = endSlot - startSlot + 1;
        return Either.right(new NegativePriceWindow(date, startSlot, endSlot, scaledMin, scaledAvg, count));
    }

    public LocalTime startTime() {
        return new TimeSlot(date, startSlot).startTime();
    }

    public LocalTime endTime() {
        return new TimeSlot(date, endSlot).endTime();
    }
}
