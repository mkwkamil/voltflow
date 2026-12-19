package pl.voltflow.infrastructure.adapter.in.web.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.TariffWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.infrastructure.adapter.in.web.error.GlobalExceptionHandler;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HouseholdProfileControllerTest {

    private MockMvc mockMvc;
    private ManageHouseholdProfileUseCase profileUseCase;

    @BeforeEach
    void setUp() {
        profileUseCase = mock(ManageHouseholdProfileUseCase.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new HouseholdProfileController(profileUseCase))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listReturnsAllProfiles() throws Exception {
        UUID id1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID id2 = UUID.fromString("22222222-2222-2222-2222-222222222222");
        when(profileUseCase.findAll()).thenReturn(Either.right(List.of(fullProfile(id1), minimalProfile(id2))));

        mockMvc.perform(get("/api/v1/profiles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(id1.toString()))
                .andExpect(jsonPath("$[0].name").value("Smart Home"))
                .andExpect(jsonPath("$[0].distributionTariff.type").value("ZONE"))
                .andExpect(jsonPath("$[0].appliances", hasSize(1)))
                .andExpect(jsonPath("$[1].id").value(id2.toString()))
                .andExpect(jsonPath("$[1].distributionTariff.type").value("FLAT"))
                .andExpect(jsonPath("$[1].pvInstallation").doesNotExist());
    }

    @Test
    void getByIdReturnsProfileWhenFound() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(profileUseCase.findById(id)).thenReturn(Either.right(Option.some(fullProfile(id))));

        mockMvc.perform(get("/api/v1/profiles/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Smart Home"))
                .andExpect(jsonPath("$.pvInstallation.peakPowerKwp").value(6.5))
                .andExpect(jsonPath("$.energyStorage.capacityKwh").value(10.0))
                .andExpect(jsonPath("$.evCharger.maxPowerKw").value(11.0))
                .andExpect(jsonPath("$.vatRate").value(0.23));
    }

    @Test
    void getByIdReturns404ProblemDetailWhenMissing() throws Exception {
        UUID id = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(profileUseCase.findById(id)).thenReturn(Either.right(Option.none()));

        mockMvc.perform(get("/api/v1/profiles/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.resource").value("HouseholdProfile"))
                .andExpect(jsonPath("$.identifier").value(id.toString()));
    }

    @Test
    void createReturns201WithLocationHeader() throws Exception {
        when(profileUseCase.save(any(HouseholdProfile.class)))
                .thenAnswer(invocation -> Either.right(invocation.getArgument(0)));

        mockMvc.perform(post("/api/v1/profiles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validFullProfileJson()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/profiles/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Smart Home"))
                .andExpect(jsonPath("$.distributionTariff.type").value("ZONE"))
                .andExpect(jsonPath("$.distributionTariff.windows", hasSize(1)));
    }

    @Test
    void createReturns400ProblemDetailOnBeanValidationFailure() throws Exception {
        String invalidJson = """
                {
                  "name": "   ",
                  "location": null,
                  "baseLoadKw": -1.0,
                  "distributionTariff": {
                    "type": "FLAT",
                    "name": "G11",
                    "defaultRatePlnPerKwh": 0.35
                  },
                  "vatRate": 1.50
                }
                """;

        mockMvc.perform(post("/api/v1/profiles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.name").isNotEmpty())
                .andExpect(jsonPath("$.errors.location").isNotEmpty())
                .andExpect(jsonPath("$.errors.baseLoadKw").isNotEmpty())
                .andExpect(jsonPath("$.errors.vatRate").isNotEmpty());

        verify(profileUseCase, never()).save(any());
    }

    @Test
    void createReturns400ProblemDetailOnDomainInvariantFailure() throws Exception {
        String invalidDomainJson = """
                {
                  "name": "Invalid Tariff",
                  "location": { "latitude": 52.23, "longitude": 21.01 },
                  "baseLoadKw": 0.5,
                  "distributionTariff": {
                    "type": "UNKNOWN_TARIFF",
                    "name": "G99",
                    "defaultRatePlnPerKwh": 0.35
                  },
                  "vatRate": 0.23
                }
                """;

        mockMvc.perform(post("/api/v1/profiles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidDomainJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.field").value("distributionTariff.type"));

        verify(profileUseCase, never()).save(any());
    }

    @Test
    void updateReturns200WhenProfileExists() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(profileUseCase.findById(id)).thenReturn(Either.right(Option.some(minimalProfile(id))));
        when(profileUseCase.save(any(HouseholdProfile.class)))
                .thenAnswer(invocation -> Either.right(invocation.getArgument(0)));

        mockMvc.perform(put("/api/v1/profiles/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validFullProfileJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Smart Home"))
                .andExpect(jsonPath("$.distributionTariff.type").value("ZONE"));
    }

    @Test
    void updateReturns404WhenProfileDoesNotExist() throws Exception {
        UUID id = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(profileUseCase.findById(id)).thenReturn(Either.right(Option.none()));

        mockMvc.perform(put("/api/v1/profiles/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validFullProfileJson()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.resource").value("HouseholdProfile"))
                .andExpect(jsonPath("$.identifier").value(id.toString()));

        verify(profileUseCase, never()).save(any());
    }

    @Test
    void listReturns502WhenPersistenceFails() throws Exception {
        when(profileUseCase.findAll()).thenReturn(Either.left(
                new DomainError.ExternalDataError("POSTGRESQL", "Database unavailable")));

        mockMvc.perform(get("/api/v1/profiles"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.source").value("POSTGRESQL"));
    }

    @Test
    void deleteReturns204WhenProfileExists() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(profileUseCase.deleteById(id)).thenReturn(Either.right(null));

        mockMvc.perform(delete("/api/v1/profiles/{id}", id))
                .andExpect(status().isNoContent());

        verify(profileUseCase).deleteById(id);
    }

    @Test
    void deleteReturns404WhenProfileMissing() throws Exception {
        UUID id = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(profileUseCase.deleteById(id)).thenReturn(Either.left(
                new DomainError.NotFoundError("HouseholdProfile", id.toString(), "Household profile not found: " + id)));

        mockMvc.perform(delete("/api/v1/profiles/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    private static HouseholdProfile fullProfile(UUID id) {
        return new HouseholdProfile(
                id,
                "Smart Home",
                new GeoLocation(new BigDecimal("52.2297"), new BigDecimal("21.0122")),
                new BigDecimal("0.4500"),
                Option.some(new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180)),
                Option.some(new EnergyStorage(
                        new BigDecimal("10.0"), new BigDecimal("5.0"), new BigDecimal("5.0"),
                        new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("50"), new BigDecimal("0.92"))),
                Option.some(new EvCharger(new BigDecimal("11.0"), new BigDecimal("22.0"), 72, 91)),
                List.of(new Appliance("app-1", "Dishwasher", new BigDecimal("2.0"), 8, 32, 71)),
                new DistributionTariff.ZoneTariff(
                        "G12",
                        new BigDecimal("0.4200"),
                        List.of(new TariffWindow(0, 23, new BigDecimal("0.1800")))
                ),
                VatRate.PL_STANDARD
        );
    }

    private static HouseholdProfile minimalProfile(UUID id) {
        return new HouseholdProfile(
                id,
                "Minimal Home",
                new GeoLocation(new BigDecimal("50.0647"), new BigDecimal("19.9450")),
                new BigDecimal("0.3000"),
                Option.none(),
                Option.none(),
                Option.none(),
                List.of(),
                new DistributionTariff.FlatTariff("G11", new BigDecimal("0.3500")),
                VatRate.PL_STANDARD
        );
    }

    private static String validFullProfileJson() {
        return """
                {
                  "name": "Smart Home",
                  "location": { "latitude": 52.2297, "longitude": 21.0122 },
                  "baseLoadKw": 0.45,
                  "pvInstallation": {
                    "peakPowerKwp": 6.5,
                    "efficiency": 0.85,
                    "tiltDegrees": 35,
                    "azimuthDegrees": 180
                  },
                  "energyStorage": {
                    "capacityKwh": 10.0,
                    "maxChargePowerKw": 5.0,
                    "maxDischargePowerKw": 5.0,
                    "minSocPercent": 10,
                    "maxSocPercent": 90,
                    "initialSocPercent": 50,
                    "roundTripEfficiency": 0.92
                  },
                  "evCharger": {
                    "maxPowerKw": 11.0,
                    "targetEnergyKwh": 22.0,
                    "earliestStartSlot": 72,
                    "latestEndSlot": 91
                  },
                  "appliances": [
                    {
                      "id": "app-1",
                      "name": "Dishwasher",
                      "powerKw": 2.0,
                      "durationSlots": 8,
                      "earliestStartSlot": 32,
                      "latestEndSlot": 71
                    }
                  ],
                  "distributionTariff": {
                    "type": "ZONE",
                    "name": "G12",
                    "defaultRatePlnPerKwh": 0.42,
                    "windows": [
                      { "startSlot": 0, "endSlot": 23, "ratePlnPerKwh": 0.18 }
                    ]
                  },
                  "vatRate": 0.23
                }
                """;
    }
}
