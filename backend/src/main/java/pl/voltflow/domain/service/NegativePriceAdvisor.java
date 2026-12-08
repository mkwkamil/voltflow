package pl.voltflow.domain.service;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.market.NegativePriceWindow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Detects negative RCE price windows and generates actionable recommendations for a household (FR-08).
 *
 * <p>Adjacent slots with {@code rcePlnPerKwh < 0} are merged into one {@link NegativePriceWindow}.
 * For every window the advisor suggests:
 * <ul>
 *     <li>{@code ChargeStorage} - battery with free headroom: {@code min(headroom, maxChargePerSlot * slots)},</li>
 *     <li>{@code ChargeEv} - EV window intersects the negative window:
 *         {@code min(target, maxChargePerSlot * overlappingSlots)},</li>
 *     <li>{@code ShiftAppliance} - one per appliance whose allowed window overlaps the negative window,</li>
 *     <li>{@code IncreaseConsumption} - fallback when none of the above applies.</li>
 * </ul>
 * Each window is evaluated independently (recommendations are advisory; the optimization engine
 * decides the final schedule). Stateless and thread-safe.
 */
public final class NegativePriceAdvisor {

    private static final int PRICE_SCALE = CalculatedPriceSlot.PRICE_SCALE;
    private static final int ENERGY_SCALE = NegativePriceRecommendation.ENERGY_SCALE;

    public Either<DomainError, List<NegativePriceWindow>> findNegativeWindows(List<CalculatedPriceSlot> priceSlots) {
        return validateSlots(priceSlots).flatMap(NegativePriceAdvisor::groupWindows);
    }

    public Either<DomainError, List<NegativePriceRecommendation>> recommend(
            List<CalculatedPriceSlot> priceSlots,
            HouseholdProfile profile
    ) {
        if (profile == null) {
            return Either.left(new DomainError.PricingError("Household profile must not be null"));
        }
        return findNegativeWindows(priceSlots).map(windows -> {
            List<NegativePriceRecommendation> recommendations = new ArrayList<>();
            for (NegativePriceWindow window : windows) {
                recommendations.addAll(recommendationsFor(window, profile));
            }
            return List.copyOf(recommendations);
        });
    }

    private static List<NegativePriceRecommendation> recommendationsFor(NegativePriceWindow window, HouseholdProfile profile) {
        List<NegativePriceRecommendation> result = new ArrayList<>();
        String period = "%s-%s".formatted(window.startTime(), window.endTime());

        profile.energyStorage().forEach(storage -> {
            BigDecimal chargeKwh = storageChargeKwh(storage, window);
            if (chargeKwh.signum() > 0) {
                result.add(new NegativePriceRecommendation.ChargeStorage(
                        window,
                        chargeKwh,
                        "Charge the home battery with up to %s kWh between %s (RCE down to %s PLN/kWh)"
                                .formatted(chargeKwh.toPlainString(), period, window.minRcePlnPerKwh().toPlainString())));
            }
        });

        profile.evCharger().forEach(ev -> {
            int overlap = overlappingSlots(ev.earliestStartSlot(), ev.latestEndSlot(), window);
            if (overlap > 0) {
                BigDecimal chargeKwh = evChargeKwh(ev, overlap);
                if (chargeKwh.signum() > 0) {
                    result.add(new NegativePriceRecommendation.ChargeEv(
                            window,
                            chargeKwh,
                            "Charge the electric vehicle with up to %s kWh between %s"
                                    .formatted(chargeKwh.toPlainString(), period)));
                }
            }
        });

        for (Appliance appliance : profile.appliances()) {
            if (appliance.overlapsWindow(window.startSlot(), window.endSlot())) {
                result.add(new NegativePriceRecommendation.ShiftAppliance(
                        window,
                        appliance.id(),
                        appliance.name(),
                        "Run %s between %s while energy prices are negative".formatted(appliance.name(), period)));
            }
        }

        if (result.isEmpty()) {
            result.add(new NegativePriceRecommendation.IncreaseConsumption(
                    window,
                    "Negative energy prices between %s (down to %s PLN/kWh) - shift flexible consumption to this period"
                            .formatted(period, window.minRcePlnPerKwh().toPlainString())));
        }
        return result;
    }

    private static BigDecimal storageChargeKwh(EnergyStorage storage, NegativePriceWindow window) {
        BigDecimal byPower = storage.maxChargePerSlotKwh().multiply(BigDecimal.valueOf(window.slotCount()));
        return storage.usableHeadroomKwh().min(byPower).setScale(ENERGY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal evChargeKwh(EvCharger ev, int overlappingSlots) {
        BigDecimal byPower = ev.maxChargePerSlotKwh().multiply(BigDecimal.valueOf(overlappingSlots));
        return ev.targetEnergyKwh().min(byPower).setScale(ENERGY_SCALE, RoundingMode.HALF_UP);
    }

    private static int overlappingSlots(int start, int end, NegativePriceWindow window) {
        int from = Math.max(start, window.startSlot());
        int to = Math.min(end, window.endSlot());
        return Math.max(0, to - from + 1);
    }

    private static Either<DomainError, List<NegativePriceWindow>> groupWindows(List<CalculatedPriceSlot> sorted) {
        List<NegativePriceWindow> windows = new ArrayList<>();
        int i = 0;
        while (i < sorted.size()) {
            if (!sorted.get(i).isNegativeRce()) {
                i++;
                continue;
            }
            int start = i;
            BigDecimal min = sorted.get(i).rcePlnPerKwh();
            BigDecimal sum = BigDecimal.ZERO;
            while (i < sorted.size() && sorted.get(i).isNegativeRce()) {
                BigDecimal rce = sorted.get(i).rcePlnPerKwh();
                min = min.min(rce);
                sum = sum.add(rce);
                i++;
            }
            int end = i - 1;
            BigDecimal avg = sum.divide(BigDecimal.valueOf(end - start + 1), PRICE_SCALE, RoundingMode.HALF_UP);
            Either<DomainError, NegativePriceWindow> window =
                    NegativePriceWindow.of(sorted.get(start).slot().date(), start, end, min, avg);
            if (window.isLeft()) {
                return Either.left(new DomainError.PricingError(
                        "Cannot build negative price window: " + window.getLeft().message()));
            }
            windows.add(window.get());
        }
        return Either.right(List.copyOf(windows));
    }

    private static Either<DomainError, List<CalculatedPriceSlot>> validateSlots(List<CalculatedPriceSlot> slots) {
        if (slots == null || slots.size() != TimeSlot.SLOTS_PER_DAY) {
            int size = slots == null ? 0 : slots.size();
            return Either.left(new DomainError.PricingError(
                    "Expected exactly %d calculated price slots, got: %d".formatted(TimeSlot.SLOTS_PER_DAY, size)));
        }
        for (CalculatedPriceSlot slot : slots) {
            if (slot == null) {
                return Either.left(new DomainError.PricingError("Calculated price slot must not be null"));
            }
        }
        LocalDate date = slots.getFirst().slot().date();
        for (CalculatedPriceSlot slot : slots) {
            if (!slot.slot().date().equals(date)) {
                return Either.left(new DomainError.PricingError(
                        "All price slots must share one date: %s vs %s".formatted(date, slot.slot().date())));
            }
        }
        List<CalculatedPriceSlot> sorted = new ArrayList<>(slots);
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
