package pl.voltflow.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.HistoricalStatisticsCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;
import pl.voltflow.domain.service.ScenarioComparator;

/**
 * Registers the pure domain services as Spring beans.
 * The domain itself stays free of Spring annotations; wiring happens only here.
 */
@Configuration
public class DomainConfig {

    @Bean
    public EnergyPriceCalculator energyPriceCalculator() {
        return new EnergyPriceCalculator();
    }

    @Bean
    public PvProductionCalculator pvProductionCalculator() {
        return new PvProductionCalculator();
    }

    @Bean
    public NegativePriceAdvisor negativePriceAdvisor() {
        return new NegativePriceAdvisor();
    }

    @Bean
    public ScenarioComparator scenarioComparator() {
        return new ScenarioComparator();
    }

    @Bean
    public HistoricalStatisticsCalculator historicalStatisticsCalculator() {
        return new HistoricalStatisticsCalculator();
    }
}
