package pl.voltflow.domain.model.common;

import io.vavr.control.Either;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Geographic coordinates used for solar irradiance forecasting.
 */
public record GeoLocation(BigDecimal latitude, BigDecimal longitude) {

    private static final BigDecimal MIN_LAT = new BigDecimal("-90");
    private static final BigDecimal MAX_LAT = new BigDecimal("90");
    private static final BigDecimal MIN_LON = new BigDecimal("-180");
    private static final BigDecimal MAX_LON = new BigDecimal("180");

    public GeoLocation {
        Objects.requireNonNull(latitude, "latitude must not be null");
        Objects.requireNonNull(longitude, "longitude must not be null");
        if (latitude.compareTo(MIN_LAT) < 0 || latitude.compareTo(MAX_LAT) > 0) {
            throw new IllegalArgumentException(
                    "Latitude must be in range [-90, 90], got: " + latitude);
        }
        if (longitude.compareTo(MIN_LON) < 0 || longitude.compareTo(MAX_LON) > 0) {
            throw new IllegalArgumentException(
                    "Longitude must be in range [-180, 180], got: " + longitude);
        }
    }

    public static Either<DomainError, GeoLocation> of(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null) {
            return Either.left(new DomainError.ValidationError("latitude", "Latitude must not be null"));
        }
        if (longitude == null) {
            return Either.left(new DomainError.ValidationError("longitude", "Longitude must not be null"));
        }
        if (latitude.compareTo(MIN_LAT) < 0 || latitude.compareTo(MAX_LAT) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "latitude",
                    "Latitude must be in range [-90, 90], got: " + latitude));
        }
        if (longitude.compareTo(MIN_LON) < 0 || longitude.compareTo(MAX_LON) > 0) {
            return Either.left(new DomainError.ValidationError(
                    "longitude",
                    "Longitude must be in range [-180, 180], got: " + longitude));
        }
        return Either.right(new GeoLocation(latitude, longitude));
    }

    public static Either<DomainError, GeoLocation> of(double latitude, double longitude) {
        if (!Double.isFinite(latitude)) {
            return Either.left(new DomainError.ValidationError("latitude", "Latitude must be finite"));
        }
        if (!Double.isFinite(longitude)) {
            return Either.left(new DomainError.ValidationError("longitude", "Longitude must be finite"));
        }
        return of(BigDecimal.valueOf(latitude), BigDecimal.valueOf(longitude));
    }
}
