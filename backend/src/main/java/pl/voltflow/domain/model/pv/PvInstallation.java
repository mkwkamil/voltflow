package pl.voltflow.domain.model.pv;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Photovoltaic installation parameters.
 * Azimuth uses 0..360 convention (180 = South, 90 = East, 270 = West).
 */
public record PvInstallation(
        BigDecimal peakPowerKwp,
        BigDecimal efficiency,
        int tiltDegrees,
        int azimuthDegrees
) {

    public static final int SCALE = 4;
    private static final int MIN_TILT = 0;
    private static final int MAX_TILT = 90;
    private static final int MIN_AZIMUTH = 0;
    private static final int MAX_AZIMUTH = 360;

    public PvInstallation {
        Objects.requireNonNull(peakPowerKwp, "peakPowerKwp must not be null");
        if (peakPowerKwp.signum() <= 0) {
            throw new IllegalArgumentException("peakPowerKwp must be positive, got: " + peakPowerKwp);
        }
        Objects.requireNonNull(efficiency, "efficiency must not be null");
        if (efficiency.signum() <= 0 || efficiency.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("efficiency must be in range (0, 1], got: " + efficiency);
        }
        if (tiltDegrees < MIN_TILT || tiltDegrees > MAX_TILT) {
            throw new IllegalArgumentException("tiltDegrees must be in range [0, 90], got: " + tiltDegrees);
        }
        if (azimuthDegrees < MIN_AZIMUTH || azimuthDegrees > MAX_AZIMUTH) {
            throw new IllegalArgumentException("azimuthDegrees must be in range [0, 360], got: " + azimuthDegrees);
        }
        peakPowerKwp = peakPowerKwp.setScale(SCALE, RoundingMode.HALF_UP);
        efficiency = efficiency.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, PvInstallation> of(
            BigDecimal peakPowerKwp,
            BigDecimal efficiency,
            int tiltDegrees,
            int azimuthDegrees
    ) {
        if (peakPowerKwp == null || peakPowerKwp.signum() <= 0) {
            return Either.left(new DomainError.ValidationError(
                    "peakPowerKwp",
                    "Peak power (kWp) must be non-null and positive"
            ));
        }
        if (efficiency == null || efficiency.signum() <= 0 || efficiency.compareTo(BigDecimal.ONE) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "efficiency",
                    "Efficiency must be in range (0, 1]"
            ));
        }
        if (tiltDegrees < MIN_TILT || tiltDegrees > MAX_TILT) {
            return Either.left(new DomainError.ValidationError(
                    "tiltDegrees",
                    "Tilt degrees must be in range [0, 90], got: " + tiltDegrees
            ));
        }
        if (azimuthDegrees < MIN_AZIMUTH || azimuthDegrees > MAX_AZIMUTH) {
            return Either.left(new DomainError.ValidationError(
                    "azimuthDegrees",
                    "Azimuth degrees must be in range [0, 360], got: " + azimuthDegrees
            ));
        }
        return Either.right(new PvInstallation(peakPowerKwp, efficiency, tiltDegrees, azimuthDegrees));
    }
}
