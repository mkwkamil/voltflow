package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.port.in.ExportScheduleUseCase;
import pl.voltflow.domain.port.out.ScheduleExportPort;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;

import java.util.UUID;

/**
 * Exports a stored schedule as CSV or JSON (FR-10). An unknown schedule id gives {@code NotFoundError}.
 */
public final class ExportScheduleService implements ExportScheduleUseCase {

    private final ScheduleRepositoryPort schedules;
    private final ScheduleExportPort exporter;

    public ExportScheduleService(ScheduleRepositoryPort schedules, ScheduleExportPort exporter) {
        this.schedules = schedules;
        this.exporter = exporter;
    }

    @Override
    public Either<DomainError, ExportedSchedule> export(UUID scheduleId, ExportFormat format) {
        if (scheduleId == null) {
            return Either.left(new DomainError.ValidationError("scheduleId", "Schedule id must not be null"));
        }
        if (format == null) {
            return Either.left(new DomainError.ValidationError("format", "Export format must not be null"));
        }
        return schedules.findById(scheduleId)
                .flatMap(found -> found
                        .map(Either::<DomainError, DailySchedule>right)
                        .getOrElse(() -> Either.left(notFound(scheduleId))))
                .flatMap(schedule -> exporter.export(schedule, format));
    }

    static DomainError notFound(UUID scheduleId) {
        return new DomainError.NotFoundError(
                "DailySchedule", String.valueOf(scheduleId), "Daily schedule %s not found".formatted(scheduleId));
    }
}
