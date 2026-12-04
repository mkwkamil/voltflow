package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Distribution tariff rate window covering inclusive 15-minute slot indices [startSlot, endSlot].
 */
public record TariffWindow(int startSlot, int endSlot, BigDecimal ratePlnPerKwh) {

    public static final int RATE_SCALE = 4;

    public TariffWindow {
        if (startSlot < 0 || startSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException("startSlot must be in range [0, 95], got: " + startSlot);
        }
        if (endSlot < startSlot || endSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "endSlot must be in range [%d, 95], got: %d".formatted(startSlot, endSlot)
            );
        }
        Objects.requireNonNull(ratePlnPerKwh, "ratePlnPerKwh must not be null");
        if (ratePlnPerKwh.signum() < 0) {
            throw new IllegalArgumentException("ratePlnPerKwh must be >= 0, got: " + ratePlnPerKwh);
        }
        ratePlnPerKwh = ratePlnPerKwh.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, TariffWindow> of(int startSlot, int endSlot, BigDecimal ratePlnPerKwh) {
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
        if (ratePlnPerKwh == null || ratePlnPerKwh.signum() < 0) {
            return Either.left(new DomainError.ValidationError(
                    "ratePlnPerKwh",
                    "Distribution rate must be non-null and >= 0"
            ));
        }
        return Either.right(new TariffWindow(startSlot, endSlot, ratePlnPerKwh));
    }

    public boolean contains(int slotIndex) {
        return slotIndex >= startSlot && slotIndex <= endSlot;
    }

    public boolean overlaps(TariffWindow other) {
        Objects.requireNonNull(other, "other must not be null");
        return this.startSlot <= other.endSlot && other.startSlot <= this.endSlot;
    }
}
