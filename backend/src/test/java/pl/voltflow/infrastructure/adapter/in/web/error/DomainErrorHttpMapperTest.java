package pl.voltflow.infrastructure.adapter.in.web.error;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import pl.voltflow.domain.model.common.DomainError;

import static org.assertj.core.api.Assertions.assertThat;

class DomainErrorHttpMapperTest {

    @Test
    void mapsValidationErrorTo400WithFieldProperty() {
        ResponseEntity<ProblemDetail> response = DomainErrorHttpMapper.toErrorResponse(
                new DomainError.ValidationError("baseLoadKw", "Base load must be >= 0"));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Validation Error");
        assertThat(response.getBody().getDetail()).isEqualTo("Base load must be >= 0");
        assertThat(response.getBody().getProperties()).containsEntry("field", "baseLoadKw");
    }

    @Test
    void mapsNotFoundErrorTo404WithResourceAndIdentifier() {
        ResponseEntity<ProblemDetail> response = DomainErrorHttpMapper.toErrorResponse(
                new DomainError.NotFoundError("HouseholdProfile", "abc-123", "Profile not found"));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties())
                .containsEntry("resource", "HouseholdProfile")
                .containsEntry("identifier", "abc-123");
    }

    @Test
    void mapsDomainLogicErrorsTo422Unprocessable() {
        DomainError[] errors = {
                new DomainError.PricingError("Missing slots"),
                new DomainError.SolarForecastError("Bad irradiance"),
                new DomainError.ScheduleError("Invalid schedule"),
                new DomainError.StatisticsError("Empty history")
        };

        for (DomainError error : errors) {
            ResponseEntity<ProblemDetail> response = DomainErrorHttpMapper.toErrorResponse(error);
            assertThat(response.getStatusCode().value()).isEqualTo(422);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getDetail()).isEqualTo(error.message());
        }
    }

    @Test
    void mapsExternalDataErrorTo502Or503WhenCircuitBreakerOpen() {
        ResponseEntity<ProblemDetail> upstreamError = DomainErrorHttpMapper.toErrorResponse(
                new DomainError.ExternalDataError("PSE", "Upstream HTTP 500"));
        ResponseEntity<ProblemDetail> openCircuit = DomainErrorHttpMapper.toErrorResponse(
                new DomainError.ExternalDataError("NBP", "Circuit breaker is OPEN for NBP"));

        assertThat(upstreamError.getStatusCode().value()).isEqualTo(502);
        assertThat(upstreamError.getBody()).isNotNull();
        assertThat(upstreamError.getBody().getProperties()).containsEntry("source", "PSE");

        assertThat(openCircuit.getStatusCode().value()).isEqualTo(503);
        assertThat(openCircuit.getBody()).isNotNull();
        assertThat(openCircuit.getBody().getProperties()).containsEntry("source", "NBP");
    }
}
