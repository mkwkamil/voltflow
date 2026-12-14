package pl.voltflow.infrastructure.adapter.in.web.profile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTOs for {@code /api/v1/profiles}.
 */
public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record SaveProfileRequest(
            @NotBlank(message = "Profile name must not be blank") String name,
            @NotNull(message = "Location is required") @Valid GeoLocationDto location,
            @NotNull(message = "baseLoadKw is required") @DecimalMin("0.0") BigDecimal baseLoadKw,
            @Valid PvInstallationDto pvInstallation,
            @Valid EnergyStorageDto energyStorage,
            @Valid EvChargerDto evCharger,
            @Valid List<ApplianceDto> appliances,
            @NotNull(message = "Distribution tariff is required") @Valid TariffDto distributionTariff,
            @NotNull(message = "vatRate is required") @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal vatRate
    ) {
    }

    public record ProfileResponse(
            UUID id,
            String name,
            GeoLocationDto location,
            BigDecimal baseLoadKw,
            PvInstallationDto pvInstallation,
            EnergyStorageDto energyStorage,
            EvChargerDto evCharger,
            List<ApplianceDto> appliances,
            TariffDto distributionTariff,
            BigDecimal vatRate
    ) {
    }

    public record GeoLocationDto(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude
    ) {
    }

    public record PvInstallationDto(
            @NotNull @DecimalMin("0.0001") BigDecimal peakPowerKwp,
            @NotNull @DecimalMin("0.0001") @DecimalMax("1.0") BigDecimal efficiency,
            @Min(0) @Max(90) int tiltDegrees,
            @Min(0) @Max(360) int azimuthDegrees
    ) {
    }

    public record EnergyStorageDto(
            @NotNull @DecimalMin("0.0001") BigDecimal capacityKwh,
            @NotNull @DecimalMin("0.0001") BigDecimal maxChargePowerKw,
            @NotNull @DecimalMin("0.0001") BigDecimal maxDischargePowerKw,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal minSocPercent,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal maxSocPercent,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal initialSocPercent,
            @NotNull @DecimalMin("0.0001") @DecimalMax("1.0") BigDecimal roundTripEfficiency
    ) {
    }

    public record EvChargerDto(
            @NotNull @DecimalMin("0.0001") BigDecimal maxPowerKw,
            @NotNull @DecimalMin("0.0001") BigDecimal targetEnergyKwh,
            @Min(0) @Max(95) int earliestStartSlot,
            @Min(0) @Max(95) int latestEndSlot
    ) {
    }

    public record ApplianceDto(
            @NotBlank String id,
            @NotBlank String name,
            @NotNull @DecimalMin("0.0001") BigDecimal powerKw,
            @Min(1) int durationSlots,
            @Min(0) @Max(95) int earliestStartSlot,
            @Min(0) @Max(95) int latestEndSlot
    ) {
    }

    public record TariffDto(
            @NotBlank String type,
            @NotBlank String name,
            @NotNull @DecimalMin("0.0") BigDecimal defaultRatePlnPerKwh,
            @Valid List<TariffWindowDto> windows
    ) {
    }

    public record TariffWindowDto(
            @Min(0) @Max(95) int startSlot,
            @Min(0) @Max(95) int endSlot,
            @NotNull @DecimalMin("0.0") BigDecimal ratePlnPerKwh
    ) {
    }
}
