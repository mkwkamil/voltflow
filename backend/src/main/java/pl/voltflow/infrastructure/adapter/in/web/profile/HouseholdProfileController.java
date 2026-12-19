package pl.voltflow.infrastructure.adapter.in.web.profile;

import io.vavr.control.Either;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.infrastructure.adapter.in.web.error.DomainErrorHttpMapper;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.ProfileResponse;
import pl.voltflow.infrastructure.adapter.in.web.profile.ProfileDtos.SaveProfileRequest;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * REST controller managing household energy profiles under {@code /api/v1/profiles}.
 */
@RestController
@RequestMapping("/api/v1/profiles")
public class HouseholdProfileController {

    private final ManageHouseholdProfileUseCase profileUseCase;
    private final ProfileWebMapper mapper;

    public HouseholdProfileController(ManageHouseholdProfileUseCase profileUseCase) {
        this.profileUseCase = Objects.requireNonNull(profileUseCase, "profileUseCase must not be null");
        this.mapper = new ProfileWebMapper();
    }

    @GetMapping
    public ResponseEntity<?> list() {
        return profileUseCase.findAll().fold(
                DomainErrorHttpMapper::toErrorResponse,
                profiles -> {
                    List<ProfileResponse> responses = profiles.stream()
                            .map(mapper::toResponse)
                            .toList();
                    return ResponseEntity.ok(responses);
                }
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getById(@PathVariable UUID id) {
        return profileUseCase.findById(id).fold(
                DomainErrorHttpMapper::toErrorResponse,
                maybeProfile -> maybeProfile
                        .<ResponseEntity<?>>map(profile -> ResponseEntity.ok(mapper.toResponse(profile)))
                        .getOrElse(() -> DomainErrorHttpMapper.toErrorResponse(notFound(id)))
        );
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody SaveProfileRequest request) {
        UUID id = UUID.randomUUID();
        return mapper.toDomain(id, request)
                .flatMap(profileUseCase::save)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        saved -> ResponseEntity
                                .created(URI.create("/api/v1/profiles/" + saved.id()))
                                .body(mapper.toResponse(saved))
                );
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(
            @PathVariable UUID id,
            @Valid @RequestBody SaveProfileRequest request
    ) {
        return mapper.toDomain(id, request)
                .flatMap(profile -> profileUseCase.findById(id)
                        .flatMap(existing -> existing.isDefined()
                                ? profileUseCase.save(profile)
                                : Either.left(notFound(id))))
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        saved -> ResponseEntity.ok(mapper.toResponse(saved))
                );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable UUID id) {
        return profileUseCase.deleteById(id).fold(
                DomainErrorHttpMapper::toErrorResponse,
                ignored -> ResponseEntity.noContent().build()
        );
    }

    private static DomainError.NotFoundError notFound(UUID id) {
        return new DomainError.NotFoundError(
                "HouseholdProfile",
                id.toString(),
                "Household profile not found: " + id
        );
    }
}
