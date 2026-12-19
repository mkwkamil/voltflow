package pl.voltflow.domain.port.out;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Outbound persistence port for optimized 24-hour schedules.
 */
public interface ScheduleRepositoryPort {

    Either<DomainError, DailySchedule> save(DailySchedule schedule);

    Either<DomainError, Option<DailySchedule>> findById(UUID id);

    Either<DomainError, List<DailySchedule>> findByProfileAndDateRange(
            UUID householdProfileId,
            LocalDate from,
            LocalDate to
    );

    Either<DomainError, Void> deleteById(UUID id);

    Either<DomainError, Void> deleteAllByProfileId(UUID householdProfileId);
}
