package pl.voltflow.domain.service;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.PvProductionSlot;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Forecasts PV production for 96 15-minute slots from irradiance and roof parameters (FR-03).
 *
 * <pre>
 * powerKw   = min(peakPowerKwp, peakPowerKwp * (irradianceWm2 / 1000) * efficiency * k_orient)
 * energyKwh = powerKw * 0.25
 * </pre>
 *
 * <p>{@code k_orient} is {@code 1.0} for {@link IrradianceType#GLOBAL_TILTED} (the forecast is already
 * computed for the panel plane, so no double scaling). For {@link IrradianceType#HORIZONTAL} it is
 * a deterministic transposition approximation:
 *
 * <pre>
 * k_orient = 1 + A * sin(tilt) * cos(deviationFromSouth) - B * (1 - cos(tilt))
 * </pre>
 *
 * with {@code A = 0.35}, {@code B = 0.50}. A flat roof gives exactly 1.0, the maximum for a south-facing
 * roof is at {@code tilt = atan(A / B) ~ 35 deg} (k ~ 1.11), east/west roofs get less, north-facing
 * roofs the least. The factor is always positive for tilt in [0, 90].
 *
 * <p>Energy and power use scale 4 with {@link RoundingMode#HALF_UP}. Stateless and thread-safe.
 */
public final class PvProductionCalculator {

    public static final int SCALE = PvProductionSlot.SCALE;

    static final double SOUTH_GAIN = 0.35;
    static final double TILT_LOSS = 0.50;

    private static final BigDecimal STC_IRRADIANCE_WM2 = new BigDecimal("1000");
    private static final int SOUTH_AZIMUTH = 180;

    public Either<DomainError, List<PvProductionSlot>> calculate(
            List<SolarIrradianceSlot> irradianceSlots,
            PvInstallation installation
    ) {
        if (installation == null) {
            return Either.left(new DomainError.SolarForecastError("PV installation must not be null"));
        }
        return validateSlots(irradianceSlots).map(sorted -> {
            List<PvProductionSlot> result = new ArrayList<>(sorted.size());
            for (SolarIrradianceSlot irradiance : sorted) {
                result.add(calculateSlot(irradiance, installation));
            }
            return List.copyOf(result);
        });
    }

    /**
     * Orientation factor applied to irradiance of the given type for this installation (scale 4).
     */
    public BigDecimal orientationFactor(PvInstallation installation, IrradianceType irradianceType) {
        if (irradianceType == IrradianceType.GLOBAL_TILTED) {
            return BigDecimal.ONE.setScale(SCALE, RoundingMode.HALF_UP);
        }
        double tilt = Math.toRadians(installation.tiltDegrees());
        double deviation = Math.toRadians(Math.abs(installation.azimuthDegrees() - SOUTH_AZIMUTH));
        double factor = 1.0
                + SOUTH_GAIN * Math.sin(tilt) * Math.cos(deviation)
                - TILT_LOSS * (1.0 - Math.cos(tilt));
        return BigDecimal.valueOf(factor).setScale(SCALE, RoundingMode.HALF_UP);
    }

    private PvProductionSlot calculateSlot(SolarIrradianceSlot irradiance, PvInstallation installation) {
        BigDecimal peak = installation.peakPowerKwp();
        BigDecimal kOrient = orientationFactor(installation, irradiance.irradianceType());
        BigDecimal rawPower = peak
                .multiply(irradiance.irradianceWm2())
                .multiply(installation.efficiency())
                .multiply(kOrient)
                .divide(STC_IRRADIANCE_WM2, SCALE, RoundingMode.HALF_UP);
        BigDecimal powerKw = rawPower.min(peak).setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal energyKwh = powerKw.multiply(TimeSlot.SLOT_DURATION_HOURS).setScale(SCALE, RoundingMode.HALF_UP);
        return new PvProductionSlot(irradiance.slot(), powerKw, energyKwh);
    }

    private static Either<DomainError, List<SolarIrradianceSlot>> validateSlots(List<SolarIrradianceSlot> slots) {
        if (slots == null || slots.size() != TimeSlot.SLOTS_PER_DAY) {
            int size = slots == null ? 0 : slots.size();
            return Either.left(new DomainError.SolarForecastError(
                    "Expected exactly %d irradiance slots, got: %d".formatted(TimeSlot.SLOTS_PER_DAY, size)));
        }
        for (SolarIrradianceSlot slot : slots) {
            if (slot == null) {
                return Either.left(new DomainError.SolarForecastError("Irradiance slot must not be null"));
            }
        }
        LocalDate date = slots.getFirst().slot().date();
        for (SolarIrradianceSlot slot : slots) {
            if (!slot.slot().date().equals(date)) {
                return Either.left(new DomainError.SolarForecastError(
                        "All irradiance slots must share one date: %s vs %s".formatted(date, slot.slot().date())));
            }
        }
        List<SolarIrradianceSlot> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparingInt(s -> s.slot().index()));
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).slot().index() != i) {
                return Either.left(new DomainError.SolarForecastError(
                        "Irradiance slots must cover indices 0..95 without gaps or duplicates (mismatch at index %d)"
                                .formatted(i)));
            }
        }
        return Either.right(List.copyOf(sorted));
    }
}
