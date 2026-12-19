package pl.voltflow.infrastructure.adapter.out.external.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;
import pl.voltflow.domain.port.out.SolarForecastPort;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * In-memory Caffeine caching decorator for {@link SolarForecastPort}.
 * Caches only successful responses; errors are never cached so subsequent calls can retry.
 */
public class CachingSolarForecastAdapter implements SolarForecastPort {

    private final SolarForecastPort delegate;
    private final Cache<ForecastCacheKey, List<SolarIrradianceSlot>> cache;

    public CachingSolarForecastAdapter(SolarForecastPort delegate, Duration ttl) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        Objects.requireNonNull(ttl, "ttl must not be null");
        this.cache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(200)
                .build();
    }

    @Override
    public Either<DomainError, List<SolarIrradianceSlot>> fetchDailyIrradiance(
            GeoLocation location,
            PvInstallation pvInstallation,
            LocalDate date
    ) {
        ForecastCacheKey key = new ForecastCacheKey(
                location,
                pvInstallation.tiltDegrees(),
                pvInstallation.azimuthDegrees(),
                date
        );
        List<SolarIrradianceSlot> cached = cache.getIfPresent(key);
        if (cached != null) {
            return Either.right(cached);
        }
        Either<DomainError, List<SolarIrradianceSlot>> result =
                delegate.fetchDailyIrradiance(location, pvInstallation, date);
        if (result.isRight()) {
            cache.put(key, List.copyOf(result.get()));
        }
        return result;
    }

    private record ForecastCacheKey(
            GeoLocation location,
            int tiltDegrees,
            int azimuthDegrees,
            LocalDate date
    ) {
    }
}
