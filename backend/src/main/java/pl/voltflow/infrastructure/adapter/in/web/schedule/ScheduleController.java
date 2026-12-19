package pl.voltflow.infrastructure.adapter.in.web.schedule;

import io.vavr.control.Either;
import io.vavr.control.Option;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.port.in.CompareScenariosCommand;
import pl.voltflow.domain.port.in.CompareScenariosUseCase;
import pl.voltflow.domain.port.in.ExportScheduleUseCase;
import pl.voltflow.domain.port.in.GetScheduleQuery;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.domain.port.in.OptimizeScheduleCommand;
import pl.voltflow.domain.port.in.OptimizeScheduleUseCase;
import pl.voltflow.domain.port.in.ScenarioVariant;
import pl.voltflow.infrastructure.adapter.in.web.error.DomainErrorHttpMapper;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.CompareScenariosRequest;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.DailyScheduleResponse;
import pl.voltflow.infrastructure.adapter.in.web.schedule.ScheduleDtos.OptimizeScheduleRequest;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * REST controller for 24-hour schedule optimization, history, scenario comparison, and CSV/JSON export.
 */
@RestController
@RequestMapping("/api/v1/schedules")
public class ScheduleController {

    private final OptimizeScheduleUseCase optimizeScheduleUseCase;
    private final GetScheduleQuery getScheduleQuery;
    private final CompareScenariosUseCase compareScenariosUseCase;
    private final ExportScheduleUseCase exportScheduleUseCase;
    private final ManageHouseholdProfileUseCase profileUseCase;
    private final ScheduleWebMapper mapper = new ScheduleWebMapper();

    public ScheduleController(
            OptimizeScheduleUseCase optimizeScheduleUseCase,
            GetScheduleQuery getScheduleQuery,
            CompareScenariosUseCase compareScenariosUseCase,
            ExportScheduleUseCase exportScheduleUseCase,
            ManageHouseholdProfileUseCase profileUseCase
    ) {
        this.optimizeScheduleUseCase = optimizeScheduleUseCase;
        this.getScheduleQuery = getScheduleQuery;
        this.compareScenariosUseCase = compareScenariosUseCase;
        this.exportScheduleUseCase = exportScheduleUseCase;
        this.profileUseCase = profileUseCase;
    }

    @PostMapping("/optimize")
    public ResponseEntity<?> optimize(@Valid @RequestBody OptimizeScheduleRequest request) {
        Option<Set<String>> enabledAppliances = request.enabledApplianceIds() == null
                ? Option.none()
                : Option.some(Set.copyOf(request.enabledApplianceIds()));
        boolean includeEv = request.includeEvCharger() == null || request.includeEvCharger();
        return OptimizeScheduleCommand.of(
                        request.householdProfileId(),
                        request.date(),
                        request.mode(),
                        enabledAppliances,
                        includeEv)
                .flatMap(optimizeScheduleUseCase::optimize)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        schedule -> ResponseEntity
                                .created(URI.create("/api/v1/schedules/" + schedule.id()))
                                .body(mapper.toResponse(schedule))
                );
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> findById(@PathVariable UUID id) {
        return getScheduleQuery.findById(id)
                .flatMap(opt -> opt.toEither(() -> (DomainError) new DomainError.NotFoundError(
                        "DailySchedule", id.toString(), "Schedule not found: " + id)))
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        schedule -> ResponseEntity.ok(mapper.toResponse(schedule))
                );
    }

    @GetMapping
    public ResponseEntity<?> findHistory(
            @RequestParam UUID profileId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return getScheduleQuery.findByProfileAndDateRange(profileId, from, to)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        schedules -> {
                            List<DailyScheduleResponse> responses = new ArrayList<>(schedules.size());
                            for (DailySchedule schedule : schedules) {
                                responses.add(mapper.toResponse(schedule));
                            }
                            return ResponseEntity.ok(responses);
                        }
                );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteById(@PathVariable UUID id) {
        return getScheduleQuery.deleteById(id)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        ignored -> ResponseEntity.noContent().build()
                );
    }

    @DeleteMapping
    public ResponseEntity<?> deleteByProfile(@RequestParam UUID profileId) {
        return getScheduleQuery.deleteAllByProfileId(profileId)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        ignored -> ResponseEntity.noContent().build()
                );
    }

    @PostMapping("/compare")
    public ResponseEntity<?> compare(@Valid @RequestBody CompareScenariosRequest request) {
        Either<DomainError, HouseholdProfile> profileResult = profileUseCase.findById(request.householdProfileId())
                .flatMap(opt -> opt.toEither(() -> (DomainError) new DomainError.NotFoundError(
                        "HouseholdProfile",
                        request.householdProfileId().toString(),
                        "Household profile not found: " + request.householdProfileId())));

        return profileResult.flatMap(profile -> {
            HouseholdProfile baselineProfile = request.baselineWithoutStorage()
                    ? profile.withoutEnergyStorage() : profile;
            HouseholdProfile alternativeProfile = request.alternativeWithoutStorage()
                    ? profile.withoutEnergyStorage() : profile;

            String baseLabel = (request.baselineLabel() != null && !request.baselineLabel().isBlank())
                    ? request.baselineLabel()
                    : (request.baselineWithoutStorage() ? "Without storage" : request.baselineMode().name());
            String altLabel = (request.alternativeLabel() != null && !request.alternativeLabel().isBlank())
                    ? request.alternativeLabel()
                    : (request.alternativeWithoutStorage() ? "Without storage" : request.alternativeMode().name());

            return ScenarioVariant.of(baseLabel, baselineProfile, request.baselineMode())
                    .flatMap(baseVariant -> ScenarioVariant.of(altLabel, alternativeProfile, request.alternativeMode())
                            .flatMap(altVariant -> CompareScenariosCommand.of(request.date(), baseVariant, altVariant)))
                    .flatMap(compareScenariosUseCase::compare);
        }).fold(
                DomainErrorHttpMapper::toErrorResponse,
                comparison -> ResponseEntity.ok(mapper.toComparisonResponse(comparison))
        );
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<?> export(
            @PathVariable UUID id,
            @RequestParam ExportFormat format
    ) {
        return exportScheduleUseCase.export(id, format)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        ScheduleController::toDownloadResponse
                );
    }

    private static ResponseEntity<byte[]> toDownloadResponse(ExportedSchedule exported) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(exported.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(exported.format().mediaType()))
                .body(exported.content());
    }
}
