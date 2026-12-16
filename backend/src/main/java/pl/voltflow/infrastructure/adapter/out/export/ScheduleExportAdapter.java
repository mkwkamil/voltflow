package pl.voltflow.infrastructure.adapter.out.export;

import io.vavr.control.Either;
import io.vavr.control.Try;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import pl.voltflow.domain.model.schedule.ScheduleSummary;
import pl.voltflow.domain.port.out.ScheduleExportPort;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Infrastructure adapter implementing {@link ScheduleExportPort} for CSV (UTF-8) and JSON export.
 */
public final class ScheduleExportAdapter implements ScheduleExportPort {

    public static final String CSV_HEADER =
            "slot_index,start_time,end_time,pv_kwh,base_load_kwh,appliances_kwh,ev_kwh,"
                    + "battery_charge_kwh,battery_discharge_kwh,battery_soc_pct,grid_import_kwh,"
                    + "grid_export_kwh,net_cost_pln,net_cost_eur,grid_status,active_appliances";

    private final ObjectMapper objectMapper;

    public ScheduleExportAdapter(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    @Override
    public Either<DomainError, ExportedSchedule> export(DailySchedule schedule, ExportFormat format) {
        if (schedule == null) {
            return Either.left(new DomainError.ValidationError("schedule", "DailySchedule must not be null"));
        }
        if (format == null) {
            return Either.left(new DomainError.ValidationError("format", "ExportFormat must not be null"));
        }

        String fileName = "voltflow-schedule-%s-%s.%s".formatted(
                schedule.date(),
                schedule.mode().name().toLowerCase(Locale.ROOT),
                format.fileExtension()
        );

        return switch (format) {
            case CSV -> exportCsv(schedule, fileName);
            case JSON -> exportJson(schedule, fileName);
        };
    }

    private Either<DomainError, ExportedSchedule> exportCsv(DailySchedule schedule, String fileName) {
        StringBuilder csv = new StringBuilder(8192);
        csv.append(CSV_HEADER).append('\n');

        for (ScheduleSlot slot : schedule.slots()) {
            String activeAppliances = String.join(";", slot.activeAppliances());
            csv.append(slot.slot().index()).append(',')
                    .append(slot.slot().startTime()).append(',')
                    .append(slot.slot().endTime()).append(',')
                    .append(slot.pvProductionKwh().toPlainString()).append(',')
                    .append(slot.baseLoadKwh().toPlainString()).append(',')
                    .append(slot.appliancesLoadKwh().toPlainString()).append(',')
                    .append(slot.evChargeKwh().toPlainString()).append(',')
                    .append(slot.batteryChargeKwh().toPlainString()).append(',')
                    .append(slot.batteryDischargeKwh().toPlainString()).append(',')
                    .append(slot.batterySocPercent().toPlainString()).append(',')
                    .append(slot.gridImportKwh().toPlainString()).append(',')
                    .append(slot.gridExportKwh().toPlainString()).append(',')
                    .append(slot.netCostPln().amount().toPlainString()).append(',')
                    .append(slot.netCostEur().amount().toPlainString()).append(',')
                    .append(slot.gridLoadStatus().name()).append(',')
                    .append(escapeCsv(activeAppliances)).append('\n');
        }

        return ExportedSchedule.of(fileName, ExportFormat.CSV, csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private Either<DomainError, ExportedSchedule> exportJson(DailySchedule schedule, String fileName) {
        ScheduleJsonPayload payload = toJsonPayload(schedule);
        return Try.of(() -> objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(payload))
                .toEither()
                .mapLeft(err -> (DomainError) new DomainError.ScheduleError(
                        "Failed to serialize schedule to JSON: " + err.getMessage()))
                .flatMap(bytes -> ExportedSchedule.of(fileName, ExportFormat.JSON, bytes));
    }

    private static String escapeCsv(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static ScheduleJsonPayload toJsonPayload(DailySchedule schedule) {
        ScheduleSummary s = schedule.summary();
        SummaryJson summary = new SummaryJson(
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

        List<SlotJson> slots = new ArrayList<>(schedule.slots().size());
        for (ScheduleSlot slot : schedule.slots()) {
            slots.add(new SlotJson(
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
                    slot.netCostPln().amount(),
                    slot.netCostEur().amount(),
                    slot.gridLoadStatus().name(),
                    slot.activeAppliances()
            ));
        }

        List<RecommendationJson> recommendations = new ArrayList<>(schedule.recommendations().size());
        for (NegativePriceRecommendation rec : schedule.recommendations()) {
            recommendations.add(toRecommendationJson(rec));
        }

        return new ScheduleJsonPayload(
                schedule.id().toString(),
                schedule.householdProfileId().toString(),
                schedule.date().toString(),
                schedule.mode().name(),
                summary,
                slots,
                recommendations
        );
    }

    private static RecommendationJson toRecommendationJson(NegativePriceRecommendation rec) {
        return switch (rec) {
            case NegativePriceRecommendation.ChargeStorage r -> new RecommendationJson(
                    "CHARGE_STORAGE", r.window().startSlot(), r.window().endSlot(),
                    r.recommendedChargeKwh(), null, null, r.message());
            case NegativePriceRecommendation.ChargeEv r -> new RecommendationJson(
                    "CHARGE_EV", r.window().startSlot(), r.window().endSlot(),
                    r.recommendedChargeKwh(), null, null, r.message());
            case NegativePriceRecommendation.ShiftAppliance r -> new RecommendationJson(
                    "SHIFT_APPLIANCE", r.window().startSlot(), r.window().endSlot(),
                    null, r.applianceId(), r.applianceName(), r.message());
            case NegativePriceRecommendation.IncreaseConsumption r -> new RecommendationJson(
                    "INCREASE_CONSUMPTION", r.window().startSlot(), r.window().endSlot(),
                    null, null, null, r.message());
        };
    }

    private record ScheduleJsonPayload(
            String id,
            String householdProfileId,
            String date,
            String mode,
            SummaryJson summary,
            List<SlotJson> slots,
            List<RecommendationJson> recommendations
    ) {
    }

    private record SummaryJson(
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

    private record SlotJson(
            int slotIndex,
            String startTime,
            String endTime,
            BigDecimal pvKwh,
            BigDecimal baseLoadKwh,
            BigDecimal appliancesKwh,
            BigDecimal evKwh,
            BigDecimal batteryChargeKwh,
            BigDecimal batteryDischargeKwh,
            BigDecimal batterySocPct,
            BigDecimal gridImportKwh,
            BigDecimal gridExportKwh,
            BigDecimal netCostPln,
            BigDecimal netCostEur,
            String gridStatus,
            List<String> activeAppliances
    ) {
    }

    private record RecommendationJson(
            String type,
            int startSlot,
            int endSlot,
            BigDecimal recommendedChargeKwh,
            String applianceId,
            String applianceName,
            String message
    ) {
    }
}
