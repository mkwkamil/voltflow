package pl.voltflow.infrastructure.adapter.out.external.common;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.vavr.control.Either;
import io.vavr.control.Try;
import org.springframework.web.client.HttpClientErrorException;
import pl.voltflow.domain.model.common.DomainError;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Executes external HTTP calls wrapped programmatically in Resilience4j {@link CircuitBreaker}
 * and {@link Retry}, converting failures into {@code Either.left(DomainError.ExternalDataError)}.
 *
 * <p>Decoration order: {@code Retry -> CircuitBreaker -> supplier}. Transient failures (network errors,
 * timeouts, HTTP 5xx) are retried and recorded by the circuit breaker. HTTP 4xx client errors
 * ({@link HttpClientErrorException}) are neither retried nor counted as circuit-breaker failures,
 * and an open circuit ({@link CallNotPermittedException}) fails fast without retries.
 */
public final class ResilientCallExecutor {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;

    public ResilientCallExecutor(
            CircuitBreakerRegistry circuitBreakerRegistry,
            RetryRegistry retryRegistry
    ) {
        this.circuitBreakerRegistry = Objects.requireNonNull(
                circuitBreakerRegistry, "circuitBreakerRegistry must not be null");
        this.retryRegistry = Objects.requireNonNull(retryRegistry, "retryRegistry must not be null");
    }

    public static ResilientCallExecutor fromProperties(ExternalApisProperties properties) {
        Objects.requireNonNull(properties, "properties must not be null");
        return new ResilientCallExecutor(
                createCircuitBreakerRegistry(properties.resilience().circuitBreaker()),
                createRetryRegistry(properties.resilience().retry())
        );
    }

    public static CircuitBreakerRegistry createCircuitBreakerRegistry(
            ExternalApisProperties.CircuitBreakerSettings settings
    ) {
        Objects.requireNonNull(settings, "circuitBreaker settings must not be null");
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(settings.slidingWindowSize())
                .minimumNumberOfCalls(settings.minimumNumberOfCalls())
                .failureRateThreshold(settings.failureRateThreshold())
                .waitDurationInOpenState(settings.waitDurationInOpenState())
                .recordException(ResilientCallExecutor::isTransientFailure)
                .build();
        return CircuitBreakerRegistry.of(config);
    }

    public static RetryRegistry createRetryRegistry(ExternalApisProperties.RetrySettings settings) {
        Objects.requireNonNull(settings, "retry settings must not be null");
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(settings.maxAttempts())
                .waitDuration(settings.waitDuration())
                .retryOnException(ResilientCallExecutor::isRetryable)
                .build();
        return RetryRegistry.of(config);
    }

    public <T> Either<DomainError, T> execute(String instanceName, String source, Supplier<T> call) {
        Objects.requireNonNull(instanceName, "instanceName must not be null");
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(call, "call must not be null");

        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(instanceName);
        Retry retry = retryRegistry.retry(instanceName);

        Supplier<T> decorated = Retry.decorateSupplier(
                retry,
                CircuitBreaker.decorateSupplier(circuitBreaker, call)
        );

        return Try.ofSupplier(decorated)
                .toEither()
                .mapLeft(error -> toExternalDataError(source, error));
    }

    public <T> Either<DomainError, T> executeEither(
            String instanceName,
            String source,
            Supplier<Either<DomainError, T>> call
    ) {
        return execute(instanceName, source, call).flatMap(result -> result);
    }

    private static boolean isTransientFailure(Throwable throwable) {
        return !(throwable instanceof HttpClientErrorException);
    }

    private static boolean isRetryable(Throwable throwable) {
        return !(throwable instanceof HttpClientErrorException)
                && !(throwable instanceof CallNotPermittedException);
    }

    private static DomainError toExternalDataError(String source, Throwable error) {
        if (error instanceof CallNotPermittedException) {
            return new DomainError.ExternalDataError(
                    source,
                    "Circuit breaker is OPEN for %s: %s".formatted(source, error.getMessage())
            );
        }
        String detail = error.getMessage() != null && !error.getMessage().isBlank()
                ? error.getMessage()
                : error.getClass().getSimpleName();
        return new DomainError.ExternalDataError(source, "External API call failed: " + detail);
    }
}
