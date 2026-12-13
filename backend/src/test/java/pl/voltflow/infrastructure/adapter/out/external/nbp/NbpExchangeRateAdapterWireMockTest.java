package pl.voltflow.infrastructure.adapter.out.external.nbp;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.vavr.control.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.infrastructure.adapter.out.external.common.ExternalApisProperties;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;

import java.time.Duration;
import java.time.LocalDate;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

class NbpExchangeRateAdapterWireMockTest {

    private WireMockServer wireMock;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        wireMock.start();
    }

    @AfterEach
    void tearDown() {
        if (wireMock != null) {
            wireMock.stop();
        }
    }

    @Test
    void fetchesEurToPlnRateFromXmlOnWorkingDay() {
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-15/"))
                .withQueryParam("format", equalTo("xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/xml")
                        .withBody(nbpXml("2026-06-15", "4.3125"))));

        NbpExchangeRateAdapter adapter = createAdapter(3, 5, 5);
        Either<DomainError, ExchangeRate> result = adapter.fetchEurToPlnRate(LocalDate.of(2026, 6, 15));

        assertThat(result.isRight()).isTrue();
        ExchangeRate rate = result.get();
        assertThat(rate.from()).isEqualTo(Currency.EUR);
        assertThat(rate.to()).isEqualTo(Currency.PLN);
        assertThat(rate.rate()).isEqualByComparingTo("4.3125");
        assertThat(rate.effectiveDate()).isEqualTo(LocalDate.of(2026, 6, 15));
    }

    @Test
    void fallsBackToLastAvailableRateWhenWeekendReturns404() {
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-14/"))
                .withQueryParam("format", equalTo("xml"))
                .willReturn(aResponse().withStatus(404).withBody("404 NotFound - Brak danych")));

        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/last/1/"))
                .withQueryParam("format", equalTo("xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/xml")
                        .withBody(nbpXml("2026-06-12", "4.2890"))));

        NbpExchangeRateAdapter adapter = createAdapter(3, 5, 5);
        Either<DomainError, ExchangeRate> result = adapter.fetchEurToPlnRate(LocalDate.of(2026, 6, 14));

        assertThat(result.isRight()).isTrue();
        ExchangeRate rate = result.get();
        assertThat(rate.rate()).isEqualByComparingTo("4.2890");
        assertThat(rate.effectiveDate()).isEqualTo(LocalDate.of(2026, 6, 12));

        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-14/")));
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/api/exchangerates/rates/a/eur/last/1/")));
    }

    @Test
    void retriesTransient500AndRecoversOnThirdAttempt() {
        String scenario = "nbp-retry";
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-16/"))
                .inScenario(scenario)
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("SECOND_ATTEMPT"));
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-16/"))
                .inScenario(scenario)
                .whenScenarioStateIs("SECOND_ATTEMPT")
                .willReturn(aResponse().withStatus(503))
                .willSetStateTo("THIRD_ATTEMPT"));
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-16/"))
                .inScenario(scenario)
                .whenScenarioStateIs("THIRD_ATTEMPT")
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/xml")
                        .withBody(nbpXml("2026-06-16", "4.3010"))));

        NbpExchangeRateAdapter adapter = createAdapter(3, 10, 5);
        Either<DomainError, ExchangeRate> result = adapter.fetchEurToPlnRate(LocalDate.of(2026, 6, 16));

        assertThat(result.isRight()).isTrue();
        assertThat(result.get().rate()).isEqualByComparingTo("4.3010");
        wireMock.verify(3, getRequestedFor(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-16/")));
    }

    @Test
    void rejectsMalformedXmlAndXxeDoctypeWithExternalDataError() {
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-17/"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/xml")
                        .withBody("<ExchangeRatesSeries><Broken")));

        String xxePayload = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <ExchangeRatesSeries><Rates><Rate><EffectiveDate>2026-06-18</EffectiveDate><Mid>&xxe;</Mid></Rate></Rates></ExchangeRatesSeries>
                """;
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-18/"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/xml")
                        .withBody(xxePayload)));

        NbpExchangeRateAdapter adapter = createAdapter(3, 5, 5);

        Either<DomainError, ExchangeRate> malformed = adapter.fetchEurToPlnRate(LocalDate.of(2026, 6, 17));
        Either<DomainError, ExchangeRate> xxe = adapter.fetchEurToPlnRate(LocalDate.of(2026, 6, 18));

        assertThat(malformed.isLeft()).isTrue();
        assertThat(malformed.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        assertThat(((DomainError.ExternalDataError) malformed.getLeft()).source()).isEqualTo("NBP");

        assertThat(xxe.isLeft()).isTrue();
        assertThat(xxe.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
    }

    @Test
    void opensCircuitBreakerAfterRepeatedServerErrorsAndFailsFast() {
        wireMock.stubFor(get(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-19/"))
                .willReturn(aResponse().withStatus(500).withBody("Internal error")));

        NbpExchangeRateAdapter adapter = createAdapter(1, 4, 3);
        LocalDate date = LocalDate.of(2026, 6, 19);

        for (int i = 0; i < 3; i++) {
            Either<DomainError, ExchangeRate> failed = adapter.fetchEurToPlnRate(date);
            assertThat(failed.isLeft()).isTrue();
        }
        wireMock.verify(3, getRequestedFor(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-19/")));

        // 4th call must be rejected by open circuit breaker without hitting WireMock
        Either<DomainError, ExchangeRate> shortCircuited = adapter.fetchEurToPlnRate(date);
        assertThat(shortCircuited.isLeft()).isTrue();
        assertThat(shortCircuited.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        assertThat(shortCircuited.getLeft().message()).contains("OPEN");
        wireMock.verify(3, getRequestedFor(urlPathEqualTo("/api/exchangerates/rates/a/eur/2026-06-19/")));
    }

    @Test
    void rejectsNullDateWithValidationError() {
        NbpExchangeRateAdapter adapter = createAdapter(3, 5, 5);
        Either<DomainError, ExchangeRate> result = adapter.fetchEurToPlnRate(null);

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    private NbpExchangeRateAdapter createAdapter(int maxAttempts, int slidingWindow, int minCalls) {
        ExternalApisProperties props = new ExternalApisProperties(
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                new ExternalApisProperties.Endpoint(wireMock.baseUrl()),
                new ExternalApisProperties.Endpoint(wireMock.baseUrl()),
                new ExternalApisProperties.Endpoint(wireMock.baseUrl()),
                new ExternalApisProperties.Resilience(
                        new ExternalApisProperties.RetrySettings(maxAttempts, Duration.ZERO),
                        new ExternalApisProperties.CircuitBreakerSettings(
                                slidingWindow,
                                minCalls,
                                50.0f,
                                Duration.ofSeconds(30)
                        )
                )
        );
        RestClient client = RestClient.builder().baseUrl(wireMock.baseUrl()).build();
        return new NbpExchangeRateAdapter(client, ResilientCallExecutor.fromProperties(props), new NbpXmlParser());
    }

    private static String nbpXml(String effectiveDate, String mid) {
        return """
                <?xml version="1.0" encoding="utf-8"?>
                <ExchangeRatesSeries xmlns:xsd="http://www.w3.org/2001/XMLSchema" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
                  <Table>A</Table>
                  <Currency>euro</Currency>
                  <Code>EUR</Code>
                  <Rates>
                    <Rate>
                      <No>114/A/NBP/2026</No>
                      <EffectiveDate>%s</EffectiveDate>
                      <Mid>%s</Mid>
                    </Rate>
                  </Rates>
                </ExchangeRatesSeries>
                """.formatted(effectiveDate, mid);
    }
}
