package pl.voltflow.domain.model.household;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Complete household energy configuration used for 24-hour schedule
 * optimization.
 */
public record HouseholdProfile(
        UUID id,
        String name,
        GeoLocation location,
        BigDecimal baseLoadKw,
        Option<PvInstallation> pvInstallation,
        Option<EnergyStorage> energyStorage,
        Option<EvCharger> evCharger,
        List<Appliance> appliances,
        DistributionTariff distributionTariff,
        VatRate vatRate) {

    public static final int SCALE = 4;

    public HouseholdProfile {
        Objects.requireNonNull(id, "id must not be null");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Household profile name must not be blank");
        }
        Objects.requireNonNull(location, "location must not be null");
        Objects.requireNonNull(baseLoadKw, "baseLoadKw must not be null");
        if (baseLoadKw.signum() < 0) {
            throw new IllegalArgumentException("baseLoadKw must be >= 0, got: " + baseLoadKw);
        }
        Objects.requireNonNull(pvInstallation, "pvInstallation option must not be null");
        Objects.requireNonNull(energyStorage, "energyStorage option must not be null");
        Objects.requireNonNull(evCharger, "evCharger option must not be null");
        Objects.requireNonNull(appliances, "appliances must not be null");
        Objects.requireNonNull(distributionTariff, "distributionTariff must not be null");
        Objects.requireNonNull(vatRate, "vatRate must not be null");

        Set<String> seenIds = new HashSet<>();
        for (Appliance appliance : appliances) {
            Objects.requireNonNull(appliance, "appliance must not be null");
            if (!seenIds.add(appliance.id())) {
                throw new IllegalArgumentException("Duplicate appliance id: " + appliance.id());
            }
        }

        baseLoadKw = baseLoadKw.setScale(SCALE, RoundingMode.HALF_UP);
        appliances = List.copyOf(appliances);
    }

    public static Either<DomainError, HouseholdProfile> of(
            UUID id,
            String name,
            GeoLocation location,
            BigDecimal baseLoadKw,
            Option<PvInstallation> pvInstallation,
            Option<EnergyStorage> energyStorage,
            Option<EvCharger> evCharger,
            List<Appliance> appliances,
            DistributionTariff distributionTariff,
            VatRate vatRate) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Profile id must not be null"));
        }
        if (name == null || name.isBlank()) {
            return Either.left(new DomainError.ValidationError("name", "Profile name must not be blank"));
        }
        if (location == null) {
            return Either.left(new DomainError.ValidationError("location", "GeoLocation must not be null"));
        }
        if (baseLoadKw == null || baseLoadKw.signum() < 0) {
            return Either.left(new DomainError.ValidationError(
                    "baseLoadKw",
                    "Base load (kW) must be non-null and >= 0"));
        }
        if (pvInstallation == null || energyStorage == null || evCharger == null) {
            return Either.left(new DomainError.ValidationError(
                    "options",
                    "Optional installation fields must use Option.none() instead of null"));
        }
        if (appliances == null) {
            return Either.left(new DomainError.ValidationError("appliances", "Appliances list must not be null"));
        }
        Set<String> seenIds = new HashSet<>();
        for (Appliance appliance : appliances) {
            if (appliance == null) {
                return Either.left(new DomainError.ValidationError("appliances", "Appliance entry must not be null"));
            }
            if (!seenIds.add(appliance.id())) {
                return Either.left(new DomainError.ValidationError(
                        "appliances",
                        "Duplicate appliance id: " + appliance.id()));
            }
        }
        if (distributionTariff == null) {
            return Either.left(new DomainError.ValidationError(
                    "distributionTariff",
                    "Distribution tariff must not be null"));
        }
        if (vatRate == null) {
            return Either.left(new DomainError.ValidationError("vatRate", "VAT rate must not be null"));
        }
        return Either.right(new HouseholdProfile(
                id,
                name,
                location,
                baseLoadKw,
                pvInstallation,
                energyStorage,
                evCharger,
                appliances,
                distributionTariff,
                vatRate));
    }

    public BigDecimal baseLoadPerSlotKwh() {
        return baseLoadKw.multiply(TimeSlot.SLOT_DURATION_HOURS).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public HouseholdProfile withoutEnergyStorage() {
        return new HouseholdProfile(
                id,
                name,
                location,
                baseLoadKw,
                pvInstallation,
                Option.none(),
                evCharger,
                appliances,
                distributionTariff,
                vatRate);
    }

    public HouseholdProfile withEnergyStorage(EnergyStorage storage) {
        Objects.requireNonNull(storage, "storage must not be null");
        return new HouseholdProfile(
                id,
                name,
                location,
                baseLoadKw,
                pvInstallation,
                Option.some(storage),
                evCharger,
                appliances,
                distributionTariff,
                vatRate);
    }

    public HouseholdProfile withSelectedDevices(Option<Set<String>> enabledApplianceIds, boolean includeEvCharger) {
        Objects.requireNonNull(enabledApplianceIds, "enabledApplianceIds option must not be null");
        Option<EvCharger> selectedEv = includeEvCharger ? evCharger : Option.none();
        List<Appliance> selectedAppliances = enabledApplianceIds
                .map(ids -> appliances.stream().filter(a -> ids.contains(a.id())).toList())
                .getOrElse(appliances);
        return new HouseholdProfile(
                id,
                name,
                location,
                baseLoadKw,
                pvInstallation,
                energyStorage,
                selectedEv,
                selectedAppliances,
                distributionTariff,
                vatRate);
    }
}
