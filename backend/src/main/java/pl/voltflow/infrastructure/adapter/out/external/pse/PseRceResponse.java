package pl.voltflow.infrastructure.adapter.out.external.pse;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/**
 * JSON response DTO for PSE API v2 {@code /api/rce-pln} (15-minute RCE prices in PLN/MWh).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PseRceResponse(
        @JsonProperty("value") List<Entry> value
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(
            @JsonProperty("rce_pln") BigDecimal rcePln,
            @JsonProperty("business_date") String businessDate,
            @JsonProperty("dtime") String dtime,
            @JsonProperty("udtczas") String udtczas,
            @JsonProperty("period") String period
    ) {
        public String sortKey() {
            if (dtime != null && !dtime.isBlank()) {
                return dtime;
            }
            if (udtczas != null && !udtczas.isBlank()) {
                return udtczas;
            }
            return period != null ? period : "";
        }
    }
}
