package pl.voltflow.infrastructure.adapter.out.external.openmeteo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/**
 * JSON response DTO for Open-Meteo {@code /v1/forecast} 15-minute solar irradiance queries.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenMeteoForecastResponse(
        @JsonProperty("minutely_15") Minutely15 minutely15
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Minutely15(
            @JsonProperty("time") List<String> time,
            @JsonProperty("global_tilted_irradiance") List<BigDecimal> globalTiltedIrradiance,
            @JsonProperty("shortwave_radiation") List<BigDecimal> shortwaveRadiation
    ) {
    }
}
