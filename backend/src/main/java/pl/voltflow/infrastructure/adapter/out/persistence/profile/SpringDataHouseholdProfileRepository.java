package pl.voltflow.infrastructure.adapter.out.persistence.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Spring Data repository for {@link HouseholdProfileEntity}. Used only by the persistence adapter.
 */
public interface SpringDataHouseholdProfileRepository extends JpaRepository<HouseholdProfileEntity, UUID> {
}
