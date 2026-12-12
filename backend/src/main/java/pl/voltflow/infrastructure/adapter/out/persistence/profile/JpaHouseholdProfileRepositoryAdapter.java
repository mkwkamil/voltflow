package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Try;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * PostgreSQL implementation of {@link HouseholdProfileRepositoryPort}.
 *
 * <p>Transactions are opened programmatically with {@link TransactionTemplate} <em>inside</em> a Vavr
 * {@link Try}: when the database fails, the transaction is rolled back first and only then the exception
 * is turned into {@code Either.left(ExternalDataError("POSTGRESQL", ...))}. (With {@code @Transactional}
 * on the same method, catching the exception inside would leave the transaction rollback-only and Spring
 * would throw {@code UnexpectedRollbackException} past the {@code Either}.)
 *
 * <p>Updating an existing profile clears its tariff windows and appliances and flushes before inserting the
 * new rows - otherwise Hibernate would insert before deleting and violate {@code uq_household_appliance}.
 */
public class JpaHouseholdProfileRepositoryAdapter implements HouseholdProfileRepositoryPort {

    private static final String SOURCE = "POSTGRESQL";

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
            Optional<HouseholdProfileEntity> existing = repository.findById(profile.id());
            HouseholdProfileEntity entity;
            if (existing.isPresent()) {
                entity = existing.get();
                mapper.clearChildren(entity);
                repository.flush();
                mapper.updateEntity(entity, profile);
            } else {
                entity = mapper.toEntity(profile);
            }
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
        return inTransaction(readTransaction, "find all household profiles", () -> {
            List<HouseholdProfile> profiles = new ArrayList<>();
            for (HouseholdProfileEntity entity : repository.findAll()) {
                Either<DomainError, HouseholdProfile> profile = mapper.toDomain(entity);
                if (profile.isLeft()) {
                    return Either.left(profile.getLeft());
                }
                profiles.add(profile.get());
            }
            return Either.right(List.copyOf(profiles));
        });
    }

    private static <T> Either<DomainError, T> inTransaction(
            TransactionTemplate transaction,
            String operation,
            Supplier<Either<DomainError, T>> work
    ) {
        return Try.of(() -> transaction.execute(status -> work.get()))
                .toEither()
                .mapLeft(error -> (DomainError) new DomainError.ExternalDataError(
                        SOURCE, "Failed to %s: %s".formatted(operation, error.getMessage())))
                .flatMap(result -> result);
    }
}
