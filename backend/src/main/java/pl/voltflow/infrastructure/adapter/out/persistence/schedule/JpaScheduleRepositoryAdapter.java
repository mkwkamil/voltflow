package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static pl.voltflow.infrastructure.adapter.out.persistence.PersistenceSupport.inTransaction;
import static pl.voltflow.infrastructure.adapter.out.persistence.PersistenceSupport.mapAll;

/**
 * PostgreSQL implementation of {@link ScheduleRepositoryPort}.
 *
 * <p>Same approach as the household profile adapter: every call runs in its own transaction via
 * {@link pl.voltflow.infrastructure.adapter.out.persistence.PersistenceSupport#inTransaction}, and overwriting
 * an existing schedule clears and flushes its slot / recommendation rows first to avoid
 * {@code uq_schedule_slot_index} conflicts.
 */
public class JpaScheduleRepositoryAdapter implements ScheduleRepositoryPort {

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
            DailyScheduleEntity entity = repository.findById(schedule.id())
                    .map(existing -> replaceContent(existing, schedule))
                    .orElseGet(() -> mapper.toEntity(schedule));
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
                "find schedules of profile %s between %s and %s".formatted(householdProfileId, from, to),
                () -> mapAll(
                        repository.findByHouseholdProfileIdAndScheduleDateBetweenOrderByScheduleDateAsc(
                                householdProfileId, from, to),
                        mapper::toDomain));
    }

    @Override
    public Either<DomainError, Void> deleteById(UUID id) {
        if (id == null) {
            return Either.left(new DomainError.ValidationError("id", "Daily schedule id must not be null"));
        }
        return inTransaction(writeTransaction, "delete daily schedule " + id, () -> {
            if (!repository.existsById(id)) {
                return Either.left(new DomainError.NotFoundError(
                        "DailySchedule", id.toString(), "Schedule not found: " + id));
            }
            repository.deleteById(id);
            repository.flush();
            return Either.right(null);
        });
    }

    @Override
    public Either<DomainError, Void> deleteAllByProfileId(UUID householdProfileId) {
        if (householdProfileId == null) {
            return Either.left(new DomainError.ValidationError(
                    "householdProfileId", "Household profile id must not be null"));
        }
        return inTransaction(writeTransaction,
                "delete schedules of profile " + householdProfileId,
                () -> {
                    repository.deleteByHouseholdProfileId(householdProfileId);
                    repository.flush();
                    return Either.right(null);
                });
    }

    private DailyScheduleEntity replaceContent(DailyScheduleEntity existing, DailySchedule schedule) {
        mapper.clearChildren(existing);
        repository.flush();
        mapper.updateEntity(existing, schedule);
        return existing;
    }
}
