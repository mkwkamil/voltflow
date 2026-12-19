package pl.voltflow.infrastructure.adapter.in.web.schedule;

import jakarta.validation.constraints.NotNull;
import pl.voltflow.domain.model.schedule.OptimizationMode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTOs for {@code /api/v1/schedules}.
 */
public final class ScheduleDtos {

    private ScheduleDtos() {
    }

    public record OptimizeScheduleRequest(
            @NotNull(message = "householdProfileId is required") UUID householdProfileId,
            @NotNull(message = "date is required") LocalDate date,
            @NotNull(message = "mode is required") OptimizationMode mode,
            List<String> enabledApplianceIds,
            Boolean includeEvCharger
    ) {
    }

    /**
     * Compares two scenario variants for a persisted household profile on a given date.
     * Supports comparing e.g. without storage vs with storage, or two optimization modes.
     */
    public record CompareScenariosRequest(
            @NotNull(message = "householdProfileId is required") UUID householdProfileId,
            @NotNull(message = "date is required") LocalDate date,
            String baselineLabel,
            @NotNull(message = "baselineMode is required") OptimizationMode baselineMode,
            boolean baselineWithoutStorage,
            String alternativeLabel,
            @NotNull(message = "alternativeMode is required") OptimizationMode alternativeMode,
            boolean alternativeWithoutStorage
    ) {
    }

    public record DailyScheduleResponse(
            UUID id,
            UUID householdProfileId,
            LocalDate date,
            OptimizationMode mode,
            ScheduleSummaryDto summary,
            List<ScheduleSlotDto> slots,
            List<RecommendationDto> recommendations
    ) {
    }

    public record ScheduleSummaryDto(
            BigDecimal totalPvProductionKwh,
            BigDecimal totalConsumptionKwh,
            BigDecimal totalGridImportKwh,
            BigDecimal totalGridExportKwh,
            BigDecimal selfConsumptionRatio,
            BigDecimal peakHoursImportKwh,
            BigDecimal totalImportCostPln,
            BigDecimal totalExportRevenuePln,
            BigDecimal netCostPln,
            BigDecimal netCostEur
    ) {
    }

    public record ScheduleSlotDto(
            int slotIndex,
            String startTime,
            String endTime,
            BigDecimal pvProductionKwh,
            BigDecimal baseLoadKwh,
            BigDecimal appliancesLoadKwh,
            BigDecimal evChargeKwh,
            BigDecimal batteryChargeKwh,
            BigDecimal batteryDischargeKwh,
            BigDecimal batterySocPercent,
            BigDecimal gridImportKwh,
            BigDecimal gridExportKwh,
            BigDecimal importCostPln,
            BigDecimal exportRevenuePln,
            BigDecimal netCostPln,
            BigDecimal netCostEur,
            String gridLoadStatus,
            List<String> activeAppliances
    ) {
    }

    public record RecommendationDto(
            String type,
            int startSlot,
            int endSlot,
            String startTime,
            String endTime,
            BigDecimal minRcePlnPerKwh,
            BigDecimal avgRcePlnPerKwh,
            BigDecimal recommendedChargeKwh,
            String applianceId,
            String applianceName,
            String message
    ) {
    }

    public record ScenarioComparisonResponse(
            String baselineLabel,
            String alternativeLabel,
            BigDecimal baselineNetCostPln,
            BigDecimal alternativeNetCostPln,
            BigDecimal savingsPln,
            BigDecimal savingsEur,
            BigDecimal savingsPercent,
            BigDecimal selfConsumptionDelta,
            BigDecimal gridImportDeltaKwh,
            BigDecimal peakHoursImportDeltaKwh
    ) {
    }
}
