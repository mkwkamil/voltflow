package pl.voltflow.infrastructure.adapter.out.external.common;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import pl.voltflow.domain.model.common.DomainError;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ResilientCallExecutorTest {

    @Test
    void returnsRightOnImmediateSuccess() {
        ResilientCallExecutor executor = executorWith(3, 10, 5, 50.0f);
        AtomicInteger attempts = new AtomicInteger();

        Either<DomainError, String> result = executor.execute("nbp", "NBP", () -> {
            attempts.incrementAndGet();
            return "ok";
        });

        assertThat(result.isRight()).isTrue();
        assertThat(result.get()).isEqualTo("ok");
        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    void retriesTransientServerAndNetworkFailuresUntilSuccess() {
        ResilientCallExecutor executor = executorWith(3, 10, 5, 50.0f);
        AtomicInteger attempts = new AtomicInteger();

        Either<DomainError, String> result = executor.execute("pse", "PSE", () -> {
            int attempt = attempts.incrementAndGet();
            if (attempt == 1) {
                throw new ResourceAccessException("Connection timed out");
            }
            if (attempt == 2) {
                throw new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE, "PSE unavailable");
            }
            return "recovered";
        });

        assertThat(result.isRight()).isTrue();
        assertThat(result.get()).isEqualTo("recovered");
        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    void mapsExhaustedRetriesToExternalDataError() {
        ResilientCallExecutor executor = executorWith(3, 10, 5, 50.0f);
        AtomicInteger attempts = new AtomicInteger();

        Either<DomainError, String> result = executor.execute("open-meteo", "OPEN_METEO", () -> {
            attempts.incrementAndGet();
            throw new HttpServerErrorException(HttpStatus.BAD_GATEWAY, "Upstream 502");
        });

        assertThat(result.isLeft()).isTrue();
        assertThat(attempts.get()).isEqualTo(3);
        assertThat(result.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        DomainError.ExternalDataError error = (DomainError.ExternalDataError) result.getLeft();
        assertThat(error.source()).isEqualTo("OPEN_METEO");
    }

    @Test
    void doesNotRetryClient4xxAndDoesNotTripCircuitBreaker() {
        ExternalApisProperties.CircuitBreakerSettings cbSettings =
                new ExternalApisProperties.CircuitBreakerSettings(4, 2, 50.0f, Duration.ofSeconds(30));
        CircuitBreakerRegistry cbRegistry = ResilientCallExecutor.createCircuitBreakerRegistry(cbSettings);
        RetryRegistry retryRegistry = ResilientCallExecutor.createRetryRegistry(
                new ExternalApisProperties.RetrySettings(3, Duration.ZERO));
        ResilientCallExecutor executor = new ResilientCallExecutor(cbRegistry, retryRegistry);

        AtomicInteger attempts = new AtomicInteger();
        for (int i = 0; i < 5; i++) {
            Either<DomainError, String> result = executor.execute("nbp", "NBP", () -> {
                attempts.incrementAndGet();
                throw new HttpClientErrorException(HttpStatus.NOT_FOUND, "No table for weekend");
            });
            assertThat(result.isLeft()).isTrue();
            assertThat(result.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        }

        // 5 calls, 0 retries -> exactly 5 attempts, and circuit remains CLOSED
        assertThat(attempts.get()).isEqualTo(5);
        assertThat(cbRegistry.circuitBreaker("nbp").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void opensCircuitBreakerAfterFailureThresholdAndFailsFastWithoutInvokingSupplier() {
        ExternalApisProperties.CircuitBreakerSettings cbSettings =
                new ExternalApisProperties.CircuitBreakerSettings(4, 3, 50.0f, Duration.ofSeconds(30));
        CircuitBreakerRegistry cbRegistry = ResilientCallExecutor.createCircuitBreakerRegistry(cbSettings);
        RetryRegistry retryRegistry = ResilientCallExecutor.createRetryRegistry(
                new ExternalApisProperties.RetrySettings(1, Duration.ZERO));
        ResilientCallExecutor executor = new ResilientCallExecutor(cbRegistry, retryRegistry);

        AtomicInteger attempts = new AtomicInteger();
        for (int i = 0; i < 3; i++) {
            Either<DomainError, String> failed = executor.execute("pse", "PSE", () -> {
                attempts.incrementAndGet();
                throw new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR, "PSE 500");
            });
            assertThat(failed.isLeft()).isTrue();
        }

        assertThat(attempts.get()).isEqualTo(3);
        assertThat(cbRegistry.circuitBreaker("pse").getState()).isEqualTo(CircuitBreaker.State.OPEN);

        // Next call must fail fast without calling the supplier
        Either<DomainError, String> shortCircuited = executor.execute("pse", "PSE", () -> {
            attempts.incrementAndGet();
            return "should-not-run";
        });

        assertThat(shortCircuited.isLeft()).isTrue();
        assertThat(attempts.get()).isEqualTo(3);
        assertThat(shortCircuited.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        assertThat(shortCircuited.getLeft().message()).contains("OPEN");

        // Independent instance ("nbp") must remain unaffected
        Either<DomainError, String> nbpResult = executor.execute("nbp", "NBP", () -> "nbp-ok");
        assertThat(nbpResult.isRight()).isTrue();
        assertThat(nbpResult.get()).isEqualTo("nbp-ok");
    }

    @Test
    void defaultsProvideValidNonNullProperties() {
        ExternalApisProperties props = ExternalApisProperties.defaults();

        assertThat(props.pse().baseUrl()).isEqualTo("https://api.raporty.pse.pl");
        assertThat(props.openMeteo().baseUrl()).isEqualTo("https://api.open-meteo.com");
        assertThat(props.nbp().baseUrl()).isEqualTo("https://api.nbp.pl");
        assertThat(props.connectTimeout()).isEqualTo(Duration.ofSeconds(3));
        assertThat(props.readTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(props.resilience().retry().maxAttempts()).isEqualTo(3);
        assertThat(props.resilience().circuitBreaker().slidingWindowSize()).isEqualTo(10);
    }

    private static ResilientCallExecutor executorWith(
            int maxAttempts,
            int slidingWindowSize,
            int minimumNumberOfCalls,
            float failureRateThreshold
    ) {
        ExternalApisProperties props = new ExternalApisProperties(
                Duration.ofSeconds(1),
                Duration.ofSeconds(1),
                new ExternalApisProperties.Endpoint("http://localhost"),
                new ExternalApisProperties.Endpoint("http://localhost"),
                new ExternalApisProperties.Endpoint("http://localhost"),
                new ExternalApisProperties.Resilience(
                        new ExternalApisProperties.RetrySettings(maxAttempts, Duration.ZERO),
                        new ExternalApisProperties.CircuitBreakerSettings(
                                slidingWindowSize,
                                minimumNumberOfCalls,
                                failureRateThreshold,
                                Duration.ofSeconds(10)
                        )
                )
        );
        return ResilientCallExecutor.fromProperties(props);
    }
}
