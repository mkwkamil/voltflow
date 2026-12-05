package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;

/**
 * Inbound port for generating and persisting an optimized 24-hour energy schedule.
 */
public interface OptimizeScheduleUseCase {

    Either<DomainError, DailySchedule> optimize(OptimizeScheduleCommand command);
}
