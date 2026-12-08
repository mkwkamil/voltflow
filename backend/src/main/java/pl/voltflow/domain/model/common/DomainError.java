package pl.voltflow.domain.model.common;

import java.util.Objects;

/**
 * Closed hierarchy of domain-level errors returned explicitly via Vavr Either.
 */
public sealed interface DomainError {

    String message();

    record ValidationError(String field, String message) implements DomainError {
        public ValidationError {
            Objects.requireNonNull(field, "field must not be null");
            Objects.requireNonNull(message, "message must not be null");
        }
    }

    record PricingError(String message) implements DomainError {
        public PricingError {
            Objects.requireNonNull(message, "message must not be null");
        }
    }

    record SolarForecastError(String message) implements DomainError {
        public SolarForecastError {
            Objects.requireNonNull(message, "message must not be null");
        }
    }

    record ScheduleError(String message) implements DomainError {
        public ScheduleError {
            Objects.requireNonNull(message, "message must not be null");
        }
    }

    record StatisticsError(String message) implements DomainError {
        public StatisticsError {
            Objects.requireNonNull(message, "message must not be null");
        }
    }

    record ExternalDataError(String source, String message) implements DomainError {
        public ExternalDataError {
            Objects.requireNonNull(source, "source must not be null");
            Objects.requireNonNull(message, "message must not be null");
        }
    }

    record NotFoundError(String resource, String identifier, String message) implements DomainError {
        public NotFoundError {
            Objects.requireNonNull(resource, "resource must not be null");
            Objects.requireNonNull(identifier, "identifier must not be null");
            Objects.requireNonNull(message, "message must not be null");
        }
    }
}
