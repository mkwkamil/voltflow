package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Try;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.pv.PvProductionSlot;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Plans one day (96 x 15 min) of a household for the chosen {@link OptimizationMode} (FR-04, FR-05).
 *
 * <p>Planning runs in three stages, each driven by the objective of the mode:
 * <ol>
 *     <li><b>Uninterruptible appliances</b> - every allowed start of the continuous block is scored and the best
 *         one is taken (ties: earliest start). Appliances are planned in profile order.</li>
 *     <li><b>EV charger</b> (interruptible) - allowed slots are ranked and filled with
 *         {@code maxChargePerSlotKwh} until {@code targetEnergyKwh} is reached (the last slot may get a fraction).</li>
 *     <li><b>Energy storage</b> - exact dynamic programming over 96 slots and battery energy levels
 *         ({@value #BATTERY_STEP_KWH_TEXT} kWh grid), respecting {@code minSoc..maxSoc}, charge / discharge power and
 *         round-trip efficiency (losses are charged on the way in). The battery must end the day with at least its
 *         initial energy, so savings come from shifting energy, not from draining the battery.</li>
 * </ol>
 *
 * <p>Objectives per mode (lower is better):
 * <ul>
 *     <li>{@code LOWEST_COST} - net cost (import cost - export revenue); the battery may also charge from the grid
 *         (cheap / negative prices) and discharge into expensive slots,</li>
 *     <li>{@code MAX_SELF_CONSUMPTION} - first exported PV energy, then cost; the battery charges only from PV
 *         surplus and discharges only into the household deficit (no grid arbitrage),</li>
 *     <li>{@code GRID_RELIEF} - first grid import in peak slots ({@code SAVING_*}), then import outside
 *         {@code RECOMMENDED_USE}, then cost; the battery charges from PV or from the grid outside peak hours and
 *         discharges only into the household deficit.</li>
 * </ul>
 *
 * <p>Per slot: {@code pv + discharge + gridImport = baseLoad + appliances + ev + charge + gridExport} with import and
 * export never both positive. Money: {@code importCost = import * importPriceGross}, {@code exportRevenue = export *
 * exportPrice} (net-billing, 0 at negative RCE), {@code netCostPln = importCost - exportRevenue}, {@code netCostEur}
 * converted with the NBP rate. Stateless, deterministic (apart from the schedule id) and thread-safe.
 */
public final class ScheduleOptimizer {

    static final String BATTERY_STEP_KWH_TEXT = "0.01";
    private static final BigDecimal BATTERY_STEP_KWH = new BigDecimal(BATTERY_STEP_KWH_TEXT);
    private static final int MAX_BATTERY_LEVELS = 2000;
    private static final int SCALE = ScheduleSlot.ENERGY_SCALE;
    private static final int SLOTS = TimeSlot.SLOTS_PER_DAY;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    /** Weight that makes the primary goal of a mode dominate its secondary goals (lexicographic objective). */
    private static final double PRIMARY = 1_000.0;
    private static final double SECONDARY = 10.0;
    private static final double EPSILON = 1e-9;

    private final Supplier<UUID> idGenerator;

    public ScheduleOptimizer() {
        this(UUID::randomUUID);
    }

    public ScheduleOptimizer(Supplier<UUID> idGenerator) {
        this.idGenerator = idGenerator;
    }

    /**
     * 96 slots of zero PV production - input for households without a PV installation.
     */
    public static List<PvProductionSlot> noPvProduction(LocalDate date) {
        List<PvProductionSlot> slots = new ArrayList<>(SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            slots.add(new PvProductionSlot(new TimeSlot(date, i), BigDecimal.ZERO, BigDecimal.ZERO));
        }
        return slots;
    }

    public Either<DomainError, DailySchedule> optimize(
            HouseholdProfile profile,
            LocalDate date,
            OptimizationMode mode,
            List<CalculatedPriceSlot> priceSlots,
            List<PvProductionSlot> pvSlots,
            ExchangeRate exchangeRate,
            List<NegativePriceRecommendation> recommendations
    ) {
        if (profile == null || date == null || mode == null || exchangeRate == null || recommendations == null) {
            return Either.left(new DomainError.ScheduleError(
                    "profile, date, mode, exchangeRate and recommendations must not be null"));
        }
        if (exchangeRate.from() != Currency.EUR || exchangeRate.to() != Currency.PLN) {
            return Either.left(new DomainError.ScheduleError("Expected EUR -> PLN exchange rate"));
        }
        return sortedPrices(priceSlots, date).flatMap(prices -> sortedPv(pvSlots, date).flatMap(pv ->
                Try.of(() -> plan(profile, date, mode, prices, pv, exchangeRate))
                        .toEither()
                        .mapLeft(error -> (DomainError) new DomainError.ScheduleError(
                                "Optimization failed: " + error.getMessage()))
                        .flatMap(slots -> DailySchedule.of(
                                idGenerator.get(), profile.id(), date, mode, slots, recommendations))));
    }

    // =================================================================== planning

    private List<ScheduleSlot> plan(
            HouseholdProfile profile,
            LocalDate date,
            OptimizationMode mode,
            List<CalculatedPriceSlot> prices,
            List<PvProductionSlot> pv,
            ExchangeRate exchangeRate
    ) {
        Day day = new Day(mode, prices, pv, profile.baseLoadPerSlotKwh());

        for (Appliance appliance : profile.appliances()) {
            int start = bestApplianceStart(day, appliance);
            for (int i = start; i < start + appliance.durationSlots(); i++) {
                day.appliances[i] = day.appliances[i].add(appliance.energyPerSlotKwh());
                day.activeAppliances.get(i).add(appliance.name());
            }
        }
        profile.evCharger().forEach(ev -> planEv(day, ev));

        BigDecimal[] storedKwh = profile.energyStorage()
                .map(storage -> planBattery(day, storage))
                .getOrNull();

        return buildSlots(date, day, profile.energyStorage().getOrNull(), storedKwh, exchangeRate);
    }

    /** Mutable working state of the day being planned. */
    private static final class Day {
        final OptimizationMode mode;
        final List<CalculatedPriceSlot> prices;
        final BigDecimal[] pv = new BigDecimal[SLOTS];
        final BigDecimal[] base = new BigDecimal[SLOTS];
        final BigDecimal[] appliances = new BigDecimal[SLOTS];
        final BigDecimal[] ev = new BigDecimal[SLOTS];
        final List<List<String>> activeAppliances = new ArrayList<>(SLOTS);

        Day(OptimizationMode mode, List<CalculatedPriceSlot> prices, List<PvProductionSlot> pvSlots, BigDecimal baseKwh) {
            this.mode = mode;
            this.prices = prices;
            for (int i = 0; i < SLOTS; i++) {
                pv[i] = pvSlots.get(i).energyKwh();
                base[i] = baseKwh;
                appliances[i] = BigDecimal.ZERO;
                ev[i] = BigDecimal.ZERO;
                activeAppliances.add(new ArrayList<>());
            }
        }

        /** PV left after the load planned so far (negative = deficit covered by the grid or the battery). */
        double surplus(int slot) {
            return pv[slot].subtract(base[slot]).subtract(appliances[slot]).subtract(ev[slot]).doubleValue();
        }

        double importPrice(int slot) {
            return prices.get(slot).importPriceGrossPlnPerKwh().doubleValue();
        }

        double exportPrice(int slot) {
            return prices.get(slot).exportPricePlnPerKwh().doubleValue();
        }

        GridLoadStatus status(int slot) {
            return prices.get(slot).gridLoadStatus();
        }

        /**
         * Mode objective of adding {@code energy} kWh of flexible load to {@code slot} (before battery planning):
         * PV surplus is used first (lost export revenue), the rest comes from the grid.
         */
        double addedLoadScore(int slot, double energy) {
            double fromPv = Math.min(energy, Math.max(surplus(slot), 0.0));
            double fromGrid = energy - fromPv;
            double cost = fromPv * exportPrice(slot) + fromGrid * importPrice(slot);
            return switch (mode) {
                case LOWEST_COST -> cost;
                case MAX_SELF_CONSUMPTION -> PRIMARY * fromGrid + cost;
                case GRID_RELIEF -> PRIMARY * (status(slot).isPeakHour() ? fromGrid : 0.0)
                        + SECONDARY * (status(slot) == GridLoadStatus.RECOMMENDED_USE ? 0.0 : fromGrid)
                        + cost;
            };
        }

        /** Mode objective of a slot whose final grid exchange is {@code net} kWh (> 0 import, < 0 export). */
        double gridScore(int slot, double net) {
            double imported = Math.max(net, 0.0);
            double exported = Math.max(-net, 0.0);
            double cost = imported * importPrice(slot) - exported * exportPrice(slot);
            return switch (mode) {
                case LOWEST_COST -> cost;
                case MAX_SELF_CONSUMPTION -> PRIMARY * exported + cost;
                case GRID_RELIEF -> PRIMARY * (status(slot).isPeakHour() ? imported : 0.0)
                        + SECONDARY * (status(slot) == GridLoadStatus.RECOMMENDED_USE ? 0.0 : imported)
                        + cost;
            };
        }
    }

    // =================================================================== stage 1: appliances

    private static int bestApplianceStart(Day day, Appliance appliance) {
        double energy = appliance.energyPerSlotKwh().doubleValue();
        int lastStart = appliance.latestEndSlot() - appliance.durationSlots() + 1;
        int bestStart = appliance.earliestStartSlot();
        double bestScore = Double.POSITIVE_INFINITY;
        for (int start = appliance.earliestStartSlot(); start <= lastStart; start++) {
            double score = 0.0;
            for (int i = start; i < start + appliance.durationSlots(); i++) {
                score += day.addedLoadScore(i, energy);
            }
            if (score < bestScore - EPSILON) {
                bestScore = score;
                bestStart = start;
            }
        }
        return bestStart;
    }

    // =================================================================== stage 2: EV

    private static void planEv(Day day, EvCharger ev) {
        BigDecimal perSlot = ev.maxChargePerSlotKwh();
        double perSlotKwh = perSlot.doubleValue();
        List<Integer> slots = new ArrayList<>();
        for (int i = ev.earliestStartSlot(); i <= ev.latestEndSlot(); i++) {
            slots.add(i);
        }
        slots.sort(Comparator.<Integer>comparingDouble(i -> day.addedLoadScore(i, perSlotKwh))
                .thenComparingInt(i -> i));

        BigDecimal remaining = ev.targetEnergyKwh();
        for (int slot : slots) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal charge = remaining.min(perSlot);
            day.ev[slot] = charge;
            remaining = remaining.subtract(charge);
        }
    }

    // =================================================================== stage 3: battery (dynamic programming)

    /**
     * Returns the stored energy (kWh) at the end of each slot. Energy levels form a grid anchored at the initial
     * energy, so the battery starts exactly at {@code initialSoc}.
     */
    private static BigDecimal[] planBattery(Day day, EnergyStorage storage) {
        BigDecimal capacity = storage.capacityKwh();
        BigDecimal initial = percentOf(capacity, storage.initialSocPercent());
        BigDecimal min = percentOf(capacity, storage.minSocPercent());
        BigDecimal max = percentOf(capacity, storage.maxSocPercent());
        BigDecimal step = batteryStep(capacity);

        int below = initial.subtract(min).divide(step, 0, RoundingMode.FLOOR).intValue();
        int above = max.subtract(initial).divide(step, 0, RoundingMode.FLOOR).intValue();
        int levels = below + above + 1;
        int startLevel = below;
        double stepKwh = step.doubleValue();
        double efficiency = storage.roundTripEfficiency().doubleValue();
        double maxCharge = storage.maxChargePerSlotKwh().doubleValue();
        double maxDischarge = storage.maxDischargePerSlotKwh().doubleValue();

        // value[k] = best objective from the current slot to the end of the day, starting at level k
        double[] value = new double[levels];
        for (int k = 0; k < levels; k++) {
            value[k] = k >= startLevel ? 0.0 : Double.POSITIVE_INFINITY;
        }
        int[][] next = new int[SLOTS][levels];

        for (int t = SLOTS - 1; t >= 0; t--) {
            double surplus = day.surplus(t);
            double chargeLimit = chargeLimit(day.mode, day.status(t), maxCharge, surplus);
            double dischargeLimit = dischargeLimit(day.mode, maxDischarge, surplus);
            int maxUp = (int) Math.floor(chargeLimit * efficiency / stepKwh + EPSILON);
            int maxDown = (int) Math.floor(dischargeLimit / stepKwh + EPSILON);

            double[] current = new double[levels];
            for (int k = 0; k < levels; k++) {
                double best = Double.POSITIVE_INFINITY;
                int bestNext = k;
                // try "idle" first, then growing moves, so ties prefer less battery cycling
                for (int move = 0; move <= Math.max(maxUp, maxDown); move++) {
                    for (int sign = 0; sign < (move == 0 ? 1 : 2); sign++) {
                        int delta = sign == 0 ? move : -move;
                        if ((delta > 0 && delta > maxUp) || (delta < 0 && -delta > maxDown)) {
                            continue;
                        }
                        int target = k + delta;
                        if (target < 0 || target >= levels || value[target] == Double.POSITIVE_INFINITY) {
                            continue;
                        }
                        double storedChange = delta * stepKwh;
                        double busCharge = storedChange > 0 ? storedChange / efficiency : 0.0;
                        double busDischarge = storedChange < 0 ? -storedChange : 0.0;
                        double net = -surplus + busCharge - busDischarge;
                        double total = day.gridScore(t, net) + value[target];
                        if (total < best - EPSILON) {
                            best = total;
                            bestNext = target;
                        }
                    }
                }
                current[k] = best;
                next[t][k] = bestNext;
            }
            value = current;
        }

        BigDecimal[] stored = new BigDecimal[SLOTS];
        int level = startLevel;
        for (int t = 0; t < SLOTS; t++) {
            level = next[t][level];
            stored[t] = initial.add(step.multiply(BigDecimal.valueOf(level - startLevel)));
        }
        return stored;
    }

    private static double chargeLimit(OptimizationMode mode, GridLoadStatus status, double maxCharge, double surplus) {
        double fromPvOnly = Math.min(maxCharge, Math.max(surplus, 0.0));
        return switch (mode) {
            case LOWEST_COST -> maxCharge;
            case MAX_SELF_CONSUMPTION -> fromPvOnly;
            case GRID_RELIEF -> status.isPeakHour() ? fromPvOnly : maxCharge;
        };
    }

    private static double dischargeLimit(OptimizationMode mode, double maxDischarge, double surplus) {
        return mode == OptimizationMode.LOWEST_COST
                ? maxDischarge
                : Math.min(maxDischarge, Math.max(-surplus, 0.0));
    }

    private static BigDecimal batteryStep(BigDecimal capacity) {
        BigDecimal step = BATTERY_STEP_KWH;
        while (capacity.divide(step, 0, RoundingMode.CEILING).intValue() > MAX_BATTERY_LEVELS) {
            step = step.add(BATTERY_STEP_KWH);
        }
        return step;
    }

    private static BigDecimal percentOf(BigDecimal capacity, BigDecimal percent) {
        return capacity.multiply(percent).divide(HUNDRED, 8, RoundingMode.HALF_UP);
    }

    // =================================================================== final balance and money

    private static List<ScheduleSlot> buildSlots(
            LocalDate date,
            Day day,
            EnergyStorage storage,
            BigDecimal[] stored,
            ExchangeRate exchangeRate
    ) {
        List<ScheduleSlot> slots = new ArrayList<>(SLOTS);
        BigDecimal previous = storage == null ? null : percentOf(storage.capacityKwh(), storage.initialSocPercent());
        for (int t = 0; t < SLOTS; t++) {
            BigDecimal charge = BigDecimal.ZERO;
            BigDecimal discharge = BigDecimal.ZERO;
            BigDecimal socPercent = BigDecimal.ZERO;
            if (storage != null) {
                BigDecimal change = stored[t].subtract(previous);
                if (change.signum() > 0) {
                    charge = change.divide(storage.roundTripEfficiency(), SCALE, RoundingMode.HALF_UP);
                } else {
                    discharge = change.negate();
                }
                socPercent = stored[t].multiply(HUNDRED).divide(storage.capacityKwh(), SCALE, RoundingMode.HALF_UP);
                previous = stored[t];
            }

            BigDecimal load = day.base[t].add(day.appliances[t]).add(day.ev[t]);
            BigDecimal net = load.add(charge).subtract(day.pv[t]).subtract(discharge).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal gridImport = net.max(BigDecimal.ZERO);
            BigDecimal gridExport = net.negate().max(BigDecimal.ZERO);

            CalculatedPriceSlot price = day.prices.get(t);
            Money importCost = Money.pln(gridImport.multiply(price.importPriceGrossPlnPerKwh()));
            Money exportRevenue = Money.pln(gridExport.multiply(price.exportPricePlnPerKwh()));
            Money netPln = Money.pln(importCost.amount().subtract(exportRevenue.amount()));
            Money netEur = exchangeRate.convertMoney(netPln, Currency.EUR)
                    .getOrElseThrow(error -> new IllegalStateException(error.message()));

            slots.add(new ScheduleSlot(
                    new TimeSlot(date, t),
                    day.pv[t],
                    day.base[t],
                    day.appliances[t],
                    day.ev[t],
                    charge,
                    discharge,
                    socPercent,
                    gridImport,
                    gridExport,
                    importCost,
                    exportRevenue,
                    netPln,
                    netEur,
                    price.gridLoadStatus(),
                    day.activeAppliances.get(t)));
        }
        return slots;
    }

    // =================================================================== input validation

    private static Either<DomainError, List<CalculatedPriceSlot>> sortedPrices(List<CalculatedPriceSlot> slots, LocalDate date) {
        if (slots == null || slots.size() != SLOTS || slots.stream().anyMatch(java.util.Objects::isNull)) {
            return Either.left(new DomainError.ScheduleError("Expected exactly 96 calculated price slots"));
        }
        List<CalculatedPriceSlot> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparingInt(slot -> slot.slot().index()));
        for (int i = 0; i < SLOTS; i++) {
            TimeSlot slot = sorted.get(i).slot();
            if (slot.index() != i || !slot.date().equals(date)) {
                return Either.left(new DomainError.ScheduleError(
                        "Price slots must cover indices 0..95 of %s exactly once".formatted(date)));
            }
        }
        return Either.right(List.copyOf(sorted));
    }

    private static Either<DomainError, List<PvProductionSlot>> sortedPv(List<PvProductionSlot> slots, LocalDate date) {
        if (slots == null || slots.size() != SLOTS || slots.stream().anyMatch(java.util.Objects::isNull)) {
            return Either.left(new DomainError.ScheduleError(
                    "Expected exactly 96 PV production slots (use ScheduleOptimizer.noPvProduction for no PV)"));
        }
        List<PvProductionSlot> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparingInt(slot -> slot.slot().index()));
        for (int i = 0; i < SLOTS; i++) {
            TimeSlot slot = sorted.get(i).slot();
            if (slot.index() != i || !slot.date().equals(date)) {
                return Either.left(new DomainError.ScheduleError(
                        "PV slots must cover indices 0..95 of %s exactly once".formatted(date)));
            }
        }
        return Either.right(List.copyOf(sorted));
    }
}
