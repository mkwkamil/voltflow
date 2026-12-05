package pl.voltflow.domain.port.out;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;

/**
 * Outbound port for serializing a daily schedule into CSV or JSON format.
 */
public interface ScheduleExportPort {

    Either<DomainError, ExportedSchedule> export(DailySchedule schedule, ExportFormat format);
}
