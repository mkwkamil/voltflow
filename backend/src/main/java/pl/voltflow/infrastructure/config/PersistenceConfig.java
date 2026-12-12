package pl.voltflow.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;
import pl.voltflow.infrastructure.adapter.out.persistence.profile.HouseholdProfilePersistenceMapper;
import pl.voltflow.infrastructure.adapter.out.persistence.profile.JpaHouseholdProfileRepositoryAdapter;
import pl.voltflow.infrastructure.adapter.out.persistence.profile.SpringDataHouseholdProfileRepository;
import pl.voltflow.infrastructure.adapter.out.persistence.schedule.DailySchedulePersistenceMapper;
import pl.voltflow.infrastructure.adapter.out.persistence.schedule.JpaScheduleRepositoryAdapter;
import pl.voltflow.infrastructure.adapter.out.persistence.schedule.SpringDataDailyScheduleRepository;

/**
 * Wires the PostgreSQL adapters as implementations of the domain persistence ports.
 * Spring Data repositories, the entity manager and the transaction manager come from Spring Boot auto-configuration.
 */
@Configuration
public class PersistenceConfig {

    @Bean
    public HouseholdProfileRepositoryPort householdProfileRepositoryPort(
            SpringDataHouseholdProfileRepository repository,
            PlatformTransactionManager transactionManager
    ) {
        return new JpaHouseholdProfileRepositoryAdapter(
                repository, new HouseholdProfilePersistenceMapper(), transactionManager);
    }

    @Bean
    public ScheduleRepositoryPort scheduleRepositoryPort(
            SpringDataDailyScheduleRepository repository,
            PlatformTransactionManager transactionManager
    ) {
        return new JpaScheduleRepositoryAdapter(
                repository, new DailySchedulePersistenceMapper(), transactionManager);
    }
}
