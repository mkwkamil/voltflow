package pl.voltflow.domain.port.in;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.schedule.OptimizationMode;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Input command requesting 24-hour schedule optimization for a household profile and date.
 */
public record OptimizeScheduleCommand(
        UUID householdProfileId,
        LocalDate date,
        OptimizationMode mode,
        Option<Set<String>> enabledApplianceIds,
        boolean includeEvCharger
) {

    public OptimizeScheduleCommand {
        Objects.requireNonNull(householdProfileId, "householdProfileId must not be null");
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(enabledApplianceIds, "enabledApplianceIds option must not be null");
        enabledApplianceIds = enabledApplianceIds.map(Set::copyOf);
    }

    public OptimizeScheduleCommand(UUID householdProfileId, LocalDate date, OptimizationMode mode) {
        this(householdProfileId, date, mode, Option.none(), true);
    }

    public static Either<DomainError, OptimizeScheduleCommand> of(
            UUID householdProfileId,
            LocalDate date,
            OptimizationMode mode
    ) {
        return of(householdProfileId, date, mode, Option.none(), true);
    }

    public static Either<DomainError, OptimizeScheduleCommand> of(
            UUID householdProfileId,
            LocalDate date,
            OptimizationMode mode,
            Option<Set<String>> enabledApplianceIds,
            boolean includeEvCharger
    ) {
        if (householdProfileId == null) {
            return Either.left(new DomainError.ValidationError(
                    "householdProfileId",
                    "Household profile id must not be null"
            ));
        }
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Schedule date must not be null"));
        }
        if (mode == null) {
            return Either.left(new DomainError.ValidationError("mode", "OptimizationMode must not be null"));
        }
        Option<Set<String>> normalizedIds = enabledApplianceIds == null ? Option.none() : enabledApplianceIds;
        return Either.right(new OptimizeScheduleCommand(
                householdProfileId, date, mode, normalizedIds, includeEvCharger));
    }
}
