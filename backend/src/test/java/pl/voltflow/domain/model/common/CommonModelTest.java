package pl.voltflow.domain.model.common;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommonModelTest {

    @Test
    void moneySupportsPositiveZeroAndNegativeAmountsWithHalfUpScale() {
        Money positive = Money.pln(new BigDecimal("12.345"));
        Money zero = Money.zero(Currency.PLN);
        Money negative = Money.pln("-5.555");

        assertThat(positive.amount()).isEqualByComparingTo("12.35");
        assertThat(positive.isPositive()).isTrue();
        assertThat(positive.isZero()).isFalse();
        assertThat(positive.isNegative()).isFalse();

        assertThat(zero.amount()).isEqualByComparingTo("0.00");
        assertThat(zero.isZero()).isTrue();
        assertThat(zero.isPositive()).isFalse();
        assertThat(zero.isNegative()).isFalse();

        assertThat(negative.amount()).isEqualByComparingTo("-5.56");
        assertThat(negative.isNegative()).isTrue();
        assertThat(negative.negate()).isEqualTo(Money.pln("5.56"));
    }

    @Test
    void moneyFactoryRejectsNullArguments() {
        assertThat(Money.of(null, Currency.PLN).isLeft()).isTrue();
        assertThat(Money.of(BigDecimal.ONE, null).isLeft()).isTrue();
        Either<DomainError, Money> valid = Money.of(new BigDecimal("10.1"), Currency.EUR);
        assertThat(valid.isRight()).isTrue();
        assertThat(valid.get()).isEqualTo(Money.eur("10.10"));
    }

    @Test
    void moneyAddSubtractMultiplyAndCurrencyMismatch() {
        Money pln10 = Money.pln("10.00");
        Money pln3 = Money.pln("3.25");
        Money eur5 = Money.eur("5.00");

        assertThat(pln10.add(pln3)).isEqualTo(Either.right(Money.pln("13.25")));
        assertThat(pln3.subtract(pln10)).isEqualTo(Either.right(Money.pln("-6.75")));
        assertThat(pln10.multiply(new BigDecimal("1.234"))).isEqualTo(Money.pln("12.34"));

        Either<DomainError, Money> addMismatch = pln10.add(eur5);
        Either<DomainError, Money> subMismatch = pln10.subtract(eur5);
        Either<DomainError, Money> addNull = pln10.add(null);
        Either<DomainError, Money> subNull = pln10.subtract(null);

        assertThat(addMismatch.getLeft()).isInstanceOf(DomainError.ValidationError.class);
        assertThat(subMismatch.getLeft()).isInstanceOf(DomainError.ValidationError.class);
        assertThat(addNull.getLeft()).isInstanceOf(DomainError.ValidationError.class);
        assertThat(subNull.getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    @Test
    void moneyConvertsBetweenPlnAndEurAndRejectsInvalidRates() {
        BigDecimal rate = new BigDecimal("4.3000");

        assertThat(Money.pln("43.00").convertTo(Currency.EUR, rate))
                .isEqualTo(Either.right(Money.eur("10.00")));
        assertThat(Money.eur("10.00").convertTo(Currency.PLN, rate))
                .isEqualTo(Either.right(Money.pln("43.00")));
        assertThat(Money.pln("-21.50").convertTo(Currency.EUR, rate))
                .isEqualTo(Either.right(Money.eur("-5.00")));
        assertThat(Money.pln("10.00").convertTo(Currency.PLN, rate))
                .isEqualTo(Either.right(Money.pln("10.00")));

        assertThat(Money.pln("10.00").convertTo(Currency.EUR, BigDecimal.ZERO).isLeft()).isTrue();
        assertThat(Money.pln("10.00").convertTo(Currency.EUR, new BigDecimal("-4.20")).isLeft()).isTrue();
        assertThat(Money.pln("10.00").convertTo(Currency.EUR, null).isLeft()).isTrue();
        assertThat(Money.pln("10.00").convertTo(null, rate).isLeft()).isTrue();
    }

    @Test
    void timeSlotValidatesBoundariesAndComputesStartEndTimes() {
        LocalDate date = LocalDate.of(2026, 6, 15);

        TimeSlot first = TimeSlot.of(date, 0).get();
        TimeSlot last = TimeSlot.of(date, 95).get();

        assertThat(first.startTime()).isEqualTo(LocalTime.of(0, 0));
        assertThat(first.endTime()).isEqualTo(LocalTime.of(0, 15));

        assertThat(last.startTime()).isEqualTo(LocalTime.of(23, 45));
        assertThat(last.endTime()).isEqualTo(LocalTime.MIDNIGHT);

        assertThat(TimeSlot.SLOTS_PER_DAY).isEqualTo(96);
        assertThat(TimeSlot.SLOT_DURATION_HOURS).isEqualByComparingTo("0.25");

        assertThat(TimeSlot.of(null, 0).isLeft()).isTrue();
        assertThat(TimeSlot.of(date, -1).isLeft()).isTrue();
        assertThat(TimeSlot.of(date, 96).isLeft()).isTrue();

        assertThatThrownBy(() -> new TimeSlot(date, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TimeSlot(date, 96))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TimeSlot(null, 0))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void timeSlotComparesByDateThenIndex() {
        LocalDate day1 = LocalDate.of(2026, 6, 15);
        LocalDate day2 = LocalDate.of(2026, 6, 16);

        TimeSlot slotDay1Morning = new TimeSlot(day1, 20);
        TimeSlot slotDay1Evening = new TimeSlot(day1, 80);
        TimeSlot slotDay2Morning = new TimeSlot(day2, 10);

        assertThat(slotDay1Morning).isLessThan(slotDay1Evening);
        assertThat(slotDay1Evening).isLessThan(slotDay2Morning);
        assertThat(slotDay1Morning.compareTo(new TimeSlot(day1, 20))).isZero();
    }

    @Test
    void geoLocationValidatesBounds() {
        assertThat(GeoLocation.of(52.2297, 21.0122).isRight()).isTrue();
        assertThat(GeoLocation.of(new BigDecimal("-90"), new BigDecimal("180")).isRight()).isTrue();
        assertThat(GeoLocation.of(new BigDecimal("90"), new BigDecimal("-180")).isRight()).isTrue();

        assertThat(GeoLocation.of(null, BigDecimal.ZERO).isLeft()).isTrue();
        assertThat(GeoLocation.of(BigDecimal.ZERO, null).isLeft()).isTrue();
        assertThat(GeoLocation.of(90.0001, 0.0).isLeft()).isTrue();
        assertThat(GeoLocation.of(-90.0001, 0.0).isLeft()).isTrue();
        assertThat(GeoLocation.of(0.0, 180.0001).isLeft()).isTrue();
        assertThat(GeoLocation.of(0.0, -180.0001).isLeft()).isTrue();
        assertThat(GeoLocation.of(Double.NaN, 20.0).isLeft()).isTrue();
        assertThat(GeoLocation.of(50.0, Double.POSITIVE_INFINITY).isLeft()).isTrue();

        assertThatThrownBy(() -> new GeoLocation(new BigDecimal("91"), BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void domainErrorSealedHierarchySupportsExhaustiveSwitch() {
        DomainError[] errors = {
                new DomainError.ValidationError("field", "invalid"),
                new DomainError.PricingError("pricing failed"),
                new DomainError.SolarForecastError("solar failed"),
                new DomainError.ScheduleError("schedule failed"),
                new DomainError.StatisticsError("stats failed"),
                new DomainError.ExternalDataError("PSE", "timeout"),
                new DomainError.NotFoundError("Profile", "123", "not found")
        };

        for (DomainError error : errors) {
            String formatted = switch (error) {
                case DomainError.ValidationError e -> e.field() + ":" + e.message();
                case DomainError.PricingError e -> e.message();
                case DomainError.SolarForecastError e -> e.message();
                case DomainError.ScheduleError e -> e.message();
                case DomainError.StatisticsError e -> e.message();
                case DomainError.ExternalDataError e -> e.source() + ":" + e.message();
                case DomainError.NotFoundError e -> e.resource() + ":" + e.identifier() + ":" + e.message();
            };
            assertThat(formatted).isNotBlank();
        }
    }
}
