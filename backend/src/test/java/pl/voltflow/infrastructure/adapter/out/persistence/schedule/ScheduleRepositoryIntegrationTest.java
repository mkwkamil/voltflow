package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Schedule persistence against a real PostgreSQL with the Flyway schema. Every test works on its own freshly
 * saved household profile, which is deleted afterwards (ON DELETE CASCADE removes its schedules, slots and
 * recommendations).
 */
@SpringBootTest
class ScheduleRepositoryIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 15);

    @Autowired
    private ScheduleRepositoryPort schedules;

    @Autowired
    private HouseholdProfileRepositoryPort profiles;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID profileId;

    @BeforeEach
    void saveHouseholdProfile() {
        profileId = UUID.randomUUID();
        profiles.save(new HouseholdProfile(
                profileId,
                "Dom testowy",
                new GeoLocation(new BigDecimal("52.229676"), new BigDecimal("21.012229")),
                new BigDecimal("0.35"),
                Option.none(),
                Option.none(),
                Option.none(),
                List.of(),
                new FlatTariff("G11", new BigDecimal("0.30")),
                new VatRate(new BigDecimal("0.2300")))).get();
    }

    @AfterEach
    void deleteHouseholdProfile() {
        jdbc.update("DELETE FROM household_profiles WHERE id = ?", profileId);
    }

    @Test
    void savesAndReadsFull96SlotScheduleWithRecommendations() {
        DailySchedule schedule = DailySchedulePersistenceMapperTest.fullSchedule(UUID.randomUUID(), profileId, DAY);

        Either<DomainError, DailySchedule> saved = schedules.save(schedule);
        DailySchedule found = schedules.findById(schedule.id()).get().get();

        assertThat(saved.isRight()).as("save: %s", saved).isTrue();
        assertThat(found).isEqualTo(schedule);
        assertThat(found.slots()).hasSize(96);
        for (int i = 0; i < 96; i++) {
            assertThat(found.slots().get(i).slot().index()).isEqualTo(i);
        }
        assertThat(found.summary()).isEqualTo(schedule.summary());
        assertThat(found.summary().netCostPln().isNegative()).isTrue();
        assertThat(found.recommendations()).isEqualTo(schedule.recommendations());
        assertThat(found.slots().get(50).activeAppliances()).containsExactly("Pralka, 60°C", "Zmywarka");
    }

    @Test
    void missingScheduleGivesEmptyOption() {
        Either<DomainError, Option<DailySchedule>> found = schedules.findById(UUID.randomUUID());

        assertThat(found.isRight()).isTrue();
        assertThat(found.get().isEmpty()).isTrue();
    }

    @Test
    void savingSameScheduleIdAgainOverwritesSlotsAndRecommendations() {
        UUID id = UUID.randomUUID();
        schedules.save(DailySchedulePersistenceMapperTest.fullSchedule(id, profileId, DAY)).get();
        DailySchedule recalculated = DailySchedule.of(id, profileId, DAY, OptimizationMode.GRID_RELIEF,
                DailySchedulePersistenceMapperTest.slots(DAY), List.of()).get();

        Either<DomainError, DailySchedule> saved = schedules.save(recalculated);

        assertThat(saved.isRight()).as("overwrite: %s", saved).isTrue();
        assertThat(schedules.findById(id).get().get()).isEqualTo(recalculated);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM schedule_slots WHERE daily_schedule_id = ?", Integer.class, id)).isEqualTo(96);
    }

    @Test
    void historyReturnsOnlyDaysInRangeOrderedByDate() {
        for (LocalDate date : List.of(DAY.plusDays(3), DAY.plusDays(10), DAY, DAY.plusDays(1), DAY.minusDays(1))) {
            schedules.save(DailySchedulePersistenceMapperTest.fullSchedule(UUID.randomUUID(), profileId, date)).get();
        }

        List<DailySchedule> history = schedules.findByProfileAndDateRange(profileId, DAY, DAY.plusDays(3)).get();

        assertThat(history).extracting(DailySchedule::date)
                .containsExactly(DAY, DAY.plusDays(1), DAY.plusDays(3));
        assertThat(history).allSatisfy(schedule -> assertThat(schedule.householdProfileId()).isEqualTo(profileId));
    }

    @Test
    void historyOfOtherProfileIsEmpty() {
        schedules.save(DailySchedulePersistenceMapperTest.fullSchedule(UUID.randomUUID(), profileId, DAY)).get();

        assertThat(schedules.findByProfileAndDateRange(UUID.randomUUID(), DAY, DAY).get()).isEmpty();
    }

    @Test
    void invalidDateRangeIsRejectedWithValidationError() {
        Either<DomainError, List<DailySchedule>> result =
                schedules.findByProfileAndDateRange(profileId, DAY.plusDays(1), DAY);

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ValidationError.class);
    }

    @Test
    void scheduleOfUnknownProfileIsRejectedWithExternalDataError() {
        DailySchedule orphan = DailySchedulePersistenceMapperTest.fullSchedule(UUID.randomUUID(), UUID.randomUUID(), DAY);

        Either<DomainError, DailySchedule> result = schedules.save(orphan);

        assertThat(result.isLeft()).isTrue();
        assertThat(result.getLeft()).isInstanceOf(DomainError.ExternalDataError.class);
    }
}
