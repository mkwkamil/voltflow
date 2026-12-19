package pl.voltflow.infrastructure.adapter.out.external.cache;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.SolarForecastPort;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalApiCachingDecoratorsTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);

    @Test
    void energyMarketCache_hitsCacheOnSecondCallAndNeverCachesErrors() {
        AtomicInteger calls = new AtomicInteger();
        List<EnergyPriceSlot> sample = List.of(
                new EnergyPriceSlot(TimeSlot.of(DATE, 0).get(), new BigDecimal("420.00"), GridLoadStatus.NORMAL)
        );
        EnergyMarketPort delegate = d -> calls.incrementAndGet() == 1
                ? Either.left(new DomainError.ExternalDataError("PSE", "Temporary error"))
                : Either.right(sample);

        EnergyMarketPort cached = new CachingEnergyMarketAdapter(delegate, Duration.ofMinutes(15));

        Either<DomainError, List<EnergyPriceSlot>> first = cached.fetchDailyPrices(DATE);
        assertThat(first.isLeft()).isTrue();

        Either<DomainError, List<EnergyPriceSlot>> second = cached.fetchDailyPrices(DATE);
        assertThat(second.isRight()).isTrue();
        assertThat(second.get()).hasSize(1);

        Either<DomainError, List<EnergyPriceSlot>> third = cached.fetchDailyPrices(DATE);
        assertThat(third.isRight()).isTrue();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void solarForecastCache_hitsCacheOnSecondCallAndNeverCachesErrors() {
        AtomicInteger calls = new AtomicInteger();
        GeoLocation location = GeoLocation.of(new BigDecimal("52.2297"), new BigDecimal("21.0122")).get();
        PvInstallation pv = PvInstallation.of(
                new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180
        ).get();
        List<SolarIrradianceSlot> sample = List.of(
                new SolarIrradianceSlot(TimeSlot.of(DATE, 48).get(), new BigDecimal("650"), IrradianceType.GLOBAL_TILTED)
        );
        SolarForecastPort delegate = (loc, inst, d) -> calls.incrementAndGet() == 1
                ? Either.left(new DomainError.ExternalDataError("Open-Meteo", "Temporary error"))
                : Either.right(sample);

        SolarForecastPort cached = new CachingSolarForecastAdapter(delegate, Duration.ofMinutes(30));

        Either<DomainError, List<SolarIrradianceSlot>> first = cached.fetchDailyIrradiance(location, pv, DATE);
        assertThat(first.isLeft()).isTrue();

        Either<DomainError, List<SolarIrradianceSlot>> second = cached.fetchDailyIrradiance(location, pv, DATE);
        assertThat(second.isRight()).isTrue();

        Either<DomainError, List<SolarIrradianceSlot>> third = cached.fetchDailyIrradiance(location, pv, DATE);
        assertThat(third.isRight()).isTrue();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void exchangeRateCache_hitsCacheOnSecondCallAndNeverCachesErrors() {
        AtomicInteger calls = new AtomicInteger();
        ExchangeRate rate = ExchangeRate.of(Currency.EUR, Currency.PLN, new BigDecimal("4.3210"), DATE).get();
        ExchangeRatePort delegate = d -> calls.incrementAndGet() == 1
                ? Either.left(new DomainError.ExternalDataError("NBP", "Temporary error"))
                : Either.right(rate);

        ExchangeRatePort cached = new CachingExchangeRateAdapter(delegate, Duration.ofHours(6));

        Either<DomainError, ExchangeRate> first = cached.fetchEurToPlnRate(DATE);
        assertThat(first.isLeft()).isTrue();

        Either<DomainError, ExchangeRate> second = cached.fetchEurToPlnRate(DATE);
        assertThat(second.isRight()).isTrue();
        assertThat(second.get()).isEqualTo(rate);

        Either<DomainError, ExchangeRate> third = cached.fetchEurToPlnRate(DATE);
        assertThat(third.isRight()).isTrue();
        assertThat(calls.get()).isEqualTo(2);
    }
}
