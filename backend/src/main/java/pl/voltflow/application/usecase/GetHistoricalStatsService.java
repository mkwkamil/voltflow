package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.port.in.GetHistoricalStatsUseCase;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;
import pl.voltflow.domain.service.HistoricalStatisticsCalculator;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Statistics (average, median, min, max) over the stored schedules of a household in a date range (FR-09).
 * A range without any stored schedule gives {@code StatisticsError} from {@link HistoricalStatisticsCalculator}.
 */
public final class GetHistoricalStatsService implements GetHistoricalStatsUseCase {

    private final ScheduleRepositoryPort schedules;
    private final HistoricalStatisticsCalculator calculator;

    public GetHistoricalStatsService(ScheduleRepositoryPort schedules, HistoricalStatisticsCalculator calculator) {
        this.schedules = schedules;
        this.calculator = calculator;
    }

    @Override
    public Either<DomainError, HistoricalStatistics> getStatistics(UUID householdProfileId, LocalDate from, LocalDate to) {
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
        return schedules.findByProfileAndDateRange(householdProfileId, from, to).flatMap(calculator::calculate);
    }
}
