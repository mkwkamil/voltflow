package pl.voltflow.infrastructure.adapter.out.external.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.port.out.EnergyMarketPort;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * In-memory Caffeine caching decorator for {@link EnergyMarketPort}.
 * Caches only successful responses; errors are never cached so subsequent calls can retry.
 */
public class CachingEnergyMarketAdapter implements EnergyMarketPort {

    private final EnergyMarketPort delegate;
    private final Cache<LocalDate, List<EnergyPriceSlot>> cache;

    public CachingEnergyMarketAdapter(EnergyMarketPort delegate, Duration ttl) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        Objects.requireNonNull(ttl, "ttl must not be null");
        this.cache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(100)
                .build();
    }

    @Override
    public Either<DomainError, List<EnergyPriceSlot>> fetchDailyPrices(LocalDate date) {
        List<EnergyPriceSlot> cached = cache.getIfPresent(date);
        if (cached != null) {
            return Either.right(cached);
        }
        Either<DomainError, List<EnergyPriceSlot>> result = delegate.fetchDailyPrices(date);
        if (result.isRight()) {
            cache.put(date, List.copyOf(result.get()));
        }
        return result;
    }
}
