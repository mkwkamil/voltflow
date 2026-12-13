package pl.voltflow.infrastructure.adapter.out.external.pse;

import io.vavr.control.Either;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * HTTP adapter implementing {@link EnergyMarketPort} against PSE API v2
 * ({@code /api/rce-pln} 15-minute RCE prices + {@code /api/pdgsz} Energy Compass).
 *
 * <p>Degrades gracefully to {@link GridLoadStatus#NORMAL} when the Energy Compass endpoint is unavailable
 * or empty, and normalizes DST days (92 or 100 slots) to the fixed 96-slot domain model.
 */
public final class PseEnergyMarketAdapter implements EnergyMarketPort {

    public static final String INSTANCE_NAME = "pse";
    public static final String COMPASS_INSTANCE_NAME = "pse-compass";
    public static final String SOURCE = "PSE";

    private static final int MIN_DST_SLOTS = 92;
    private static final int SLOTS_PER_HOUR = 4;

    private final RestClient restClient;
    private final ResilientCallExecutor callExecutor;

    public PseEnergyMarketAdapter(RestClient restClient, ResilientCallExecutor callExecutor) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.callExecutor = Objects.requireNonNull(callExecutor, "callExecutor must not be null");
    }

    @Override
    public Either<DomainError, List<EnergyPriceSlot>> fetchDailyPrices(LocalDate date) {
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Market price date must not be null"));
        }
        String filter = "business_date eq '%s'".formatted(date.format(DateTimeFormatter.ISO_LOCAL_DATE));

        return fetchRcePrices(filter)
                .flatMap(rceEntries -> normalizePrices(rceEntries).map(normalizedPrices -> {
                    List<GridLoadStatus> statuses = fetchCompassStatusesWithFallback(filter);
                    List<EnergyPriceSlot> slots = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
                    for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
                        slots.add(new EnergyPriceSlot(
                                new TimeSlot(date, i),
                                normalizedPrices.get(i),
                                statuses.get(i)
                        ));
                    }
                    return List.copyOf(slots);
                }));
    }

    private Either<DomainError, List<PseRceResponse.Entry>> fetchRcePrices(String filter) {
        return callExecutor.execute(INSTANCE_NAME, SOURCE, () ->
                restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/api/rce-pln")
                                .queryParam("$filter", filter)
                                .build())
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(PseRceResponse.class)
        ).flatMap(response -> {
            if (response == null || response.value() == null || response.value().isEmpty()) {
                return Either.left(new DomainError.ExternalDataError(
                        SOURCE, "Empty RCE price response from PSE"));
            }
            return Either.right(response.value());
        });
    }

    private List<GridLoadStatus> fetchCompassStatusesWithFallback(String filter) {
        Either<DomainError, PseCompassResponse> compassResult = callExecutor.execute(
                COMPASS_INSTANCE_NAME,
                SOURCE,
                () -> restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/api/pdgsz")
                                .queryParam("$filter", filter)
                                .build())
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(PseCompassResponse.class)
        );
        if (compassResult.isLeft()
                || compassResult.get() == null
                || compassResult.get().value() == null
                || compassResult.get().value().isEmpty()) {
            return allNormalStatuses();
        }
        return expandHourlyCompassTo96Slots(compassResult.get().value());
    }

    private static Either<DomainError, List<BigDecimal>> normalizePrices(List<PseRceResponse.Entry> entries) {
        List<PseRceResponse.Entry> validEntries = new ArrayList<>(entries.size());
        for (PseRceResponse.Entry entry : entries) {
            if (entry == null || entry.rcePln() == null) {
                return Either.left(new DomainError.ExternalDataError(
                        SOURCE, "PSE RCE entry is missing rce_pln value"));
            }
            validEntries.add(entry);
        }
        if (validEntries.size() < MIN_DST_SLOTS) {
            return Either.left(new DomainError.ExternalDataError(
                    SOURCE,
                    "Incomplete PSE RCE data: expected at least %d slots, got %d"
                            .formatted(MIN_DST_SLOTS, validEntries.size())
            ));
        }

        boolean hasSortKeys = validEntries.getFirst().sortKey() != null && !validEntries.getFirst().sortKey().isBlank();
        if (hasSortKeys) {
            validEntries.sort((a, b) -> a.sortKey().compareTo(b.sortKey()));
        }

        List<BigDecimal> normalized = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        int limit = Math.min(validEntries.size(), TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < limit; i++) {
            normalized.add(validEntries.get(i).rcePln());
        }
        // Spring DST (92 slots): duplicate the last available values up to 96 slots
        int sourceSize = normalized.size();
        while (normalized.size() < TimeSlot.SLOTS_PER_DAY) {
            int offset = (normalized.size() - sourceSize) % SLOTS_PER_HOUR;
            int copyFrom = Math.max(0, sourceSize - SLOTS_PER_HOUR + offset);
            normalized.add(normalized.get(copyFrom));
        }
        return Either.right(normalized);
    }

    private static List<GridLoadStatus> expandHourlyCompassTo96Slots(List<PseCompassResponse.Entry> entries) {
        List<PseCompassResponse.Entry> sorted = new ArrayList<>(entries.size());
        for (PseCompassResponse.Entry entry : entries) {
            if (entry != null) {
                sorted.add(entry);
            }
        }
        if (sorted.isEmpty()) {
            return allNormalStatuses();
        }
        if (!sorted.getFirst().sortKey().isBlank()) {
            sorted.sort((a, b) -> a.sortKey().compareTo(b.sortKey()));
        }

        List<GridLoadStatus> slots = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        for (PseCompassResponse.Entry entry : sorted) {
            GridLoadStatus status = mapUsageForecast(entry.usageFcst());
            for (int q = 0; q < SLOTS_PER_HOUR && slots.size() < TimeSlot.SLOTS_PER_DAY; q++) {
                slots.add(status);
            }
        }
        while (slots.size() < TimeSlot.SLOTS_PER_DAY) {
            slots.add(GridLoadStatus.NORMAL);
        }
        return slots;
    }

    static GridLoadStatus mapUsageForecast(Integer code) {
        if (code == null) {
            return GridLoadStatus.NORMAL;
        }
        return switch (code) {
            case 0 -> GridLoadStatus.RECOMMENDED_USE;
            case 1 -> GridLoadStatus.NORMAL;
            case 2 -> GridLoadStatus.SAVING_RECOMMENDED;
            case 3 -> GridLoadStatus.SAVING_REQUIRED;
            default -> GridLoadStatus.NORMAL;
        };
    }

    private static List<GridLoadStatus> allNormalStatuses() {
        List<GridLoadStatus> statuses = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            statuses.add(GridLoadStatus.NORMAL);
        }
        return statuses;
    }
}
