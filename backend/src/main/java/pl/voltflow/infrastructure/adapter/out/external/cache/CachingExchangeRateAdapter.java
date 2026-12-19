package pl.voltflow.infrastructure.adapter.out.external.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.port.out.ExchangeRatePort;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Objects;

/**
 * In-memory Caffeine caching decorator for {@link ExchangeRatePort}.
 * Caches only successful responses; errors are never cached so subsequent calls can retry.
 */
public class CachingExchangeRateAdapter implements ExchangeRatePort {

    private final ExchangeRatePort delegate;
    private final Cache<LocalDate, ExchangeRate> cache;

    public CachingExchangeRateAdapter(ExchangeRatePort delegate, Duration ttl) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        Objects.requireNonNull(ttl, "ttl must not be null");
        this.cache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(100)
                .build();
    }

    @Override
    public Either<DomainError, ExchangeRate> fetchEurToPlnRate(LocalDate date) {
        ExchangeRate cached = cache.getIfPresent(date);
        if (cached != null) {
            return Either.right(cached);
        }
        Either<DomainError, ExchangeRate> result = delegate.fetchEurToPlnRate(date);
        if (result.isRight()) {
            cache.put(date, result.get());
        }
        return result;
    }
}
