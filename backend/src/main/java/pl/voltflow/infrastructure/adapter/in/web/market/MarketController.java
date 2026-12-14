package pl.voltflow.infrastructure.adapter.in.web.market;

import io.vavr.control.Either;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.CalculatedPriceSlot;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.NegativePriceWindow;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.port.in.GetMarketPricesQuery;
import pl.voltflow.domain.port.in.GetMarketPricesQuery.MarketPricesView;
import pl.voltflow.domain.port.in.ManageHouseholdProfileUseCase;
import pl.voltflow.infrastructure.adapter.in.web.error.DomainErrorHttpMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * REST controller exposing calculated 15-minute market prices, PSE statuses, and negative price windows.
 */
// TODO(stage3-merge): remove @ConditionalOnBean once feature/optimization-engine is merged
@ConditionalOnBean({GetMarketPricesQuery.class, ManageHouseholdProfileUseCase.class})
@RestController
@RequestMapping("/api/v1/market")
public class MarketController {

    private static final DistributionTariff DEFAULT_TARIFF =
            new DistributionTariff.FlatTariff("G11", new BigDecimal("0.3500"));

    private final GetMarketPricesQuery getMarketPricesQuery;
    private final ManageHouseholdProfileUseCase profileUseCase;

    public MarketController(
            GetMarketPricesQuery getMarketPricesQuery,
            ManageHouseholdProfileUseCase profileUseCase
    ) {
        this.getMarketPricesQuery = getMarketPricesQuery;
        this.profileUseCase = profileUseCase;
    }

    @GetMapping("/prices")
    public ResponseEntity<?> getDailyPrices(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID profileId
    ) {
        Either<DomainError, MarketPricesView> result;
        if (profileId == null) {
            result = getMarketPricesQuery.getDailyPrices(date, DEFAULT_TARIFF, VatRate.PL_STANDARD);
        } else {
            result = profileUseCase.findById(profileId)
                    .flatMap(opt -> opt.toEither(() -> (DomainError) new DomainError.NotFoundError(
                            "HouseholdProfile", profileId.toString(), "Household profile not found: " + profileId)))
                    .flatMap(profile -> getMarketPricesQuery.getDailyPrices(
                            date, profile.distributionTariff(), profile.vatRate()));
        }

        return result.fold(
                DomainErrorHttpMapper::toErrorResponse,
                view -> ResponseEntity.ok(toResponse(view))
        );
    }

    private static MarketPricesResponse toResponse(MarketPricesView view) {
        List<PriceSlotDto> slotDtos = new ArrayList<>(view.slots().size());
        for (CalculatedPriceSlot s : view.slots()) {
            slotDtos.add(new PriceSlotDto(
                    s.slot().index(),
                    s.slot().startTime().toString(),
                    s.slot().endTime().toString(),
                    s.gridLoadStatus().name(),
                    s.rcePlnPerKwh(),
                    s.distributionPlnPerKwh(),
                    s.importPriceNetPlnPerKwh(),
                    s.importPriceGrossPlnPerKwh(),
                    s.importPriceGrossEurPerKwh(),
                    s.exportPricePlnPerKwh(),
                    s.exportPriceEurPerKwh(),
                    s.isNegativeRce()
            ));
        }

        List<NegativeWindowDto> windowDtos = new ArrayList<>(view.negativePriceWindows().size());
        for (NegativePriceWindow w : view.negativePriceWindows()) {
            windowDtos.add(new NegativeWindowDto(
                    w.startSlot(),
                    w.endSlot(),
                    w.startTime().toString(),
                    w.endTime().toString(),
                    w.slotCount(),
                    w.minRcePlnPerKwh(),
                    w.avgRcePlnPerKwh()
            ));
        }

        return new MarketPricesResponse(
                view.date(),
                view.exchangeRate().rate(),
                view.exchangeRate().effectiveDate(),
                slotDtos,
                windowDtos
        );
    }

    public record MarketPricesResponse(
            LocalDate date,
            BigDecimal eurToPlnRate,
            LocalDate exchangeRateDate,
            List<PriceSlotDto> slots,
            List<NegativeWindowDto> negativePriceWindows
    ) {
    }

    public record PriceSlotDto(
            int slotIndex,
            String startTime,
            String endTime,
            String gridLoadStatus,
            BigDecimal rcePlnPerKwh,
            BigDecimal distributionPlnPerKwh,
            BigDecimal importPriceNetPlnPerKwh,
            BigDecimal importPriceGrossPlnPerKwh,
            BigDecimal importPriceGrossEurPerKwh,
            BigDecimal exportPricePlnPerKwh,
            BigDecimal exportPriceEurPerKwh,
            boolean negativeRce
    ) {
    }

    public record NegativeWindowDto(
            int startSlot,
            int endSlot,
            String startTime,
            String endTime,
            int slotCount,
            BigDecimal minRcePlnPerKwh,
            BigDecimal avgRcePlnPerKwh
    ) {
    }
}
