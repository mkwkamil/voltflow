package pl.voltflow.domain.model.market;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Actionable recommendation generated when negative electricity prices are detected.
 */
public sealed interface NegativePriceRecommendation {

    int ENERGY_SCALE = 4;

    NegativePriceWindow window();

    String message();

    record ChargeStorage(
            NegativePriceWindow window,
            BigDecimal recommendedChargeKwh,
            String message
    ) implements NegativePriceRecommendation {

        public ChargeStorage {
            Objects.requireNonNull(window, "window must not be null");
            Objects.requireNonNull(recommendedChargeKwh, "recommendedChargeKwh must not be null");
            if (recommendedChargeKwh.signum() <= 0) {
                throw new IllegalArgumentException("recommendedChargeKwh must be positive");
            }
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message must not be blank");
            }
            recommendedChargeKwh = recommendedChargeKwh.setScale(ENERGY_SCALE, RoundingMode.HALF_UP);
        }
    }

    record ChargeEv(
            NegativePriceWindow window,
            BigDecimal recommendedChargeKwh,
            String message
    ) implements NegativePriceRecommendation {

        public ChargeEv {
            Objects.requireNonNull(window, "window must not be null");
            Objects.requireNonNull(recommendedChargeKwh, "recommendedChargeKwh must not be null");
            if (recommendedChargeKwh.signum() <= 0) {
                throw new IllegalArgumentException("recommendedChargeKwh must be positive");
            }
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message must not be blank");
            }
            recommendedChargeKwh = recommendedChargeKwh.setScale(ENERGY_SCALE, RoundingMode.HALF_UP);
        }
    }

    record ShiftAppliance(
            NegativePriceWindow window,
            String applianceId,
            String applianceName,
            String message
    ) implements NegativePriceRecommendation {

        public ShiftAppliance {
            Objects.requireNonNull(window, "window must not be null");
            if (applianceId == null || applianceId.isBlank()) {
                throw new IllegalArgumentException("applianceId must not be blank");
            }
            if (applianceName == null || applianceName.isBlank()) {
                throw new IllegalArgumentException("applianceName must not be blank");
            }
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message must not be blank");
            }
        }
    }

    record IncreaseConsumption(
            NegativePriceWindow window,
            String message
    ) implements NegativePriceRecommendation {

        public IncreaseConsumption {
            Objects.requireNonNull(window, "window must not be null");
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message must not be blank");
            }
        }
    }
}
