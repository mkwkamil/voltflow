package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.port.in.GetScheduleQuery;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read side for stored schedules, so that REST controllers never talk to {@code port.out} directly.
 */
public final class GetScheduleService implements GetScheduleQuery {

    private final ScheduleRepositoryPort schedules;

    public GetScheduleService(ScheduleRepositoryPort schedules) {
        this.schedules = schedules;
    }

    @Override
    public Either<DomainError, Option<DailySchedule>> findById(UUID scheduleId) {
        if (scheduleId == null) {
            return Either.left(new DomainError.ValidationError("scheduleId", "Schedule id must not be null"));
        }
        return schedules.findById(scheduleId);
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
        return schedules.findByProfileAndDateRange(householdProfileId, from, to);
    }

    @Override
    public Either<DomainError, Void> deleteById(UUID scheduleId) {
        if (scheduleId == null) {
            return Either.left(new DomainError.ValidationError("scheduleId", "Schedule id must not be null"));
        }
        return schedules.deleteById(scheduleId);
    }

    @Override
    public Either<DomainError, Void> deleteAllByProfileId(UUID householdProfileId) {
        if (householdProfileId == null) {
            return Either.left(new DomainError.ValidationError(
                    "householdProfileId", "Household profile id must not be null"));
        }
        return schedules.deleteAllByProfileId(householdProfileId);
    }
}
