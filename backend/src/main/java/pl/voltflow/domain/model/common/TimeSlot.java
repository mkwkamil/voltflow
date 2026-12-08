package pl.voltflow.domain.model.common;

import io.vavr.control.Either;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Fixed 15-minute slot within a 24-hour day (96 slots total, index 0..95).
 */
public record TimeSlot(LocalDate date, int index) implements Comparable<TimeSlot> {

    public static final int SLOTS_PER_DAY = 96;
    public static final int MINUTES_PER_SLOT = 15;
    public static final BigDecimal SLOT_DURATION_HOURS = new BigDecimal("0.25");

    public TimeSlot {
        Objects.requireNonNull(date, "date must not be null");
        if (index < 0 || index >= SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "TimeSlot index must be in range [0, %d], got: %d".formatted(SLOTS_PER_DAY - 1, index));
        }
    }

    public static Either<DomainError, TimeSlot> of(LocalDate date, int index) {
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Date must not be null"));
        }
        if (index < 0 || index >= SLOTS_PER_DAY) {
            return Either.left(new DomainError.ValidationError(
                    "index",
                    "TimeSlot index must be in range [0, %d], got: %d".formatted(SLOTS_PER_DAY - 1, index)));
        }
        return Either.right(new TimeSlot(date, index));
    }

    public LocalTime startTime() {
        return LocalTime.MIDNIGHT.plusMinutes((long) index * MINUTES_PER_SLOT);
    }

    public LocalTime endTime() {
        // For slot 95, LocalTime wraps cleanly to 00:00 (end of the 24h day).
        return LocalTime.MIDNIGHT.plusMinutes((long) (index + 1) * MINUTES_PER_SLOT);
    }

    @Override
    public int compareTo(TimeSlot other) {
        Objects.requireNonNull(other, "other must not be null");
        int byDate = this.date.compareTo(other.date);
        return byDate != 0 ? byDate : Integer.compare(this.index, other.index);
    }
}
