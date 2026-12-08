package pl.voltflow.domain.model.pv;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Calculated PV power (kW) and energy (kWh) produced in a single 15-minute slot.
 */
public record PvProductionSlot(
        TimeSlot slot,
        BigDecimal powerKw,
        BigDecimal energyKwh
) {

    public static final int SCALE = PvInstallation.SCALE;

    public PvProductionSlot {
        Objects.requireNonNull(slot, "slot must not be null");
        Objects.requireNonNull(powerKw, "powerKw must not be null");
        Objects.requireNonNull(energyKwh, "energyKwh must not be null");
        if (powerKw.signum() < 0) {
            throw new IllegalArgumentException("powerKw must be >= 0, got: " + powerKw);
        }
        if (energyKwh.signum() < 0) {
            throw new IllegalArgumentException("energyKwh must be >= 0, got: " + energyKwh);
        }
        powerKw = powerKw.setScale(SCALE, RoundingMode.HALF_UP);
        energyKwh = energyKwh.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, PvProductionSlot> of(
            TimeSlot slot,
            BigDecimal powerKw,
            BigDecimal energyKwh
    ) {
        if (slot == null) {
            return Either.left(new DomainError.ValidationError("slot", "TimeSlot must not be null"));
        }
        if (powerKw == null || powerKw.signum() < 0) {
            return Either.left(new DomainError.ValidationError(
                    "powerKw",
                    "Power (kW) must be non-null and >= 0"
            ));
        }
        if (energyKwh == null || energyKwh.signum() < 0) {
            return Either.left(new DomainError.ValidationError(
                    "energyKwh",
                    "Energy (kWh) must be non-null and >= 0"
            ));
        }
        return Either.right(new PvProductionSlot(slot, powerKw, energyKwh));
    }
}
