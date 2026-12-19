package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Inbound query port for reading persisted daily schedules.
 */
public interface GetScheduleQuery {

    Either<DomainError, Option<DailySchedule>> findById(UUID scheduleId);

    Either<DomainError, List<DailySchedule>> findByProfileAndDateRange(
            UUID householdProfileId,
            LocalDate from,
            LocalDate to
    );

    Either<DomainError, Void> deleteById(UUID scheduleId);

    Either<DomainError, Void> deleteAllByProfileId(UUID householdProfileId);
}
