package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Try;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.DistributionTariff.ZoneTariff;
import pl.voltflow.domain.model.market.TariffWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;

import java.util.ArrayList;
import java.util.List;

/**
 * Two-way mapping {@link HouseholdProfile} &lt;-&gt; {@link HouseholdProfileEntity}.
 *
 * <p>Writing: {@link #toEntity(HouseholdProfile)} builds a new entity, {@link #updateEntity} overwrites a
 * managed one. To replace child rows without hitting {@code uq_household_appliance}, the adapter first calls
 * {@link #clearChildren}, flushes (orphan rows are deleted) and only then {@link #updateEntity} adds new rows.
 *
 * <p>Reading: {@link #toDomain} rebuilds the domain record through its validating constructors; corrupted
 * rows (unknown tariff type, half-filled optional groups, broken invariants) become
 * {@code Either.left(ExternalDataError("POSTGRESQL", ...))} instead of exceptions.
 */
public final class HouseholdProfilePersistenceMapper {

    static final String TARIFF_FLAT = "FLAT";
    static final String TARIFF_ZONE = "ZONE";
    private static final String SOURCE = "POSTGRESQL";

    public HouseholdProfileEntity toEntity(HouseholdProfile profile) {
        HouseholdProfileEntity entity = new HouseholdProfileEntity(profile.id());
        updateEntity(entity, profile);
        return entity;
    }

    /**
     * Removes all tariff windows and appliances; with {@code orphanRemoval = true} their rows are deleted
     * on the next flush.
     */
    public void clearChildren(HouseholdProfileEntity entity) {
        entity.getTariffWindows().clear();
        entity.getAppliances().clear();
    }

    /**
     * Copies every field of {@code profile} into {@code entity} and replaces its child collections.
     */
    public void updateEntity(HouseholdProfileEntity entity, HouseholdProfile profile) {
        clearChildren(entity);
        entity.setName(profile.name());
        entity.setLatitude(profile.location().latitude());
        entity.setLongitude(profile.location().longitude());
        entity.setBaseLoadKw(profile.baseLoadKw());
        writePv(entity, profile.pvInstallation());
        writeStorage(entity, profile.energyStorage());
        writeEv(entity, profile.evCharger());
        writeTariff(entity, profile.distributionTariff());
        entity.setVatRate(profile.vatRate().rate());

        for (Appliance appliance : profile.appliances()) {
            entity.addAppliance(new HouseholdApplianceEntity(
                    appliance.id(),
                    appliance.name(),
                    appliance.powerKw(),
                    appliance.durationSlots(),
                    appliance.earliestStartSlot(),
                    appliance.latestEndSlot()));
        }
    }

    public Either<DomainError, HouseholdProfile> toDomain(HouseholdProfileEntity entity) {
        if (entity == null) {
            return Either.left(new DomainError.ExternalDataError(SOURCE, "Household profile entity must not be null"));
        }
        return readTariff(entity).flatMap(tariff -> Try.of(() -> new HouseholdProfile(
                        entity.getId(),
                        entity.getName(),
                        new GeoLocation(entity.getLatitude(), entity.getLongitude()),
                        entity.getBaseLoadKw(),
                        readPv(entity),
                        readStorage(entity),
                        readEv(entity),
                        readAppliances(entity),
                        tariff,
                        new VatRate(entity.getVatRate())))
                .toEither()
                .mapLeft(error -> corrupted(entity, error)));
    }

    // ---------------------------------------------------------------- write helpers

    private static void writePv(HouseholdProfileEntity entity, Option<PvInstallation> pv) {
        entity.setPvPeakPowerKwp(pv.map(PvInstallation::peakPowerKwp).getOrNull());
        entity.setPvEfficiency(pv.map(PvInstallation::efficiency).getOrNull());
        entity.setPvTiltDegrees(pv.map(PvInstallation::tiltDegrees).getOrNull());
        entity.setPvAzimuthDegrees(pv.map(PvInstallation::azimuthDegrees).getOrNull());
    }

    private static void writeStorage(HouseholdProfileEntity entity, Option<EnergyStorage> storage) {
        entity.setStorageCapacityKwh(storage.map(EnergyStorage::capacityKwh).getOrNull());
        entity.setStorageMaxChargeKw(storage.map(EnergyStorage::maxChargePowerKw).getOrNull());
        entity.setStorageMaxDischargeKw(storage.map(EnergyStorage::maxDischargePowerKw).getOrNull());
        entity.setStorageMinSoc(storage.map(EnergyStorage::minSocPercent).getOrNull());
        entity.setStorageMaxSoc(storage.map(EnergyStorage::maxSocPercent).getOrNull());
        entity.setStorageInitialSoc(storage.map(EnergyStorage::initialSocPercent).getOrNull());
        entity.setStorageEfficiency(storage.map(EnergyStorage::roundTripEfficiency).getOrNull());
    }

    private static void writeEv(HouseholdProfileEntity entity, Option<EvCharger> ev) {
        entity.setEvMaxPowerKw(ev.map(EvCharger::maxPowerKw).getOrNull());
        entity.setEvTargetEnergyKwh(ev.map(EvCharger::targetEnergyKwh).getOrNull());
        entity.setEvEarliestStartSlot(ev.map(EvCharger::earliestStartSlot).getOrNull());
        entity.setEvLatestEndSlot(ev.map(EvCharger::latestEndSlot).getOrNull());
    }

    private static void writeTariff(HouseholdProfileEntity entity, DistributionTariff tariff) {
        entity.setTariffName(tariff.name());
        switch (tariff) {
            case FlatTariff flat -> {
                entity.setTariffType(TARIFF_FLAT);
                entity.setTariffDefaultRate(flat.ratePlnPerKwh());
            }
            case ZoneTariff zone -> {
                entity.setTariffType(TARIFF_ZONE);
                entity.setTariffDefaultRate(zone.defaultRatePlnPerKwh());
                for (TariffWindow window : zone.windows()) {
                    entity.addTariffWindow(new HouseholdTariffWindowEntity(
                            window.startSlot(), window.endSlot(), window.ratePlnPerKwh()));
                }
            }
        }
    }

    // ---------------------------------------------------------------- read helpers

    private static Option<PvInstallation> readPv(HouseholdProfileEntity entity) {
        if (entity.getPvPeakPowerKwp() == null) {
            return Option.none();
        }
        return Option.some(new PvInstallation(
                entity.getPvPeakPowerKwp(),
                entity.getPvEfficiency(),
                required(entity.getPvTiltDegrees(), "pv_tilt_degrees"),
                required(entity.getPvAzimuthDegrees(), "pv_azimuth_degrees")));
    }

    private static Option<EnergyStorage> readStorage(HouseholdProfileEntity entity) {
        if (entity.getStorageCapacityKwh() == null) {
            return Option.none();
        }
        return Option.some(new EnergyStorage(
                entity.getStorageCapacityKwh(),
                entity.getStorageMaxChargeKw(),
                entity.getStorageMaxDischargeKw(),
                entity.getStorageMinSoc(),
                entity.getStorageMaxSoc(),
                entity.getStorageInitialSoc(),
                entity.getStorageEfficiency()));
    }

    private static Option<EvCharger> readEv(HouseholdProfileEntity entity) {
        if (entity.getEvMaxPowerKw() == null) {
            return Option.none();
        }
        return Option.some(new EvCharger(
                entity.getEvMaxPowerKw(),
                entity.getEvTargetEnergyKwh(),
                required(entity.getEvEarliestStartSlot(), "ev_earliest_start_slot"),
                required(entity.getEvLatestEndSlot(), "ev_latest_end_slot")));
    }

    private static List<Appliance> readAppliances(HouseholdProfileEntity entity) {
        List<Appliance> appliances = new ArrayList<>(entity.getAppliances().size());
        for (HouseholdApplianceEntity row : entity.getAppliances()) {
            appliances.add(new Appliance(
                    row.getApplianceId(),
                    row.getName(),
                    row.getPowerKw(),
                    row.getDurationSlots(),
                    row.getEarliestStartSlot(),
                    row.getLatestEndSlot()));
        }
        return appliances;
    }

    private static Either<DomainError, DistributionTariff> readTariff(HouseholdProfileEntity entity) {
        String type = entity.getTariffType();
        if (TARIFF_FLAT.equals(type)) {
            return Try.<DistributionTariff>of(() -> new FlatTariff(entity.getTariffName(), entity.getTariffDefaultRate()))
                    .toEither()
                    .mapLeft(error -> corrupted(entity, error));
        }
        if (TARIFF_ZONE.equals(type)) {
            return Try.<DistributionTariff>of(() -> {
                        List<TariffWindow> windows = new ArrayList<>(entity.getTariffWindows().size());
                        for (HouseholdTariffWindowEntity row : entity.getTariffWindows()) {
                            windows.add(new TariffWindow(row.getStartSlot(), row.getEndSlot(), row.getRatePlnPerKwh()));
                        }
                        return new ZoneTariff(entity.getTariffName(), entity.getTariffDefaultRate(), windows);
                    })
                    .toEither()
                    .mapLeft(error -> corrupted(entity, error));
        }
        return Either.left(new DomainError.ExternalDataError(SOURCE,
                "Unknown tariff_type '%s' for household profile %s".formatted(type, entity.getId())));
    }

    private static int required(Integer value, String column) {
        if (value == null) {
            throw new IllegalStateException("Column " + column + " must not be null when its group is present");
        }
        return value;
    }

    private static DomainError corrupted(HouseholdProfileEntity entity, Throwable error) {
        return new DomainError.ExternalDataError(SOURCE,
                "Corrupted household profile %s: %s".formatted(entity.getId(), error.getMessage()));
    }
}
