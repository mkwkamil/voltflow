package pl.voltflow.infrastructure.adapter.in.web.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.TariffWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.ApplianceDto;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.EnergyStorageDto;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.EvChargerDto;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.GeoLocationDto;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.ProfileResponse;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.PvInstallationDto;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.SaveProfileRequest;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.TariffDto;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.TariffWindowDto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Maps between REST DTOs and the {@link HouseholdProfile} domain aggregate.
 */
public final class ProfileWebMapper {

    public Either<DomainError, HouseholdProfile> toDomain(UUID id, SaveProfileRequest req) {
        Either<DomainError, GeoLocation> location = GeoLocation.of(
                req.location().latitude(), req.location().longitude());
        if (location.isLeft()) {
            return Either.left(location.getLeft());
        }

        Either<DomainError, Option<PvInstallation>> pv = mapPv(req.pvInstallation());
        if (pv.isLeft()) {
            return Either.left(pv.getLeft());
        }

        Either<DomainError, Option<EnergyStorage>> storage = mapStorage(req.energyStorage());
        if (storage.isLeft()) {
            return Either.left(storage.getLeft());
        }

        Either<DomainError, Option<EvCharger>> ev = mapEv(req.evCharger());
        if (ev.isLeft()) {
            return Either.left(ev.getLeft());
        }

        Either<DomainError, List<Appliance>> appliances = mapAppliances(req.appliances());
        if (appliances.isLeft()) {
            return Either.left(appliances.getLeft());
        }

        Either<DomainError, DistributionTariff> tariff = mapTariff(req.distributionTariff());
        if (tariff.isLeft()) {
            return Either.left(tariff.getLeft());
        }

        Either<DomainError, VatRate> vat = VatRate.of(req.vatRate());
        if (vat.isLeft()) {
            return Either.left(vat.getLeft());
        }

        return HouseholdProfile.of(
                id,
                req.name(),
                location.get(),
                req.baseLoadKw(),
                pv.get(),
                storage.get(),
                ev.get(),
                appliances.get(),
                tariff.get(),
                vat.get()
        );
    }

    public ProfileResponse toResponse(HouseholdProfile profile) {
        PvInstallationDto pvDto = profile.pvInstallation()
                .map(p -> new PvInstallationDto(
                        p.peakPowerKwp(), p.efficiency(), p.tiltDegrees(), p.azimuthDegrees()))
                .getOrNull();

        EnergyStorageDto storageDto = profile.energyStorage()
                .map(s -> new EnergyStorageDto(
                        s.capacityKwh(), s.maxChargePowerKw(), s.maxDischargePowerKw(),
                        s.minSocPercent(), s.maxSocPercent(), s.initialSocPercent(), s.roundTripEfficiency()))
                .getOrNull();

        EvChargerDto evDto = profile.evCharger()
                .map(e -> new EvChargerDto(
                        e.maxPowerKw(), e.targetEnergyKwh(), e.earliestStartSlot(), e.latestEndSlot()))
                .getOrNull();

        List<ApplianceDto> applianceDtos = new ArrayList<>(profile.appliances().size());
        for (Appliance a : profile.appliances()) {
            applianceDtos.add(new ApplianceDto(
                    a.id(), a.name(), a.powerKw(), a.durationSlots(), a.earliestStartSlot(), a.latestEndSlot()));
        }

        TariffDto tariffDto = switch (profile.distributionTariff()) {
            case DistributionTariff.FlatTariff flat -> new TariffDto(
                    "FLAT", flat.name(), flat.ratePlnPerKwh(), List.of());
            case DistributionTariff.ZoneTariff zone -> {
                List<TariffWindowDto> windows = new ArrayList<>(zone.windows().size());
                for (TariffWindow w : zone.windows()) {
                    windows.add(new TariffWindowDto(w.startSlot(), w.endSlot(), w.ratePlnPerKwh()));
                }
                yield new TariffDto("ZONE", zone.name(), zone.defaultRatePlnPerKwh(), windows);
            }
        };

        return new ProfileResponse(
                profile.id(),
                profile.name(),
                new GeoLocationDto(profile.location().latitude(), profile.location().longitude()),
                profile.baseLoadKw(),
                pvDto,
                storageDto,
                evDto,
                applianceDtos,
                tariffDto,
                profile.vatRate().rate()
        );
    }

    private static Either<DomainError, Option<PvInstallation>> mapPv(PvInstallationDto dto) {
        if (dto == null) {
            return Either.right(Option.none());
        }
        return PvInstallation.of(dto.peakPowerKwp(), dto.efficiency(), dto.tiltDegrees(), dto.azimuthDegrees())
                .map(Option::some);
    }

    private static Either<DomainError, Option<EnergyStorage>> mapStorage(EnergyStorageDto dto) {
        if (dto == null) {
            return Either.right(Option.none());
        }
        return EnergyStorage.of(
                dto.capacityKwh(), dto.maxChargePowerKw(), dto.maxDischargePowerKw(),
                dto.minSocPercent(), dto.maxSocPercent(), dto.initialSocPercent(), dto.roundTripEfficiency()
        ).map(Option::some);
    }

    private static Either<DomainError, Option<EvCharger>> mapEv(EvChargerDto dto) {
        if (dto == null) {
            return Either.right(Option.none());
        }
        return EvCharger.of(dto.maxPowerKw(), dto.targetEnergyKwh(), dto.earliestStartSlot(), dto.latestEndSlot())
                .map(Option::some);
    }

    private static Either<DomainError, List<Appliance>> mapAppliances(List<ApplianceDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return Either.right(List.of());
        }
        List<Appliance> result = new ArrayList<>(dtos.size());
        for (ApplianceDto dto : dtos) {
            Either<DomainError, Appliance> mapped = Appliance.of(
                    dto.id(), dto.name(), dto.powerKw(), dto.durationSlots(),
                    dto.earliestStartSlot(), dto.latestEndSlot());
            if (mapped.isLeft()) {
                return Either.left(mapped.getLeft());
            }
            result.add(mapped.get());
        }
        return Either.right(result);
    }

    private static Either<DomainError, DistributionTariff> mapTariff(TariffDto dto) {
        String type = dto.type().trim().toUpperCase(Locale.ROOT);
        return switch (type) {
            case "FLAT" -> DistributionTariff.FlatTariff.of(dto.name(), dto.defaultRatePlnPerKwh())
                    .map(t -> t);
            case "ZONE" -> {
                List<TariffWindow> windows = new ArrayList<>();
                if (dto.windows() != null) {
                    for (TariffWindowDto w : dto.windows()) {
                        Either<DomainError, TariffWindow> mapped =
                                TariffWindow.of(w.startSlot(), w.endSlot(), w.ratePlnPerKwh());
                        if (mapped.isLeft()) {
                            yield Either.left(mapped.getLeft());
                        }
                        windows.add(mapped.get());
                    }
                }
                yield DistributionTariff.ZoneTariff.of(dto.name(), dto.defaultRatePlnPerKwh(), windows)
                        .map(t -> t);
            }
            default -> Either.left(new DomainError.ValidationError(
                    "distributionTariff.type", "Unsupported tariff type: " + dto.type()));
        };
    }
}
