package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;

import java.util.List;
import java.util.UUID;

import static pl.voltflow.infrastructure.adapter.out.persistence.PersistenceSupport.inTransaction;
import static pl.voltflow.infrastructure.adapter.out.persistence.PersistenceSupport.mapAll;

/**
 * PostgreSQL implementation of {@link HouseholdProfileRepositoryPort}.
 *
 * <p>Every call runs in its own transaction via
 * {@link pl.voltflow.infrastructure.adapter.out.persistence.PersistenceSupport#inTransaction}, so database
 * failures come back as {@code Either.left(ExternalDataError("POSTGRESQL", ...))}.
 *
 * <p>Updating an existing profile clears its tariff windows and appliances and flushes before inserting the
 * new rows - otherwise Hibernate would insert before deleting and violate {@code uq_household_appliance}.
 */
public class JpaHouseholdProfileRepositoryAdapter implements HouseholdProfileRepositoryPort {

    private final SpringDataHouseholdProfileRepository repository;
    private final HouseholdProfilePersistenceMapper mapper;
    private final TransactionTemplate writeTransaction;
    private final TransactionTemplate readTransaction;

    public JpaHouseholdProfileRepositoryAdapter(
            SpringDataHouseholdProfileRepository repository,
            HouseholdProfilePersistenceMapper mapper,
            PlatformTransactionManager transactionManager
    ) {
        this.repository = repository;
        this.mapper = mapper;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
    }

    @Override
    public Either<DomainError, HouseholdProfile> save(HouseholdProfile profile) {
        if (profile == null) {
            return Either.left(new DomainError.ValidationError("profile", "Household profile must not be null"));
        }
        return inTransaction(writeTransaction, "save household profile " + profile.id(), () -> {
            HouseholdProfileEntity entity = repository.findById(profile.id())
                    .map(existing -> replaceContent(existing, profile))
                    .orElseGet(() -> mapper.toEntity(profile));
            return mapper.toDomain(repository.saveAndFlush(entity));
        });
    }

    @Override
    public Either<DomainError, Option<HouseholdProfile>> findById(UUID id) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Household profile id must not be null"));
        }
        return inTransaction(readTransaction, "find household profile " + id, () -> repository.findById(id)
                .map(entity -> mapper.toDomain(entity).map(Option::some))
                .orElseGet(() -> Either.right(Option.none())));
    }

    @Override
    public Either<DomainError, List<HouseholdProfile>> findAll() {
        return inTransaction(readTransaction, "find all household profiles",
                () -> mapAll(repository.findAll(), mapper::toDomain));
    }

    @Override
    public Either<DomainError, Void> deleteById(UUID id) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Household profile id must not be null"));
        }
        return inTransaction(writeTransaction, "delete household profile " + id, () -> {
            if (!repository.existsById(id)) {
                return Either.left(new DomainError.NotFoundError(
                        "HouseholdProfile", id.toString(), "Household profile not found: " + id));
            }
            repository.deleteById(id);
            repository.flush();
            return Either.right(null);
        });
    }

    private HouseholdProfileEntity replaceContent(HouseholdProfileEntity existing, HouseholdProfile profile) {
        mapper.clearChildren(existing);
        repository.flush();
        mapper.updateEntity(existing, profile);
        return existing;
    }
}
