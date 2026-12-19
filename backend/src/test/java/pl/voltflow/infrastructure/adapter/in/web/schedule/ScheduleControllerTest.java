package pl.voltflow.infrastructure.adapter.in.web.schedule;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import pl.voltflow.domain.port.in.CompareScenariosUseCase;
import pl.voltflow.domain.port.in.ExportScheduleUseCase;
import pl.voltflow.domain.port.in.GetScheduleQuery;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.domain.port.in.OptimizeScheduleUseCase;
import pl.voltflow.infrastructure.adapter.in.web.error.GlobalExceptionHandler;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ScheduleControllerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private static final UUID PROFILE_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SCHEDULE_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        DailySchedule sample = sampleSchedule();
        HouseholdProfile profile = sampleProfile();

        OptimizeScheduleUseCase optimizeUseCase = cmd -> Either.right(sample);
        GetScheduleQuery query = new GetScheduleQuery() {
            @Override
            public Either<DomainError, Option<DailySchedule>> findById(UUID id) {
                return Either.right(id.equals(SCHEDULE_ID) ? Option.some(sample) : Option.none());
            }

            @Override
            public Either<DomainError, List<DailySchedule>> findByProfileAndDateRange(
                    UUID profileId, LocalDate from, LocalDate to
            ) {
                return Either.right(List.of(sample));
            }

            @Override
            public Either<DomainError, Void> deleteById(UUID id) {
                if (!id.equals(SCHEDULE_ID)) {
                    return Either.left(new DomainError.NotFoundError(
                            "DailySchedule", id.toString(), "Schedule not found: " + id));
                }
                return Either.right(null);
            }

            @Override
            public Either<DomainError, Void> deleteAllByProfileId(UUID profileId) {
                return Either.right(null);
            }
        };
        CompareScenariosUseCase compareUseCase = cmd -> ScenarioComparison.of(
                cmd.baseline().label(),
                cmd.alternative().label(),
                Money.pln("10.00"),
                Money.pln("7.50"),
                Money.pln("2.50"),
                Money.eur("0.60"),
                new BigDecimal("25.00"),
                new BigDecimal("0.2000"),
                new BigDecimal("-4.0000"),
                new BigDecimal("-2.0000")
        );
        ExportScheduleUseCase exportUseCase = (id, format) -> {
            if (!id.equals(SCHEDULE_ID)) {
                return Either.left(new DomainError.NotFoundError("DailySchedule", id.toString(), "Not found"));
            }
            return ExportedSchedule.of(
                    "voltflow-schedule-2026-06-15-lowest_cost." + format.fileExtension(),
                    format,
                    "slot_index,net_cost_pln\n0,0.10\n".getBytes(StandardCharsets.UTF_8)
            );
        };
        ManageHouseholdProfileUseCase profileUseCase = new ManageHouseholdProfileUseCase() {
            @Override
            public Either<DomainError, HouseholdProfile> save(HouseholdProfile p) {
                return Either.right(p);
            }

            @Override
            public Either<DomainError, Option<HouseholdProfile>> findById(UUID id) {
                return Either.right(id.equals(PROFILE_ID) ? Option.some(profile) : Option.none());
            }

            @Override
            public Either<DomainError, List<HouseholdProfile>> findAll() {
                return Either.right(List.of(profile));
            }

            @Override
            public Either<DomainError, Void> deleteById(UUID id) {
                return Either.right(null);
            }
        };

        ScheduleController controller = new ScheduleController(
                optimizeUseCase, query, compareUseCase, exportUseCase, profileUseCase);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void optimizeReturns201WithLocationAndScheduleBody() throws Exception {
        String requestJson = """
                {
                  "householdProfileId": "%s",
                  "date": "2026-06-15",
                  "mode": "LOWEST_COST"
                }
                """.formatted(PROFILE_ID);

        mockMvc.perform(post("/api/v1/schedules/optimize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/schedules/" + SCHEDULE_ID))
                .andExpect(jsonPath("$.id").value(SCHEDULE_ID.toString()))
                .andExpect(jsonPath("$.mode").value("LOWEST_COST"))
                .andExpect(jsonPath("$.slots.length()").value(96))
                .andExpect(jsonPath("$.summary.netCostPln").value(9.60));
    }

    @Test
    void findByIdReturns200Or404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/schedules/{id}", SCHEDULE_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(SCHEDULE_ID.toString()));

        UUID missingId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/schedules/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.resource").value("DailySchedule"));
    }

    @Test
    void findHistoryReturnsListOfSchedules() throws Exception {
        mockMvc.perform(get("/api/v1/schedules")
                        .param("profileId", PROFILE_ID.toString())
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(SCHEDULE_ID.toString()));
    }

    @Test
    void compareReturns200WithSavingsMetrics() throws Exception {
        String requestJson = """
                {
                  "householdProfileId": "%s",
                  "date": "2026-06-15",
                  "baselineLabel": "Without storage",
                  "baselineMode": "LOWEST_COST",
                  "baselineWithoutStorage": true,
                  "alternativeLabel": "With storage",
                  "alternativeMode": "LOWEST_COST",
                  "alternativeWithoutStorage": false
                }
                """.formatted(PROFILE_ID);

        mockMvc.perform(post("/api/v1/schedules/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baselineLabel").value("Without storage"))
                .andExpect(jsonPath("$.alternativeLabel").value("With storage"))
                .andExpect(jsonPath("$.savingsPln").value(2.50))
                .andExpect(jsonPath("$.savingsPercent").value(25.00));
    }

    @Test
    void exportReturnsAttachmentWithContentDispositionAndMediaType() throws Exception {
        mockMvc.perform(get("/api/v1/schedules/{id}/export", SCHEDULE_ID)
                        .param("format", ExportFormat.CSV.name()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("voltflow-schedule-2026-06-15-lowest_cost.csv")))
                .andExpect(content().contentType("text/csv"))
                .andExpect(content().string(containsString("slot_index,net_cost_pln")));
    }

    @Test
    void deleteByIdReturns204Or404ProblemDetail() throws Exception {
        mockMvc.perform(delete("/api/v1/schedules/{id}", SCHEDULE_ID))
                .andExpect(status().isNoContent());

        UUID missingId = UUID.randomUUID();
        mockMvc.perform(delete("/api/v1/schedules/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.resource").value("DailySchedule"));
    }

    @Test
    void deleteByProfileReturns204() throws Exception {
        mockMvc.perform(delete("/api/v1/schedules")
                        .param("profileId", PROFILE_ID.toString()))
                .andExpect(status().isNoContent());
    }

    private static DailySchedule sampleSchedule() {
        List<ScheduleSlot> slots = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            slots.add(new ScheduleSlot(
                    new TimeSlot(DATE, i),
                    BigDecimal.ZERO,
                    new BigDecimal("0.1000"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    new BigDecimal("50.0000"),
                    new BigDecimal("0.1000"),
                    BigDecimal.ZERO,
                    Money.pln("0.10"),
                    Money.pln("0.00"),
                    Money.pln("0.10"),
                    Money.eur("0.02"),
                    GridLoadStatus.NORMAL,
                    List.of()
            ));
        }
        return DailySchedule.of(
                SCHEDULE_ID, PROFILE_ID, DATE, OptimizationMode.LOWEST_COST, slots, List.of()
        ).get();
    }

    private static HouseholdProfile sampleProfile() {
        return HouseholdProfile.of(
                PROFILE_ID,
                "Test Home",
                GeoLocation.of(52.23, 21.01).get(),
                new BigDecimal("0.35"),
                Option.none(),
                Option.some(EnergyStorage.of(
                        new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("5"),
                        new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("30"),
                        new BigDecimal("0.90")).get()),
                Option.none(),
                List.of(),
                DistributionTariff.FlatTariff.of("G11", new BigDecimal("0.35")).get(),
                VatRate.PL_STANDARD
        ).get();
    }
}
