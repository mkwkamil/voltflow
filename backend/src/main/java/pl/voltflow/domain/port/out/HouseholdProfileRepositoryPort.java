package pl.voltflow.domain.port.out;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;

import java.util.List;
import java.util.UUID;

/**
 * Outbound persistence port for household profiles.
 */
public interface HouseholdProfileRepositoryPort {

    Either<DomainError, HouseholdProfile> save(HouseholdProfile profile);

    Either<DomainError, Option<HouseholdProfile>> findById(UUID id);

    Either<DomainError, List<HouseholdProfile>> findAll();

    Either<DomainError, Void> deleteById(UUID id);
}
