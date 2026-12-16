package pl.voltflow.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pl.voltflow.application.usecase.CompareScenariosService;
import pl.voltflow.application.usecase.ExportScheduleService;
import pl.voltflow.application.usecase.GetHistoricalStatsService;
import pl.voltflow.application.usecase.GetMarketPricesService;
import pl.voltflow.application.usecase.GetScheduleService;
import pl.voltflow.application.usecase.ManageHouseholdProfileService;
import pl.voltflow.application.usecase.OptimizeScheduleService;
import pl.voltflow.application.usecase.ScheduleOptimizer;
import pl.voltflow.domain.port.in.CompareScenariosUseCase;
import pl.voltflow.domain.port.in.ExportScheduleUseCase;
import pl.voltflow.domain.port.in.GetHistoricalStatsUseCase;
import pl.voltflow.domain.port.in.GetMarketPricesQuery;
import pl.voltflow.domain.port.in.GetScheduleQuery;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.domain.port.in.OptimizeScheduleUseCase;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;
import pl.voltflow.domain.port.out.ScheduleExportPort;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;
import pl.voltflow.domain.port.out.SolarForecastPort;
import pl.voltflow.domain.service.EnergyPriceCalculator;
import pl.voltflow.domain.service.HistoricalStatisticsCalculator;
import pl.voltflow.domain.service.NegativePriceAdvisor;
import pl.voltflow.domain.service.PvProductionCalculator;
import pl.voltflow.domain.service.ScenarioComparator;

/**
 * Registers the schedule optimizer and the application services as implementations of the input ports.
 * Output ports come from {@link PersistenceConfig}, {@link ExternalApisConfig} and {@link ExportConfig}.
 */
@Configuration
public class ApplicationConfig {

    @Bean
    public ScheduleOptimizer scheduleOptimizer() {
        return new ScheduleOptimizer();
    }

    @Bean
    public OptimizeScheduleUseCase optimizeScheduleUseCase(
            HouseholdProfileRepositoryPort profiles,
            ScheduleRepositoryPort schedules,
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            SolarForecastPort solarForecast,
            EnergyPriceCalculator priceCalculator,
            PvProductionCalculator pvCalculator,
            NegativePriceAdvisor negativePriceAdvisor,
            ScheduleOptimizer optimizer
    ) {
        return new OptimizeScheduleService(
                profiles, schedules, energyMarket, exchangeRates, solarForecast,
                priceCalculator, pvCalculator, negativePriceAdvisor, optimizer);
    }

    @Bean
    public CompareScenariosUseCase compareScenariosUseCase(
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            SolarForecastPort solarForecast,
            EnergyPriceCalculator priceCalculator,
            PvProductionCalculator pvCalculator,
            NegativePriceAdvisor negativePriceAdvisor,
            ScheduleOptimizer optimizer,
            ScenarioComparator comparator
    ) {
        return new CompareScenariosService(
                energyMarket, exchangeRates, solarForecast,
                priceCalculator, pvCalculator, negativePriceAdvisor, optimizer, comparator);
    }

    @Bean
    public GetHistoricalStatsUseCase getHistoricalStatsUseCase(
            ScheduleRepositoryPort schedules,
            HistoricalStatisticsCalculator calculator
    ) {
        return new GetHistoricalStatsService(schedules, calculator);
    }

    @Bean
    public ManageHouseholdProfileUseCase manageHouseholdProfileUseCase(HouseholdProfileRepositoryPort profiles) {
        return new ManageHouseholdProfileService(profiles);
    }

    @Bean
    public GetScheduleQuery getScheduleQuery(ScheduleRepositoryPort schedules) {
        return new GetScheduleService(schedules);
    }

    @Bean
    public GetMarketPricesQuery getMarketPricesQuery(
            EnergyMarketPort energyMarket,
            ExchangeRatePort exchangeRates,
            EnergyPriceCalculator priceCalculator,
            NegativePriceAdvisor negativePriceAdvisor
    ) {
        return new GetMarketPricesService(energyMarket, exchangeRates, priceCalculator, negativePriceAdvisor);
    }

    @Bean
    public ExportScheduleUseCase exportScheduleUseCase(ScheduleRepositoryPort schedules, ScheduleExportPort exporter) {
        return new ExportScheduleService(schedules, exporter);
    }
}
