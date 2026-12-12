package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Try;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * PostgreSQL implementation of {@link ScheduleRepositoryPort}.
 *
 * <p>Same approach as the household profile adapter: a programmatic {@link TransactionTemplate} runs inside a
 * Vavr {@link Try}, so a database failure is rolled back and returned as
 * {@code Either.left(ExternalDataError("POSTGRESQL", ...))}. Overwriting an existing schedule clears and flushes
 * its slot / recommendation rows first to avoid {@code uq_schedule_slot_index} conflicts.
 */
public class JpaScheduleRepositoryAdapter implements ScheduleRepositoryPort {

    private static final String SOURCE = "POSTGRESQL";

    private final SpringDataDailyScheduleRepository repository;
    private final DailySchedulePersistenceMapper mapper;
    private final TransactionTemplate writeTransaction;
    private final TransactionTemplate readTransaction;

    public JpaScheduleRepositoryAdapter(
            SpringDataDailyScheduleRepository repository,
            DailySchedulePersistenceMapper mapper,
            PlatformTransactionManager transactionManager
    ) {
        this.repository = repository;
        this.mapper = mapper;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
    }

    @Override
    public Either<DomainError, DailySchedule> save(DailySchedule schedule) {
        if (schedule == null) {
            return Either.left(new DomainError.ValidationError("schedule", "Daily schedule must not be null"));
        }
        return inTransaction(writeTransaction, "save daily schedule " + schedule.id(), () -> {
            Optional<DailyScheduleEntity> existing = repository.findById(schedule.id());
            DailyScheduleEntity entity;
            if (existing.isPresent()) {
                entity = existing.get();
                mapper.clearChildren(entity);
                repository.flush();
                mapper.updateEntity(entity, schedule);
            } else {
                entity = mapper.toEntity(schedule);
            }
            return mapper.toDomain(repository.saveAndFlush(entity));
        });
    }

    @Override
    public Either<DomainError, Option<DailySchedule>> findById(UUID id) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Daily schedule id must not be null"));
        }
        return inTransaction(readTransaction, "find daily schedule " + id, () -> repository.findById(id)
                .map(entity -> mapper.toDomain(entity).map(Option::some))
                .orElseGet(() -> Either.right(Option.none())));
    }

    @Override
    public Either<DomainError, List<DailySchedule>> findByProfileAndDateRange(
            UUID householdProfileId,
            LocalDate from,
            LocalDate to
    ) {
        if (householdProfileId == null) {
            return Either.left(new DomainError.ValidationError(
                    "householdProfileId", "Household profile id must not be null"));
        }
        if (from == null || to == null) {
            return Either.left(new DomainError.ValidationError("dateRange", "Both 'from' and 'to' dates are required"));
        }
        if (from.isAfter(to)) {
            return Either.left(new DomainError.ValidationError(
                    "dateRange", "'from' (%s) must not be after 'to' (%s)".formatted(from, to)));
        }
        return inTransaction(readTransaction,
                "find schedules of profile %s between %s and %s".formatted(householdProfileId, from, to), () -> {
                    List<DailySchedule> schedules = new ArrayList<>();
                    for (DailyScheduleEntity entity : repository
                            .findByHouseholdProfileIdAndScheduleDateBetweenOrderByScheduleDateAsc(
                                    householdProfileId, from, to)) {
                        Either<DomainError, DailySchedule> schedule = mapper.toDomain(entity);
                        if (schedule.isLeft()) {
                            return Either.left(schedule.getLeft());
                        }
                        schedules.add(schedule.get());
                    }
                    return Either.right(List.copyOf(schedules));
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
