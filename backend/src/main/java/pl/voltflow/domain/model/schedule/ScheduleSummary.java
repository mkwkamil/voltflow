package pl.voltflow.domain.model.schedule;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Aggregated daily energy and financial metrics computed from schedule slots.
 */
public record ScheduleSummary(
        BigDecimal totalPvProductionKwh,
        BigDecimal totalConsumptionKwh,
        BigDecimal totalGridImportKwh,
        BigDecimal totalGridExportKwh,
        BigDecimal selfConsumptionRatio,
        BigDecimal peakHoursImportKwh,
        Money totalImportCostPln,
        Money totalExportRevenuePln,
        Money netCostPln,
        Money netCostEur
) {

    public static final int SCALE = ScheduleSlot.ENERGY_SCALE;

    public ScheduleSummary {
        Objects.requireNonNull(totalPvProductionKwh, "totalPvProductionKwh must not be null");
        Objects.requireNonNull(totalConsumptionKwh, "totalConsumptionKwh must not be null");
        Objects.requireNonNull(totalGridImportKwh, "totalGridImportKwh must not be null");
        Objects.requireNonNull(totalGridExportKwh, "totalGridExportKwh must not be null");
        Objects.requireNonNull(selfConsumptionRatio, "selfConsumptionRatio must not be null");
        Objects.requireNonNull(peakHoursImportKwh, "peakHoursImportKwh must not be null");
        Objects.requireNonNull(totalImportCostPln, "totalImportCostPln must not be null");
        Objects.requireNonNull(totalExportRevenuePln, "totalExportRevenuePln must not be null");
        Objects.requireNonNull(netCostPln, "netCostPln must not be null");
        Objects.requireNonNull(netCostEur, "netCostEur must not be null");

        requireNonNegative(totalPvProductionKwh, "totalPvProductionKwh");
        requireNonNegative(totalConsumptionKwh, "totalConsumptionKwh");
        requireNonNegative(totalGridImportKwh, "totalGridImportKwh");
        requireNonNegative(totalGridExportKwh, "totalGridExportKwh");
        requireNonNegative(peakHoursImportKwh, "peakHoursImportKwh");

        if (selfConsumptionRatio.signum() < 0 || selfConsumptionRatio.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(
                    "selfConsumptionRatio must be in range [0, 1], got: " + selfConsumptionRatio
            );
        }
        if (totalImportCostPln.currency() != Currency.PLN
                || totalExportRevenuePln.currency() != Currency.PLN
                || netCostPln.currency() != Currency.PLN
                || netCostEur.currency() != Currency.EUR) {
            throw new IllegalArgumentException("ScheduleSummary monetary fields have invalid currencies");
        }
        if (totalExportRevenuePln.isNegative()) {
            throw new IllegalArgumentException("totalExportRevenuePln must be >= 0");
        }

        totalPvProductionKwh = totalPvProductionKwh.setScale(SCALE, RoundingMode.HALF_UP);
        totalConsumptionKwh = totalConsumptionKwh.setScale(SCALE, RoundingMode.HALF_UP);
        totalGridImportKwh = totalGridImportKwh.setScale(SCALE, RoundingMode.HALF_UP);
        totalGridExportKwh = totalGridExportKwh.setScale(SCALE, RoundingMode.HALF_UP);
        selfConsumptionRatio = selfConsumptionRatio.setScale(SCALE, RoundingMode.HALF_UP);
        peakHoursImportKwh = peakHoursImportKwh.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, ScheduleSummary> fromSlots(List<ScheduleSlot> slots) {
        if (slots == null || slots.isEmpty()) {
            return Either.left(new DomainError.ScheduleError("Cannot build ScheduleSummary from empty slot list"));
        }

        BigDecimal pvTotal = BigDecimal.ZERO;
        BigDecimal consumptionTotal = BigDecimal.ZERO;
        BigDecimal gridImportTotal = BigDecimal.ZERO;
        BigDecimal gridExportTotal = BigDecimal.ZERO;
        BigDecimal peakImportTotal = BigDecimal.ZERO;
        BigDecimal importCostPlnTotal = BigDecimal.ZERO;
        BigDecimal exportRevenuePlnTotal = BigDecimal.ZERO;
        BigDecimal netCostPlnTotal = BigDecimal.ZERO;
        BigDecimal netCostEurTotal = BigDecimal.ZERO;

        for (ScheduleSlot slot : slots) {
            if (slot == null) {
                return Either.left(new DomainError.ScheduleError("Schedule slot must not be null"));
            }
            pvTotal = pvTotal.add(slot.pvProductionKwh());
            consumptionTotal = consumptionTotal.add(slot.totalConsumptionKwh());
            gridImportTotal = gridImportTotal.add(slot.gridImportKwh());
            gridExportTotal = gridExportTotal.add(slot.gridExportKwh());
            if (slot.gridLoadStatus().isPeakHour()) {
                peakImportTotal = peakImportTotal.add(slot.gridImportKwh());
            }
            importCostPlnTotal = importCostPlnTotal.add(slot.importCostPln().amount());
            exportRevenuePlnTotal = exportRevenuePlnTotal.add(slot.exportRevenuePln().amount());
            netCostPlnTotal = netCostPlnTotal.add(slot.netCostPln().amount());
            netCostEurTotal = netCostEurTotal.add(slot.netCostEur().amount());
        }

        BigDecimal selfConsumptionRatio = computeSelfConsumptionRatio(pvTotal, gridExportTotal);

        return Either.right(new ScheduleSummary(
                pvTotal,
                consumptionTotal,
                gridImportTotal,
                gridExportTotal,
                selfConsumptionRatio,
                peakImportTotal,
                Money.pln(importCostPlnTotal),
                Money.pln(exportRevenuePlnTotal),
                Money.pln(netCostPlnTotal),
                Money.eur(netCostEurTotal)
        ));
    }

    private static BigDecimal computeSelfConsumptionRatio(BigDecimal pvTotal, BigDecimal gridExportTotal) {
        if (pvTotal.signum() == 0) {
            return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal selfConsumed = pvTotal.subtract(gridExportTotal);
        if (selfConsumed.signum() <= 0) {
            return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal ratio = selfConsumed.divide(pvTotal, SCALE, RoundingMode.HALF_UP);
        return ratio.compareTo(BigDecimal.ONE) > 0
                ? BigDecimal.ONE.setScale(SCALE, RoundingMode.HALF_UP)
                : ratio;
    }

    private static void requireNonNegative(BigDecimal value, String field) {
        if (value.signum() < 0) {
            throw new IllegalArgumentException(field + " must be >= 0, got: " + value);
        }
    }
}
