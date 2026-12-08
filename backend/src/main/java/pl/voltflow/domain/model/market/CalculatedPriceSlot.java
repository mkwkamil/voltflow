package pl.voltflow.domain.model.market;

import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Fully calculated 15-minute price slot including distribution, VAT,
 * net-billing export, and EUR conversion.
 */
public record CalculatedPriceSlot(
        TimeSlot slot,
        GridLoadStatus gridLoadStatus,
        BigDecimal rcePlnPerKwh,
        BigDecimal distributionPlnPerKwh,
        BigDecimal importPriceNetPlnPerKwh,
        BigDecimal importPriceGrossPlnPerKwh,
        BigDecimal importPriceGrossEurPerKwh,
        BigDecimal exportPricePlnPerKwh,
        BigDecimal exportPriceEurPerKwh) {

    public static final int PRICE_SCALE = 4;

    public CalculatedPriceSlot {
        Objects.requireNonNull(slot, "slot must not be null");
        Objects.requireNonNull(gridLoadStatus, "gridLoadStatus must not be null");
        Objects.requireNonNull(rcePlnPerKwh, "rcePlnPerKwh must not be null");
        Objects.requireNonNull(distributionPlnPerKwh, "distributionPlnPerKwh must not be null");
        Objects.requireNonNull(importPriceNetPlnPerKwh, "importPriceNetPlnPerKwh must not be null");
        Objects.requireNonNull(importPriceGrossPlnPerKwh, "importPriceGrossPlnPerKwh must not be null");
        Objects.requireNonNull(importPriceGrossEurPerKwh, "importPriceGrossEurPerKwh must not be null");
        Objects.requireNonNull(exportPricePlnPerKwh, "exportPricePlnPerKwh must not be null");
        Objects.requireNonNull(exportPriceEurPerKwh, "exportPriceEurPerKwh must not be null");

        if (distributionPlnPerKwh.signum() < 0) {
            throw new IllegalArgumentException("distributionPlnPerKwh must be >= 0");
        }
        if (exportPricePlnPerKwh.signum() < 0) {
            throw new IllegalArgumentException("exportPricePlnPerKwh must be >= 0");
        }
        if (exportPriceEurPerKwh.signum() < 0) {
            throw new IllegalArgumentException("exportPriceEurPerKwh must be >= 0");
        }

        rcePlnPerKwh = rcePlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        distributionPlnPerKwh = distributionPlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        importPriceNetPlnPerKwh = importPriceNetPlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        importPriceGrossPlnPerKwh = importPriceGrossPlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        importPriceGrossEurPerKwh = importPriceGrossEurPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        exportPricePlnPerKwh = exportPricePlnPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        exportPriceEurPerKwh = exportPriceEurPerKwh.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }

    public boolean isNegativeRce() {
        return rcePlnPerKwh.signum() < 0;
    }
}
