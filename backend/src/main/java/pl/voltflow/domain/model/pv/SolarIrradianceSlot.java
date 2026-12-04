package pl.voltflow.domain.model.pv;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * 15-minute solar irradiance forecast slot (W/m^2).
 */
public record SolarIrradianceSlot(
        TimeSlot slot,
        BigDecimal irradianceWm2,
        IrradianceType irradianceType
) {

    public static final int SCALE = PvInstallation.SCALE;

    public SolarIrradianceSlot {
        Objects.requireNonNull(slot, "slot must not be null");
        Objects.requireNonNull(irradianceWm2, "irradianceWm2 must not be null");
        Objects.requireNonNull(irradianceType, "irradianceType must not be null");
        if (irradianceWm2.signum() < 0) {
            throw new IllegalArgumentException("irradianceWm2 must be >= 0, got: " + irradianceWm2);
        }
        irradianceWm2 = irradianceWm2.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, SolarIrradianceSlot> of(
            TimeSlot slot,
            BigDecimal irradianceWm2,
            IrradianceType irradianceType
    ) {
        if (slot == null) {
            return Either.left(new DomainError.ValidationError("slot", "TimeSlot must not be null"));
        }
        if (irradianceWm2 == null || irradianceWm2.signum() < 0) {
            return Either.left(new DomainError.ValidationError(
                    "irradianceWm2",
                    "Irradiance (W/m^2) must be non-null and >= 0"
            ));
        }
        if (irradianceType == null) {
            return Either.left(new DomainError.ValidationError(
                    "irradianceType",
                    "IrradianceType must not be null"
            ));
        }
        return Either.right(new SolarIrradianceSlot(slot, irradianceWm2, irradianceType));
    }
}
