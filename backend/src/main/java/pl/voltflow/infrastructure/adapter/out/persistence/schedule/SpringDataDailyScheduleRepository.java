package pl.voltflow.infrastructure.adapter.out.persistence.schedule;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Spring Data repository for {@link DailyScheduleEntity}. Used only by the persistence adapter.
 */
public interface SpringDataDailyScheduleRepository extends JpaRepository<DailyScheduleEntity, UUID> {

    List<DailyScheduleEntity> findByHouseholdProfileIdAndScheduleDateBetweenOrderByScheduleDateAsc(
            UUID householdProfileId,
            LocalDate from,
            LocalDate to
    );

    void deleteByHouseholdProfileId(UUID householdProfileId);
}
