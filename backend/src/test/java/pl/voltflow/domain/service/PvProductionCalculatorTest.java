package pl.voltflow.domain.service;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.PvProductionSlot;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class PvProductionCalculatorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 21);
    private static final PvInstallation SOUTH_35 = new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180);

    private final PvProductionCalculator calculator = new PvProductionCalculator();

    @Test
    void fullStcSunOnTiltedForecastGivesRatedPowerTimesEfficiency() {
        List<PvProductionSlot> result = calculateOk(irradiance(i -> "1000", IrradianceType.GLOBAL_TILTED), SOUTH_35);

        assertThat(result).hasSize(96);
        PvProductionSlot slot = result.get(48);
        // 6.5 * (1000/1000) * 0.85 * 1.0 = 5.525 kW ; 5.525 * 0.25 = 1.38125 -> 1.3813
        assertThat(slot.powerKw()).isEqualByComparingTo("5.5250");
        assertThat(slot.energyKwh()).isEqualByComparingTo("1.3813");
        assertThat(slot.energyKwh().scale()).isEqualTo(4);
    }

    @Test
    void nightGivesExactlyZeroPowerAndEnergy() {
        List<PvProductionSlot> result = calculateOk(irradiance(i -> "0", IrradianceType.HORIZONTAL), SOUTH_35);

        assertThat(result).allSatisfy(slot -> {
            assertThat(slot.powerKw()).isEqualByComparingTo("0");
            assertThat(slot.energyKwh()).isEqualByComparingTo("0");
        });
    }

    @Test
    void typicalDayProducesOnlyAroundNoon() {
        // sun between 06:00 (slot 24) and 20:00 (slot 79), 600 W/m^2
        List<PvProductionSlot> result = calculateOk(
                irradiance(i -> i >= 24 && i < 80 ? "600" : "0", IrradianceType.GLOBAL_TILTED), SOUTH_35);

        assertThat(result.get(10).energyKwh()).isEqualByComparingTo("0");
        // 6.5 * 0.6 * 0.85 = 3.315 kW ; * 0.25 = 0.82875 -> 0.8288
        assertThat(result.get(50).powerKw()).isEqualByComparingTo("3.3150");
        assertThat(result.get(50).energyKwh()).isEqualByComparingTo("0.8288");
        assertThat(result.get(90).energyKwh()).isEqualByComparingTo("0");
    }

    @Test
    void horizontalIrradianceFavoursSouthOverEastAndNorthRoofs() {
        PvInstallation east = new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 90);
        PvInstallation north = new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 0);
        List<SolarIrradianceSlot> ghi = irradiance(i -> "800", IrradianceType.HORIZONTAL);

        BigDecimal southPower = calculateOk(ghi, SOUTH_35).get(48).powerKw();
        BigDecimal eastPower = calculateOk(ghi, east).get(48).powerKw();
        BigDecimal northPower = calculateOk(ghi, north).get(48).powerKw();

        assertThat(southPower).isGreaterThan(eastPower);
        assertThat(eastPower).isGreaterThan(northPower);
        assertThat(northPower).isPositive();
    }

    @Test
    void orientationFactorIsNeutralForFlatRoofAndPeaksNear35DegreesSouth() {
        PvInstallation flat = new PvInstallation(new BigDecimal("5"), new BigDecimal("0.9"), 0, 90);
        PvInstallation south15 = new PvInstallation(new BigDecimal("5"), new BigDecimal("0.9"), 15, 180);
        PvInstallation south60 = new PvInstallation(new BigDecimal("5"), new BigDecimal("0.9"), 60, 180);

        BigDecimal kFlat = calculator.orientationFactor(flat, IrradianceType.HORIZONTAL);
        BigDecimal k35 = calculator.orientationFactor(SOUTH_35, IrradianceType.HORIZONTAL);

        assertThat(kFlat).isEqualByComparingTo("1.0000");
        assertThat(k35).isGreaterThan(BigDecimal.ONE);
        assertThat(k35).isGreaterThan(calculator.orientationFactor(south15, IrradianceType.HORIZONTAL));
        assertThat(k35).isGreaterThan(calculator.orientationFactor(south60, IrradianceType.HORIZONTAL));
    }

    @Test
    void globalTiltedForecastIsNotScaledByOrientationAgain() {
        PvInstallation north = new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 0);
        List<SolarIrradianceSlot> gti = irradiance(i -> "800", IrradianceType.GLOBAL_TILTED);

        assertThat(calculator.orientationFactor(north, IrradianceType.GLOBAL_TILTED)).isEqualByComparingTo("1");
        // same GTI input -> same output regardless of roof orientation
        assertThat(calculateOk(gti, north).get(48).powerKw())
                .isEqualByComparingTo(calculateOk(gti, SOUTH_35).get(48).powerKw())
                .isEqualByComparingTo("4.4200");
    }

    @Test
    void powerIsClippedAtPeakPowerAbove1000WattsPerSquareMetre() {
        PvInstallation ideal = new PvInstallation(new BigDecimal("6.5"), BigDecimal.ONE, 35, 180);

        List<PvProductionSlot> result = calculateOk(irradiance(i -> "1300", IrradianceType.GLOBAL_TILTED), ideal);

        // 6.5 * 1.3 * 1.0 = 8.45 kW -> clipped to 6.5 kW ; 6.5 * 0.25 = 1.625 kWh
        assertThat(result.get(48).powerKw()).isEqualByComparingTo("6.5000");
        assertThat(result.get(48).energyKwh()).isEqualByComparingTo("1.6250");
    }

    @Test
    void unsortedInputIsReturnedSortedByIndex() {
        List<SolarIrradianceSlot> slots = new ArrayList<>(irradiance(i -> String.valueOf(i * 10), IrradianceType.GLOBAL_TILTED));
        Collections.shuffle(slots, new java.util.Random(7));

        List<PvProductionSlot> result = calculateOk(slots, SOUTH_35);

        for (int i = 0; i < 96; i++) {
            assertThat(result.get(i).slot().index()).isEqualTo(i);
        }
    }

    @Test
    void incompleteDataIsRejectedWithSolarForecastError() {
        List<SolarIrradianceSlot> only50 = irradiance(i -> "500", IrradianceType.HORIZONTAL).subList(0, 50);

        assertSolarError(calculator.calculate(only50, SOUTH_35));
        assertSolarError(calculator.calculate(null, SOUTH_35));
        assertSolarError(calculator.calculate(List.of(), SOUTH_35));
    }

    @Test
    void duplicateIndexOrMixedDatesAreRejectedWithSolarForecastError() {
        List<SolarIrradianceSlot> duplicate = new ArrayList<>(irradiance(i -> "500", IrradianceType.HORIZONTAL));
        duplicate.set(0, slot(DATE, 1, "500", IrradianceType.HORIZONTAL));
        List<SolarIrradianceSlot> mixedDates = new ArrayList<>(irradiance(i -> "500", IrradianceType.HORIZONTAL));
        mixedDates.set(10, slot(DATE.minusDays(1), 10, "500", IrradianceType.HORIZONTAL));

        assertSolarError(calculator.calculate(duplicate, SOUTH_35));
        assertSolarError(calculator.calculate(mixedDates, SOUTH_35));
    }

    @Test
    void missingInstallationIsRejectedWithSolarForecastError() {
        assertSolarError(calculator.calculate(irradiance(i -> "500", IrradianceType.HORIZONTAL), null));
    }

    private List<PvProductionSlot> calculateOk(List<SolarIrradianceSlot> slots, PvInstallation installation) {
        Either<DomainError, List<PvProductionSlot>> result = calculator.calculate(slots, installation);
        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        return result.get();
    }

    private static void assertSolarError(Either<DomainError, ?> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.SolarForecastError.class);
    }

    private static List<SolarIrradianceSlot> irradiance(IntFunction<String> wm2, IrradianceType type) {
        List<SolarIrradianceSlot> slots = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            slots.add(slot(DATE, i, wm2.apply(i), type));
        }
        return slots;
    }

    private static SolarIrradianceSlot slot(LocalDate date, int index, String wm2, IrradianceType type) {
        return new SolarIrradianceSlot(new TimeSlot(date, index), new BigDecimal(wm2), type);
    }
}
