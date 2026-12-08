package pl.voltflow.domain.service;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.VatRate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Converts 96 raw PSE RCE price slots into fully calculated consumer prices (FR-01, FR-06).
 *
 * <pre>
 * rcePlnPerKwh         = rcePlnPerMwh / 1000
 * importNetPlnPerKwh   = rcePlnPerKwh + tariff.rateFor(slot)
 * importGrossPlnPerKwh = importNet * (1 + vat)
 * exportPricePlnPerKwh = max(0, rcePlnPerKwh)          (net-billing, zero at negative RCE)
 * xxxEurPerKwh         = xxxPlnPerKwh / eurToPlnRate
 * </pre>
 *
 * All unit prices use scale 4 with {@link RoundingMode#HALF_UP}. Stateless and thread-safe.
 */
public final class EnergyPriceCalculator {

    private static final BigDecimal KWH_PER_MWH = new BigDecimal("1000");
    private static final int PRICE_SCALE = CalculatedPriceSlot.PRICE_SCALE;

    public Either<DomainError, List<CalculatedPriceSlot>> calculate(
            List<EnergyPriceSlot> priceSlots,
            HouseholdProfile profile,
            ExchangeRate eurToPlnRate
    ) {
        if (profile == null) {
            return Either.left(new DomainError.PricingError("Household profile must not be null"));
        }
        return calculate(priceSlots, profile.distributionTariff(), profile.vatRate(), eurToPlnRate);
    }

    public Either<DomainError, List<CalculatedPriceSlot>> calculate(
            List<EnergyPriceSlot> priceSlots,
            DistributionTariff tariff,
            VatRate vatRate,
            ExchangeRate eurToPlnRate
    ) {
        if (tariff == null) {
            return Either.left(new DomainError.PricingError("Distribution tariff must not be null"));
        }
        if (vatRate == null) {
            return Either.left(new DomainError.PricingError("VAT rate must not be null"));
        }
        return validateExchangeRate(eurToPlnRate)
                .flatMap(ignored -> validateSlots(priceSlots))
                .flatMap(sorted -> calculateAll(sorted, tariff, vatRate, eurToPlnRate));
    }

    private Either<DomainError, List<CalculatedPriceSlot>> calculateAll(
            List<EnergyPriceSlot> sortedSlots,
            DistributionTariff tariff,
            VatRate vatRate,
            ExchangeRate eurToPlnRate
    ) {
        List<CalculatedPriceSlot> result = new ArrayList<>(sortedSlots.size());
        for (EnergyPriceSlot priceSlot : sortedSlots) {
            Either<DomainError, CalculatedPriceSlot> calculated =
                    calculateSlot(priceSlot, tariff, vatRate, eurToPlnRate);
            if (calculated.isLeft()) {
                return Either.left(calculated.getLeft());
            }
            result.add(calculated.get());
        }
        return Either.right(List.copyOf(result));
    }

    private Either<DomainError, CalculatedPriceSlot> calculateSlot(
            EnergyPriceSlot priceSlot,
            DistributionTariff tariff,
            VatRate vatRate,
            ExchangeRate eurToPlnRate
    ) {
        TimeSlot slot = priceSlot.slot();
        BigDecimal rcePlnPerKwh = priceSlot.rcePlnPerMwh().divide(KWH_PER_MWH, PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal distribution = tariff.rateFor(slot).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal importNet = rcePlnPerKwh.add(distribution);
        BigDecimal importGross = vatRate.applyTo(importNet);
        BigDecimal exportPln = rcePlnPerKwh.max(BigDecimal.ZERO).setScale(PRICE_SCALE, RoundingMode.HALF_UP);

        return toEur(importGross, eurToPlnRate).flatMap(importGrossEur ->
                toEur(exportPln, eurToPlnRate).map(exportEur -> new CalculatedPriceSlot(
                        slot,
                        priceSlot.gridLoadStatus(),
                        rcePlnPerKwh,
                        distribution,
                        importNet,
                        importGross,
                        importGrossEur,
                        exportPln,
                        exportEur
                )));
    }

    private static Either<DomainError, BigDecimal> toEur(BigDecimal plnPerKwh, ExchangeRate eurToPlnRate) {
        return eurToPlnRate.convertUnitPrice(plnPerKwh, Currency.PLN, Currency.EUR)
                .mapLeft(error -> new DomainError.PricingError("EUR conversion failed: " + error.message()));
    }

    private static Either<DomainError, ExchangeRate> validateExchangeRate(ExchangeRate rate) {
        if (rate == null) {
            return Either.left(new DomainError.PricingError("EUR/PLN exchange rate must not be null"));
        }
        if (rate.from() != Currency.EUR || rate.to() != Currency.PLN) {
            return Either.left(new DomainError.PricingError(
                    "Expected EUR -> PLN exchange rate, got: %s -> %s".formatted(rate.from(), rate.to())));
        }
        return Either.right(rate);
    }

    private static Either<DomainError, List<EnergyPriceSlot>> validateSlots(List<EnergyPriceSlot> slots) {
        if (slots == null || slots.size() != TimeSlot.SLOTS_PER_DAY) {
            int size = slots == null ? 0 : slots.size();
            return Either.left(new DomainError.PricingError(
                    "Expected exactly %d price slots, got: %d".formatted(TimeSlot.SLOTS_PER_DAY, size)));
        }
        for (EnergyPriceSlot slot : slots) {
            if (slot == null) {
                return Either.left(new DomainError.PricingError("Price slot must not be null"));
            }
        }
        LocalDate date = slots.getFirst().slot().date();
        for (EnergyPriceSlot slot : slots) {
            if (!slot.slot().date().equals(date)) {
                return Either.left(new DomainError.PricingError(
                        "All price slots must share one date: %s vs %s".formatted(date, slot.slot().date())));
            }
        }
        List<EnergyPriceSlot> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparingInt(s -> s.slot().index()));
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).slot().index() != i) {
                return Either.left(new DomainError.PricingError(
                        "Price slots must cover indices 0..95 without gaps or duplicates (mismatch at index %d)"
                                .formatted(i)));
            }
        }
        return Either.right(List.copyOf(sorted));
    }
}
