package pl.voltflow.domain.model.household;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Home battery energy storage parameters and SoC bounds.
 */
public record EnergyStorage(
        BigDecimal capacityKwh,
        BigDecimal maxChargePowerKw,
        BigDecimal maxDischargePowerKw,
        BigDecimal minSocPercent,
        BigDecimal maxSocPercent,
        BigDecimal initialSocPercent,
        BigDecimal roundTripEfficiency
) {

    public static final int SCALE = 4;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public EnergyStorage {
        Objects.requireNonNull(capacityKwh, "capacityKwh must not be null");
        Objects.requireNonNull(maxChargePowerKw, "maxChargePowerKw must not be null");
        Objects.requireNonNull(maxDischargePowerKw, "maxDischargePowerKw must not be null");
        Objects.requireNonNull(minSocPercent, "minSocPercent must not be null");
        Objects.requireNonNull(maxSocPercent, "maxSocPercent must not be null");
        Objects.requireNonNull(initialSocPercent, "initialSocPercent must not be null");
        Objects.requireNonNull(roundTripEfficiency, "roundTripEfficiency must not be null");

        if (capacityKwh.signum() <= 0) {
            throw new IllegalArgumentException("capacityKwh must be positive, got: " + capacityKwh);
        }
        if (maxChargePowerKw.signum() <= 0) {
            throw new IllegalArgumentException("maxChargePowerKw must be positive, got: " + maxChargePowerKw);
        }
        if (maxDischargePowerKw.signum() <= 0) {
            throw new IllegalArgumentException("maxDischargePowerKw must be positive, got: " + maxDischargePowerKw);
        }
        if (minSocPercent.signum() < 0 || maxSocPercent.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("SoC percentages must be within [0, 100]");
        }
        if (minSocPercent.compareTo(initialSocPercent) > 0 || initialSocPercent.compareTo(maxSocPercent) > 0) {
            throw new IllegalArgumentException(
                    "SoC must satisfy minSoc <= initialSoc <= maxSoc"
            );
        }
        if (roundTripEfficiency.signum() <= 0 || roundTripEfficiency.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(
                    "roundTripEfficiency must be in range (0, 1], got: " + roundTripEfficiency
            );
        }

        capacityKwh = capacityKwh.setScale(SCALE, RoundingMode.HALF_UP);
        maxChargePowerKw = maxChargePowerKw.setScale(SCALE, RoundingMode.HALF_UP);
        maxDischargePowerKw = maxDischargePowerKw.setScale(SCALE, RoundingMode.HALF_UP);
        minSocPercent = minSocPercent.setScale(SCALE, RoundingMode.HALF_UP);
        maxSocPercent = maxSocPercent.setScale(SCALE, RoundingMode.HALF_UP);
        initialSocPercent = initialSocPercent.setScale(SCALE, RoundingMode.HALF_UP);
        roundTripEfficiency = roundTripEfficiency.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, EnergyStorage> of(
            BigDecimal capacityKwh,
            BigDecimal maxChargePowerKw,
            BigDecimal maxDischargePowerKw,
            BigDecimal minSocPercent,
            BigDecimal maxSocPercent,
            BigDecimal initialSocPercent,
            BigDecimal roundTripEfficiency
    ) {
        if (capacityKwh == null || capacityKwh.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "capacityKwh",
                    "Battery capacity must be non-null and positive"
            ));
        }
        if (maxChargePowerKw == null || maxChargePowerKw.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "maxChargePowerKw",
                    "Max charge power must be non-null and positive"
            ));
        }
        if (maxDischargePowerKw == null || maxDischargePowerKw.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "maxDischargePowerKw",
                    "Max discharge power must be non-null and positive"
            ));
        }
        if (minSocPercent == null || maxSocPercent == null || initialSocPercent == null) {
            return Either.left(new DomainError.ValidationError(
                    "soc",
                    "minSocPercent, maxSocPercent, and initialSocPercent must not be null"
            ));
        }
        if (minSocPercent.signum() < 0 || maxSocPercent.compareTo(HUNDRED) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "soc",
                    "SoC percentages must be within [0, 100]"
            ));
        }
        if (minSocPercent.compareTo(initialSocPercent) > 0 || initialSocPercent.compareTo(maxSocPercent) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "soc",
                    "SoC must satisfy minSocPercent <= initialSocPercent <= maxSocPercent"
            ));
        }
        if (roundTripEfficiency == null
                || roundTripEfficiency.signum() <= 0
                || roundTripEfficiency.compareTo(BigDecimal.ONE) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "roundTripEfficiency",
                    "Round-trip efficiency must be in range (0, 1]"
            ));
        }
        return Either.right(new EnergyStorage(
                capacityKwh,
                maxChargePowerKw,
                maxDischargePowerKw,
                minSocPercent,
                maxSocPercent,
                initialSocPercent,
                roundTripEfficiency
        ));
    }

    /**
     * Energy (kWh) that can be stored from initialSocPercent up to maxSocPercent.
     */
    public BigDecimal usableHeadroomKwh() {
        return capacityKwh
                .multiply(maxSocPercent.subtract(initialSocPercent))
                .divide(HUNDRED, SCALE, RoundingMode.HALF_UP);
    }

    public BigDecimal maxChargePerSlotKwh() {
        return maxChargePowerKw.multiply(TimeSlot.SLOT_DURATION_HOURS).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public BigDecimal maxDischargePerSlotKwh() {
        return maxDischargePowerKw.multiply(TimeSlot.SLOT_DURATION_HOURS).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
