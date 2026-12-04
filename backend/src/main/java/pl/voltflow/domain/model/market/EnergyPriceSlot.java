package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Raw 15-minute market price slot from PSE (RCE in PLN/MWh, may be negative)
 * paired with grid load status.
 */
public record EnergyPriceSlot(TimeSlot slot, BigDecimal rcePlnPerMwh, GridLoadStatus gridLoadStatus) {

    public EnergyPriceSlot {
        Objects.requireNonNull(slot, "slot must not be null");
        Objects.requireNonNull(rcePlnPerMwh, "rcePlnPerMwh must not be null");
        Objects.requireNonNull(gridLoadStatus, "gridLoadStatus must not be null");
    }

    public static Either<DomainError, EnergyPriceSlot> of(
            TimeSlot slot,
            BigDecimal rcePlnPerMwh,
            GridLoadStatus gridLoadStatus
    ) {
        if (slot == null) {
            return Either.left(new DomainError.ValidationError("slot", "TimeSlot must not be null"));
        }
        if (rcePlnPerMwh == null) {
            return Either.left(new DomainError.ValidationError("rcePlnPerMwh", "RCE price must not be null"));
        }
        if (gridLoadStatus == null) {
            return Either.left(new DomainError.ValidationError("gridLoadStatus", "GridLoadStatus must not be null"));
        }
        return Either.right(new EnergyPriceSlot(slot, rcePlnPerMwh, gridLoadStatus));
    }
}
