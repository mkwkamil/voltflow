package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.common.DomainError;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Inbound port for calculating historical statistics over saved daily schedules.
 */
public interface GetHistoricalStatsUseCase {

    Either<DomainError, HistoricalStatistics> getStatistics(UUID householdProfileId, LocalDate from, LocalDate to);
}
