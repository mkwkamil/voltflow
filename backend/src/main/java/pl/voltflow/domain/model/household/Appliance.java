package pl.voltflow.domain.model.household;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Uninterruptible household appliance (e.g. washing machine, dishwasher)
 * scheduled as a single contiguous block of durationSlots within
 * [earliestStartSlot, latestEndSlot].
 */
public record Appliance(
        String id,
        String name,
        BigDecimal powerKw,
        int durationSlots,
        int earliestStartSlot,
        int latestEndSlot) {

    public static final int SCALE = 4;

    public Appliance {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Appliance id must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Appliance name must not be blank");
        }
        Objects.requireNonNull(powerKw, "powerKw must not be null");
        if (powerKw.signum() <= 0) {
            throw new IllegalArgumentException("powerKw must be positive, got: " + powerKw);
        }
        if (durationSlots < 1) {
            throw new IllegalArgumentException("durationSlots must be >= 1, got: " + durationSlots);
        }
        if (earliestStartSlot < 0 || earliestStartSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "earliestStartSlot must be in range [0, 95], got: " + earliestStartSlot);
        }
        if (latestEndSlot < earliestStartSlot || latestEndSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "latestEndSlot must be in range [%d, 95], got: %d".formatted(earliestStartSlot, latestEndSlot));
        }
        int windowSlots = latestEndSlot - earliestStartSlot + 1;
        if (windowSlots < durationSlots) {
            throw new IllegalArgumentException(
                    "Appliance duration (%d slots) exceeds available window (%d slots)"
                            .formatted(durationSlots, windowSlots));
        }
        powerKw = powerKw.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, Appliance> of(
            String id,
            String name,
            BigDecimal powerKw,
            int durationSlots,
            int earliestStartSlot,
            int latestEndSlot) {
        if (id == null || id.isBlank()) {
            return Either.left(new DomainError.ValidationError("id", "Appliance id must not be blank"));
        }
        if (name == null || name.isBlank()) {
            return Either.left(new DomainError.ValidationError("name", "Appliance name must not be blank"));
        }
        if (powerKw == null || powerKw.signum() <= 0) {
            return Either.left(new DomainError.ValidationError("powerKw", "Appliance power must be positive"));
        }
        if (durationSlots < 1) {
            return Either.left(new DomainError.ValidationError(
                    "durationSlots",
                    "Duration slots must be >= 1"));
        }
        if (earliestStartSlot < 0 || earliestStartSlot >= TimeSlot.SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "earliestStartSlot",
                    "earliestStartSlot must be in range [0, 95], got: " + earliestStartSlot));
        }
        if (latestEndSlot < earliestStartSlot || latestEndSlot >= TimeSlot.SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "latestEndSlot",
                    "latestEndSlot must be in range [%d, 95], got: %d".formatted(earliestStartSlot, latestEndSlot)));
        }
        int windowSlots = latestEndSlot - earliestStartSlot + 1;
        if (windowSlots < durationSlots) {
            return Either.left(new DomainError.ValidationError(
                    "durationSlots",
                    "Appliance duration (%d slots) does not fit in window [%d..%d]"
                            .formatted(durationSlots, earliestStartSlot, latestEndSlot)));
        }
        return Either.right(new Appliance(id, name, powerKw, durationSlots, earliestStartSlot, latestEndSlot));
    }

    public BigDecimal energyPerSlotKwh() {
        return powerKw.multiply(TimeSlot.SLOT_DURATION_HOURS).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public BigDecimal totalEnergyKwh() {
        return energyPerSlotKwh().multiply(BigDecimal.valueOf(durationSlots)).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public boolean overlapsWindow(int startSlot, int endSlot) {
        return this.earliestStartSlot <= endSlot && startSlot <= this.latestEndSlot;
    }
}
