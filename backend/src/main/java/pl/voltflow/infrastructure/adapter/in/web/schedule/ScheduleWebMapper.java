package pl.voltflow.infrastructure.adapter.in.web.schedule;

import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import pl.voltflow.domain.model.schedule.ScheduleSummary;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.DailyScheduleResponse;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.RecommendationDto;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.ScenarioComparisonResponse;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.ScheduleSlotDto;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.ScheduleSummaryDto;

import java.util.ArrayList;
import java.util.List;

/**
 * Maps schedule and scenario comparison domain models to REST response DTOs.
 */
public final class ScheduleWebMapper {

    public DailyScheduleResponse toResponse(DailySchedule schedule) {
        ScheduleSummary s = schedule.summary();
        ScheduleSummaryDto summaryDto = new ScheduleSummaryDto(
                s.totalPvProductionKwh(),
                s.totalConsumptionKwh(),
                s.totalGridImportKwh(),
                s.totalGridExportKwh(),
                s.selfConsumptionRatio(),
                s.peakHoursImportKwh(),
                s.totalImportCostPln().amount(),
                s.totalExportRevenuePln().amount(),
                s.netCostPln().amount(),
                s.netCostEur().amount()
        );

        List<ScheduleSlotDto> slotDtos = new ArrayList<>(schedule.slots().size());
        for (ScheduleSlot slot : schedule.slots()) {
            slotDtos.add(new ScheduleSlotDto(
                    slot.slot().index(),
                    slot.slot().startTime().toString(),
                    slot.slot().endTime().toString(),
                    slot.pvProductionKwh(),
                    slot.baseLoadKwh(),
                    slot.appliancesLoadKwh(),
                    slot.evChargeKwh(),
                    slot.batteryChargeKwh(),
                    slot.batteryDischargeKwh(),
                    slot.batterySocPercent(),
                    slot.gridImportKwh(),
                    slot.gridExportKwh(),
                    slot.importCostPln().amount(),
                    slot.exportRevenuePln().amount(),
                    slot.netCostPln().amount(),
                    slot.netCostEur().amount(),
                    slot.gridLoadStatus().name(),
                    slot.activeAppliances()
            ));
        }

        List<RecommendationDto> recDtos = new ArrayList<>(schedule.recommendations().size());
        for (NegativePriceRecommendation rec : schedule.recommendations()) {
            recDtos.add(toRecommendationDto(rec));
        }

        return new DailyScheduleResponse(
                schedule.id(),
                schedule.householdProfileId(),
                schedule.date(),
                schedule.mode(),
                summaryDto,
                slotDtos,
                recDtos
        );
    }

    public ScenarioComparisonResponse toComparisonResponse(ScenarioComparison comparison) {
        return new ScenarioComparisonResponse(
                comparison.baselineLabel(),
                comparison.alternativeLabel(),
                comparison.baselineNetCostPln().amount(),
                comparison.alternativeNetCostPln().amount(),
                comparison.savingsPln().amount(),
                comparison.savingsEur().amount(),
                comparison.savingsPercent(),
                comparison.selfConsumptionDelta(),
                comparison.gridImportDeltaKwh(),
                comparison.peakHoursImportDeltaKwh()
        );
    }

    private static RecommendationDto toRecommendationDto(NegativePriceRecommendation rec) {
        NegativePriceWindow w = rec.window();
        return switch (rec) {
            case NegativePriceRecommendation.ChargeStorage r -> new RecommendationDto(
                    "CHARGE_STORAGE", w.startSlot(), w.endSlot(),
                    w.startTime().toString(), w.endTime().toString(),
                    w.minRcePlnPerKwh(), w.avgRcePlnPerKwh(),
                    r.recommendedChargeKwh(), null, null, r.message());
            case NegativePriceRecommendation.ChargeEv r -> new RecommendationDto(
                    "CHARGE_EV", w.startSlot(), w.endSlot(),
                    w.startTime().toString(), w.endTime().toString(),
                    w.minRcePlnPerKwh(), w.avgRcePlnPerKwh(),
                    r.recommendedChargeKwh(), null, null, r.message());
            case NegativePriceRecommendation.ShiftAppliance r -> new RecommendationDto(
                    "SHIFT_APPLIANCE", w.startSlot(), w.endSlot(),
                    w.startTime().toString(), w.endTime().toString(),
                    w.minRcePlnPerKwh(), w.avgRcePlnPerKwh(),
                    null, r.applianceId(), r.applianceName(), r.message());
            case NegativePriceRecommendation.IncreaseConsumption r -> new RecommendationDto(
                    "INCREASE_CONSUMPTION", w.startSlot(), w.endSlot(),
                    w.startTime().toString(), w.endTime().toString(),
                    w.minRcePlnPerKwh(), w.avgRcePlnPerKwh(),
                    null, null, null, r.message());
        };
    }
}
