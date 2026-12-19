package pl.voltflow.application.usecase;

import io.vavr.control.Either;
import io.vavr.control.Option;
import pl.voltflow.domain.model.common.Currency;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.common.TimeSlot;
import pl.voltflow.domain.model.household.Appliance;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.EvCharger;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff.FlatTariff;
import pl.voltflow.domain.model.market.EnergyPriceSlot;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.IrradianceType;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.pv.SolarIrradianceSlot;
import pl.voltflow.domain.model.schedule.DailySchedule;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;
import pl.voltflow.domain.port.out.ScheduleRepositoryPort;
import pl.voltflow.domain.port.out.SolarForecastPort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lightweight in-memory implementations of the outbound ports plus test data for the application services.
 * Each external port can be switched to fail and counts its calls.
 */
final class InMemoryPorts {

    static final LocalDate DATE = LocalDate.of(2026, 6, 15);
    static final PvInstallation PV = new PvInstallation(new BigDecimal("6.5"), new BigDecimal("0.85"), 35, 180);
    static final EnergyStorage BATTERY = new EnergyStorage(new BigDecimal("10"), new BigDecimal("5"),
            new BigDecimal("5"), new BigDecimal("10"), new BigDecimal("90"), new BigDecimal("30"), new BigDecimal("0.9"));
    static final EvCharger EV = new EvCharger(new BigDecimal("11"), new BigDecimal("20"), 64, 95);
    static final Appliance WASHER = new Appliance("washer", "Pralka", new BigDecimal("2"), 8, 24, 80);

    private InMemoryPorts() {
    }

    // ------------------------------------------------------------------ repositories

    static final class Profiles implements HouseholdProfileRepositoryPort {
        final Map<UUID, HouseholdProfile> stored = new LinkedHashMap<>();
        DomainError failure;

        Profiles with(HouseholdProfile profile) {
            stored.put(profile.id(), profile);
            return this;
        }

        @Override
        public Either<DomainError, HouseholdProfile> save(HouseholdProfile profile) {
            if (failure != null) {
                return Either.left(failure);
            }
            stored.put(profile.id(), profile);
            return Either.right(profile);
        }

        @Override
        public Either<DomainError, Option<HouseholdProfile>> findById(UUID id) {
            return failure != null ? Either.left(failure) : Either.right(Option.of(stored.get(id)));
        }

        @Override
        public Either<DomainError, List<HouseholdProfile>> findAll() {
            return failure != null ? Either.left(failure) : Either.right(List.copyOf(stored.values()));
        }

        @Override
        public Either<DomainError, Void> deleteById(UUID id) {
            if (failure != null) {
                return Either.left(failure);
            }
            if (stored.remove(id) == null) {
                return Either.left(new DomainError.NotFoundError(
                        "HouseholdProfile", id.toString(), "Household profile not found: " + id));
            }
            return Either.right(null);
        }
    }

    static final class Schedules implements ScheduleRepositoryPort {
        final List<DailySchedule> saved = new ArrayList<>();
        DomainError failure;

        @Override
        public Either<DomainError, DailySchedule> save(DailySchedule schedule) {
            if (failure != null) {
                return Either.left(failure);
            }
            saved.removeIf(existing -> existing.id().equals(schedule.id()));
            saved.add(schedule);
            return Either.right(schedule);
        }

        @Override
        public Either<DomainError, Option<DailySchedule>> findById(UUID id) {
            if (failure != null) {
                return Either.left(failure);
            }
            return Either.right(Option.ofOptional(saved.stream().filter(s -> s.id().equals(id)).findFirst()));
        }

        @Override
        public Either<DomainError, List<DailySchedule>> findByProfileAndDateRange(UUID profileId, LocalDate from, LocalDate to) {
            if (failure != null) {
                return Either.left(failure);
            }
            return Either.right(saved.stream()
                    .filter(s -> s.householdProfileId().equals(profileId))
                    .filter(s -> !s.date().isBefore(from) && !s.date().isAfter(to))
                    .sorted((a, b) -> a.date().compareTo(b.date()))
                    .toList());
        }

        @Override
        public Either<DomainError, Void> deleteById(UUID id) {
            if (failure != null) {
                return Either.left(failure);
            }
            boolean removed = saved.removeIf(s -> s.id().equals(id));
            if (!removed) {
                return Either.left(new DomainError.NotFoundError(
                        "DailySchedule", id.toString(), "Schedule not found: " + id));
            }
            return Either.right(null);
        }

        @Override
        public Either<DomainError, Void> deleteAllByProfileId(UUID profileId) {
            if (failure != null) {
                return Either.left(failure);
            }
            saved.removeIf(s -> s.householdProfileId().equals(profileId));
            return Either.right(null);
        }
    }

    // ------------------------------------------------------------------ external APIs

    static final class Market implements EnergyMarketPort {
        int calls;
        DomainError failure;
        boolean negativeMiddayPrices;

        @Override
        public Either<DomainError, List<EnergyPriceSlot>> fetchDailyPrices(LocalDate date) {
            calls++;
            if (failure != null) {
                return Either.left(failure);
            }
            List<EnergyPriceSlot> slots = new ArrayList<>();
            for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
                String rce = negativeMiddayPrices && i >= 44 && i < 56
                        ? "-250.00"
                        : ScheduleOptimizerTest.typicalDayRce().apply(i);
                slots.add(new EnergyPriceSlot(new TimeSlot(date, i), new BigDecimal(rce), ScheduleOptimizerTest.status(i)));
            }
            return Either.right(slots);
        }
    }

    static final class Rates implements ExchangeRatePort {
        int calls;
        DomainError failure;

        @Override
        public Either<DomainError, ExchangeRate> fetchEurToPlnRate(LocalDate date) {
            calls++;
            return failure != null
                    ? Either.left(failure)
                    : Either.right(new ExchangeRate(Currency.EUR, Currency.PLN, new BigDecimal("4.2500"), date));
        }
    }

    static final class Solar implements SolarForecastPort {
        int calls;
        DomainError failure;

        @Override
        public Either<DomainError, List<SolarIrradianceSlot>> fetchDailyIrradiance(
                GeoLocation location, PvInstallation pvInstallation, LocalDate date) {
            calls++;
            if (failure != null) {
                return Either.left(failure);
            }
            List<SolarIrradianceSlot> slots = new ArrayList<>();
            for (int i = 0; i < TimeSlot.SLOTS_PER_DAY; i++) {
                double x = (i - 52) / 22.0;
                double wm2 = Math.abs(x) >= 1 ? 0 : 900 * Math.cos(x * Math.PI / 2);
                slots.add(new SolarIrradianceSlot(new TimeSlot(date, i), BigDecimal.valueOf(Math.round(wm2)),
                        IrradianceType.GLOBAL_TILTED));
            }
            return Either.right(slots);
        }
    }

    // ------------------------------------------------------------------ test data

    static HouseholdProfile fullProfile(UUID id) {
        return profile(id, Option.some(PV), Option.some(BATTERY), Option.some(EV), List.of(WASHER));
    }

    static HouseholdProfile bareProfile(UUID id) {
        return profile(id, Option.none(), Option.none(), Option.none(), List.of(WASHER));
    }

    static HouseholdProfile profile(
            UUID id,
            Option<PvInstallation> pv,
            Option<EnergyStorage> storage,
            Option<EvCharger> ev,
            List<Appliance> appliances
    ) {
        return new HouseholdProfile(id, "Dom testowy",
                new GeoLocation(new BigDecimal("52.229676"), new BigDecimal("21.012229")), new BigDecimal("0.4"),
                pv, storage, ev, appliances, new FlatTariff("G11", new BigDecimal("0.3500")), VatRate.PL_STANDARD);
    }

    static DomainError externalError(String source) {
        return new DomainError.ExternalDataError(source, source + " is down");
    }
}
