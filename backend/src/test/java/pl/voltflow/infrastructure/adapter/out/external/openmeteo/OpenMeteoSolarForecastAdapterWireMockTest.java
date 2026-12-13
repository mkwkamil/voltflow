package pl.voltflow.infrastructure.adapter.out.external.openmeteo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.vavr.control.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;
import pl.voltflow.infrastructure.adapter.out.external.common.ExternalApisProperties;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

class OpenMeteoSolarForecastAdapterWireMockTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 21);
    private static final GeoLocation WARSAW = new GeoLocation(new BigDecimal("52.2297"), new BigDecimal("21.0122"));
    private static final PvInstallation SOUTH_ROOF =
            new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180);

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
    void fetches96GlobalTiltedIrradianceSlotsAndVerifiesQueryParameters() {
        String gtiArray = IntStream.range(0, 96)
                .mapToObj(i -> i == 0 ? "-0.05" : (i == 48 ? "850.5" : "0"))
                .collect(Collectors.joining(","));
        String body = """
                {
                  "minutely_15": {
                    "time": %s,
                    "global_tilted_irradiance": [%s],
                    "shortwave_radiation": [%s]
                  }
                }
                """.formatted(timesJson(96), gtiArray, zeros(96));

        wireMock.stubFor(get(urlPathEqualTo("/v1/forecast"))
                .withQueryParam("latitude", equalTo("52.2297"))
                .withQueryParam("longitude", equalTo("21.0122"))
                .withQueryParam("minutely_15", equalTo("global_tilted_irradiance,shortwave_radiation"))
                .withQueryParam("tilt", equalTo("35"))
                .withQueryParam("azimuth", equalTo("0"))
                .withQueryParam("start_date", equalTo("2026-06-21"))
                .withQueryParam("end_date", equalTo("2026-06-21"))
                .withQueryParam("timezone", equalTo("Europe/Warsaw"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));

        OpenMeteoSolarForecastAdapter adapter = createAdapter(3);
        Either<DomainError, List<SolarIrradianceSlot>> result =
                adapter.fetchDailyIrradiance(WARSAW, SOUTH_ROOF, DATE);

        assertThat(result.isRight()).isTrue();
        List<SolarIrradianceSlot> slots = result.get();
        assertThat(slots).hasSize(TimeSlot.SLOTS_PER_DAY);
        // Negative noise (-0.05) clamped to 0
        assertThat(slots.get(0).irradianceWm2()).isEqualByComparingTo("0");
        assertThat(slots.get(0).irradianceType()).isEqualTo(IrradianceType.GLOBAL_TILTED);
        assertThat(slots.get(48).irradianceWm2()).isEqualByComparingTo("850.5000");
        assertThat(slots.get(48).slot()).isEqualTo(new TimeSlot(DATE, 48));
    }

    @Test
    void convertsEastAzimuth90ToMinus90InRequest() {
        PvInstallation eastRoof = new PvInstallation(new BigDecimal("5.0"), new BigDecimal("0.85"), 30, 90);
        String body = """
                {
                  "minutely_15": {
                    "time": %s,
                    "global_tilted_irradiance": [%s]
                  }
                }
                """.formatted(timesJson(96), zeros(96));

        wireMock.stubFor(get(urlPathEqualTo("/v1/forecast"))
                .withQueryParam("azimuth", equalTo("-90"))
                .withQueryParam("tilt", equalTo("30"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));

        OpenMeteoSolarForecastAdapter adapter = createAdapter(3);
        Either<DomainError, List<SolarIrradianceSlot>> result =
                adapter.fetchDailyIrradiance(WARSAW, eastRoof, DATE);

        assertThat(result.isRight()).isTrue();
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/v1/forecast"))
                .withQueryParam("azimuth", equalTo("-90")));
    }

    @Test
    void fallsBackToHorizontalShortwaveRadiationWhenGtiIsNull() {
        String ghiArray = IntStream.range(0, 96)
                .mapToObj(i -> i == 50 ? "720.25" : "0")
                .collect(Collectors.joining(","));
        String body = """
                {
                  "minutely_15": {
                    "time": %s,
                    "global_tilted_irradiance": null,
                    "shortwave_radiation": [%s]
                  }
                }
                """.formatted(timesJson(96), ghiArray);

        wireMock.stubFor(get(urlPathEqualTo("/v1/forecast"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));

        OpenMeteoSolarForecastAdapter adapter = createAdapter(3);
        Either<DomainError, List<SolarIrradianceSlot>> result =
                adapter.fetchDailyIrradiance(WARSAW, SOUTH_ROOF, DATE);

        assertThat(result.isRight()).isTrue();
        List<SolarIrradianceSlot> slots = result.get();
        assertThat(slots).hasSize(96);
        assertThat(slots.get(50).irradianceType()).isEqualTo(IrradianceType.HORIZONTAL);
        assertThat(slots.get(50).irradianceWm2()).isEqualByComparingTo("720.2500");
    }

    @Test
    void retriesOn503AndRecovers() {
        String body = """
                {
                  "minutely_15": {
                    "time": %s,
                    "global_tilted_irradiance": [%s]
                  }
                }
                """.formatted(timesJson(96), zeros(96));

        wireMock.stubFor(get(urlPathEqualTo("/v1/forecast"))
                .inScenario("openmeteo-retry")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(503))
                .willSetStateTo("RECOVERED"));
        wireMock.stubFor(get(urlPathEqualTo("/v1/forecast"))
                .inScenario("openmeteo-retry")
                .whenScenarioStateIs("RECOVERED")
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));

        OpenMeteoSolarForecastAdapter adapter = createAdapter(3);
        Either<DomainError, List<SolarIrradianceSlot>> result =
                adapter.fetchDailyIrradiance(WARSAW, SOUTH_ROOF, DATE);

        assertThat(result.isRight()).isTrue();
        wireMock.verify(2, getRequestedFor(urlPathEqualTo("/v1/forecast")));
    }

    @Test
    void rejectsMalformedOrIncompletePayloadWithExternalDataError() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/forecast"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"minutely_15\":{\"global_tilted_irradiance\":[100,200]}}")));

        OpenMeteoSolarForecastAdapter adapter = createAdapter(1);
        Either<DomainError, List<SolarIrradianceSlot>> result =
                adapter.fetchDailyIrradiance(WARSAW, SOUTH_ROOF, DATE);

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
        assertThat(((DomainError.ExternalDataError) result.getLeft()).source()).isEqualTo("OPEN_METEO");
    }

    @Test
    void rejectsNullArgumentsWithValidationError() {
        OpenMeteoSolarForecastAdapter adapter = createAdapter(1);

        assertThat(adapter.fetchDailyIrradiance(null, SOUTH_ROOF, DATE).getLeft())
                .isInstanceOf(DomainError.ValidationError.class);
        assertThat(adapter.fetchDailyIrradiance(WARSAW, null, DATE).getLeft())
                .isInstanceOf(DomainError.ValidationError.class);
        assertThat(adapter.fetchDailyIrradiance(WARSAW, SOUTH_ROOF, null).getLeft())
                .isInstanceOf(DomainError.ValidationError.class);
    }

    private OpenMeteoSolarForecastAdapter createAdapter(int maxAttempts) {
        ExternalApisProperties props = new ExternalApisProperties(
                Duration.ofSeconds(2),
                Duration.ofSeconds(2),
                new ExternalApisProperties.Endpoint(wireMock.baseUrl()),
                new ExternalApisProperties.Endpoint(wireMock.baseUrl()),
                new ExternalApisProperties.Endpoint(wireMock.baseUrl()),
                new ExternalApisProperties.Resilience(
                        new ExternalApisProperties.RetrySettings(maxAttempts, Duration.ZERO),
                        new ExternalApisProperties.CircuitBreakerSettings(10, 5, 50.0f, Duration.ofSeconds(30))
                )
        );
        RestClient client = RestClient.builder().baseUrl(wireMock.baseUrl()).build();
        return new OpenMeteoSolarForecastAdapter(client, ResilientCallExecutor.fromProperties(props));
    }

    private static String zeros(int count) {
        return IntStream.range(0, count).mapToObj(i -> "0").collect(Collectors.joining(","));
    }

    private static String timesJson(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> "\"2026-06-21T%02d:%02d\"".formatted((i * 15) / 60, (i * 15) % 60))
                .collect(Collectors.joining(",", "[", "]"));
    }
}
