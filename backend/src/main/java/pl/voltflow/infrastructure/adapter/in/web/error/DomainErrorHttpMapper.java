package pl.voltflow.infrastructure.adapter.in.web.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import pl.voltflow.domain.model.common.DomainError;

import java.net.URI;
import java.util.Objects;

/**
 * Exhaustively maps {@link DomainError} sealed hierarchy variants to RFC 7807 {@link ProblemDetail} responses.
 */
public final class DomainErrorHttpMapper {

    private static final HttpStatus UNPROCESSABLE = HttpStatus.valueOf(422);

    private DomainErrorHttpMapper() {
    }

    public static ResponseEntity<ProblemDetail> toErrorResponse(DomainError error) {
        Objects.requireNonNull(error, "error must not be null");
        ProblemDetail problem = toProblemDetail(error);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    public static ProblemDetail toProblemDetail(DomainError error) {
        Objects.requireNonNull(error, "error must not be null");
        return switch (error) {
            case DomainError.ValidationError e -> {
                ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Validation Error", e.message(), "validation");
                detail.setProperty("field", e.field());
                yield detail;
            }
            case DomainError.NotFoundError e -> {
                ProblemDetail detail = problem(HttpStatus.NOT_FOUND, "Resource Not Found", e.message(), "not-found");
                detail.setProperty("resource", e.resource());
                detail.setProperty("identifier", e.identifier());
                yield detail;
            }
            case DomainError.PricingError e ->
                    problem(UNPROCESSABLE, "Pricing Error", e.message(), "pricing");
            case DomainError.SolarForecastError e ->
                    problem(UNPROCESSABLE, "Solar Forecast Error", e.message(), "solar-forecast");
            case DomainError.ScheduleError e ->
                    problem(UNPROCESSABLE, "Schedule Error", e.message(), "schedule");
            case DomainError.StatisticsError e ->
                    problem(UNPROCESSABLE, "Statistics Error", e.message(), "statistics");
            case DomainError.ExternalDataError e -> {
                HttpStatus status = e.message().contains("OPEN")
                        ? HttpStatus.SERVICE_UNAVAILABLE
                        : HttpStatus.BAD_GATEWAY;
                ProblemDetail detail = problem(status, "External Service Error", e.message(), "external-data");
                detail.setProperty("source", e.source());
                yield detail;
            }
        };
    }

    private static ProblemDetail problem(HttpStatus status, String title, String message, String typeSlug) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setTitle(title);
        detail.setType(URI.create("urn:voltflow:error:" + typeSlug));
        return detail;
    }
}
