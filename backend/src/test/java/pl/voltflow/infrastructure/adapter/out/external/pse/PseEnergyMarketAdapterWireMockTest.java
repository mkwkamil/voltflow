package pl.voltflow.infrastructure.adapter.out.external.pse;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.vavr.control.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.infrastructure.adapter.out.external.common.ExternalApisProperties;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

class PseEnergyMarketAdapterWireMockTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private static final String FILTER = "business_date eq '2026-06-15'";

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
    void fetches96RceSlotsWithNegativePricesAndMapsHourlyCompassStatuses() {
        String rceBody = rceJson(96, i -> i >= 48 && i <= 51 ? "-120.50" : "450.25");
        String compassBody = compassJson(24, hour -> switch (hour) {
            case 12 -> 0; // slots 48..51 -> RECOMMENDED_USE
            case 18 -> 2; // slots 72..75 -> SAVING_RECOMMENDED
            case 19 -> 3; // slots 76..79 -> SAVING_REQUIRED
            default -> 1; // NORMAL
        });

        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .withQueryParam("$filter", equalTo(FILTER))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(rceBody)));

        wireMock.stubFor(get(urlPathEqualTo("/api/pdgsz"))
                .withQueryParam("$filter", equalTo(FILTER))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(compassBody)));

        PseEnergyMarketAdapter adapter = createAdapter(3, 10, 5);
        Either<DomainError, List<EnergyPriceSlot>> result = adapter.fetchDailyPrices(DATE);

        assertThat(result.isRight()).isTrue();
        List<EnergyPriceSlot> slots = result.get();
        assertThat(slots).hasSize(TimeSlot.SLOTS_PER_DAY);

        assertThat(slots.get(0).rcePlnPerMwh()).isEqualByComparingTo("450.25");
        assertThat(slots.get(0).gridLoadStatus()).isEqualTo(GridLoadStatus.NORMAL);

        assertThat(slots.get(48).rcePlnPerMwh()).isEqualByComparingTo("-120.50");
        assertThat(slots.get(48).gridLoadStatus()).isEqualTo(GridLoadStatus.RECOMMENDED_USE);
        assertThat(slots.get(51).gridLoadStatus()).isEqualTo(GridLoadStatus.RECOMMENDED_USE);

        assertThat(slots.get(72).gridLoadStatus()).isEqualTo(GridLoadStatus.SAVING_RECOMMENDED);
        assertThat(slots.get(76).gridLoadStatus()).isEqualTo(GridLoadStatus.SAVING_REQUIRED);
        assertThat(slots.get(79).gridLoadStatus()).isEqualTo(GridLoadStatus.SAVING_REQUIRED);
    }

    @Test
    void fallsBackToNormalGridStatusWhenCompassFailsOrIsEmpty() {
        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(rceJson(96, i -> "300.00"))));

        wireMock.stubFor(get(urlPathEqualTo("/api/pdgsz"))
                .willReturn(aResponse().withStatus(500)));

        PseEnergyMarketAdapter adapter = createAdapter(1, 10, 5);
        Either<DomainError, List<EnergyPriceSlot>> resultOn500 = adapter.fetchDailyPrices(DATE);

        assertThat(resultOn500.isRight()).isTrue();
        assertThat(resultOn500.get()).hasSize(96)
                .allSatisfy(slot -> assertThat(slot.gridLoadStatus()).isEqualTo(GridLoadStatus.NORMAL));

        // Now test empty compass response {"value": []}
        wireMock.stubFor(get(urlPathEqualTo("/api/pdgsz"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"value\": []}")));

        Either<DomainError, List<EnergyPriceSlot>> resultOnEmpty = adapter.fetchDailyPrices(DATE);
        assertThat(resultOnEmpty.isRight()).isTrue();
        assertThat(resultOnEmpty.get()).hasSize(96)
                .allSatisfy(slot -> assertThat(slot.gridLoadStatus()).isEqualTo(GridLoadStatus.NORMAL));
    }

    @Test
    void normalizesSpring92AndAutumn100DstDaysToExactly96Slots() {
        wireMock.stubFor(get(urlPathEqualTo("/api/pdgsz"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"value\": []}")));

        PseEnergyMarketAdapter adapter = createAdapter(1, 10, 5);

        // Spring DST (92 slots)
        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(rceJson(92, i -> String.valueOf(200 + i)))));

        Either<DomainError, List<EnergyPriceSlot>> springResult = adapter.fetchDailyPrices(DATE);
        assertThat(springResult.isRight()).isTrue();
        assertThat(springResult.get()).hasSize(96);
        assertThat(springResult.get().getFirst().slot().index()).isZero();
        assertThat(springResult.get().getLast().slot().index()).isEqualTo(95);

        // Autumn DST (100 slots)
        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(rceJson(100, i -> String.valueOf(300 + i)))));

        Either<DomainError, List<EnergyPriceSlot>> autumnResult = adapter.fetchDailyPrices(DATE);
        assertThat(autumnResult.isRight()).isTrue();
        assertThat(autumnResult.get()).hasSize(96);
        assertThat(autumnResult.get().getLast().slot().index()).isEqualTo(95);
    }

    @Test
    void retriesOnTransient500AndOpensCircuitBreakerOnPersistentFailure() {
        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .inScenario("pse-retry")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("RECOVERED"));
        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .inScenario("pse-retry")
                .whenScenarioStateIs("RECOVERED")
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(rceJson(96, i -> "250.00"))));
        wireMock.stubFor(get(urlPathEqualTo("/api/pdgsz"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"value\": []}")));

        PseEnergyMarketAdapter retryAdapter = createAdapter(3, 10, 5);
        Either<DomainError, List<EnergyPriceSlot>> recovered = retryAdapter.fetchDailyPrices(DATE);
        assertThat(recovered.isRight()).isTrue();
        wireMock.verify(2, getRequestedFor(urlPathEqualTo("/api/rce-pln")));

        // Now test CircuitBreaker tripping on persistent 500
        wireMock.resetAll();
        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .willReturn(aResponse().withStatus(500)));

        PseEnergyMarketAdapter cbAdapter = createAdapter(1, 4, 3);
        for (int i = 0; i < 3; i++) {
            Either<DomainError, List<EnergyPriceSlot>> failed = cbAdapter.fetchDailyPrices(DATE);
            assertThat(failed.isLeft()).isTrue();
            assertThat(failed.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        }
        wireMock.verify(3, getRequestedFor(urlPathEqualTo("/api/rce-pln")));

        Either<DomainError, List<EnergyPriceSlot>> openCircuit = cbAdapter.fetchDailyPrices(DATE);
        assertThat(openCircuit.isLeft()).isTrue();
        assertThat(openCircuit.getLeft().message()).contains("OPEN");
        wireMock.verify(3, getRequestedFor(urlPathEqualTo("/api/rce-pln")));
    }

    @Test
    void rejectsNullDateAndIncompleteRcePayload() {
        PseEnergyMarketAdapter adapter = createAdapter(1, 10, 5);
        assertThat(adapter.fetchDailyPrices(null).getLeft()).isInstanceOf(DomainError.ValidationError.class);

        wireMock.stubFor(get(urlPathEqualTo("/api/rce-pln"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(rceJson(20, i -> "100.00"))));

        Either<DomainError, List<EnergyPriceSlot>> incomplete = adapter.fetchDailyPrices(DATE);
        assertThat(incomplete.isLeft()).isTrue();
        assertThat(incomplete.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        assertThat(((DomainError.ExternalDataError) incomplete.getLeft()).source()).isEqualTo("PSE");
    }

    private PseEnergyMarketAdapter createAdapter(int maxAttempts, int slidingWindow, int minCalls) {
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
        return new PseEnergyMarketAdapter(client, ResilientCallExecutor.fromProperties(props));
    }

    private static String rceJson(int count, IntFunction<String> priceProvider) {
        String items = IntStream.range(0, count)
                .mapToObj(i -> """
                        {"dtime":"2026-06-15 %02d:%02d:00","rce_pln":%s,"business_date":"2026-06-15"}"""
                        .formatted((i * 15) / 60, (i * 15) % 60, priceProvider.apply(i)))
                .collect(Collectors.joining(","));
        return "{\"value\":[" + items + "]}";
    }

    private static String compassJson(int hours, IntFunction<Integer> statusCodeProvider) {
        String items = IntStream.range(0, hours)
                .mapToObj(h -> """
                        {"dtime":"2026-06-15 %02d:00:00","usage_fcst":%d,"business_date":"2026-06-15"}"""
                        .formatted(h, statusCodeProvider.apply(h)))
                .collect(Collectors.joining(","));
        return "{\"value\":[" + items + "]}";
    }
}
