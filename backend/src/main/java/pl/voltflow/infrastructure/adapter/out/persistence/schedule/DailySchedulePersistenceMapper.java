package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import io.vavr.control.Either;
import io.vavr.control.Try;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ChargeEv;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ChargeStorage;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.IncreaseConsumption;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ShiftAppliance;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import pl.voltflow.domain.model.schedule.ScheduleSummary;

import java.util.ArrayList;
import java.util.List;

/**
 * Two-way mapping {@link DailySchedule} &lt;-&gt; {@link DailyScheduleEntity}.
 *
 * <ul>
 *     <li>96 {@link ScheduleSlot}s become 96 {@code schedule_slots} rows; {@code activeAppliances} is stored as
 *         one TEXT value (see {@link #encodeAppliances}),</li>
 *     <li>{@link ScheduleSummary} is stored as-is (not recomputed on read), money via {@code Money.pln/eur},</li>
 *     <li>the 4 variants of the sealed {@link NegativePriceRecommendation} are flattened into one table with a
 *         {@code recommendation_type} discriminator and kept in their original order.</li>
 * </ul>
 *
 * <p>Like the profile mapper, {@link #toDomain} never throws: corrupted rows become
 * {@code Either.left(ExternalDataError("POSTGRESQL", ...))}.
 */
public final class DailySchedulePersistenceMapper {

    static final String CHARGE_STORAGE = "CHARGE_STORAGE";
    static final String CHARGE_EV = "CHARGE_EV";
    static final String SHIFT_APPLIANCE = "SHIFT_APPLIANCE";
    static final String INCREASE_CONSUMPTION = "INCREASE_CONSUMPTION";

    private static final String SOURCE = "POSTGRESQL";
    private static final char SEPARATOR = ',';
    private static final char ESCAPE = '\\';

    public DailyScheduleEntity toEntity(DailySchedule schedule) {
        DailyScheduleEntity entity = new DailyScheduleEntity(schedule.id(), schedule.householdProfileId());
        updateEntity(entity, schedule);
        return entity;
    }

    /**
     * Removes all slot and recommendation rows; with {@code orphanRemoval = true} they are deleted on the next
     * flush. The adapter flushes before {@link #updateEntity} to avoid {@code uq_schedule_slot_index} conflicts.
     */
    public void clearChildren(DailyScheduleEntity entity) {
        entity.getSlots().clear();
        entity.getRecommendations().clear();
    }

    public void updateEntity(DailyScheduleEntity entity, DailySchedule schedule) {
        clearChildren(entity);
        entity.setHouseholdProfileId(schedule.householdProfileId());
        entity.setScheduleDate(schedule.date());
        entity.setOptimizationMode(schedule.mode().name());
        writeSummary(entity, schedule.summary());
        for (ScheduleSlot slot : schedule.slots()) {
            entity.addSlot(toSlotEntity(slot));
        }
        int order = 0;
        for (NegativePriceRecommendation recommendation : schedule.recommendations()) {
            entity.addRecommendation(toRecommendationEntity(recommendation, order++));
        }
    }

    public Either<DomainError, DailySchedule> toDomain(DailyScheduleEntity entity) {
        if (entity == null) {
            return Either.left(new DomainError.ExternalDataError(SOURCE, "Daily schedule entity must not be null"));
        }
        return Try.of(() -> new DailySchedule(
                        entity.getId(),
                        entity.getHouseholdProfileId(),
                        entity.getScheduleDate(),
                        OptimizationMode.valueOf(entity.getOptimizationMode()),
                        readSlots(entity),
                        readSummary(entity),
                        readRecommendations(entity)))
                .toEither()
                .mapLeft(error -> new DomainError.ExternalDataError(SOURCE,
                        "Corrupted daily schedule %s: %s".formatted(entity.getId(), error.getMessage())));
    }

    // ---------------------------------------------------------------- active appliances encoding

    /**
     * Joins appliance names with {@code ','}; a literal {@code ','} or {@code '\'} inside a name is escaped with
     * {@code '\'}. An empty list is stored as {@code ""} (the column default).
     */
    static String encodeAppliances(List<String> appliances) {
        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < appliances.size(); i++) {
            if (i > 0) {
                encoded.append(SEPARATOR);
            }
            for (char c : appliances.get(i).toCharArray()) {
                if (c == SEPARATOR || c == ESCAPE) {
                    encoded.append(ESCAPE);
                }
                encoded.append(c);
            }
        }
        return encoded.toString();
    }

    static List<String> decodeAppliances(String encoded) {
        List<String> appliances = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) {
            return appliances;
        }
        StringBuilder current = new StringBuilder();
        boolean escaped = false;
        for (char c : encoded.toCharArray()) {
            if (escaped) {
                current.append(c);
                escaped = false;
            } else if (c == ESCAPE) {
                escaped = true;
            } else if (c == SEPARATOR) {
                appliances.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        appliances.add(current.toString());
        return appliances;
    }

    // ---------------------------------------------------------------- write helpers

    private static void writeSummary(DailyScheduleEntity entity, ScheduleSummary summary) {
        entity.setTotalPvProductionKwh(summary.totalPvProductionKwh());
        entity.setTotalConsumptionKwh(summary.totalConsumptionKwh());
        entity.setTotalGridImportKwh(summary.totalGridImportKwh());
        entity.setTotalGridExportKwh(summary.totalGridExportKwh());
        entity.setSelfConsumptionRatio(summary.selfConsumptionRatio());
        entity.setPeakHoursImportKwh(summary.peakHoursImportKwh());
        entity.setTotalImportCostPln(summary.totalImportCostPln().amount());
        entity.setTotalExportRevenuePln(summary.totalExportRevenuePln().amount());
        entity.setNetCostPln(summary.netCostPln().amount());
        entity.setNetCostEur(summary.netCostEur().amount());
    }

    private static ScheduleSlotEntity toSlotEntity(ScheduleSlot slot) {
        ScheduleSlotEntity row = new ScheduleSlotEntity();
        row.setSlotIndex(slot.slot().index());
        row.setPvProductionKwh(slot.pvProductionKwh());
        row.setBaseLoadKwh(slot.baseLoadKwh());
        row.setAppliancesLoadKwh(slot.appliancesLoadKwh());
        row.setEvChargeKwh(slot.evChargeKwh());
        row.setBatteryChargeKwh(slot.batteryChargeKwh());
        row.setBatteryDischargeKwh(slot.batteryDischargeKwh());
        row.setBatterySocPercent(slot.batterySocPercent());
        row.setGridImportKwh(slot.gridImportKwh());
        row.setGridExportKwh(slot.gridExportKwh());
        row.setImportCostPln(slot.importCostPln().amount());
        row.setExportRevenuePln(slot.exportRevenuePln().amount());
        row.setNetCostPln(slot.netCostPln().amount());
        row.setNetCostEur(slot.netCostEur().amount());
        row.setGridLoadStatus(slot.gridLoadStatus().name());
        row.setActiveAppliances(encodeAppliances(slot.activeAppliances()));
        return row;
    }

    private static ScheduleRecommendationEntity toRecommendationEntity(NegativePriceRecommendation recommendation, int order) {
        ScheduleRecommendationEntity row = new ScheduleRecommendationEntity();
        NegativePriceWindow window = recommendation.window();
        row.setRecommendationOrder(order);
        row.setWindowDate(window.date());
        row.setStartSlot(window.startSlot());
        row.setEndSlot(window.endSlot());
        row.setMinRcePlnPerKwh(window.minRcePlnPerKwh());
        row.setAvgRcePlnPerKwh(window.avgRcePlnPerKwh());
        row.setSlotCount(window.slotCount());
        row.setMessage(recommendation.message());
        switch (recommendation) {
            case ChargeStorage storage -> {
                row.setRecommendationType(CHARGE_STORAGE);
                row.setRecommendedChargeKwh(storage.recommendedChargeKwh());
            }
            case ChargeEv ev -> {
                row.setRecommendationType(CHARGE_EV);
                row.setRecommendedChargeKwh(ev.recommendedChargeKwh());
            }
            case ShiftAppliance shift -> {
                row.setRecommendationType(SHIFT_APPLIANCE);
                row.setApplianceId(shift.applianceId());
                row.setApplianceName(shift.applianceName());
            }
            case IncreaseConsumption ignored -> row.setRecommendationType(INCREASE_CONSUMPTION);
        }
        return row;
    }

    // ---------------------------------------------------------------- read helpers

    private static List<ScheduleSlot> readSlots(DailyScheduleEntity entity) {
        List<ScheduleSlot> slots = new ArrayList<>(entity.getSlots().size());
        for (ScheduleSlotEntity row : entity.getSlots()) {
            slots.add(new ScheduleSlot(
                    new TimeSlot(entity.getScheduleDate(), row.getSlotIndex()),
                    row.getPvProductionKwh(),
                    row.getBaseLoadKwh(),
                    row.getAppliancesLoadKwh(),
                    row.getEvChargeKwh(),
                    row.getBatteryChargeKwh(),
                    row.getBatteryDischargeKwh(),
                    row.getBatterySocPercent(),
                    row.getGridImportKwh(),
                    row.getGridExportKwh(),
                    Money.pln(row.getImportCostPln()),
                    Money.pln(row.getExportRevenuePln()),
                    Money.pln(row.getNetCostPln()),
                    Money.eur(row.getNetCostEur()),
                    GridLoadStatus.valueOf(row.getGridLoadStatus()),
                    decodeAppliances(row.getActiveAppliances())));
        }
        return slots;
    }

    private static ScheduleSummary readSummary(DailyScheduleEntity entity) {
        return new ScheduleSummary(
                entity.getTotalPvProductionKwh(),
                entity.getTotalConsumptionKwh(),
                entity.getTotalGridImportKwh(),
                entity.getTotalGridExportKwh(),
                entity.getSelfConsumptionRatio(),
                entity.getPeakHoursImportKwh(),
                Money.pln(entity.getTotalImportCostPln()),
                Money.pln(entity.getTotalExportRevenuePln()),
                Money.pln(entity.getNetCostPln()),
                Money.eur(entity.getNetCostEur()));
    }

    private static List<NegativePriceRecommendation> readRecommendations(DailyScheduleEntity entity) {
        List<ScheduleRecommendationEntity> rows = new ArrayList<>(entity.getRecommendations());
        rows.sort((a, b) -> Integer.compare(a.getRecommendationOrder(), b.getRecommendationOrder()));
        List<NegativePriceRecommendation> recommendations = new ArrayList<>(rows.size());
        for (ScheduleRecommendationEntity row : rows) {
            NegativePriceWindow window = new NegativePriceWindow(
                    row.getWindowDate(),
                    row.getStartSlot(),
                    row.getEndSlot(),
                    row.getMinRcePlnPerKwh(),
                    row.getAvgRcePlnPerKwh(),
                    row.getSlotCount());
            recommendations.add(switch (row.getRecommendationType()) {
                case CHARGE_STORAGE -> new ChargeStorage(window, row.getRecommendedChargeKwh(), row.getMessage());
                case CHARGE_EV -> new ChargeEv(window, row.getRecommendedChargeKwh(), row.getMessage());
                case SHIFT_APPLIANCE -> new ShiftAppliance(
                        window, row.getApplianceId(), row.getApplianceName(), row.getMessage());
                case INCREASE_CONSUMPTION -> new IncreaseConsumption(window, row.getMessage());
                default -> throw new IllegalStateException(
                        "Unknown recommendation_type: " + row.getRecommendationType());
            });
        }
        return recommendations;
    }
}
