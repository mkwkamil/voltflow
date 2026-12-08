package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.schedule.OptimizationMode;

import java.util.Objects;

/**
 * Single scenario variant used in scenario comparison (label, household setup, optimization mode).
 */
public record ScenarioVariant(
        String label,
        HouseholdProfile profile,
        OptimizationMode mode
) {

    public ScenarioVariant {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("ScenarioVariant label must not be blank");
        }
        Objects.requireNonNull(profile, "profile must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
    }

    public static Either<DomainError, ScenarioVariant> of(
            String label,
            HouseholdProfile profile,
            OptimizationMode mode
    ) {
        if (label == null || label.isBlank()) {
            return Either.left(new DomainError.ValidationError("label", "Scenario label must not be blank"));
        }
        if (profile == null) {
            return Either.left(new DomainError.ValidationError("profile", "HouseholdProfile must not be null"));
        }
        if (mode == null) {
            return Either.left(new DomainError.ValidationError("mode", "OptimizationMode must not be null"));
        }
        return Either.right(new ScenarioVariant(label, profile, mode));
    }
}
