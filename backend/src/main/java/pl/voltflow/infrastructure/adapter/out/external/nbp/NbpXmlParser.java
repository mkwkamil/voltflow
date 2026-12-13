package pl.voltflow.infrastructure.adapter.out.external.nbp;

import io.vavr.control.Either;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.market.ExchangeRate;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * XXE-hardened XML parser for NBP Table A EUR/PLN exchange rate responses.
 */
public final class NbpXmlParser {

    public static final String SOURCE = "NBP";

    public Either<DomainError, ExchangeRate> parse(String xml) {
        if (xml == null || xml.isBlank()) {
            return Either.left(new DomainError.ExternalDataError(SOURCE, "Empty XML response from NBP"));
        }
        try {
            DocumentBuilder builder = createSecureDocumentBuilder();
            Document document = builder.parse(new InputSource(new StringReader(xml)));

            String midText = extractFirstTagText(document, "Mid");
            String effectiveDateText = extractFirstTagText(document, "EffectiveDate");
            if (midText == null || midText.isBlank()) {
                return Either.left(new DomainError.ExternalDataError(SOURCE, "Missing <Mid> element in NBP XML"));
            }
            if (effectiveDateText == null || effectiveDateText.isBlank()) {
                return Either.left(new DomainError.ExternalDataError(
                        SOURCE, "Missing <EffectiveDate> element in NBP XML"));
            }

            BigDecimal rate = new BigDecimal(midText.trim());
            LocalDate effectiveDate = LocalDate.parse(effectiveDateText.trim());
            return ExchangeRate.eurToPln(rate, effectiveDate)
                    .mapLeft(err -> new DomainError.ExternalDataError(
                            SOURCE, "Invalid NBP exchange rate data: " + err.message()));
        } catch (Exception ex) {
            return Either.left(new DomainError.ExternalDataError(
                    SOURCE, "Failed to parse NBP XML response: " + ex.getMessage()));
        }
    }

    private static DocumentBuilder createSecureDocumentBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder();
    }

    private static String extractFirstTagText(Document document, String tagName) {
        NodeList nodes = document.getElementsByTagName(tagName);
        if (nodes.getLength() == 0) {
            return null;
        }
        return nodes.item(0).getTextContent();
    }
}
