package pl.voltflow.infrastructure.adapter.out.external.pse;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * JSON response DTO for PSE API v2 {@code /api/pdgsz} (Kompas Energetyczny hourly grid load forecast).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PseCompassResponse(
        @JsonProperty("value") List<Entry> value
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(
            @JsonProperty("usage_fcst") Integer usageFcst,
            @JsonProperty("business_date") String businessDate,
            @JsonProperty("dtime") String dtime,
            @JsonProperty("udtczas") String udtczas
    ) {
        public String sortKey() {
            if (dtime != null && !dtime.isBlank()) {
                return dtime;
            }
            return udtczas != null ? udtczas : "";
        }
    }
}
