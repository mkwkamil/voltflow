package pl.voltflow.domain.model.household;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Interruptible electric vehicle charger configuration with target energy and time window.
 */
public record EvCharger(
        BigDecimal maxPowerKw,
        BigDecimal targetEnergyKwh,
        int earliestStartSlot,
        int latestEndSlot
) {

    public static final int SCALE = 4;

    public EvCharger {
        Objects.requireNonNull(maxPowerKw, "maxPowerKw must not be null");
        Objects.requireNonNull(targetEnergyKwh, "targetEnergyKwh must not be null");
        if (maxPowerKw.signum() <= 0) {
            throw new IllegalArgumentException("maxPowerKw must be positive, got: " + maxPowerKw);
        }
        if (targetEnergyKwh.signum() <= 0) {
            throw new IllegalArgumentException("targetEnergyKwh must be positive, got: " + targetEnergyKwh);
        }
        if (earliestStartSlot < 0 || earliestStartSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "earliestStartSlot must be in range [0, 95], got: " + earliestStartSlot
            );
        }
        if (latestEndSlot < earliestStartSlot || latestEndSlot >= TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "latestEndSlot must be in range [%d, 95], got: %d".formatted(earliestStartSlot, latestEndSlot)
            );
        }

        maxPowerKw = maxPowerKw.setScale(SCALE, RoundingMode.HALF_UP);
        targetEnergyKwh = targetEnergyKwh.setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal maxPossibleEnergy = maxDeliverableEnergyKwh(maxPowerKw, earliestStartSlot, latestEndSlot);
        if (maxPossibleEnergy.compareTo(targetEnergyKwh) < 0) {
            throw new IllegalArgumentException(
                    "EV charging target %.4f kWh exceeds window capacity %.4f kWh"
                            .formatted(targetEnergyKwh, maxPossibleEnergy)
            );
        }
    }

    public static Either<DomainError, EvCharger> of(
            BigDecimal maxPowerKw,
            BigDecimal targetEnergyKwh,
            int earliestStartSlot,
            int latestEndSlot
    ) {
        if (maxPowerKw == null || maxPowerKw.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "maxPowerKw",
                    "EV max power must be non-null and positive"
            ));
        }
        if (targetEnergyKwh == null || targetEnergyKwh.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "targetEnergyKwh",
                    "EV target energy must be non-null and positive"
            ));
        }
        if (earliestStartSlot < 0 || earliestStartSlot >= TimeSlot.SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "earliestStartSlot",
                    "earliestStartSlot must be in range [0, 95], got: " + earliestStartSlot
            ));
        }
        if (latestEndSlot < earliestStartSlot || latestEndSlot >= TimeSlot.SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "latestEndSlot",
                    "latestEndSlot must be in range [%d, 95], got: %d".formatted(earliestStartSlot, latestEndSlot)
            ));
        }
        BigDecimal scaledPower = maxPowerKw.setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal scaledTarget = targetEnergyKwh.setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal maxPossibleEnergy = maxDeliverableEnergyKwh(scaledPower, earliestStartSlot, latestEndSlot);
        if (maxPossibleEnergy.compareTo(scaledTarget) < 0) {
            return Either.left(new DomainError.ValidationError(
                    "targetEnergyKwh",
                    "EV target %.4f kWh cannot be charged within window [%d..%d] (max %.4f kWh)"
                            .formatted(scaledTarget, earliestStartSlot, latestEndSlot, maxPossibleEnergy)
            ));
        }
        return Either.right(new EvCharger(scaledPower, scaledTarget, earliestStartSlot, latestEndSlot));
    }

    private static BigDecimal maxDeliverableEnergyKwh(BigDecimal maxPowerKw, int startSlot, int endSlot) {
        int slots = endSlot - startSlot + 1;
        return maxPowerKw
                .multiply(TimeSlot.SLOT_DURATION_HOURS)
                .multiply(BigDecimal.valueOf(slots))
                .setScale(SCALE, RoundingMode.HALF_UP);
    }

    public int availableWindowSlots() {
        return latestEndSlot - earliestStartSlot + 1;
    }

    public BigDecimal maxChargePerSlotKwh() {
        return maxPowerKw.multiply(TimeSlot.SLOT_DURATION_HOURS).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public boolean canChargeInSlot(int slotIndex) {
        return slotIndex >= earliestStartSlot && slotIndex <= latestEndSlot;
    }
}
