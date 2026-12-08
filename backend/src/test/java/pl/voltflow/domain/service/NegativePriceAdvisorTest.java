package pl.voltflow.domain.service;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ChargeEv;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ChargeStorage;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.IncreaseConsumption;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ShiftAppliance;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class NegativePriceAdvisorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 1);

    private final NegativePriceAdvisor advisor = new NegativePriceAdvisor();

    @Test
    void dayWithoutNegativePricesGivesNoWindowsAndNoRecommendations() {
        List<CalculatedPriceSlot> prices = prices(i -> "0.4500");

        assertThat(advisor.findNegativeWindows(prices).get()).isEmpty();
        assertThat(advisor.recommend(prices, bareProfile()).get()).isEmpty();
    }

    @Test
    void zeroPriceIsNotTreatedAsNegative() {
        assertThat(advisor.findNegativeWindows(prices(i -> "0")).get()).isEmpty();
    }

    @Test
    void singleContinuousWindowIsMergedWithMinAndAverage() {
        // 11:00-13:00 -> slots 44..51, prices -0.0100 .. -0.0800
        List<CalculatedPriceSlot> prices = prices(i -> i >= 44 && i <= 51 ? "-0.0%d00".formatted(i - 43) : "0.3000");

        List<NegativePriceWindow> windows = advisor.findNegativeWindows(prices).get();

        assertThat(windows).hasSize(1);
        NegativePriceWindow window = windows.getFirst();
        assertThat(window.date()).isEqualTo(DATE);
        assertThat(window.startSlot()).isEqualTo(44);
        assertThat(window.endSlot()).isEqualTo(51);
        assertThat(window.slotCount()).isEqualTo(8);
        assertThat(window.minRcePlnPerKwh()).isEqualByComparingTo("-0.0800");
        // (-0.01 - 0.02 - ... - 0.08) / 8 = -0.36 / 8 = -0.045
        assertThat(window.avgRcePlnPerKwh()).isEqualByComparingTo("-0.0450");
        assertThat(window.startTime()).isEqualTo(LocalTime.of(11, 0));
        assertThat(window.endTime()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void twoSeparateWindowsInOneDayAreDetectedSeparately() {
        List<CalculatedPriceSlot> prices = prices(i ->
                (i >= 0 && i <= 3) || (i >= 52 && i <= 55) ? "-0.1000" : "0.2000");

        List<NegativePriceWindow> windows = advisor.findNegativeWindows(prices).get();

        assertThat(windows).hasSize(2);
        assertThat(windows.get(0).startSlot()).isEqualTo(0);
        assertThat(windows.get(0).endSlot()).isEqualTo(3);
        assertThat(windows.get(1).startSlot()).isEqualTo(52);
        assertThat(windows.get(1).endSlot()).isEqualTo(55);
    }

    @Test
    void windowReachingEndOfDayIsClosed() {
        List<NegativePriceWindow> windows = advisor.findNegativeWindows(prices(i -> i >= 92 ? "-0.0500" : "0.1000")).get();

        assertThat(windows).hasSize(1);
        assertThat(windows.getFirst().endSlot()).isEqualTo(95);
        assertThat(windows.getFirst().endTime()).isEqualTo(LocalTime.MIDNIGHT);
    }

    @Test
    void profileWithStorageEvAndWashingMachineGetsAllMatchingRecommendations() {
        // negative 12:00-14:00 -> slots 48..55
        List<CalculatedPriceSlot> prices = prices(i -> i >= 48 && i <= 55 ? "-0.1500" : "0.5000");
        EnergyStorage battery = new EnergyStorage(new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("5"),
                new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("30"), new BigDecimal("0.9"));
        // EV available 13:00-23:00 -> slots 52..91, 4 slots overlap with the window
        EvCharger ev = new EvCharger(new BigDecimal("11"), new BigDecimal("20"), 52, 91);
        Appliance washer = new Appliance("washer", "Washing machine", new BigDecimal("2"), 8, 40, 80);
        Appliance dishwasherAtNight = new Appliance("dish", "Dishwasher", new BigDecimal("1.5"), 6, 80, 95);
        HouseholdProfile profile = profile(Option.some(battery), Option.some(ev), List.of(washer, dishwasherAtNight));

        List<NegativePriceRecommendation> recommendations = advisor.recommend(prices, profile).get();

        assertThat(recommendations).hasSize(3);
        assertThat(recommendations).noneMatch(r -> r instanceof IncreaseConsumption);

        ChargeStorage storage = find(recommendations, ChargeStorage.class);
        // headroom = 10 * (90 - 30) / 100 = 6 kWh ; by power = 5 * 0.25 * 8 = 10 kWh -> 6 kWh
        assertThat(storage.recommendedChargeKwh()).isEqualByComparingTo("6.0000");

        ChargeEv evRec = find(recommendations, ChargeEv.class);
        // overlap slots 52..55 = 4 ; 11 * 0.25 * 4 = 11 kWh < target 20 kWh
        assertThat(evRec.recommendedChargeKwh()).isEqualByComparingTo("11.0000");

        ShiftAppliance shift = find(recommendations, ShiftAppliance.class);
        assertThat(shift.applianceId()).isEqualTo("washer");
        assertThat(shift.applianceName()).isEqualTo("Washing machine");
        assertThat(recommendations).allSatisfy(r -> {
            assertThat(r.window().startSlot()).isEqualTo(48);
            assertThat(r.message()).isNotBlank();
        });
    }

    @Test
    void storageChargeIsLimitedByChargePowerInShortWindow() {
        List<CalculatedPriceSlot> prices = prices(i -> i == 50 ? "-0.0200" : "0.5000");
        EnergyStorage battery = new EnergyStorage(new BigDecimal("10"), new BigDecimal("3"), new BigDecimal("3"),
                BigDecimal.ZERO, new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ONE);

        ChargeStorage storage = find(advisor.recommend(prices, profile(Option.some(battery), Option.none(), List.of())).get(),
                ChargeStorage.class);

        // one slot: 3 kW * 0.25 h = 0.75 kWh (headroom 10 kWh)
        assertThat(storage.recommendedChargeKwh()).isEqualByComparingTo("0.7500");
    }

    @Test
    void fullBatteryAndEvOutsideWindowFallBackToIncreaseConsumption() {
        List<CalculatedPriceSlot> prices = prices(i -> i >= 48 && i <= 51 ? "-0.1000" : "0.5000");
        EnergyStorage fullBattery = new EnergyStorage(new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("5"),
                new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("90"), new BigDecimal("0.9"));
        EvCharger nightEv = new EvCharger(new BigDecimal("7"), new BigDecimal("10"), 80, 95);

        List<NegativePriceRecommendation> recommendations =
                advisor.recommend(prices, profile(Option.some(fullBattery), Option.some(nightEv), List.of())).get();

        assertThat(recommendations).hasSize(1);
        assertThat(recommendations.getFirst()).isInstanceOf(IncreaseConsumption.class);
    }

    @Test
    void tinyEvPowerRoundingToZeroInShortWindowSkipsChargeEvWithoutThrowing() {
        List<CalculatedPriceSlot> prices = prices(i -> i == 50 ? "-0.1000" : "0.5000");
        // 0.0001 kW over 96 slots can deliver 0.0024 kWh >= 0.0001 kWh (valid),
        // but in 1 slot 0.0001 * 0.25 = 0.000025 -> rounds to 0.0000 kWh.
        EvCharger tinyEv = new EvCharger(new BigDecimal("0.0001"), new BigDecimal("0.0001"), 0, 95);

        List<NegativePriceRecommendation> recommendations =
                advisor.recommend(prices, profile(Option.none(), Option.some(tinyEv), List.of())).get();

        assertThat(recommendations).hasSize(1);
        assertThat(recommendations.getFirst()).isInstanceOf(IncreaseConsumption.class);
    }

    @Test
    void bareProfileWithoutPvStorageOrEvGetsIncreaseConsumptionPerWindow() {
        List<CalculatedPriceSlot> prices = prices(i -> (i >= 4 && i <= 7) || (i >= 50 && i <= 53) ? "-0.3000" : "0.2000");

        List<NegativePriceRecommendation> recommendations = advisor.recommend(prices, bareProfile()).get();

        assertThat(recommendations).hasSize(2).allMatch(r -> r instanceof IncreaseConsumption);
        assertThat(recommendations.get(0).window().startSlot()).isEqualTo(4);
        assertThat(recommendations.get(1).window().startSlot()).isEqualTo(50);
        assertThat(recommendations.get(0).message()).contains("01:00").contains("-0.3000");
    }

    @Test
    void invalidInputIsRejectedWithPricingError() {
        List<CalculatedPriceSlot> duplicate = new ArrayList<>(prices(i -> "0.1000"));
        duplicate.set(3, slot(4, "0.1000"));

        assertPricingError(advisor.findNegativeWindows(null));
        assertPricingError(advisor.findNegativeWindows(prices(i -> "0.1000").subList(0, 90)));
        assertPricingError(advisor.findNegativeWindows(duplicate));
        assertPricingError(advisor.recommend(prices(i -> "-0.1000"), null));
    }

    private static <T extends NegativePriceRecommendation> T find(List<NegativePriceRecommendation> list, Class<T> type) {
        return list.stream().filter(type::isInstance).map(type::cast).findFirst()
                .orElseThrow(() -> new AssertionError("No recommendation of type " + type.getSimpleName()));
    }

    private static void assertPricingError(Either<DomainError, ?> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.PricingError.class);
    }

    private static HouseholdProfile bareProfile() {
        return profile(Option.none(), Option.none(), List.of());
    }

    private static HouseholdProfile profile(Option<EnergyStorage> storage, Option<EvCharger> ev, List<Appliance> appliances) {
        Option<PvInstallation> pv = storage.isDefined()
                ? Option.some(new PvInstallation(new BigDecimal("6"), new BigDecimal("0.85"), 35, 180))
                : Option.none();
        return new HouseholdProfile(
                UUID.randomUUID(),
                "Test house",
                new GeoLocation(new BigDecimal("52.23"), new BigDecimal("21.01")),
                new BigDecimal("0.35"),
                pv,
                storage,
                ev,
                appliances,
                new FlatTariff("G11", new BigDecimal("0.30")),
                VatRate.PL_STANDARD);
    }

    private static List<CalculatedPriceSlot> prices(IntFunction<String> rcePlnPerKwh) {
        List<CalculatedPriceSlot> slots = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            slots.add(slot(i, rcePlnPerKwh.apply(i)));
        }
        return slots;
    }

    private static CalculatedPriceSlot slot(int index, String rcePlnPerKwh) {
        BigDecimal rce = new BigDecimal(rcePlnPerKwh);
        BigDecimal export = rce.max(BigDecimal.ZERO);
        return new CalculatedPriceSlot(new TimeSlot(DATE, index), GridLoadStatus.NORMAL, rce, new BigDecimal("0.30"),
                rce.add(new BigDecimal("0.30")), rce.add(new BigDecimal("0.30")), BigDecimal.ZERO, export, BigDecimal.ZERO);
    }
}
