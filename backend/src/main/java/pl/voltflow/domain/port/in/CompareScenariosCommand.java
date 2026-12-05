package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Input command for comparing two scenario variants on the same target date.
 */
public record CompareScenariosCommand(
        LocalDate date,
        ScenarioVariant baseline,
        ScenarioVariant alternative
) {

    public CompareScenariosCommand {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(baseline, "baseline must not be null");
        Objects.requireNonNull(alternative, "alternative must not be null");
    }

    public static Either<DomainError, CompareScenariosCommand> of(
            LocalDate date,
            ScenarioVariant baseline,
            ScenarioVariant alternative
    ) {
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Comparison date must not be null"));
        }
        if (baseline == null) {
            return Either.left(new DomainError.ValidationError("baseline", "Baseline variant must not be null"));
        }
        if (alternative == null) {
            return Either.left(new DomainError.ValidationError("alternative", "Alternative variant must not be null"));
        }
        return Either.right(new CompareScenariosCommand(date, baseline, alternative));
    }
}
