package pl.voltflow.domain.model.household;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.PvProductionSlot;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HouseholdAndPvModelTest {

    private static final LocalDate DATE = LocalDate.of(2026, 7, 15);

    @Test
    void pvInstallationAndIrradianceAndProductionSlotsValidateInvariants() {
        Either<DomainError, PvInstallation> validPv = PvInstallation.of(
                new BigDecimal("6.50"),
                new BigDecimal("0.85"),
                35,
                180
        );
        assertThat(validPv.isRight()).isTrue();

        assertThat(PvInstallation.of(BigDecimal.ZERO, new BigDecimal("0.85"), 35, 180).isLeft()).isTrue();
        assertThat(PvInstallation.of(new BigDecimal("5"), BigDecimal.ZERO, 35, 180).isLeft()).isTrue();
        assertThat(PvInstallation.of(new BigDecimal("5"), new BigDecimal("1.01"), 35, 180).isLeft()).isTrue();
        assertThat(PvInstallation.of(new BigDecimal("5"), new BigDecimal("0.85"), 91, 180).isLeft()).isTrue();
        assertThat(PvInstallation.of(new BigDecimal("5"), new BigDecimal("0.85"), 35, 361).isLeft()).isTrue();

        TimeSlot slot = new TimeSlot(DATE, 48);
        Either<DomainError, SolarIrradianceSlot> gti = SolarIrradianceSlot.of(
                slot,
                new BigDecimal("850"),
                IrradianceType.GLOBAL_TILTED
        );
        Either<DomainError, SolarIrradianceSlot> ghi = SolarIrradianceSlot.of(
                slot,
                BigDecimal.ZERO,
                IrradianceType.HORIZONTAL
        );
        assertThat(gti.isRight()).isTrue();
        assertThat(ghi.isRight()).isTrue();
        assertThat(SolarIrradianceSlot.of(slot, new BigDecimal("-1"), IrradianceType.HORIZONTAL).isLeft()).isTrue();
        assertThat(SolarIrradianceSlot.of(slot, BigDecimal.TEN, null).isLeft()).isTrue();

        Either<DomainError, PvProductionSlot> production = PvProductionSlot.of(
                slot,
                new BigDecimal("4.0000"),
                new BigDecimal("1.0000")
        );
        assertThat(production.isRight()).isTrue();
        assertThat(PvProductionSlot.of(slot, new BigDecimal("-0.1"), BigDecimal.ZERO).isLeft()).isTrue();
    }

    @Test
    void energyStorageValidatesSocBoundsAndComputesHeadroomAndSlotLimits() {
        Either<DomainError, EnergyStorage> storageEither = EnergyStorage.of(
                new BigDecimal("10.0"),
                new BigDecimal("5.0"),
                new BigDecimal("4.0"),
                new BigDecimal("10"),
                new BigDecimal("90"),
                new BigDecimal("30"),
                new BigDecimal("0.90")
        );

        assertThat(storageEither.isRight()).isTrue();
        EnergyStorage storage = storageEither.get();
        // 10.0 * (90 - 30) / 100 = 6.0000 kWh
        assertThat(storage.usableHeadroomKwh()).isEqualByComparingTo("6.0000");
        assertThat(storage.maxChargePerSlotKwh()).isEqualByComparingTo("1.2500");
        assertThat(storage.maxDischargePerSlotKwh()).isEqualByComparingTo("1.0000");

        // initialSoc < minSoc
        assertThat(EnergyStorage.of(
                new BigDecimal("10"),
                new BigDecimal("5"),
                new BigDecimal("5"),
                new BigDecimal("20"),
                new BigDecimal("90"),
                new BigDecimal("10"),
                new BigDecimal("0.90")
        ).isLeft()).isTrue();

        // maxSoc > 100
        assertThat(EnergyStorage.of(
                new BigDecimal("10"),
                new BigDecimal("5"),
                new BigDecimal("5"),
                new BigDecimal("10"),
                new BigDecimal("105"),
                new BigDecimal("50"),
                new BigDecimal("0.90")
        ).isLeft()).isTrue();

        // roundTripEfficiency out of (0, 1]
        assertThat(EnergyStorage.of(
                new BigDecimal("10"),
                new BigDecimal("5"),
                new BigDecimal("5"),
                new BigDecimal("10"),
                new BigDecimal("90"),
                new BigDecimal("50"),
                BigDecimal.ZERO
        ).isLeft()).isTrue();
    }

    @Test
    void evChargerValidatesWindowFeasibility() {
        // Window of 4 slots (1 hour) at 11 kW = max 11.0 kWh
        Either<DomainError, EvCharger> exactFit = EvCharger.of(
                new BigDecimal("11.0"),
                new BigDecimal("11.0"),
                80,
                83
        );
        assertThat(exactFit.isRight()).isTrue();
        assertThat(exactFit.get().availableWindowSlots()).isEqualTo(4);
        assertThat(exactFit.get().maxChargePerSlotKwh()).isEqualByComparingTo("2.7500");
        assertThat(exactFit.get().canChargeInSlot(80)).isTrue();
        assertThat(exactFit.get().canChargeInSlot(79)).isFalse();

        // Infeasible target (11.1 kWh in 4 slots at 11 kW)
        Either<DomainError, EvCharger> infeasible = EvCharger.of(
                new BigDecimal("11.0"),
                new BigDecimal("11.1"),
                80,
                83
        );
        assertThat(infeasible.isLeft()).isTrue();
        assertThat(infeasible.getLeft()).isInstanceOf(DomainError.ValidationError.class);

        assertThatThrownBy(() -> new EvCharger(new BigDecimal("11.0"), new BigDecimal("11.1"), 80, 83))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void applianceValidatesContiguousDurationAndEnergyHelpers() {
        Either<DomainError, Appliance> exactFit = Appliance.of(
                "washer-1",
                "Washing Machine",
                new BigDecimal("2.0"),
                6,
                40,
                45
        );
        assertThat(exactFit.isRight()).isTrue();
        Appliance washer = exactFit.get();
        assertThat(washer.energyPerSlotKwh()).isEqualByComparingTo("0.5000");
        assertThat(washer.totalEnergyKwh()).isEqualByComparingTo("3.0000");
        assertThat(washer.overlapsWindow(44, 50)).isTrue();
        assertThat(washer.overlapsWindow(46, 50)).isFalse();

        // Window of 5 slots cannot fit 6-slot contiguous appliance
        Either<DomainError, Appliance> tooShort = Appliance.of(
                "washer-1",
                "Washing Machine",
                new BigDecimal("2.0"),
                6,
                40,
                44
        );
        assertThat(tooShort.isLeft()).isTrue();
        assertThat(Appliance.of(" ", "Washer", BigDecimal.ONE, 1, 0, 10).isLeft()).isTrue();
    }

    @Test
    void householdProfileSupportsOptionalComponentsDefensiveCopyAndStorageToggling() {
        GeoLocation warsaw = GeoLocation.of(52.2297, 21.0122).get();
        DistributionTariff tariff = DistributionTariff.FlatTariff.of("G11", new BigDecimal("0.35")).get();
        PvInstallation pv = PvInstallation.of(new BigDecimal("6.0"), new BigDecimal("0.85"), 35, 180).get();
        EnergyStorage storage = EnergyStorage.of(
                new BigDecimal("10"),
                new BigDecimal("5"),
                new BigDecimal("5"),
                new BigDecimal("10"),
                new BigDecimal("90"),
                new BigDecimal("20"),
                new BigDecimal("0.90")
        ).get();
        EvCharger ev = EvCharger.of(new BigDecimal("11"), new BigDecimal("22"), 0, 23).get();
        Appliance dishwasher = Appliance.of("dw-1", "Dishwasher", new BigDecimal("1.8"), 4, 30, 60).get();

        List<Appliance> mutableAppliances = new ArrayList<>();
        mutableAppliances.add(dishwasher);

        Either<DomainError, HouseholdProfile> fullEither = HouseholdProfile.of(
                UUID.randomUUID(),
                "My Home",
                warsaw,
                new BigDecimal("0.40"),
                Option.some(pv),
                Option.some(storage),
                Option.some(ev),
                mutableAppliances,
                tariff,
                VatRate.PL_STANDARD
        );

        assertThat(fullEither.isRight()).isTrue();
        HouseholdProfile full = fullEither.get();
        mutableAppliances.clear();
        assertThat(full.appliances()).hasSize(1);
        assertThat(full.baseLoadPerSlotKwh()).isEqualByComparingTo("0.1000");

        HouseholdProfile withoutStorage = full.withoutEnergyStorage();
        assertThat(withoutStorage.energyStorage().isEmpty()).isTrue();
        assertThat(withoutStorage.withEnergyStorage(storage).energyStorage().contains(storage)).isTrue();

        // Duplicate appliance IDs must be rejected
        Appliance duplicateId = Appliance.of("dw-1", "Dryer", new BigDecimal("2.2"), 4, 40, 70).get();
        Either<DomainError, HouseholdProfile> duplicateEither = HouseholdProfile.of(
                UUID.randomUUID(),
                "Bad Home",
                warsaw,
                new BigDecimal("0.40"),
                Option.none(),
                Option.none(),
                Option.none(),
                List.of(dishwasher, duplicateId),
                tariff,
                VatRate.PL_STANDARD
        );
        assertThat(duplicateEither.isLeft()).isTrue();
        assertThat(duplicateEither.getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }
}
