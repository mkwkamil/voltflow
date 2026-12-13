package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.DistributionTariff.ZoneTariff;
import pl.voltflow.domain.model.market.TariffWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HouseholdProfilePersistenceMapperTest {

    private final HouseholdProfilePersistenceMapper mapper = new HouseholdProfilePersistenceMapper();

    @Test
    void fullProfileWithZoneTariffSurvivesRoundTrip() {
        HouseholdProfile profile = fullProfile();

        HouseholdProfileEntity entity = mapper.toEntity(profile);
        Either<DomainError, HouseholdProfile> back = mapper.toDomain(entity);

        assertThat(back.isRight()).as("expected Right but got %s", back).isTrue();
        assertThat(back.get()).isEqualTo(profile);
    }

    @Test
    void fullProfileIsWrittenToFlatColumnsAndChildRows() {
        HouseholdProfileEntity entity = mapper.toEntity(fullProfile());

        assertThat(entity.getPvPeakPowerKwp()).isEqualByComparingTo("6.5");
        assertThat(entity.getPvAzimuthDegrees()).isEqualTo(180);
        assertThat(entity.getStorageCapacityKwh()).isEqualByComparingTo("10");
        assertThat(entity.getStorageInitialSoc()).isEqualByComparingTo("50");
        assertThat(entity.getEvTargetEnergyKwh()).isEqualByComparingTo("20");
        assertThat(entity.getEvLatestEndSlot()).isEqualTo(95);
        assertThat(entity.getTariffType()).isEqualTo("ZONE");
        assertThat(entity.getTariffName()).isEqualTo("G12");
        assertThat(entity.getTariffDefaultRate()).isEqualByComparingTo("0.40");
        assertThat(entity.getVatRate()).isEqualByComparingTo("0.23");
        assertThat(entity.getTariffWindows()).hasSize(2)
                .allSatisfy(window -> assertThat(window.getProfile()).isSameAs(entity));
        assertThat(entity.getAppliances()).extracting(HouseholdApplianceEntity::getApplianceId)
                .containsExactly("washer", "dishwasher");
        assertThat(entity.getAppliances()).allSatisfy(app -> assertThat(app.getProfile()).isSameAs(entity));
    }

    @Test
    void minimalProfileWithFlatTariffSurvivesRoundTrip() {
        HouseholdProfile profile = minimalProfile(UUID.randomUUID());

        HouseholdProfileEntity entity = mapper.toEntity(profile);
        Either<DomainError, HouseholdProfile> back = mapper.toDomain(entity);

        assertThat(entity.getPvPeakPowerKwp()).isNull();
        assertThat(entity.getPvTiltDegrees()).isNull();
        assertThat(entity.getStorageCapacityKwh()).isNull();
        assertThat(entity.getEvMaxPowerKw()).isNull();
        assertThat(entity.getTariffType()).isEqualTo("FLAT");
        assertThat(entity.getTariffWindows()).isEmpty();
        assertThat(entity.getAppliances()).isEmpty();
        assertThat(back.get()).isEqualTo(profile);
        assertThat(back.get().pvInstallation()).isEqualTo(Option.none());
        assertThat(back.get().energyStorage()).isEqualTo(Option.none());
        assertThat(back.get().evCharger()).isEqualTo(Option.none());
    }

    @Test
    void updateEntityReplacesScalarsOptionalGroupsAndChildren() {
        HouseholdProfile full = fullProfile();
        HouseholdProfileEntity entity = mapper.toEntity(full);
        HouseholdProfile minimal = minimalProfile(full.id());

        mapper.updateEntity(entity, minimal);

        assertThat(entity.getId()).isEqualTo(full.id());
        assertThat(entity.getName()).isEqualTo("Mieszkanie");
        assertThat(entity.getPvPeakPowerKwp()).isNull();
        assertThat(entity.getStorageCapacityKwh()).isNull();
        assertThat(entity.getEvMaxPowerKw()).isNull();
        assertThat(entity.getTariffWindows()).isEmpty();
        assertThat(entity.getAppliances()).isEmpty();
        assertThat(mapper.toDomain(entity).get()).isEqualTo(minimal);
    }

    @Test
    void clearChildrenRemovesWindowsAndAppliances() {
        HouseholdProfileEntity entity = mapper.toEntity(fullProfile());

        mapper.clearChildren(entity);

        assertThat(entity.getTariffWindows()).isEmpty();
        assertThat(entity.getAppliances()).isEmpty();
    }

    @Test
    void unknownTariffTypeGivesExternalDataError() {
        HouseholdProfileEntity entity = mapper.toEntity(minimalProfile(UUID.randomUUID()));
        entity.setTariffType("WEIRD");

        assertPostgresError(mapper.toDomain(entity));
    }

    @Test
    void halfFilledPvGroupGivesExternalDataError() {
        HouseholdProfileEntity entity = mapper.toEntity(minimalProfile(UUID.randomUUID()));
        entity.setPvPeakPowerKwp(new BigDecimal("5"));

        assertPostgresError(mapper.toDomain(entity));
    }

    @Test
    void brokenDomainInvariantGivesExternalDataErrorInsteadOfException() {
        HouseholdProfileEntity entity = mapper.toEntity(fullProfile());
        entity.setStorageInitialSoc(new BigDecimal("99"));

        assertPostgresError(mapper.toDomain(entity));
    }

    private static void assertPostgresError(Either<DomainError, HouseholdProfile> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOfSatisfying(DomainError.ExternalDataError.class,
                error -> assertThat(error.source()).isEqualTo("POSTGRESQL"));
    }

    static HouseholdProfile fullProfile() {
        return new HouseholdProfile(
                UUID.fromString("11111111-2222-3333-4444-555555555555"),
                "Dom pod Warszawą",
                new GeoLocation(new BigDecimal("52.229676"), new BigDecimal("21.012229")),
                new BigDecimal("0.35"),
                Option.some(new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180)),
                Option.some(new EnergyStorage(new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("5"),
                        new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("50"), new BigDecimal("0.9"))),
                Option.some(new EvCharger(new BigDecimal("11"), new BigDecimal("20"), 72, 95)),
                List.of(
                        new Appliance("washer", "Pralka", new BigDecimal("2"), 8, 40, 80),
                        new Appliance("dishwasher", "Zmywarka", new BigDecimal("1.5"), 6, 80, 95)),
                new ZoneTariff("G12", new BigDecimal("0.40"), List.of(
                        new TariffWindow(0, 23, new BigDecimal("0.10")),
                        new TariffWindow(88, 95, new BigDecimal("0.10")))),
                new VatRate(new BigDecimal("0.2300")));
    }

    static HouseholdProfile minimalProfile(UUID id) {
        return new HouseholdProfile(
                id,
                "Mieszkanie",
                new GeoLocation(new BigDecimal("50.064650"), new BigDecimal("19.944980")),
                new BigDecimal("0.25"),
                Option.none(),
                Option.none(),
                Option.none(),
                List.of(),
                new FlatTariff("G11", new BigDecimal("0.30")),
                new VatRate(new BigDecimal("0.2300")));
    }
}
