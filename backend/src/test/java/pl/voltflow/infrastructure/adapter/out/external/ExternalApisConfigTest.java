package pl.voltflow.infrastructure.adapter.out.external;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.infrastructure.adapter.out.external.common.ExternalApisProperties;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;
import pl.voltflow.infrastructure.config.ExternalApisConfig;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalApisConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ExternalApisConfig.class)
            .withPropertyValues(
                    "voltflow.external.connect-timeout=2s",
                    "voltflow.external.read-timeout=4s",
                    "voltflow.external.pse.base-url=http://localhost:18081",
                    "voltflow.external.open-meteo.base-url=http://localhost:18082",
                    "voltflow.external.nbp.base-url=http://localhost:18083",
                    "voltflow.external.resilience.retry.max-attempts=4",
                    "voltflow.external.resilience.retry.wait-duration=50ms",
                    "voltflow.external.resilience.circuit-breaker.sliding-window-size=8",
                    "voltflow.external.resilience.circuit-breaker.minimum-number-of-calls=4",
                    "voltflow.external.resilience.circuit-breaker.failure-rate-threshold=60",
                    "voltflow.external.resilience.circuit-breaker.wait-duration-in-open-state=15s"
            );

    @Test
    void bindsExternalApiPropertiesAndRegistersAllPortBeans() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ExternalApisProperties.class);
            assertThat(context).hasSingleBean(CircuitBreakerRegistry.class);
            assertThat(context).hasSingleBean(RetryRegistry.class);
            assertThat(context).hasSingleBean(ResilientCallExecutor.class);
            assertThat(context).hasSingleBean(ExchangeRatePort.class);
            assertThat(context).hasSingleBean(SolarForecastPort.class);
            assertThat(context).hasSingleBean(EnergyMarketPort.class);

            ExternalApisProperties props = context.getBean(ExternalApisProperties.class);
            assertThat(props.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
            assertThat(props.readTimeout()).isEqualTo(Duration.ofSeconds(4));
            assertThat(props.pse().baseUrl()).isEqualTo("http://localhost:18081");
            assertThat(props.openMeteo().baseUrl()).isEqualTo("http://localhost:18082");
            assertThat(props.nbp().baseUrl()).isEqualTo("http://localhost:18083");
            assertThat(props.resilience().retry().maxAttempts()).isEqualTo(4);
            assertThat(props.resilience().circuitBreaker().slidingWindowSize()).isEqualTo(8);
        });
    }
}
