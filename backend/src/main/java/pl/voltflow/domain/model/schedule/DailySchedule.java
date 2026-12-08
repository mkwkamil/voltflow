package pl.voltflow.domain.model.schedule;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Optimized 24-hour energy schedule consisting of exactly 96 15-minute slots (index 0..95).
 */
public record DailySchedule(
        UUID id,
        UUID householdProfileId,
        LocalDate date,
        OptimizationMode mode,
        List<ScheduleSlot> slots,
        ScheduleSummary summary,
        List<NegativePriceRecommendation> recommendations
) {

    public DailySchedule {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(householdProfileId, "householdProfileId must not be null");
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(slots, "slots must not be null");
        Objects.requireNonNull(summary, "summary must not be null");
        Objects.requireNonNull(recommendations, "recommendations must not be null");

        if (slots.size() != TimeSlot.SLOTS_PER_DAY) {
            throw new IllegalArgumentException(
                    "DailySchedule must contain exactly %d slots, got: %d"
                            .formatted(TimeSlot.SLOTS_PER_DAY, slots.size())
            );
        }
        for (ScheduleSlot slot : slots) {
            Objects.requireNonNull(slot, "schedule slot must not be null");
            if (!slot.slot().date().equals(date)) {
                throw new IllegalArgumentException(
                        "Slot date %s does not match schedule date %s".formatted(slot.slot().date(), date)
                );
            }
        }
        List<ScheduleSlot> sortedSlots = sortByIndex(slots);
        for (int i = 0; i < sortedSlots.size(); i++) {
            if (sortedSlots.get(i).slot().index() != i) {
                throw new IllegalArgumentException(
                        "Schedule slots must cover indices 0..95 without gaps or duplicates"
                );
            }
        }

        for (NegativePriceRecommendation recommendation : recommendations) {
            Objects.requireNonNull(recommendation, "recommendation must not be null");
        }

        slots = sortedSlots;
        recommendations = List.copyOf(recommendations);
    }

    public static Either<DomainError, DailySchedule> of(
            UUID id,
            UUID householdProfileId,
            LocalDate date,
            OptimizationMode mode,
            List<ScheduleSlot> slots,
            ScheduleSummary summary,
            List<NegativePriceRecommendation> recommendations
    ) {
        Either<DomainError, List<ScheduleSlot>> validatedSlots = validateSlots(date, slots);
        if (validatedSlots.isLeft()) {
            return Either.left(validatedSlots.getLeft());
        }
        if (id == null || householdProfileId == null || mode == null || summary == null) {
            return Either.left(new DomainError.ScheduleError(
                    "id, householdProfileId, mode, and summary must not be null"
            ));
        }
        if (recommendations == null) {
            return Either.left(new DomainError.ScheduleError("recommendations must not be null"));
        }
        for (NegativePriceRecommendation recommendation : recommendations) {
            if (recommendation == null) {
                return Either.left(new DomainError.ScheduleError("recommendation entry must not be null"));
            }
        }
        return Either.right(new DailySchedule(
                id,
                householdProfileId,
                date,
                mode,
                validatedSlots.get(),
                summary,
                recommendations
        ));
    }

    public static Either<DomainError, DailySchedule> of(
            UUID id,
            UUID householdProfileId,
            LocalDate date,
            OptimizationMode mode,
            List<ScheduleSlot> slots,
            List<NegativePriceRecommendation> recommendations
    ) {
        Either<DomainError, List<ScheduleSlot>> validatedSlots = validateSlots(date, slots);
        if (validatedSlots.isLeft()) {
            return Either.left(validatedSlots.getLeft());
        }
        return ScheduleSummary.fromSlots(validatedSlots.get())
                .flatMap(summary -> of(id, householdProfileId, date, mode, validatedSlots.get(), summary, recommendations));
    }

    private static Either<DomainError, List<ScheduleSlot>> validateSlots(LocalDate date, List<ScheduleSlot> slots) {
        if (date == null) {
            return Either.left(new DomainError.ScheduleError("Schedule date must not be null"));
        }
        if (slots == null || slots.size() != TimeSlot.SLOTS_PER_DAY) {
            int size = slots == null ? 0 : slots.size();
            return Either.left(new DomainError.ScheduleError(
                    "DailySchedule must contain exactly %d slots, got: %d".formatted(TimeSlot.SLOTS_PER_DAY, size)
            ));
        }
        for (ScheduleSlot slot : slots) {
            if (slot == null) {
                return Either.left(new DomainError.ScheduleError("Schedule slot must not be null"));
            }
            if (!slot.slot().date().equals(date)) {
                return Either.left(new DomainError.ScheduleError(
                        "Slot date %s does not match schedule date %s".formatted(slot.slot().date(), date)
                ));
            }
        }
        List<ScheduleSlot> sorted = sortByIndex(slots);
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).slot().index() != i) {
                return Either.left(new DomainError.ScheduleError(
                        "Schedule slots must cover indices 0..95 without gaps or duplicates (mismatch at index %d)"
                                .formatted(i)
                ));
            }
        }
        return Either.right(sorted);
    }

    private static List<ScheduleSlot> sortByIndex(List<ScheduleSlot> slots) {
        List<ScheduleSlot> sorted = new ArrayList<>(slots);
        sorted.sort((a, b) -> Integer.compare(a.slot().index(), b.slot().index()));
        return List.copyOf(sorted);
    }
}
