package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import io.vavr.control.Either;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.Money;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.NegativePriceRecommendation;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ChargeEv;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ChargeStorage;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.IncreaseConsumption;
import pl.voltflow.domain.model.market.NegativePriceRecommendation.ShiftAppliance;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.model.schedule.ScheduleSlot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DailySchedulePersistenceMapperTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);

    private final DailySchedulePersistenceMapper mapper = new DailySchedulePersistenceMapper();

    @Test
    void full96SlotScheduleWithAllRecommendationVariantsSurvivesRoundTrip() {
        DailySchedule schedule = fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE);

        DailyScheduleEntity entity = mapper.toEntity(schedule);
        Either<DomainError, DailySchedule> back = mapper.toDomain(entity);

        assertThat(back.isRight()).as("expected Right but got %s", back).isTrue();
        assertThat(back.get()).isEqualTo(schedule);
        assertThat(back.get().slots()).hasSize(96);
        assertThat(back.get().summary().netCostPln().isNegative()).isTrue();
        assertThat(back.get().recommendations()).extracting(r -> r.getClass().getSimpleName())
                .containsExactly("ChargeStorage", "ChargeEv", "ShiftAppliance", "IncreaseConsumption");
    }

    @Test
    void scheduleIsWrittenToRowsWithSummaryAndOrderedRecommendations() {
        DailySchedule schedule = fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE);

        DailyScheduleEntity entity = mapper.toEntity(schedule);

        assertThat(entity.getId()).isEqualTo(schedule.id());
        assertThat(entity.getHouseholdProfileId()).isEqualTo(schedule.householdProfileId());
        assertThat(entity.getScheduleDate()).isEqualTo(DATE);
        assertThat(entity.getOptimizationMode()).isEqualTo("MAX_SELF_CONSUMPTION");
        assertThat(entity.getNetCostPln()).isEqualByComparingTo(schedule.summary().netCostPln().amount());
        assertThat(entity.getSlots()).hasSize(96).allSatisfy(slot -> assertThat(slot.getSchedule()).isSameAs(entity));
        assertThat(entity.getSlots().get(50).getActiveAppliances()).isEqualTo("Pralka\\, 60°C,Zmywarka");
        assertThat(entity.getSlots().get(0).getActiveAppliances()).isEmpty();
        assertThat(entity.getSlots().get(7).getGridLoadStatus()).isEqualTo("SAVING_REQUIRED");

        List<ScheduleRecommendationEntity> recs = entity.getRecommendations();
        assertThat(recs).extracting(ScheduleRecommendationEntity::getRecommendationOrder).containsExactly(0, 1, 2, 3);
        assertThat(recs).extracting(ScheduleRecommendationEntity::getRecommendationType)
                .containsExactly("CHARGE_STORAGE", "CHARGE_EV", "SHIFT_APPLIANCE", "INCREASE_CONSUMPTION");
        assertThat(recs.get(0).getRecommendedChargeKwh()).isEqualByComparingTo("6");
        assertThat(recs.get(0).getApplianceId()).isNull();
        assertThat(recs.get(2).getApplianceId()).isEqualTo("washer");
        assertThat(recs.get(2).getRecommendedChargeKwh()).isNull();
        assertThat(recs.get(3).getRecommendedChargeKwh()).isNull();
        assertThat(recs).allSatisfy(rec -> {
            assertThat(rec.getStartSlot()).isEqualTo(48);
            assertThat(rec.getSlotCount()).isEqualTo(8);
        });
    }

    @Test
    void recommendationsAreReadInStoredOrderEvenIfRowsAreShuffled() {
        DailyScheduleEntity entity = mapper.toEntity(fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE));
        java.util.Collections.reverse(entity.getRecommendations());

        assertThat(mapper.toDomain(entity).get().recommendations()).extracting(r -> r.getClass().getSimpleName())
                .containsExactly("ChargeStorage", "ChargeEv", "ShiftAppliance", "IncreaseConsumption");
    }

    @Test
    void updateEntityReplacesSlotsAndRecommendations() {
        UUID id = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        DailyScheduleEntity entity = mapper.toEntity(fullSchedule(id, profileId, DATE));
        DailySchedule withoutRecommendations = DailySchedule.of(
                id, profileId, DATE, OptimizationMode.LOWEST_COST, slots(DATE), List.of()).get();

        mapper.updateEntity(entity, withoutRecommendations);

        assertThat(entity.getSlots()).hasSize(96);
        assertThat(entity.getRecommendations()).isEmpty();
        assertThat(entity.getOptimizationMode()).isEqualTo("LOWEST_COST");
        assertThat(mapper.toDomain(entity).get()).isEqualTo(withoutRecommendations);
    }

    @Test
    void activeAppliancesEncodingRoundTripsSeparatorsAndEscapes() {
        List<List<String>> cases = List.of(
                List.of(),
                List.of("Pralka"),
                List.of("Pralka", "Zmywarka"),
                List.of("a,b", "c\\d", "e\\,f", ",", "\\"));

        for (List<String> appliances : cases) {
            String encoded = DailySchedulePersistenceMapper.encodeAppliances(appliances);
            assertThat(DailySchedulePersistenceMapper.decodeAppliances(encoded)).isEqualTo(appliances);
        }
        assertThat(DailySchedulePersistenceMapper.encodeAppliances(List.of())).isEmpty();
        assertThat(DailySchedulePersistenceMapper.decodeAppliances(null)).isEmpty();
    }

    @Test
    void unknownRecommendationTypeGivesExternalDataError() {
        DailyScheduleEntity entity = mapper.toEntity(fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE));
        entity.getRecommendations().get(1).setRecommendationType("BUY_CRYPTO");

        assertPostgresError(mapper.toDomain(entity));
    }

    @Test
    void missingSlotRowGivesExternalDataError() {
        DailyScheduleEntity entity = mapper.toEntity(fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE));
        entity.getSlots().remove(95);

        assertPostgresError(mapper.toDomain(entity));
    }

    @Test
    void unknownGridStatusOrModeGivesExternalDataError() {
        DailyScheduleEntity badStatus = mapper.toEntity(fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE));
        badStatus.getSlots().get(3).setGridLoadStatus("BLACKOUT");
        DailyScheduleEntity badMode = mapper.toEntity(fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DATE));
        badMode.setOptimizationMode("RANDOM");

        assertPostgresError(mapper.toDomain(badStatus));
        assertPostgresError(mapper.toDomain(badMode));
    }

    private static void assertPostgresError(Either<DomainError, DailySchedule> result) {
        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOfSatisfying(DomainError.ExternalDataError.class,
                error -> assertThat(error.source()).isEqualTo("POSTGRESQL"));
    }

    /**
     * 96 slots: night import, midday PV surplus exported (negative net cost), appliances running at slot 50-51.
     */
    static DailySchedule fullSchedule(UUID id, UUID profileId, LocalDate date) {
        NegativePriceWindow window = new NegativePriceWindow(
                date, 48, 55, new BigDecimal("-0.1500"), new BigDecimal("-0.1000"), 8);
        List<NegativePriceRecommendation> recommendations = List.of(
                new ChargeStorage(window, new BigDecimal("6"), "Charge the home battery with up to 6 kWh"),
                new ChargeEv(window, new BigDecimal("11"), "Charge the electric vehicle with up to 11 kWh"),
                new ShiftAppliance(window, "washer", "Pralka", "Run Pralka between 12:00-14:00"),
                new IncreaseConsumption(window, "Shift flexible consumption to 12:00-14:00"));
        return DailySchedule.of(id, profileId, date, OptimizationMode.MAX_SELF_CONSUMPTION, slots(date), recommendations)
                .get();
    }

    static List<ScheduleSlot> slots(LocalDate date) {
        List<ScheduleSlot> slots = new ArrayList<>();
        for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
            boolean sunny = i >= 40 && i < 64;
            List<String> active = i == 50 ? List.of("Pralka, 60°C", "Zmywarka") : i == 51 ? List.of("Pralka, 60°C") : List.of();
            slots.add(new ScheduleSlot(
                    new TimeSlot(date, i),
                    new BigDecimal(sunny ? "1.2" : "0"),
                    new BigDecimal("0.0875"),
                    new BigDecimal(i == 50 || i == 51 ? "0.5" : "0"),
                    new BigDecimal(i >= 88 ? "2.75" : "0"),
                    new BigDecimal(sunny ? "0.25" : "0"),
                    new BigDecimal(i >= 72 && i < 80 ? "0.3" : "0"),
                    new BigDecimal(sunny ? "70" : "40"),
                    new BigDecimal(sunny ? "0" : "0.0875"),
                    new BigDecimal(sunny ? "0.8" : "0"),
                    Money.pln(sunny ? "0" : "0.06"),
                    Money.pln(sunny ? "0.30" : "0"),
                    Money.pln(sunny ? "-0.30" : "0.06"),
                    Money.eur(sunny ? "-0.07" : "0.01"),
                    i % 7 == 0 ? GridLoadStatus.SAVING_REQUIRED : GridLoadStatus.NORMAL,
                    active));
        }
        return slots;
    }
}
