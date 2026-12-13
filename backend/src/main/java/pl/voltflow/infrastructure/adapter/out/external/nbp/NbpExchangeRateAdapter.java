package pl.voltflow.infrastructure.adapter.out.external.nbp;

import io.vavr.control.Either;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.infrastructure.adapter.out.external.common.ResilientCallExecutor;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * HTTP adapter implementing {@link ExchangeRatePort} against the NBP Table A XML API.
 * Falls back to {@code /last/1/} whenever NBP returns 404 (weekends, public holidays,
 * or dates before the daily table is published).
 */
public final class NbpExchangeRateAdapter implements ExchangeRatePort {

    public static final String INSTANCE_NAME = "nbp";
    public static final String SOURCE = NbpXmlParser.SOURCE;

    private static final String DATE_RATE_URI = "/api/exchangerates/rates/a/eur/{date}/?format=xml";
    private static final String LATEST_RATE_URI = "/api/exchangerates/rates/a/eur/last/1/?format=xml";

    private final RestClient restClient;
    private final ResilientCallExecutor callExecutor;
    private final NbpXmlParser xmlParser;

    public NbpExchangeRateAdapter(
            RestClient restClient,
            ResilientCallExecutor callExecutor,
            NbpXmlParser xmlParser
    ) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.callExecutor = Objects.requireNonNull(callExecutor, "callExecutor must not be null");
        this.xmlParser = Objects.requireNonNull(xmlParser, "xmlParser must not be null");
    }

    @Override
    public Either<DomainError, ExchangeRate> fetchEurToPlnRate(LocalDate date) {
        if (date == null) {
            return Either.left(new DomainError.ValidationError("date", "Exchange rate date must not be null"));
        }
        return callExecutor.executeEither(INSTANCE_NAME, SOURCE, () -> {
            String xml = fetchXmlWithWeekendFallback(date);
            return xmlParser.parse(xml);
        });
    }

    private String fetchXmlWithWeekendFallback(LocalDate date) {
        String formattedDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE);
        try {
            return restClient.get()
                    .uri(DATE_RATE_URI, formattedDate)
                    .accept(MediaType.APPLICATION_XML)
                    .retrieve()
                    .body(String.class);
        } catch (HttpClientErrorException.NotFound notFound) {
            return restClient.get()
                    .uri(LATEST_RATE_URI)
                    .accept(MediaType.APPLICATION_XML)
                    .retrieve()
                    .body(String.class);
        }
    }
}
