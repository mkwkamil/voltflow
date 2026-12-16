package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.PvProductionSlot;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.PvProductionCalculator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduleOptimizerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private static final ExchangeRate EUR_PLN =
            new ExchangeRate(Currency.EUR, Currency.PLN, new BigDecimal("4.2500"), DATE);
    private static final UUID SCHEDULE_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final PvInstallation PV = new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180);
    private static final EnergyStorage BATTERY = new EnergyStorage(new BigDecimal("10"), new BigDecimal("5"),
            new BigDecimal("5"), new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("30"), new BigDecimal("0.9"));
    private static final EvCharger EV = new EvCharger(new BigDecimal("11"), new BigDecimal("20"), 64, 95);
    private static final Appliance WASHER = new Appliance("washer", "Pralka", new BigDecimal("2"), 8, 24, 80);
    private static final Appliance DISHWASHER = new Appliance("dishwasher", "Zmywarka", new BigDecimal("1.5"), 6, 72, 95);

    /**
     * The battery moves in 0.01 kWh steps, so a peak slot may keep a residual import below one step.
     * Appliances and EV are placed before the battery, so self-consumption is near-optimal, not exact.
     */
    private static final BigDecimal PEAK_IMPORT_TOLERANCE_KWH = new BigDecimal("0.02");
    private static final BigDecimal SELF_CONSUMPTION_TOLERANCE = new BigDecimal("0.005");

    private final ScheduleOptimizer optimizer = new ScheduleOptimizer(() -> SCHEDULE_ID);

    // ------------------------------------------------------------------ physical consistency

    @Test
    void everySlotOfEveryModeIsEnergyBalanced() {
        for (OptimizationMode mode : OptimizationMode.values()) {
            DailySchedule schedule = optimizeOk(fullProfile(), mode, typicalDayRce());

            assertThat(schedule.slots()).hasSize(96);
            for (ScheduleSlot slot : schedule.slots()) {
                BigDecimal supply = slot.pvProductionKwh().add(slot.batteryDischargeKwh()).add(slot.gridImportKwh());
                BigDecimal demand = slot.baseLoadKwh().add(slot.appliancesLoadKwh()).add(slot.evChargeKwh())
                        .add(slot.batteryChargeKwh()).add(slot.gridExportKwh());
                assertThat(supply).as("%s slot %d balance", mode, slot.slot().index()).isEqualByComparingTo(demand);
                assertThat(slot.gridImportKwh().signum() > 0 && slot.gridExportKwh().signum() > 0)
                        .as("%s slot %d imports and exports at once", mode, slot.slot().index()).isFalse();
                assertThat(slot.batteryChargeKwh().signum() > 0 && slot.batteryDischargeKwh().signum() > 0)
                        .as("%s slot %d charges and discharges at once", mode, slot.slot().index()).isFalse();
            }
        }
    }

    @Test
    void batteryStaysWithinSocAndPowerLimitsAndEndsAtLeastAsFullAsItStarted() {
        for (OptimizationMode mode : OptimizationMode.values()) {
            DailySchedule schedule = optimizeOk(fullProfile(), mode, typicalDayRce());

            for (ScheduleSlot slot : schedule.slots()) {
                assertThat(slot.batterySocPercent()).as("%s SoC", mode)
                        .isBetween(BATTERY.minSocPercent(), BATTERY.maxSocPercent());
                assertThat(slot.batteryChargeKwh()).isLessThanOrEqualTo(BATTERY.maxChargePerSlotKwh());
                assertThat(slot.batteryDischargeKwh()).isLessThanOrEqualTo(BATTERY.maxDischargePerSlotKwh());
            }
            assertThat(schedule.slots().getLast().batterySocPercent()).as("%s end SoC", mode)
                    .isGreaterThanOrEqualTo(BATTERY.initialSocPercent());
            assertThat(totalOf(schedule, ScheduleSlot::batteryChargeKwh)).as("%s battery is used", mode).isPositive();
        }
    }

    @Test
    void appliancesRunAsOneContinuousBlockInsideTheirWindow() {
        for (OptimizationMode mode : OptimizationMode.values()) {
            DailySchedule schedule = optimizeOk(fullProfile(), mode, typicalDayRce());

            for (Appliance appliance : List.of(WASHER, DISHWASHER)) {
                List<Integer> active = activeSlots(schedule, appliance.name());
                assertThat(active).as("%s %s slots", mode, appliance.name()).hasSize(appliance.durationSlots());
                assertThat(active.getLast() - active.getFirst() + 1).as("continuous").isEqualTo(appliance.durationSlots());
                assertThat(active.getFirst()).isGreaterThanOrEqualTo(appliance.earliestStartSlot());
                assertThat(active.getLast()).isLessThanOrEqualTo(appliance.latestEndSlot());
            }
            BigDecimal expectedApplianceEnergy = WASHER.totalEnergyKwh().add(DISHWASHER.totalEnergyKwh());
            assertThat(totalOf(schedule, ScheduleSlot::appliancesLoadKwh)).isEqualByComparingTo(expectedApplianceEnergy);
        }
    }

    @Test
    void evIsChargedExactlyToTargetOnlyInsideItsWindow() {
        for (OptimizationMode mode : OptimizationMode.values()) {
            DailySchedule schedule = optimizeOk(fullProfile(), mode, typicalDayRce());

            assertThat(totalOf(schedule, ScheduleSlot::evChargeKwh)).as("%s EV energy", mode)
                    .isEqualByComparingTo(EV.targetEnergyKwh());
            for (ScheduleSlot slot : schedule.slots()) {
                int index = slot.slot().index();
                assertThat(slot.evChargeKwh()).isLessThanOrEqualTo(EV.maxChargePerSlotKwh());
                if (index < EV.earliestStartSlot() || index > EV.latestEndSlot()) {
                    assertThat(slot.evChargeKwh()).as("%s EV outside window at %d", mode, index).isZero();
                }
            }
        }
    }

    @Test
    void summaryAndMoneyAreConsistentWithSlots() {
        DailySchedule schedule = optimizeOk(fullProfile(), OptimizationMode.LOWEST_COST, typicalDayRce());
        List<CalculatedPriceSlot> prices = prices(typicalDayRce());

        BigDecimal netSum = BigDecimal.ZERO;
        for (ScheduleSlot slot : schedule.slots()) {
            CalculatedPriceSlot price = prices.get(slot.slot().index());
            assertThat(slot.importCostPln().amount()).isEqualByComparingTo(
                    slot.gridImportKwh().multiply(price.importPriceGrossPlnPerKwh()).setScale(2, java.math.RoundingMode.HALF_UP));
            assertThat(slot.exportRevenuePln().amount()).isEqualByComparingTo(
                    slot.gridExportKwh().multiply(price.exportPricePlnPerKwh()).setScale(2, java.math.RoundingMode.HALF_UP));
            assertThat(slot.netCostPln().amount())
                    .isEqualByComparingTo(slot.importCostPln().amount().subtract(slot.exportRevenuePln().amount()));
            assertThat(slot.gridLoadStatus()).isEqualTo(price.gridLoadStatus());
            netSum = netSum.add(slot.netCostPln().amount());
        }
        assertThat(schedule.summary().netCostPln().amount()).isEqualByComparingTo(netSum);
        assertThat(schedule.id()).isEqualTo(SCHEDULE_ID);
        assertThat(schedule.mode()).isEqualTo(OptimizationMode.LOWEST_COST);
    }

    // ------------------------------------------------------------------ comparing the three modes

    @Test
    void eachModeWinsOnItsOwnMetricOnTheSameDay() {
        Map<OptimizationMode, DailySchedule> byMode = new EnumMap<>(OptimizationMode.class);
        for (OptimizationMode mode : OptimizationMode.values()) {
            byMode.put(mode, optimizeOk(fullProfile(), mode, typicalDayRce()));
        }
        DailySchedule cheapest = byMode.get(OptimizationMode.LOWEST_COST);
        DailySchedule selfConsumption = byMode.get(OptimizationMode.MAX_SELF_CONSUMPTION);
        DailySchedule gridRelief = byMode.get(OptimizationMode.GRID_RELIEF);
        DailySchedule unoptimizedForPeak = byMode.get(OptimizationMode.MAX_SELF_CONSUMPTION);

        for (DailySchedule other : byMode.values()) {
            assertThat(cheapest.summary().netCostPln().amount())
                    .as("LOWEST_COST vs %s", other.mode())
                    .isLessThanOrEqualTo(other.summary().netCostPln().amount());
            assertThat(selfConsumption.summary().selfConsumptionRatio().add(SELF_CONSUMPTION_TOLERANCE))
                    .as("MAX_SELF_CONSUMPTION vs %s", other.mode())
                    .isGreaterThanOrEqualTo(other.summary().selfConsumptionRatio());
            assertThat(gridRelief.summary().peakHoursImportKwh())
                    .as("GRID_RELIEF vs %s", other.mode())
                    .isLessThanOrEqualTo(other.summary().peakHoursImportKwh().add(PEAK_IMPORT_TOLERANCE_KWH));
        }
        // the differences are real, not just ties: grid relief removes several kWh of peak import
        assertThat(gridRelief.summary().peakHoursImportKwh())
                .isLessThan(unoptimizedForPeak.summary().peakHoursImportKwh().subtract(BigDecimal.ONE));
        assertThat(cheapest.summary().netCostPln().amount())
                .isLessThan(selfConsumption.summary().netCostPln().amount());
    }

    @Test
    void batteryLowersCostAndRaisesSelfConsumptionComparedToHouseholdWithoutIt() {
        HouseholdProfile withBattery = fullProfile();
        HouseholdProfile withoutBattery = withBattery.withoutEnergyStorage();

        DailySchedule cheapWith = optimizeOk(withBattery, OptimizationMode.LOWEST_COST, typicalDayRce());
        DailySchedule cheapWithout = optimizeOk(withoutBattery, OptimizationMode.LOWEST_COST, typicalDayRce());
        DailySchedule selfWith = optimizeOk(withBattery, OptimizationMode.MAX_SELF_CONSUMPTION, typicalDayRce());
        DailySchedule selfWithout = optimizeOk(withoutBattery, OptimizationMode.MAX_SELF_CONSUMPTION, typicalDayRce());

        assertThat(cheapWith.summary().netCostPln().amount())
                .isLessThan(cheapWithout.summary().netCostPln().amount());
        assertThat(selfWith.summary().selfConsumptionRatio())
                .isGreaterThan(selfWithout.summary().selfConsumptionRatio());
        assertThat(cheapWithout.slots()).allSatisfy(slot -> {
            assertThat(slot.batteryChargeKwh()).isZero();
            assertThat(slot.batterySocPercent()).isZero();
        });
    }

    // ------------------------------------------------------------------ scenarios

    @Test
    void bareHouseholdRunsWasherInCheapestWindowAndImportsWholeLoad() {
        HouseholdProfile bare = profile(Option.none(), Option.none(), Option.none(), List.of(WASHER));
        // cheapest grid price between 10:00 and 12:00 (slots 40..47)
        IntFunction<String> rce = i -> i >= 40 && i < 48 ? "50.00" : "600.00";

        DailySchedule schedule = optimizer.optimize(bare, DATE, OptimizationMode.LOWEST_COST, prices(rce),
                ScheduleOptimizer.noPvProduction(DATE), EUR_PLN, List.of()).get();

        assertThat(activeSlots(schedule, "Pralka")).containsExactly(40, 41, 42, 43, 44, 45, 46, 47);
        for (ScheduleSlot slot : schedule.slots()) {
            assertThat(slot.pvProductionKwh()).isZero();
            assertThat(slot.batteryChargeKwh()).isZero();
            assertThat(slot.batteryDischargeKwh()).isZero();
            assertThat(slot.batterySocPercent()).isZero();
            assertThat(slot.gridExportKwh()).isZero();
            assertThat(slot.gridImportKwh()).isEqualByComparingTo(slot.totalConsumptionKwh());
        }
        assertThat(schedule.summary().selfConsumptionRatio()).isZero();
    }

    @Test
    void negativePricesAttractWasherEvAndGridChargingInLowestCostMode() {
        // RCE drops to -300 PLN/MWh between 11:00 and 14:00 (slots 44..55)
        IntFunction<String> rce = i -> i >= 44 && i < 56 ? "-300.00" : (i >= 68 && i < 84 ? "900.00" : "450.00");
        EvCharger middayEv = new EvCharger(new BigDecimal("7.4"), new BigDecimal("10"), 32, 70);
        HouseholdProfile profile = profile(Option.none(), Option.some(BATTERY), Option.some(middayEv), List.of(WASHER));

        DailySchedule schedule = optimizer.optimize(profile, DATE, OptimizationMode.LOWEST_COST, prices(rce),
                ScheduleOptimizer.noPvProduction(DATE), EUR_PLN, List.of()).get();

        assertThat(activeSlots(schedule, "Pralka")).allMatch(i -> i >= 44 && i < 56);
        BigDecimal evInNegativeWindow = BigDecimal.ZERO;
        BigDecimal chargeInNegativeWindow = BigDecimal.ZERO;
        for (ScheduleSlot slot : schedule.slots()) {
            int index = slot.slot().index();
            if (index >= 44 && index < 56) {
                evInNegativeWindow = evInNegativeWindow.add(slot.evChargeKwh());
                chargeInNegativeWindow = chargeInNegativeWindow.add(slot.batteryChargeKwh());
                assertThat(slot.gridExportKwh()).as("no export at negative price").isZero();
            }
        }
        assertThat(evInNegativeWindow).isEqualByComparingTo(middayEv.targetEnergyKwh());
        assertThat(chargeInNegativeWindow).as("battery charged from grid at negative prices").isPositive();
        assertThat(totalOf(schedule, ScheduleSlot::batteryDischargeKwh).signum()).as("and used in expensive hours").isPositive();
    }

    @Test
    void selfConsumptionAndGridReliefModesDoNotTradeBatteryEnergyWithTheGrid() {
        for (OptimizationMode mode : List.of(OptimizationMode.MAX_SELF_CONSUMPTION, OptimizationMode.GRID_RELIEF)) {
            DailySchedule schedule = optimizeOk(fullProfile(), mode, typicalDayRce());

            for (ScheduleSlot slot : schedule.slots()) {
                if (slot.batteryDischargeKwh().signum() > 0) {
                    assertThat(slot.gridExportKwh()).as("%s never discharges into the grid", mode).isZero();
                }
                boolean chargesFromGrid = slot.batteryChargeKwh().signum() > 0 && slot.gridImportKwh().signum() > 0;
                if (mode == OptimizationMode.MAX_SELF_CONSUMPTION || slot.gridLoadStatus().isPeakHour()) {
                    assertThat(chargesFromGrid).as("%s grid charging at slot %d", mode, slot.slot().index()).isFalse();
                }
            }
        }
    }

    @Test
    void sameInputGivesSameSchedule() {
        DailySchedule first = optimizeOk(fullProfile(), OptimizationMode.GRID_RELIEF, typicalDayRce());
        DailySchedule second = optimizeOk(fullProfile(), OptimizationMode.GRID_RELIEF, typicalDayRce());

        assertThat(second).isEqualTo(first);
    }

    // ------------------------------------------------------------------ invalid input

    @Test
    void incompleteOrForeignDayInputIsRejectedWithScheduleError() {
        List<CalculatedPriceSlot> prices = prices(typicalDayRce());
        List<PvProductionSlot> pv = pv();

        assertScheduleError(optimizer.optimize(fullProfile(), DATE, OptimizationMode.LOWEST_COST,
                prices.subList(0, 95), pv, EUR_PLN, List.of()));
        assertScheduleError(optimizer.optimize(fullProfile(), DATE, OptimizationMode.LOWEST_COST,
                prices, ScheduleOptimizer.noPvProduction(DATE.plusDays(1)), EUR_PLN, List.of()));
        assertScheduleError(optimizer.optimize(fullProfile(), DATE.plusDays(1), OptimizationMode.LOWEST_COST,
                prices, pv, EUR_PLN, List.of()));
        assertScheduleError(optimizer.optimize(null, DATE, OptimizationMode.LOWEST_COST,
                prices, pv, EUR_PLN, List.of()));
        assertScheduleError(optimizer.optimize(fullProfile(), DATE, OptimizationMode.LOWEST_COST, prices, pv,
                new ExchangeRate(Currency.PLN, Currency.EUR, new BigDecimal("0.24"), DATE), List.of()));
    }

    // ------------------------------------------------------------------ fixtures

    private DailySchedule optimizeOk(HouseholdProfile profile, OptimizationMode mode, IntFunction<String> rce) {
        Either<DomainError, DailySchedule> result =
                optimizer.optimize(profile, DATE, mode, prices(rce), pv(), EUR_PLN, List.of());
        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        return result.get();
    }

    private static void assertScheduleError(Either<DomainError, DailySchedule> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ScheduleError.class);
    }

    /** Night 350, morning peak 650, cheap sunny midday 120, evening peak 900 PLN/MWh. */
    static IntFunction<String> typicalDayRce() {
        return i -> {
            if (i < 24) {
                return "350.00";
            }
            if (i < 36) {
                return "650.00";
            }
            if (i >= 40 && i < 60) {
                return "120.00";
            }
            if (i >= 68 && i < 84) {
                return "900.00";
            }
            return "450.00";
        };
    }

    /** PSE-like grid status: morning and evening peaks, recommended use at sunny midday. */
    static GridLoadStatus status(int slot) {
        if (slot >= 68 && slot < 84) {
            return GridLoadStatus.SAVING_REQUIRED;
        }
        if (slot >= 28 && slot < 36) {
            return GridLoadStatus.SAVING_RECOMMENDED;
        }
        if (slot >= 40 && slot < 60) {
            return GridLoadStatus.RECOMMENDED_USE;
        }
        return GridLoadStatus.NORMAL;
    }

    static List<CalculatedPriceSlot> prices(IntFunction<String> rcePlnPerMwh) {
        List<EnergyPriceSlot> raw = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            raw.add(new EnergyPriceSlot(new TimeSlot(DATE, i), new BigDecimal(rcePlnPerMwh.apply(i)), status(i)));
        }
        return new EnergyPriceCalculator()
                .calculate(raw, new FlatTariff("G11", new BigDecimal("0.3500")), VatRate.PL_STANDARD, EUR_PLN)
                .get();
    }

    /** Clear summer day: bell-shaped irradiance between 05:00 and 21:00, peak ~900 W/m^2 at 13:00. */
    static List<PvProductionSlot> pv() {
        List<SolarIrradianceSlot> irradiance = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            double x = (i - 52) / 22.0;
            double wm2 = Math.abs(x) >= 1 ? 0 : 900 * Math.cos(x * Math.PI / 2);
            irradiance.add(new SolarIrradianceSlot(new TimeSlot(DATE, i),
                    BigDecimal.valueOf(Math.round(wm2)), IrradianceType.GLOBAL_TILTED));
        }
        return new PvProductionCalculator().calculate(irradiance, PV).get();
    }

    static HouseholdProfile fullProfile() {
        return profile(Option.some(PV), Option.some(BATTERY), Option.some(EV), List.of(WASHER, DISHWASHER));
    }

    static HouseholdProfile profile(
            Option<PvInstallation> pv,
            Option<EnergyStorage> storage,
            Option<EvCharger> ev,
            List<Appliance> appliances
    ) {
        return new HouseholdProfile(UUID.fromString("00000000-0000-0000-0000-000000000001"), "Dom testowy",
                new GeoLocation(new BigDecimal("52.229676"), new BigDecimal("21.012229")), new BigDecimal("0.4"),
                pv, storage, ev, appliances, new FlatTariff("G11", new BigDecimal("0.3500")), VatRate.PL_STANDARD);
    }

    private static List<Integer> activeSlots(DailySchedule schedule, String applianceName) {
        return schedule.slots().stream()
                .filter(slot -> slot.activeAppliances().contains(applianceName))
                .map(slot -> slot.slot().index())
                .toList();
    }

    private static BigDecimal totalOf(DailySchedule schedule, java.util.function.Function<ScheduleSlot, BigDecimal> field) {
        return schedule.slots().stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
