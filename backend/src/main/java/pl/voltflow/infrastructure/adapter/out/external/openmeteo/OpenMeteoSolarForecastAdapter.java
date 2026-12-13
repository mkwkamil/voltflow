package pl.voltflow.infrastructure.adapter.out.external.openmeteo;

import io.vavr.control.Either;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * HTTP adapter implementing {@link SolarForecastPort} against the Open-Meteo 15-minute forecast API.
 * Prefers {@code global_tilted_irradiance} ({@link IrradianceType#GLOBAL_TILTED}) and falls back to
 * {@code shortwave_radiation} ({@link IrradianceType#HORIZONTAL}) when tilted values are unavailable.
 */
public final class OpenMeteoSolarForecastAdapter implements SolarForecastPort {

    public static final String INSTANCE_NAME = "open-meteo";
    public static final String SOURCE = "OPEN_METEO";

    private static final int MIN_DST_SLOTS = 92;
    private static final int SOUTH_AZIMUTH = 180;
    private static final String TIMEZONE = "Europe/Warsaw";
    private static final String MINUTELY_15_FIELDS = "global_tilted_irradiance,shortwave_radiation";

    private final RestClient restClient;
    private final ResilientCallExecutor callExecutor;

    public OpenMeteoSolarForecastAdapter(RestClient restClient, ResilientCallExecutor callExecutor) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.callExecutor = Objects.requireNonNull(callExecutor, "callExecutor must not be null");
    }

    @Override
    public Either<DomainError, List<SolarIrradianceSlot>> fetchDailyIrradiance(
            GeoLocation location,
            PvInstallation pvInstallation,
            LocalDate date
    ) {
        if (location == null) {
            return Either.left(new DomainError.ValidationError("location", "GeoLocation must not be null"));
        }
        if (pvInstallation == null) {
            return Either.left(new DomainError.ValidationError("pvInstallation", "PvInstallation must not be null"));
        }
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Forecast date must not be null"));
        }

        int openMeteoAzimuth = toOpenMeteoAzimuth(pvInstallation.azimuthDegrees());
        String formattedDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE);

        return callExecutor.execute(INSTANCE_NAME, SOURCE, () ->
                restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/v1/forecast")
                                .queryParam("latitude", location.latitude().toPlainString())
                                .queryParam("longitude", location.longitude().toPlainString())
                                .queryParam("minutely_15", MINUTELY_15_FIELDS)
                                .queryParam("tilt", pvInstallation.tiltDegrees())
                                .queryParam("azimuth", openMeteoAzimuth)
                                .queryParam("start_date", formattedDate)
                                .queryParam("end_date", formattedDate)
                                .queryParam("timezone", TIMEZONE)
                                .build())
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(OpenMeteoForecastResponse.class)
        ).flatMap(response -> mapResponse(response, date));
    }

    static int toOpenMeteoAzimuth(int domainAzimuthDegrees) {
        return domainAzimuthDegrees - SOUTH_AZIMUTH;
    }

    private static Either<DomainError, List<SolarIrradianceSlot>> mapResponse(
            OpenMeteoForecastResponse response,
            LocalDate date
    ) {
        if (response == null || response.minutely15() == null) {
            return Either.left(new DomainError.ExternalDataError(
                    SOURCE, "Missing minutely_15 section in Open-Meteo response"));
        }
        OpenMeteoForecastResponse.Minutely15 data = response.minutely15();

        List<BigDecimal> values;
        IrradianceType type;
        if (hasUsableValues(data.globalTiltedIrradiance())) {
            values = data.globalTiltedIrradiance();
            type = IrradianceType.GLOBAL_TILTED;
        } else if (hasUsableValues(data.shortwaveRadiation())) {
            values = data.shortwaveRadiation();
            type = IrradianceType.HORIZONTAL;
        } else {
            return Either.left(new DomainError.ExternalDataError(
                    SOURCE, "Neither global_tilted_irradiance nor shortwave_radiation is available"));
        }

        if (values.size() < MIN_DST_SLOTS) {
            return Either.left(new DomainError.ExternalDataError(
                    SOURCE,
                    "Incomplete Open-Meteo forecast: expected at least %d slots, got %d"
                            .formatted(MIN_DST_SLOTS, values.size())
            ));
        }

        List<BigDecimal> normalized = normalizeTo96(values);
        List<SolarIrradianceSlot> slots = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            BigDecimal raw = normalized.get(i);
            BigDecimal clamped = raw == null || raw.signum() < 0 ? BigDecimal.ZERO : raw;
            slots.add(new SolarIrradianceSlot(new TimeSlot(date, i), clamped, type));
        }
        return Either.right(List.copyOf(slots));
    }

    private static boolean hasUsableValues(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) {
            return false;
        }
        for (BigDecimal value : values) {
            if (value != null) {
                return true;
            }
        }
        return false;
    }

    private static List<BigDecimal> normalizeTo96(List<BigDecimal> values) {
        List<BigDecimal> normalized = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        int limit = Math.min(values.size(), TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < limit; i++) {
            normalized.add(values.get(i));
        }
        BigDecimal padValue = normalized.getLast();
        while (normalized.size() < TimeSlot.SLOTS_PER_DAY) {
            normalized.add(padValue);
        }
        return normalized;
    }
}
