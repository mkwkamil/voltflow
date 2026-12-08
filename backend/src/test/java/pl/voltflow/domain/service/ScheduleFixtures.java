package pl.voltflow.domain.service;

import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Builds valid 96-slot {@link DailySchedule}s with chosen daily totals for service tests.
 * Slot 0 carries PV, off-peak import, export and money; slot 1 carries the peak-hour import.
 */
final class ScheduleFixtures {

    static final UUID PROFILE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private ScheduleFixtures() {
    }

    static DailySchedule schedule(LocalDate date, String netCostPln, String netCostEur) {
        return schedule(date, "10", "5", "2", "1", netCostPln, netCostEur);
    }

    static DailySchedule schedule(
            LocalDate date,
            String pvKwh,
            String gridImportKwh,
            String gridExportKwh,
            String peakImportKwh,
            String netCostPln,
            String netCostEur
    ) {
        BigDecimal peak = new BigDecimal(peakImportKwh);
        BigDecimal offPeakImport = new BigDecimal(gridImportKwh).subtract(peak);
        BigDecimal netPln = new BigDecimal(netCostPln);
        Money importCost = Money.pln(netPln.max(BigDecimal.ZERO));
        Money exportRevenue = Money.pln(netPln.negate().max(BigDecimal.ZERO));

        List<ScheduleSlot> slots = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            TimeSlot slot = new TimeSlot(date, i);
            if (i == 0) {
                slots.add(slot(slot, new BigDecimal(pvKwh), offPeakImport, new BigDecimal(gridExportKwh),
                        importCost, exportRevenue, Money.pln(netPln), Money.eur(netCostEur), GridLoadStatus.NORMAL));
            } else if (i == 1) {
                slots.add(slot(slot, BigDecimal.ZERO, peak, BigDecimal.ZERO,
                        Money.zero(Currency.PLN),
                        Money.zero(Currency.PLN),
                        Money.zero(Currency.PLN),
                        Money.zero(Currency.EUR),
                        GridLoadStatus.SAVING_REQUIRED));
            } else {
                slots.add(slot(slot, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        Money.zero(Currency.PLN),
                        Money.zero(Currency.PLN),
                        Money.zero(Currency.PLN),
                        Money.zero(Currency.EUR),
                        GridLoadStatus.NORMAL));
            }
        }
        return DailySchedule.of(UUID.randomUUID(), PROFILE_ID, date, OptimizationMode.LOWEST_COST, slots, List.of())
                .getOrElseThrow(error -> new IllegalStateException(error.message()));
    }

    private static ScheduleSlot slot(
            TimeSlot slot,
            BigDecimal pv,
            BigDecimal gridImport,
            BigDecimal gridExport,
            Money importCost,
            Money exportRevenue,
            Money netPln,
            Money netEur,
            GridLoadStatus status
    ) {
        return new ScheduleSlot(slot, pv, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, gridImport, gridExport, importCost, exportRevenue, netPln, netEur,
                status, List.of());
    }
}
