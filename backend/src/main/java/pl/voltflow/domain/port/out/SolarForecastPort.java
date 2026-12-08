package pl.voltflow.domain.port.out;

import io.vavr.control.Either;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;

import java.time.LocalDate;
import java.util.List;

/**
 * Outbound port for fetching 96 15-minute solar irradiance forecast slots (Open-Meteo).
 */
public interface SolarForecastPort {

    Either<DomainError, List<SolarIrradianceSlot>> fetchDailyIrradiance(
            GeoLocation location,
            PvInstallation pvInstallation,
            LocalDate date
    );
}
