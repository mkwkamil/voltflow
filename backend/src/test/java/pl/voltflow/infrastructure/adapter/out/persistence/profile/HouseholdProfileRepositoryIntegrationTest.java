package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against a real PostgreSQL (docker compose locally, the {@code postgres} service in CI):
 * Flyway applies V1 + V2, Hibernate validates the entities ({@code ddl-auto: validate}) and the adapter is used
 * through its domain port, exactly as the rest of the application will use it.
 */
@SpringBootTest
class HouseholdProfileRepositoryIntegrationTest {

    @Autowired
    private HouseholdProfileRepositoryPort repository;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<UUID> createdProfiles = new ArrayList<>();

    @AfterEach
    void deleteCreatedProfiles() {
        for (UUID id : createdProfiles) {
            jdbc.update("DELETE FROM household_profiles WHERE id = ?", id);
        }
    }

    @Test
    void flywayAppliedBothMigrations() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);

        assertThat(versions).contains("1", "2");
    }

    @Test
    void savesAndReadsFullProfileWithZoneTariff() {
        HouseholdProfile profile = newProfile(HouseholdProfilePersistenceMapperTest.fullProfile());

        Either<DomainError, HouseholdProfile> saved = repository.save(profile);
        Either<DomainError, Option<HouseholdProfile>> found = repository.findById(profile.id());

        assertThat(saved.isRight()).as("save: %s", saved).isTrue();
        assertThat(saved.get()).isEqualTo(profile);
        assertThat(found.get().isDefined()).isTrue();
        assertThat(found.get().get()).isEqualTo(profile);
        assertThat(countRows("household_tariff_windows", profile.id())).isEqualTo(2);
        assertThat(countRows("household_appliances", profile.id())).isEqualTo(2);
    }

    @Test
    void savesAndReadsMinimalProfile() {
        HouseholdProfile profile = newProfile(HouseholdProfilePersistenceMapperTest.minimalProfile(UUID.randomUUID()));

        repository.save(profile).get();

        HouseholdProfile found = repository.findById(profile.id()).get().get();
        assertThat(found).isEqualTo(profile);
        assertThat(found.pvInstallation().isEmpty()).isTrue();
        assertThat(found.energyStorage().isEmpty()).isTrue();
        assertThat(found.evCharger().isEmpty()).isTrue();
    }

    @Test
    void missingProfileGivesEmptyOption() {
        Either<DomainError, Option<HouseholdProfile>> found = repository.findById(UUID.randomUUID());

        assertThat(found.isRight()).isTrue();
        assertThat(found.get().isEmpty()).isTrue();
    }

    @Test
    void updateReplacesAppliancesAndSwitchesTariffFromG12ToG11() {
        HouseholdProfile original = newProfile(HouseholdProfilePersistenceMapperTest.fullProfile());
        repository.save(original).get();
        // same appliance id "washer" again (would violate uq_household_appliance without the flush) + new dryer
        HouseholdProfile updated = copy(original, "Dom po remoncie",
                List.of(
                        new Appliance("washer", "Pralka", new BigDecimal("2.2"), 8, 40, 80),
                        new Appliance("dryer", "Suszarka", new BigDecimal("2.5"), 4, 0, 95)),
                new FlatTariff("G11", new BigDecimal("0.30")));

        Either<DomainError, HouseholdProfile> saved = repository.save(updated);

        assertThat(saved.isRight()).as("update: %s", saved).isTrue();
        assertThat(repository.findById(original.id()).get().get()).isEqualTo(updated);
        assertThat(countRows("household_tariff_windows", original.id())).isZero();
        assertThat(countRows("household_appliances", original.id())).isEqualTo(2);
    }

    @Test
    void findAllReturnsSavedProfiles() {
        HouseholdProfile first = newProfile(HouseholdProfilePersistenceMapperTest.fullProfile());
        HouseholdProfile second = newProfile(HouseholdProfilePersistenceMapperTest.minimalProfile(UUID.randomUUID()));
        repository.save(first).get();
        repository.save(second).get();

        List<HouseholdProfile> all = repository.findAll().get();

        assertThat(all).contains(first, second);
    }

    private int countRows(String table, UUID profileId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE household_profile_id = ?", Integer.class, profileId);
        return count == null ? 0 : count;
    }

    /** Same data with a fresh id, so tests never collide with each other or with data from other runs. */
    private HouseholdProfile newProfile(HouseholdProfile template) {
        HouseholdProfile profile = new HouseholdProfile(
                UUID.randomUUID(), template.name(), template.location(), template.baseLoadKw(),
                template.pvInstallation(), template.energyStorage(), template.evCharger(),
                template.appliances(), template.distributionTariff(), template.vatRate());
        createdProfiles.add(profile.id());
        return profile;
    }

    private static HouseholdProfile copy(
            HouseholdProfile base, String name, List<Appliance> appliances, DistributionTariff tariff) {
        return new HouseholdProfile(base.id(), name, base.location(), base.baseLoadKw(), base.pvInstallation(),
                base.energyStorage(), base.evCharger(), appliances, tariff, base.vatRate());
    }
}
