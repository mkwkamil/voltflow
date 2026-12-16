package pl.voltflow.infrastructure.adapter.in.web.statistics;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.analytics.MetricStats;
import pl.voltflow.domain.port.in.GetHistoricalStatsUseCase;
import pl.voltflow.infrastructure.adapter.in.web.error.DomainErrorHttpMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * REST controller exposing historical statistics (average, median, min, max) for a household profile.
 */
// TODO(stage3-merge): remove @ConditionalOnBean once feature/optimization-engine is merged
@ConditionalOnBean(GetHistoricalStatsUseCase.class)
@RestController
@RequestMapping("/api/v1/statistics")
public class StatisticsController {

    private final GetHistoricalStatsUseCase getHistoricalStatsUseCase;

    public StatisticsController(GetHistoricalStatsUseCase getHistoricalStatsUseCase) {
        this.getHistoricalStatsUseCase = getHistoricalStatsUseCase;
    }

    @GetMapping
    public ResponseEntity<?> getStatistics(
            @RequestParam UUID profileId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return getHistoricalStatsUseCase.getStatistics(profileId, from, to)
                .fold(
                        DomainErrorHttpMapper::toErrorResponse,
                        stats -> ResponseEntity.ok(toResponse(stats))
                );
    }

    private static HistoricalStatisticsResponse toResponse(HistoricalStatistics stats) {
        return new HistoricalStatisticsResponse(
                stats.daysCount(),
                stats.fromDate(),
                stats.toDate(),
                toMetricDto(stats.netCostPln()),
                toMetricDto(stats.netCostEur()),
                toMetricDto(stats.selfConsumptionRatio()),
                toMetricDto(stats.pvProductionKwh()),
                toMetricDto(stats.gridImportKwh())
        );
    }

    private static MetricStatsDto toMetricDto(MetricStats m) {
        return new MetricStatsDto(m.average(), m.median(), m.min(), m.max());
    }

    public record HistoricalStatisticsResponse(
            int daysCount,
            LocalDate fromDate,
            LocalDate toDate,
            MetricStatsDto netCostPln,
            MetricStatsDto netCostEur,
            MetricStatsDto selfConsumptionRatio,
            MetricStatsDto pvProductionKwh,
            MetricStatsDto gridImportKwh
    ) {
    }

    public record MetricStatsDto(
            BigDecimal average,
            BigDecimal median,
            BigDecimal min,
            BigDecimal max
    ) {
    }
}
