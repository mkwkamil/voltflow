package pl.voltflow.domain.model.market;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Distribution tariff model (G11 flat rate or G12/G12w zone-based rate).
 * Fixed subscription/capacity fees are excluded from daily optimization.
 */
public sealed interface DistributionTariff permits DistributionTariff.FlatTariff, DistributionTariff.ZoneTariff {

    int RATE_SCALE = TariffWindow.RATE_SCALE;

    String name();

    BigDecimal rateFor(TimeSlot slot);

    record FlatTariff(String name, BigDecimal ratePlnPerKwh) implements DistributionTariff {

        public FlatTariff {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Tariff name must not be blank");
            }
            Objects.requireNonNull(ratePlnPerKwh, "ratePlnPerKwh must not be null");
            if (ratePlnPerKwh.signum() < 0) {
                throw new IllegalArgumentException("ratePlnPerKwh must be >= 0");
            }
            ratePlnPerKwh = ratePlnPerKwh.setScale(RATE_SCALE, RoundingMode.HALF_UP);
        }

        public static Either<DomainError, FlatTariff> of(String name, BigDecimal ratePlnPerKwh) {
            if (name == null || name.isBlank()) {
                return Either.left(new DomainError.ValidationError("name", "Tariff name must not be blank"));
            }
            if (ratePlnPerKwh == null || ratePlnPerKwh.signum() < 0) {
                return Either.left(new DomainError.ValidationError(
                        "ratePlnPerKwh",
                        "Distribution rate must be non-null and >= 0"));
            }
            return Either.right(new FlatTariff(name, ratePlnPerKwh));
        }

        @Override
        public BigDecimal rateFor(TimeSlot slot) {
            Objects.requireNonNull(slot, "slot must not be null");
            return ratePlnPerKwh;
        }
    }

    record ZoneTariff(
            String name,
            BigDecimal defaultRatePlnPerKwh,
            List<TariffWindow> windows) implements DistributionTariff {

        public ZoneTariff {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Tariff name must not be blank");
            }
            Objects.requireNonNull(defaultRatePlnPerKwh, "defaultRatePlnPerKwh must not be null");
            if (defaultRatePlnPerKwh.signum() < 0) {
                throw new IllegalArgumentException("defaultRatePlnPerKwh must be >= 0");
            }
            Objects.requireNonNull(windows, "windows must not be null");
            defaultRatePlnPerKwh = defaultRatePlnPerKwh.setScale(RATE_SCALE, RoundingMode.HALF_UP);

            for (TariffWindow window : windows) {
                Objects.requireNonNull(window, "tariff window must not be null");
            }
            List<TariffWindow> sorted = sortByStartSlot(windows);
            for (int i = 1; i < sorted.size(); i++) {
                if (sorted.get(i - 1).overlaps(sorted.get(i))) {
                    throw new IllegalArgumentException("Tariff windows must not overlap");
                }
            }
            windows = sorted;
        }

        public static Either<DomainError, ZoneTariff> of(
                String name,
                BigDecimal defaultRatePlnPerKwh,
                List<TariffWindow> windows) {
            if (name == null || name.isBlank()) {
                return Either.left(new DomainError.ValidationError("name", "Tariff name must not be blank"));
            }
            if (defaultRatePlnPerKwh == null || defaultRatePlnPerKwh.signum() < 0) {
                return Either.left(new DomainError.ValidationError(
                        "defaultRatePlnPerKwh",
                        "Default distribution rate must be non-null and >= 0"));
            }
            if (windows == null) {
                return Either.left(new DomainError.ValidationError("windows", "Tariff windows must not be null"));
            }
            for (TariffWindow window : windows) {
                if (window == null) {
                    return Either.left(new DomainError.ValidationError("windows", "Tariff window must not be null"));
                }
            }
            List<TariffWindow> sorted = sortByStartSlot(windows);
            for (int i = 1; i < sorted.size(); i++) {
                if (sorted.get(i - 1).overlaps(sorted.get(i))) {
                    return Either.left(new DomainError.ValidationError(
                            "windows",
                            "Tariff windows [%d..%d] and [%d..%d] overlap".formatted(
                                    sorted.get(i - 1).startSlot(),
                                    sorted.get(i - 1).endSlot(),
                                    sorted.get(i).startSlot(),
                                    sorted.get(i).endSlot())));
                }
            }
            return Either.right(new ZoneTariff(name, defaultRatePlnPerKwh, sorted));
        }

        private static List<TariffWindow> sortByStartSlot(List<TariffWindow> windows) {
            List<TariffWindow> sorted = new ArrayList<>(windows);
            sorted.sort((a, b) -> Integer.compare(a.startSlot(), b.startSlot()));
            return List.copyOf(sorted);
        }

        @Override
        public BigDecimal rateFor(TimeSlot slot) {
            Objects.requireNonNull(slot, "slot must not be null");
            int index = slot.index();
            for (TariffWindow window : windows) {
                if (window.contains(index)) {
                    return window.ratePlnPerKwh();
                }
            }
            return defaultRatePlnPerKwh;
        }
    }
}
