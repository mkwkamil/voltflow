package pl.voltflow.domain.model.schedule;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Complete energy and financial state of a single 15-minute slot in an optimized 24h schedule.
 */
public record ScheduleSlot(
        TimeSlot slot,
        BigDecimal pvProductionKwh,
        BigDecimal baseLoadKwh,
        BigDecimal appliancesLoadKwh,
        BigDecimal evChargeKwh,
        BigDecimal batteryChargeKwh,
        BigDecimal batteryDischargeKwh,
        BigDecimal batterySocPercent,
        BigDecimal gridImportKwh,
        BigDecimal gridExportKwh,
        Money importCostPln,
        Money exportRevenuePln,
        Money netCostPln,
        Money netCostEur,
        GridLoadStatus gridLoadStatus,
        List<String> activeAppliances
) {

    public static final int ENERGY_SCALE = 4;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public ScheduleSlot {
        Objects.requireNonNull(slot, "slot must not be null");
        Objects.requireNonNull(pvProductionKwh, "pvProductionKwh must not be null");
        Objects.requireNonNull(baseLoadKwh, "baseLoadKwh must not be null");
        Objects.requireNonNull(appliancesLoadKwh, "appliancesLoadKwh must not be null");
        Objects.requireNonNull(evChargeKwh, "evChargeKwh must not be null");
        Objects.requireNonNull(batteryChargeKwh, "batteryChargeKwh must not be null");
        Objects.requireNonNull(batteryDischargeKwh, "batteryDischargeKwh must not be null");
        Objects.requireNonNull(batterySocPercent, "batterySocPercent must not be null");
        Objects.requireNonNull(gridImportKwh, "gridImportKwh must not be null");
        Objects.requireNonNull(gridExportKwh, "gridExportKwh must not be null");
        Objects.requireNonNull(importCostPln, "importCostPln must not be null");
        Objects.requireNonNull(exportRevenuePln, "exportRevenuePln must not be null");
        Objects.requireNonNull(netCostPln, "netCostPln must not be null");
        Objects.requireNonNull(netCostEur, "netCostEur must not be null");
        Objects.requireNonNull(gridLoadStatus, "gridLoadStatus must not be null");
        Objects.requireNonNull(activeAppliances, "activeAppliances must not be null");

        requireNonNegative(pvProductionKwh, "pvProductionKwh");
        requireNonNegative(baseLoadKwh, "baseLoadKwh");
        requireNonNegative(appliancesLoadKwh, "appliancesLoadKwh");
        requireNonNegative(evChargeKwh, "evChargeKwh");
        requireNonNegative(batteryChargeKwh, "batteryChargeKwh");
        requireNonNegative(batteryDischargeKwh, "batteryDischargeKwh");
        requireNonNegative(gridImportKwh, "gridImportKwh");
        requireNonNegative(gridExportKwh, "gridExportKwh");

        if (batterySocPercent.signum() < 0 || batterySocPercent.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("batterySocPercent must be in range [0, 100], got: " + batterySocPercent);
        }
        requireCurrency(importCostPln, Currency.PLN, "importCostPln");
        requireCurrency(exportRevenuePln, Currency.PLN, "exportRevenuePln");
        requireCurrency(netCostPln, Currency.PLN, "netCostPln");
        requireCurrency(netCostEur, Currency.EUR, "netCostEur");
        if (exportRevenuePln.isNegative()) {
            throw new IllegalArgumentException("exportRevenuePln must be >= 0, got: " + exportRevenuePln.amount());
        }
        for (String appliance : activeAppliances) {
            if (appliance == null || appliance.isBlank()) {
                throw new IllegalArgumentException("activeAppliances entries must not be null or blank");
            }
        }

        pvProductionKwh = scaleEnergy(pvProductionKwh);
        baseLoadKwh = scaleEnergy(baseLoadKwh);
        appliancesLoadKwh = scaleEnergy(appliancesLoadKwh);
        evChargeKwh = scaleEnergy(evChargeKwh);
        batteryChargeKwh = scaleEnergy(batteryChargeKwh);
        batteryDischargeKwh = scaleEnergy(batteryDischargeKwh);
        batterySocPercent = scaleEnergy(batterySocPercent);
        gridImportKwh = scaleEnergy(gridImportKwh);
        gridExportKwh = scaleEnergy(gridExportKwh);
        activeAppliances = List.copyOf(activeAppliances);
    }

    public static Either<DomainError, ScheduleSlot> of(
            TimeSlot slot,
            BigDecimal pvProductionKwh,
            BigDecimal baseLoadKwh,
            BigDecimal appliancesLoadKwh,
            BigDecimal evChargeKwh,
            BigDecimal batteryChargeKwh,
            BigDecimal batteryDischargeKwh,
            BigDecimal batterySocPercent,
            BigDecimal gridImportKwh,
            BigDecimal gridExportKwh,
            Money importCostPln,
            Money exportRevenuePln,
            Money netCostPln,
            Money netCostEur,
            GridLoadStatus gridLoadStatus,
            List<String> activeAppliances
    ) {
        if (slot == null || gridLoadStatus == null || activeAppliances == null) {
            return Either.left(new DomainError.ValidationError(
                    "scheduleSlot",
                    "slot, gridLoadStatus, and activeAppliances must not be null"
            ));
        }
        if (isInvalidNonNegative(pvProductionKwh)
                || isInvalidNonNegative(baseLoadKwh)
                || isInvalidNonNegative(appliancesLoadKwh)
                || isInvalidNonNegative(evChargeKwh)
                || isInvalidNonNegative(batteryChargeKwh)
                || isInvalidNonNegative(batteryDischargeKwh)
                || isInvalidNonNegative(gridImportKwh)
                || isInvalidNonNegative(gridExportKwh)) {
            return Either.left(new DomainError.ValidationError(
                    "energy",
                    "All energy quantities must be non-null and >= 0"
            ));
        }
        if (batterySocPercent == null
                || batterySocPercent.signum() < 0
                || batterySocPercent.compareTo(HUNDRED) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "batterySocPercent",
                    "Battery SoC must be non-null and within [0, 100]"
            ));
        }
        if (importCostPln == null || importCostPln.currency() != Currency.PLN
                || exportRevenuePln == null || exportRevenuePln.currency() != Currency.PLN
                || netCostPln == null || netCostPln.currency() != Currency.PLN
                || netCostEur == null || netCostEur.currency() != Currency.EUR) {
            return Either.left(new DomainError.ValidationError(
                    "currency",
                    "Slot monetary fields have null values or mismatched currencies"
            ));
        }
        if (exportRevenuePln.isNegative()) {
            return Either.left(new DomainError.ValidationError(
                    "exportRevenuePln",
                    "Export revenue must be >= 0"
            ));
        }
        for (String appliance : activeAppliances) {
            if (appliance == null || appliance.isBlank()) {
                return Either.left(new DomainError.ValidationError(
                        "activeAppliances",
                        "Active appliance names must not be null or blank"
                ));
            }
        }
        return Either.right(new ScheduleSlot(
                slot,
                pvProductionKwh,
                baseLoadKwh,
                appliancesLoadKwh,
                evChargeKwh,
                batteryChargeKwh,
                batteryDischargeKwh,
                batterySocPercent,
                gridImportKwh,
                gridExportKwh,
                importCostPln,
                exportRevenuePln,
                netCostPln,
                netCostEur,
                gridLoadStatus,
                activeAppliances
        ));
    }

    public BigDecimal totalConsumptionKwh() {
        return baseLoadKwh
                .add(appliancesLoadKwh)
                .add(evChargeKwh)
                .setScale(ENERGY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal scaleEnergy(BigDecimal value) {
        return value.setScale(ENERGY_SCALE, RoundingMode.HALF_UP);
    }

    private static void requireNonNegative(BigDecimal value, String field) {
        if (value.signum() < 0) {
            throw new IllegalArgumentException(field + " must be >= 0, got: " + value);
        }
    }

    private static boolean isInvalidNonNegative(BigDecimal value) {
        return value == null || value.signum() < 0;
    }

    private static void requireCurrency(Money money, Currency expected, String field) {
        if (money.currency() != expected) {
            throw new IllegalArgumentException(field + " must be in " + expected + ", got: " + money.currency());
        }
    }
}
