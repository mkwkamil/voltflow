package pl.voltflow.infrastructure.adapter.out.export;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduleExportAdapterTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ScheduleExportAdapter adapter = new ScheduleExportAdapter(objectMapper);

    @Test
    void exportsScheduleToCsvWithHeader96RowsAndEscapedAppliances() {
        DailySchedule schedule = sampleSchedule();

        Either<DomainError, ExportedSchedule> result = adapter.export(schedule, ExportFormat.CSV);

        assertThat(result.isRight()).isTrue();
        ExportedSchedule exported = result.get();
        assertThat(exported.fileName()).isEqualTo("voltflow-schedule-2026-06-15-lowest_cost.csv");
        assertThat(exported.format()).isEqualTo(ExportFormat.CSV);

        String csv = new String(exported.content(), StandardCharsets.UTF_8);
        String[] lines = csv.split("\n");
        assertThat(lines).hasSize(97); // 1 header + 96 slots
        assertThat(lines[0]).isEqualTo(ScheduleExportAdapter.CSV_HEADER);
        assertThat(lines[1]).startsWith("0,00:00,00:15,");
        assertThat(lines[1]).contains("\"Dishwasher, Eco;Washer\"");
        assertThat(lines[96]).startsWith("95,23:45,00:00,");
    }

    @Test
    void exportsScheduleToValidJsonWithSummarySlotsAndRecommendations() {
        DailySchedule schedule = sampleSchedule();

        Either<DomainError, ExportedSchedule> result = adapter.export(schedule, ExportFormat.JSON);

        assertThat(result.isRight()).isTrue();
        ExportedSchedule exported = result.get();
        assertThat(exported.fileName()).isEqualTo("voltflow-schedule-2026-06-15-lowest_cost.json");
        assertThat(exported.format()).isEqualTo(ExportFormat.JSON);

        JsonNode root = objectMapper.readTree(exported.content());
        assertThat(root.get("date").asString()).isEqualTo("2026-06-15");
        assertThat(root.get("mode").asString()).isEqualTo("LOWEST_COST");
        assertThat(root.get("slots").size()).isEqualTo(96);
        assertThat(root.get("recommendations").size()).isEqualTo(1);
        assertThat(root.get("recommendations").get(0).get("type").asString()).isEqualTo("CHARGE_STORAGE");
        assertThat(root.get("summary").get("netCostPln").decimalValue()).isEqualByComparingTo("9.60");
    }

    @Test
    void rejectsNullScheduleOrFormatWithValidationError() {
        DailySchedule schedule = sampleSchedule();

        Either<DomainError, ExportedSchedule> nullSchedule = adapter.export(null, ExportFormat.CSV);
        Either<DomainError, ExportedSchedule> nullFormat = adapter.export(schedule, null);

        assertThat(nullSchedule.isLeft()).isTrue();
        assertThat(nullSchedule.getLeft()).isInstanceOf(DomainError.ValidationError.class);
        assertThat(nullFormat.isLeft()).isTrue();
        assertThat(nullFormat.getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    private static DailySchedule sampleSchedule() {
        List<ScheduleSlot> slots = new ArrayList<>(TimeSlot.SLOTS_PER_DAY);
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            List<String> active = i == 0 ? List.of("Dishwasher, Eco", "Washer") : List.of();
            slots.add(new ScheduleSlot(
                    new TimeSlot(DATE, i),
                    BigDecimal.ZERO,
                    new BigDecimal("0.1000"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    new BigDecimal("50.0000"),
                    new BigDecimal("0.1000"),
                    BigDecimal.ZERO,
                    Money.pln("0.10"),
                    Money.pln("0.00"),
                    Money.pln("0.10"),
                    Money.eur("0.02"),
                    GridLoadStatus.NORMAL,
                    active
            ));
        }
        NegativePriceWindow window = NegativePriceWindow.of(
                DATE, 48, 51, new BigDecimal("-0.1000"), new BigDecimal("-0.0800")
        ).get();
        List<NegativePriceRecommendation> recs = List.of(
                new NegativePriceRecommendation.ChargeStorage(window, new BigDecimal("4.0000"), "Charge battery")
        );
        return DailySchedule.of(
                UUID.randomUUID(),
                UUID.randomUUID(),
                DATE,
                OptimizationMode.LOWEST_COST,
                slots,
                recs
        ).get();
    }
}
