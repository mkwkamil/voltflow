package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;

import java.util.List;
import java.util.UUID;

/**
 * Creates, updates and reads household profiles (FR-02). Invariants of the profile itself are guaranteed by the
 * domain record, so this use case only guards against missing input and delegates to the repository.
 */
public final class ManageHouseholdProfileService implements ManageHouseholdProfileUseCase {

    private final HouseholdProfileRepositoryPort profiles;

    public ManageHouseholdProfileService(HouseholdProfileRepositoryPort profiles) {
        this.profiles = profiles;
    }

    @Override
    public Either<DomainError, HouseholdProfile> save(HouseholdProfile profile) {
        if (profile == null) {
            return Either.left(new DomainError.ValidationError("profile", "Household profile must not be null"));
        }
        return profiles.save(profile);
    }

    @Override
    public Either<DomainError, Option<HouseholdProfile>> findById(UUID id) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Household profile id must not be null"));
        }
        return profiles.findById(id);
    }

    @Override
    public Either<DomainError, List<HouseholdProfile>> findAll() {
        return profiles.findAll();
    }

    @Override
    public Either<DomainError, Void> deleteById(UUID id) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Household profile id must not be null"));
        }
        return profiles.deleteById(id);
    }
}
