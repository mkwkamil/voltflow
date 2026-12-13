package pl.voltflow.infrastructure.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.infrastructure.adapter.out.external.common.ExternalApisProperties;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;
import pl.voltflow.infrastructure.adapter.out.external.nbp.NbpExchangeRateAdapter;
import pl.voltflow.infrastructure.adapter.out.external.nbp.NbpXmlParser;
import pl.voltflow.infrastructure.adapter.out.external.openmeteo.OpenMeteoSolarForecastAdapter;
import pl.voltflow.infrastructure.adapter.out.external.pse.PseEnergyMarketAdapter;

import java.net.http.HttpClient;

/**
 * Wires external API adapters (PSE, Open-Meteo, NBP) and Resilience4j registries as Spring beans.
 */
@Configuration
@EnableConfigurationProperties(ExternalApisProperties.class)
public class ExternalApisConfig {

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry(ExternalApisProperties properties) {
        return ResilientCallExecutor.createCircuitBreakerRegistry(properties.resilience().circuitBreaker());
    }

    @Bean
    public RetryRegistry retryRegistry(ExternalApisProperties properties) {
        return ResilientCallExecutor.createRetryRegistry(properties.resilience().retry());
    }

    @Bean
    public ResilientCallExecutor resilientCallExecutor(
            CircuitBreakerRegistry circuitBreakerRegistry,
            RetryRegistry retryRegistry
    ) {
        return new ResilientCallExecutor(circuitBreakerRegistry, retryRegistry);
    }

    @Bean
    public ExchangeRatePort exchangeRatePort(
            ExternalApisProperties properties,
            ResilientCallExecutor callExecutor
    ) {
        RestClient restClient = buildRestClient(properties.nbp().baseUrl(), properties);
        return new NbpExchangeRateAdapter(restClient, callExecutor, new NbpXmlParser());
    }

    @Bean
    public SolarForecastPort solarForecastPort(
            ExternalApisProperties properties,
            ResilientCallExecutor callExecutor
    ) {
        RestClient restClient = buildRestClient(properties.openMeteo().baseUrl(), properties);
        return new OpenMeteoSolarForecastAdapter(restClient, callExecutor);
    }

    @Bean
    public EnergyMarketPort energyMarketPort(
            ExternalApisProperties properties,
            ResilientCallExecutor callExecutor
    ) {
        RestClient restClient = buildRestClient(properties.pse().baseUrl(), properties);
        return new PseEnergyMarketAdapter(restClient, callExecutor);
    }

    private static RestClient buildRestClient(String baseUrl, ExternalApisProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
