package pl.voltflow.infrastructure.adapter.in.web.market;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pl.voltflow.domain.model.analytics.HistoricalStatistics;
import pl.voltflow.domain.model.analytics.MetricStats;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.GridLoadStatus;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.port.in.GetHistoricalStatsUseCase;
import pl.voltflow.domain.port.in.GetMarketPricesQuery;
import pl.voltflow.domain.port.in.GetMarketPricesQuery.MarketPricesView;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.infrastructure.adapter.in.web.error.GlobalExceptionHandler;
import pl.voltflow.infrastructure.adapter.in.web.statistics.StatisticsController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MarketAndStatisticsControllerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    private static final UUID PROFILE_ID = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    private GetMarketPricesQuery getMarketPricesQuery;
    private ManageHouseholdProfileUseCase profileUseCase;
    private GetHistoricalStatsUseCase getHistoricalStatsUseCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        getMarketPricesQuery = mock(GetMarketPricesQuery.class);
        profileUseCase = mock(ManageHouseholdProfileUseCase.class);
        getHistoricalStatsUseCase = mock(GetHistoricalStatsUseCase.class);

        MarketController marketController = new MarketController(getMarketPricesQuery, profileUseCase);
        StatisticsController statisticsController = new StatisticsController(getHistoricalStatsUseCase);

        mockMvc = MockMvcBuilders.standaloneSetup(marketController, statisticsController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getDailyPrices_withoutProfileId_usesDefaultG11AndReturns200() throws Exception {
        MarketPricesView view = sampleMarketPricesView();
        when(getMarketPricesQuery.getDailyPrices(eq(DATE), any(DistributionTariff.class), eq(VatRate.PL_STANDARD)))
                .thenReturn(Either.right(view));

        mockMvc.perform(get("/api/v1/market/prices").param("date", "2026-06-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-06-15"))
                .andExpect(jsonPath("$.eurToPlnRate").value(4.30))
                .andExpect(jsonPath("$.slots.length()").value(2))
                .andExpect(jsonPath("$.slots[0].slotIndex").value(0))
                .andExpect(jsonPath("$.slots[0].negativeRce").value(false))
                .andExpect(jsonPath("$.slots[1].slotIndex").value(52))
                .andExpect(jsonPath("$.slots[1].negativeRce").value(true))
                .andExpect(jsonPath("$.negativePriceWindows.length()").value(1))
                .andExpect(jsonPath("$.negativePriceWindows[0].startSlot").value(52));
    }

    @Test
    void getDailyPrices_withProfileId_usesProfileTariffAndVat() throws Exception {
        DistributionTariff customTariff = new DistributionTariff.FlatTariff("G11-Custom", new BigDecimal("0.4200"));
        VatRate customVat = VatRate.of(new BigDecimal("0.08")).get();
        HouseholdProfile profile = sampleProfile(customTariff, customVat);

        when(profileUseCase.findById(PROFILE_ID)).thenReturn(Either.right(Option.some(profile)));
        when(getMarketPricesQuery.getDailyPrices(DATE, customTariff, customVat))
                .thenReturn(Either.right(sampleMarketPricesView()));

        mockMvc.perform(get("/api/v1/market/prices")
                        .param("date", "2026-06-15")
                        .param("profileId", PROFILE_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-06-15"));

        verify(getMarketPricesQuery).getDailyPrices(DATE, customTariff, customVat);
    }

    @Test
    void getDailyPrices_withUnknownProfileId_returns404ProblemDetail() throws Exception {
        when(profileUseCase.findById(PROFILE_ID)).thenReturn(Either.right(Option.none()));

        mockMvc.perform(get("/api/v1/market/prices")
                        .param("date", "2026-06-15")
                        .param("profileId", PROFILE_ID.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Household profile not found: " + PROFILE_ID));
    }

    @Test
    void getStatistics_returns200WithMetrics() throws Exception {
        LocalDate from = LocalDate.of(2026, 6, 1);
        LocalDate to = LocalDate.of(2026, 6, 30);
        MetricStats costPln = new MetricStats(
                new BigDecimal("18.50"), new BigDecimal("17.20"), new BigDecimal("9.10"), new BigDecimal("29.40"));
        MetricStats costEur = new MetricStats(
                new BigDecimal("4.30"), new BigDecimal("4.00"), new BigDecimal("2.12"), new BigDecimal("6.84"));
        MetricStats selfCons = new MetricStats(
                new BigDecimal("0.65"), new BigDecimal("0.68"), new BigDecimal("0.40"), new BigDecimal("0.85"));
        MetricStats pvProd = new MetricStats(
                new BigDecimal("22.00"), new BigDecimal("23.50"), new BigDecimal("8.00"), new BigDecimal("35.00"));
        MetricStats gridImport = new MetricStats(
                new BigDecimal("11.20"), new BigDecimal("10.50"), new BigDecimal("4.00"), new BigDecimal("19.80"));

        HistoricalStatistics stats = new HistoricalStatistics(
                14, from, to, costPln, costEur, selfCons, pvProd, gridImport);

        when(getHistoricalStatsUseCase.getStatistics(PROFILE_ID, from, to))
                .thenReturn(Either.right(stats));

        mockMvc.perform(get("/api/v1/statistics")
                        .param("profileId", PROFILE_ID.toString())
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysCount").value(14))
                .andExpect(jsonPath("$.netCostPln.average").value(18.50))
                .andExpect(jsonPath("$.netCostPln.median").value(17.20))
                .andExpect(jsonPath("$.netCostPln.min").value(9.10))
                .andExpect(jsonPath("$.netCostPln.max").value(29.40))
                .andExpect(jsonPath("$.pvProductionKwh.max").value(35.00));
    }

    @Test
    void getStatistics_whenDomainReturnsStatisticsError_returns422ProblemDetail() throws Exception {
        LocalDate from = LocalDate.of(2026, 6, 1);
        LocalDate to = LocalDate.of(2026, 6, 30);

        when(getHistoricalStatsUseCase.getStatistics(PROFILE_ID, from, to))
                .thenReturn(Either.left(new DomainError.StatisticsError("No schedules found in requested date range")));

        mockMvc.perform(get("/api/v1/statistics")
                        .param("profileId", PROFILE_ID.toString())
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.title").value("Statistics Error"))
                .andExpect(jsonPath("$.detail").value("No schedules found in requested date range"));
    }

    private static MarketPricesView sampleMarketPricesView() {
        ExchangeRate rate = ExchangeRate.of(Currency.EUR, Currency.PLN, new BigDecimal("4.30"), DATE).get();
        CalculatedPriceSlot slot0 = new CalculatedPriceSlot(
                TimeSlot.of(DATE, 0).get(),
                GridLoadStatus.NORMAL,
                new BigDecimal("0.4000"),
                new BigDecimal("0.3500"),
                new BigDecimal("0.7500"),
                new BigDecimal("0.9225"),
                new BigDecimal("0.2145"),
                new BigDecimal("0.4000"),
                new BigDecimal("0.0930")
        );
        CalculatedPriceSlot slot52 = new CalculatedPriceSlot(
                TimeSlot.of(DATE, 52).get(),
                GridLoadStatus.RECOMMENDED_USE,
                new BigDecimal("-0.1000"),
                new BigDecimal("0.3500"),
                new BigDecimal("0.2500"),
                new BigDecimal("0.3075"),
                new BigDecimal("0.0715"),
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );
        NegativePriceWindow window = NegativePriceWindow.of(
                DATE, 52, 52, new BigDecimal("-0.1000"), new BigDecimal("-0.1000")
        ).get();
        return new MarketPricesView(DATE, rate, List.of(slot0, slot52), List.of(window));
    }

    private static HouseholdProfile sampleProfile(DistributionTariff tariff, VatRate vatRate) {
        return HouseholdProfile.of(
                PROFILE_ID,
                "Dom testowy",
                GeoLocation.of(new BigDecimal("52.2297"), new BigDecimal("21.0122")).get(),
                new BigDecimal("0.50"),
                Option.none(),
                Option.none(),
                Option.none(),
                List.of(),
                tariff,
                vatRate
        ).get();
    }
}
