package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;

import java.util.List;
import java.util.UUID;

/**
 * Inbound port for managing household profiles.
 */
public interface ManageHouseholdProfileUseCase {

    Either<DomainError, HouseholdProfile> save(HouseholdProfile profile);

    Either<DomainError, Option<HouseholdProfile>> findById(UUID id);

    Either<DomainError, List<HouseholdProfile>> findAll();

    Either<DomainError, Void> deleteById(UUID id);
}
