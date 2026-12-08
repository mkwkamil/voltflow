package pl.voltflow.domain.service;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.DistributionTariff.ZoneTariff;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.TariffWindow;
import pl.voltflow.domain.model.market.VatRate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class EnergyPriceCalculatorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private static final ExchangeRate EUR_PLN = new ExchangeRate(Currency.EUR, Currency.PLN, new BigDecimal("4.0000"), DATE);
    private static final FlatTariff G11 = new FlatTariff("G11", new BigDecimal("0.3000"));

    private final EnergyPriceCalculator calculator = new EnergyPriceCalculator();

    @Test
    void flatTariffAppliesDistributionVatAndEurConversionToPositivePrice() {
        List<CalculatedPriceSlot> result = calculateOk(prices(i -> "500.00"), G11);

        assertThat(result).hasSize(96);
        CalculatedPriceSlot slot = result.get(10);
        assertThat(slot.slot().index()).isEqualTo(10);
        assertThat(slot.rcePlnPerKwh()).isEqualByComparingTo("0.5000");
        assertThat(slot.distributionPlnPerKwh()).isEqualByComparingTo("0.3000");
        assertThat(slot.importPriceNetPlnPerKwh()).isEqualByComparingTo("0.8000");
        assertThat(slot.importPriceGrossPlnPerKwh()).isEqualByComparingTo("0.9840");
        assertThat(slot.importPriceGrossEurPerKwh()).isEqualByComparingTo("0.2460");
        assertThat(slot.exportPricePlnPerKwh()).isEqualByComparingTo("0.5000");
        assertThat(slot.exportPriceEurPerKwh()).isEqualByComparingTo("0.1250");
        assertThat(slot.isNegativeRce()).isFalse();
    }

    @Test
    void rcePerMwhIsConvertedToPerKwhWithScale4HalfUp() {
        CalculatedPriceSlot slot = calculateOk(prices(i -> "123.45"), G11).getFirst();

        // 123.45 / 1000 = 0.12345 -> 0.1235 (HALF_UP)
        assertThat(slot.rcePlnPerKwh()).isEqualByComparingTo("0.1235");
        assertThat(slot.rcePlnPerKwh().scale()).isEqualTo(4);
    }

    @Test
    void zoneTariffUsesWindowRateInsideAndDefaultRateOutside() {
        // G12: cheap night zone 22:00-06:00 -> slots 88..95 and 0..23
        ZoneTariff g12 = new ZoneTariff("G12", new BigDecimal("0.4000"), List.of(
                new TariffWindow(0, 23, new BigDecimal("0.1000")),
                new TariffWindow(88, 95, new BigDecimal("0.1000"))));

        List<CalculatedPriceSlot> result = calculateOk(prices(i -> "400.00"), g12);

        assertThat(result.get(5).distributionPlnPerKwh()).isEqualByComparingTo("0.1000");
        assertThat(result.get(5).importPriceNetPlnPerKwh()).isEqualByComparingTo("0.5000");
        assertThat(result.get(5).importPriceGrossPlnPerKwh()).isEqualByComparingTo("0.6150");
        assertThat(result.get(50).distributionPlnPerKwh()).isEqualByComparingTo("0.4000");
        assertThat(result.get(50).importPriceNetPlnPerKwh()).isEqualByComparingTo("0.8000");
        assertThat(result.get(90).distributionPlnPerKwh()).isEqualByComparingTo("0.1000");
    }

    @Test
    void zeroPriceGivesDistributionOnlyImportAndZeroExport() {
        CalculatedPriceSlot slot = calculateOk(prices(i -> "0"), G11).getFirst();

        assertThat(slot.rcePlnPerKwh()).isEqualByComparingTo("0");
        assertThat(slot.importPriceNetPlnPerKwh()).isEqualByComparingTo("0.3000");
        assertThat(slot.importPriceGrossPlnPerKwh()).isEqualByComparingTo("0.3690");
        assertThat(slot.exportPricePlnPerKwh()).isEqualByComparingTo("0");
        assertThat(slot.isNegativeRce()).isFalse();
    }

    @Test
    void negativePriceZeroesExportButKeepsNegativeRceInImport() {
        CalculatedPriceSlot slot = calculateOk(prices(i -> "-100.00"), G11).getFirst();

        assertThat(slot.rcePlnPerKwh()).isEqualByComparingTo("-0.1000");
        assertThat(slot.isNegativeRce()).isTrue();
        assertThat(slot.importPriceNetPlnPerKwh()).isEqualByComparingTo("0.2000");
        assertThat(slot.importPriceGrossPlnPerKwh()).isEqualByComparingTo("0.2460");
        assertThat(slot.exportPricePlnPerKwh()).isEqualByComparingTo("0");
        assertThat(slot.exportPriceEurPerKwh()).isEqualByComparingTo("0");
    }

    @Test
    void stronglyNegativePriceMakesImportNegativeAndExportStillZero() {
        CalculatedPriceSlot slot = calculateOk(prices(i -> "-800.00"), G11).getFirst();

        assertThat(slot.rcePlnPerKwh()).isEqualByComparingTo("-0.8000");
        assertThat(slot.importPriceNetPlnPerKwh()).isEqualByComparingTo("-0.5000");
        assertThat(slot.importPriceGrossPlnPerKwh()).isEqualByComparingTo("-0.6150");
        assertThat(slot.importPriceGrossEurPerKwh()).isEqualByComparingTo("-0.1538");
        assertThat(slot.exportPricePlnPerKwh()).isEqualByComparingTo("0");
        assertThat(slot.exportPriceEurPerKwh()).isEqualByComparingTo("0");
    }

    @Test
    void eurConversionUsesNbpRateWithFullInputPrecision() {
        ExchangeRate nbp = new ExchangeRate(Currency.EUR, Currency.PLN, new BigDecimal("4.3125"), DATE);

        CalculatedPriceSlot slot = calculator.calculate(prices(i -> "500.00"), G11, VatRate.PL_STANDARD, nbp)
                .get().getFirst();

        // 0.9840 / 4.3125 = 0.22817... -> 0.2282 ; 0.5 / 4.3125 = 0.11594... -> 0.1159
        assertThat(slot.importPriceGrossEurPerKwh()).isEqualByComparingTo("0.2282");
        assertThat(slot.exportPriceEurPerKwh()).isEqualByComparingTo("0.1159");
    }

    @Test
    void mixedDayKeepsGridStatusAndReturnsSlotsSortedByIndex() {
        List<EnergyPriceSlot> input = new ArrayList<>(prices(i -> i < 48 ? "-50.00" : "350.00"));
        Collections.reverse(input);

        List<CalculatedPriceSlot> result = calculateOk(input, G11);

        for (int i = 0; i < 96; i++) {
            assertThat(result.get(i).slot().index()).isEqualTo(i);
        }
        assertThat(result.get(0).isNegativeRce()).isTrue();
        assertThat(result.get(0).gridLoadStatus()).isEqualTo(GridLoadStatus.RECOMMENDED_USE);
        assertThat(result.get(70).isNegativeRce()).isFalse();
        assertThat(result.get(70).gridLoadStatus()).isEqualTo(GridLoadStatus.SAVING_REQUIRED);
    }

    @Test
    void incompleteListIsRejectedWithPricingError() {
        List<EnergyPriceSlot> only95 = prices(i -> "100").subList(0, 95);

        assertPricingError(calculator.calculate(only95, G11, VatRate.PL_STANDARD, EUR_PLN));
        assertPricingError(calculator.calculate(List.of(), G11, VatRate.PL_STANDARD, EUR_PLN));
        assertPricingError(calculator.calculate(null, G11, VatRate.PL_STANDARD, EUR_PLN));
    }

    @Test
    void duplicateIndexIsRejectedWithPricingError() {
        List<EnergyPriceSlot> slots = new ArrayList<>(prices(i -> "100"));
        slots.set(95, slot(DATE, 94, "100"));

        assertPricingError(calculator.calculate(slots, G11, VatRate.PL_STANDARD, EUR_PLN));
    }

    @Test
    void slotsFromDifferentDatesAreRejectedWithPricingError() {
        List<EnergyPriceSlot> slots = new ArrayList<>(prices(i -> "100"));
        slots.set(40, slot(DATE.plusDays(1), 40, "100"));

        assertPricingError(calculator.calculate(slots, G11, VatRate.PL_STANDARD, EUR_PLN));
    }

    @Test
    void missingOrWrongDirectionExchangeRateIsRejectedWithPricingError() {
        ExchangeRate plnToEur = new ExchangeRate(Currency.PLN, Currency.EUR, new BigDecimal("0.25"), DATE);

        assertPricingError(calculator.calculate(prices(i -> "100"), G11, VatRate.PL_STANDARD, null));
        assertPricingError(calculator.calculate(prices(i -> "100"), G11, VatRate.PL_STANDARD, plnToEur));
    }

    @Test
    void missingTariffOrVatIsRejectedWithPricingError() {
        DistributionTariff noTariff = null;

        assertPricingError(calculator.calculate(prices(i -> "100"), noTariff, VatRate.PL_STANDARD, EUR_PLN));
        assertPricingError(calculator.calculate(prices(i -> "100"), G11, null, EUR_PLN));
    }

    private List<CalculatedPriceSlot> calculateOk(List<EnergyPriceSlot> slots, DistributionTariff tariff) {
        Either<DomainError, List<CalculatedPriceSlot>> result =
                calculator.calculate(slots, tariff, VatRate.PL_STANDARD, EUR_PLN);
        assertThat(result.isRight()).as("expected Right but got %s", result).isTrue();
        return result.get();
    }

    private static void assertPricingError(Either<DomainError, ?> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.PricingError.class);
    }

    private static List<EnergyPriceSlot> prices(IntFunction<String> rcePlnPerMwh) {
        List<EnergyPriceSlot> slots = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            slots.add(slot(DATE, i, rcePlnPerMwh.apply(i)));
        }
        return slots;
    }

    private static EnergyPriceSlot slot(LocalDate date, int index, String rcePlnPerMwh) {
        GridLoadStatus status = index < 48 ? GridLoadStatus.RECOMMENDED_USE : GridLoadStatus.SAVING_REQUIRED;
        return new EnergyPriceSlot(new TimeSlot(date, index), new BigDecimal(rcePlnPerMwh), status);
    }
}
