package pl.voltflow.infrastructure.adapter.out.external.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * External API base URLs, HTTP timeouts, and Resilience4j settings bound from {@code voltflow.external.*}.
 */
@ConfigurationProperties(prefix = "voltflow.external")
public record ExternalApisProperties(
        Duration connectTimeout,
        Duration readTimeout,
        Endpoint pse,
        Endpoint openMeteo,
        Endpoint nbp,
        Resilience resilience
) {

    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(3);
    public static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(5);
    public static final String DEFAULT_PSE_BASE_URL = "https://api.raporty.pse.pl";
    public static final String DEFAULT_OPEN_METEO_BASE_URL = "https://api.open-meteo.com";
    public static final String DEFAULT_NBP_BASE_URL = "https://api.nbp.pl";

    public ExternalApisProperties {
        connectTimeout = connectTimeout != null ? connectTimeout : DEFAULT_CONNECT_TIMEOUT;
        readTimeout = readTimeout != null ? readTimeout : DEFAULT_READ_TIMEOUT;
        pse = pse != null && pse.baseUrl() != null && !pse.baseUrl().isBlank()
                ? pse : new Endpoint(DEFAULT_PSE_BASE_URL);
        openMeteo = openMeteo != null && openMeteo.baseUrl() != null && !openMeteo.baseUrl().isBlank()
                ? openMeteo : new Endpoint(DEFAULT_OPEN_METEO_BASE_URL);
        nbp = nbp != null && nbp.baseUrl() != null && !nbp.baseUrl().isBlank()
                ? nbp : new Endpoint(DEFAULT_NBP_BASE_URL);
        resilience = resilience != null ? resilience : Resilience.defaults();
    }

    public static ExternalApisProperties defaults() {
        return new ExternalApisProperties(
                DEFAULT_CONNECT_TIMEOUT,
                DEFAULT_READ_TIMEOUT,
                new Endpoint(DEFAULT_PSE_BASE_URL),
                new Endpoint(DEFAULT_OPEN_METEO_BASE_URL),
                new Endpoint(DEFAULT_NBP_BASE_URL),
                Resilience.defaults()
        );
    }

    public record Endpoint(String baseUrl) {
    }

    public record Resilience(
            RetrySettings retry,
            CircuitBreakerSettings circuitBreaker
    ) {
        public Resilience {
            retry = retry != null ? retry : RetrySettings.defaults();
            circuitBreaker = circuitBreaker != null ? circuitBreaker : CircuitBreakerSettings.defaults();
        }

        public static Resilience defaults() {
            return new Resilience(RetrySettings.defaults(), CircuitBreakerSettings.defaults());
        }
    }

    public record RetrySettings(
            int maxAttempts,
            Duration waitDuration
    ) {
        public static final int DEFAULT_MAX_ATTEMPTS = 3;
        public static final Duration DEFAULT_WAIT_DURATION = Duration.ofMillis(200);

        public RetrySettings {
            if (maxAttempts <= 0) {
                maxAttempts = DEFAULT_MAX_ATTEMPTS;
            }
            if (waitDuration == null || waitDuration.isNegative()) {
                waitDuration = DEFAULT_WAIT_DURATION;
            }
        }

        public static RetrySettings defaults() {
            return new RetrySettings(DEFAULT_MAX_ATTEMPTS, DEFAULT_WAIT_DURATION);
        }
    }

    public record CircuitBreakerSettings(
            int slidingWindowSize,
            int minimumNumberOfCalls,
            float failureRateThreshold,
            Duration waitDurationInOpenState
    ) {
        public static final int DEFAULT_SLIDING_WINDOW_SIZE = 10;
        public static final int DEFAULT_MINIMUM_NUMBER_OF_CALLS = 5;
        public static final float DEFAULT_FAILURE_RATE_THRESHOLD = 50.0f;
        public static final Duration DEFAULT_WAIT_DURATION_IN_OPEN_STATE = Duration.ofSeconds(10);

        public CircuitBreakerSettings {
            if (slidingWindowSize <= 0) {
                slidingWindowSize = DEFAULT_SLIDING_WINDOW_SIZE;
            }
            if (minimumNumberOfCalls <= 0) {
                minimumNumberOfCalls = DEFAULT_MINIMUM_NUMBER_OF_CALLS;
            }
            if (failureRateThreshold <= 0.0f || failureRateThreshold > 100.0f) {
                failureRateThreshold = DEFAULT_FAILURE_RATE_THRESHOLD;
            }
            if (waitDurationInOpenState == null || waitDurationInOpenState.isNegative()) {
                waitDurationInOpenState = DEFAULT_WAIT_DURATION_IN_OPEN_STATE;
            }
        }

        public static CircuitBreakerSettings defaults() {
            return new CircuitBreakerSettings(
                    DEFAULT_SLIDING_WINDOW_SIZE,
                    DEFAULT_MINIMUM_NUMBER_OF_CALLS,
                    DEFAULT_FAILURE_RATE_THRESHOLD,
                    DEFAULT_WAIT_DURATION_IN_OPEN_STATE
            );
        }
    }
}
