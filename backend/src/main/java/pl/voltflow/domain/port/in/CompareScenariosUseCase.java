package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.analytics.ScenarioComparison;
import pl.voltflow.domain.model.common.DomainError;

/**
 * Inbound port for comparing two optimization scenarios (e.g. without storage vs with storage).
 */
public interface CompareScenariosUseCase {

    Either<DomainError, ScenarioComparison> compare(CompareScenariosCommand command);
}
