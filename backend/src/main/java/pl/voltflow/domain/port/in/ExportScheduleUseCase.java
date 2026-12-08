package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;

import java.util.UUID;

/**
 * Inbound port for exporting a persisted daily schedule to CSV or JSON.
 */
public interface ExportScheduleUseCase {

    Either<DomainError, ExportedSchedule> export(UUID scheduleId, ExportFormat format);
}
