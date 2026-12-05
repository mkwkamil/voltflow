package pl.voltflow.domain.model.analytics;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Comparison result between two optimization scenarios for the same day
 * (e.g. without energy storage vs with energy storage).
 */
public record ScenarioComparison(
        String baselineLabel,
        String alternativeLabel,
        Money baselineNetCostPln,
        Money alternativeNetCostPln,
        Money savingsPln,
        Money savingsEur,
        BigDecimal savingsPercent,
        BigDecimal selfConsumptionDelta,
        BigDecimal gridImportDeltaKwh,
        BigDecimal peakHoursImportDeltaKwh
) {

    public static final int PERCENT_SCALE = 2;
    public static final int DELTA_SCALE = 4;

    public ScenarioComparison {
        if (baselineLabel == null || baselineLabel.isBlank()) {
            throw new IllegalArgumentException("baselineLabel must not be blank");
        }
        if (alternativeLabel == null || alternativeLabel.isBlank()) {
            throw new IllegalArgumentException("alternativeLabel must not be blank");
        }
        Objects.requireNonNull(baselineNetCostPln, "baselineNetCostPln must not be null");
        Objects.requireNonNull(alternativeNetCostPln, "alternativeNetCostPln must not be null");
        Objects.requireNonNull(savingsPln, "savingsPln must not be null");
        Objects.requireNonNull(savingsEur, "savingsEur must not be null");
        Objects.requireNonNull(savingsPercent, "savingsPercent must not be null");
        Objects.requireNonNull(selfConsumptionDelta, "selfConsumptionDelta must not be null");
        Objects.requireNonNull(gridImportDeltaKwh, "gridImportDeltaKwh must not be null");
        Objects.requireNonNull(peakHoursImportDeltaKwh, "peakHoursImportDeltaKwh must not be null");

        if (baselineNetCostPln.currency() != Currency.PLN
                || alternativeNetCostPln.currency() != Currency.PLN
                || savingsPln.currency() != Currency.PLN
                || savingsEur.currency() != Currency.EUR) {
            throw new IllegalArgumentException("ScenarioComparison monetary fields have invalid currencies");
        }

        savingsPercent = savingsPercent.setScale(PERCENT_SCALE, RoundingMode.HALF_UP);
        selfConsumptionDelta = selfConsumptionDelta.setScale(DELTA_SCALE, RoundingMode.HALF_UP);
        gridImportDeltaKwh = gridImportDeltaKwh.setScale(DELTA_SCALE, RoundingMode.HALF_UP);
        peakHoursImportDeltaKwh = peakHoursImportDeltaKwh.setScale(DELTA_SCALE, RoundingMode.HALF_UP);
    }

    public static Either<DomainError, ScenarioComparison> of(
            String baselineLabel,
            String alternativeLabel,
            Money baselineNetCostPln,
            Money alternativeNetCostPln,
            Money savingsPln,
            Money savingsEur,
            BigDecimal savingsPercent,
            BigDecimal selfConsumptionDelta,
            BigDecimal gridImportDeltaKwh,
            BigDecimal peakHoursImportDeltaKwh
    ) {
        if (baselineLabel == null || baselineLabel.isBlank()) {
            return Either.left(new DomainError.ValidationError("baselineLabel", "Baseline label must not be blank"));
        }
        if (alternativeLabel == null || alternativeLabel.isBlank()) {
            return Either.left(new DomainError.ValidationError(
                    "alternativeLabel",
                    "Alternative label must not be blank"
            ));
        }
        if (baselineNetCostPln == null || alternativeNetCostPln == null
                || savingsPln == null || savingsEur == null) {
            return Either.left(new DomainError.ValidationError("money", "Monetary fields must not be null"));
        }
        if (baselineNetCostPln.currency() != Currency.PLN
                || alternativeNetCostPln.currency() != Currency.PLN
                || savingsPln.currency() != Currency.PLN
                || savingsEur.currency() != Currency.EUR) {
            return Either.left(new DomainError.ValidationError(
                    "currency",
                    "ScenarioComparison monetary fields have invalid currencies"
            ));
        }
        if (savingsPercent == null || selfConsumptionDelta == null
                || gridImportDeltaKwh == null || peakHoursImportDeltaKwh == null) {
            return Either.left(new DomainError.ValidationError(
                    "deltas",
                    "Comparison percentage and delta metrics must not be null"
            ));
        }
        return Either.right(new ScenarioComparison(
                baselineLabel,
                alternativeLabel,
                baselineNetCostPln,
                alternativeNetCostPln,
                savingsPln,
                savingsEur,
                savingsPercent,
                selfConsumptionDelta,
                gridImportDeltaKwh,
                peakHoursImportDeltaKwh
        ));
    }
}
