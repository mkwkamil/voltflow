package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MarketModelTest {

    private static final LocalDate DATE = LocalDate.of(2026, 7, 10);

    @Test
    void gridLoadStatusIdentifiesPeakHours() {
        assertThat(GridLoadStatus.RECOMMENDED_USE.isPeakHour()).isFalse();
        assertThat(GridLoadStatus.NORMAL.isPeakHour()).isFalse();
        assertThat(GridLoadStatus.SAVING_RECOMMENDED.isPeakHour()).isTrue();
        assertThat(GridLoadStatus.SAVING_REQUIRED.isPeakHour()).isTrue();
    }

    @Test
    void energyPriceSlotAcceptsPositiveZeroAndNegativeRceAndRejectsNulls() {
        TimeSlot slot = new TimeSlot(DATE, 48);

        Either<DomainError, EnergyPriceSlot> negative = EnergyPriceSlot.of(
                slot,
                new BigDecimal("-125.50"),
                GridLoadStatus.RECOMMENDED_USE
        );
        Either<DomainError, EnergyPriceSlot> zero = EnergyPriceSlot.of(
                slot,
                BigDecimal.ZERO,
                GridLoadStatus.NORMAL
        );

        assertThat(negative.isRight()).isTrue();
        assertThat(negative.get().rcePlnPerMwh()).isEqualByComparingTo("-125.50");
        assertThat(zero.isRight()).isTrue();

        assertThat(EnergyPriceSlot.of(null, BigDecimal.TEN, GridLoadStatus.NORMAL).isLeft()).isTrue();
        assertThat(EnergyPriceSlot.of(slot, null, GridLoadStatus.NORMAL).isLeft()).isTrue();
        assertThat(EnergyPriceSlot.of(slot, BigDecimal.TEN, null).isLeft()).isTrue();
    }

    @Test
    void flatAndZoneTariffResolveRatesAndRejectOverlappingWindows() {
        DistributionTariff.FlatTariff g11 = DistributionTariff.FlatTariff.of("G11", new BigDecimal("0.3210")).get();
        assertThat(g11.rateFor(new TimeSlot(DATE, 0))).isEqualByComparingTo("0.3210");
        assertThat(g11.rateFor(new TimeSlot(DATE, 95))).isEqualByComparingTo("0.3210");

        TariffWindow nightWindow = TariffWindow.of(0, 23, new BigDecimal("0.1800")).get();
        TariffWindow afternoonWindow = TariffWindow.of(52, 59, new BigDecimal("0.1800")).get();

        DistributionTariff.ZoneTariff g12 = DistributionTariff.ZoneTariff.of(
                "G12",
                new BigDecimal("0.4500"),
                List.of(afternoonWindow, nightWindow)
        ).get();

        assertThat(g12.rateFor(new TimeSlot(DATE, 10))).isEqualByComparingTo("0.1800");
        assertThat(g12.rateFor(new TimeSlot(DATE, 55))).isEqualByComparingTo("0.1800");
        assertThat(g12.rateFor(new TimeSlot(DATE, 40))).isEqualByComparingTo("0.4500");

        TariffWindow overlapping = TariffWindow.of(20, 30, new BigDecimal("0.2000")).get();
        Either<DomainError, DistributionTariff.ZoneTariff> overlapResult = DistributionTariff.ZoneTariff.of(
                "G12-bad",
                new BigDecimal("0.4500"),
                List.of(nightWindow, overlapping)
        );
        assertThat(overlapResult.isLeft()).isTrue();
        assertThat(overlapResult.getLeft()).isInstanceOf(DomainError.ValidationError.class);

        assertThatThrownBy(() -> new DistributionTariff.ZoneTariff(
                "G12-bad",
                new BigDecimal("0.4500"),
                List.of(nightWindow, overlapping)
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void vatRateValidatesRangeAndAppliesToPositiveAndNegativeAmounts() {
        assertThat(VatRate.PL_STANDARD.applyTo(new BigDecimal("1.0000"))).isEqualByComparingTo("1.2300");
        assertThat(VatRate.PL_STANDARD.applyTo(new BigDecimal("-0.5000"))).isEqualByComparingTo("-0.6150");
        assertThat(VatRate.ZERO.applyTo(new BigDecimal("1.0000"))).isEqualByComparingTo("1.0000");

        assertThat(VatRate.of(new BigDecimal("-0.01")).isLeft()).isTrue();
        assertThat(VatRate.of(new BigDecimal("1.01")).isLeft()).isTrue();
        assertThat(VatRate.of(null).isLeft()).isTrue();
        assertThat(VatRate.of(new BigDecimal("0.08")).isRight()).isTrue();
    }

    @Test
    void exchangeRateConvertsUnitPricesAndMoneyAndRejectsInvalidInputs() {
        ExchangeRate eurPln = ExchangeRate.eurToPln(new BigDecimal("4.3000"), DATE).get();

        Either<DomainError, BigDecimal> unitPlnToEur = eurPln.convertUnitPrice(
                new BigDecimal("0.8600"),
                Currency.PLN,
                Currency.EUR
        );
        Either<DomainError, BigDecimal> unitEurToPln = eurPln.convertUnitPrice(
                new BigDecimal("0.2000"),
                Currency.EUR,
                Currency.PLN
        );
        Either<DomainError, Money> moneyPlnToEur = eurPln.convertMoney(Money.pln("43.00"), Currency.EUR);
        Either<DomainError, Money> moneyEurToPln = eurPln.convertMoney(Money.eur("10.00"), Currency.PLN);

        assertThat(unitPlnToEur.get()).isEqualByComparingTo("0.2000");
        assertThat(unitEurToPln.get()).isEqualByComparingTo("0.8600");
        assertThat(moneyPlnToEur.get()).isEqualTo(Money.eur("10.00"));
        assertThat(moneyEurToPln.get()).isEqualTo(Money.pln("43.00"));

        assertThat(ExchangeRate.of(Currency.PLN, Currency.PLN, new BigDecimal("1.0"), DATE).isLeft()).isTrue();
        assertThat(ExchangeRate.eurToPln(BigDecimal.ZERO, DATE).isLeft()).isTrue();
        assertThat(ExchangeRate.eurToPln(new BigDecimal("-4.10"), DATE).isLeft()).isTrue();
        assertThat(ExchangeRate.eurToPln(new BigDecimal("4.30"), null).isLeft()).isTrue();
    }

    @Test
    void calculatedPriceSlotDetectsNegativeRce() {
        TimeSlot slot = new TimeSlot(DATE, 50);
        CalculatedPriceSlot negative = new CalculatedPriceSlot(
                slot,
                GridLoadStatus.RECOMMENDED_USE,
                new BigDecimal("-0.1000"),
                new BigDecimal("0.3000"),
                new BigDecimal("0.2000"),
                new BigDecimal("0.2460"),
                new BigDecimal("0.0572"),
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );
        CalculatedPriceSlot positive = new CalculatedPriceSlot(
                slot,
                GridLoadStatus.NORMAL,
                new BigDecimal("0.4000"),
                new BigDecimal("0.3000"),
                new BigDecimal("0.7000"),
                new BigDecimal("0.8610"),
                new BigDecimal("0.2002"),
                new BigDecimal("0.4000"),
                new BigDecimal("0.0930")
        );

        assertThat(negative.isNegativeRce()).isTrue();
        assertThat(positive.isNegativeRce()).isFalse();
    }

    @Test
    void negativePriceWindowAndRecommendationsCoverAllVariants() {
        NegativePriceWindow window = NegativePriceWindow.of(
                DATE,
                48,
                51,
                new BigDecimal("-0.2500"),
                new BigDecimal("-0.1500")
        ).get();

        assertThat(window.slotCount()).isEqualTo(4);
        assertThat(window.startTime()).isEqualTo(LocalTime.of(12, 0));
        assertThat(window.endTime()).isEqualTo(LocalTime.of(13, 0));

        assertThat(NegativePriceWindow.of(DATE, 48, 51, BigDecimal.ZERO, new BigDecimal("-0.1")).isLeft()).isTrue();
        assertThat(NegativePriceWindow.of(DATE, 48, 51, new BigDecimal("-0.1"), new BigDecimal("-0.2")).isLeft()).isTrue();

        List<NegativePriceRecommendation> recs = List.of(
                new NegativePriceRecommendation.ChargeStorage(window, new BigDecimal("4.5000"), "Charge battery"),
                new NegativePriceRecommendation.ChargeEv(window, new BigDecimal("7.0000"), "Charge EV"),
                new NegativePriceRecommendation.ShiftAppliance(window, "app-1", "Dishwasher", "Run dishwasher"),
                new NegativePriceRecommendation.IncreaseConsumption(window, "Use surplus energy")
        );

        for (NegativePriceRecommendation rec : recs) {
            String summary = switch (rec) {
                case NegativePriceRecommendation.ChargeStorage r -> "STORAGE:" + r.recommendedChargeKwh();
                case NegativePriceRecommendation.ChargeEv r -> "EV:" + r.recommendedChargeKwh();
                case NegativePriceRecommendation.ShiftAppliance r -> "APP:" + r.applianceName();
                case NegativePriceRecommendation.IncreaseConsumption r -> "GEN:" + r.message();
            };
            assertThat(summary).isNotBlank();
        }
    }
}
