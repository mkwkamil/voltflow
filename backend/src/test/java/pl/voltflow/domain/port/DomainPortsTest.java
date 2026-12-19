package pl.voltflow.domain.port;

import io.vavr.control.Either;
import io.vavr.control.Option;
import org.junit.jupiter.api.Test;
import pl.voltflow.domain.model.common.DomainError;
import pl.voltflow.domain.model.common.GeoLocation;
import pl.voltflow.domain.model.household.EnergyStorage;
import pl.voltflow.domain.model.household.HouseholdProfile;
import pl.voltflow.domain.model.market.DistributionTariff;
import pl.voltflow.domain.model.market.ExchangeRate;
import pl.voltflow.domain.model.market.VatRate;
import pl.voltflow.domain.model.pv.PvInstallation;
import pl.voltflow.domain.model.schedule.ExportFormat;
import pl.voltflow.domain.model.schedule.ExportedSchedule;
import pl.voltflow.domain.model.schedule.OptimizationMode;
import pl.voltflow.domain.port.in.CompareScenariosCommand;
import pl.voltflow.domain.port.in.ExportScheduleUseCase;
import pl.voltflow.domain.port.in.OptimizeScheduleCommand;
import pl.voltflow.domain.port.in.ScenarioVariant;
import pl.voltflow.domain.port.out.EnergyMarketPort;
import pl.voltflow.domain.port.out.ExchangeRatePort;
import pl.voltflow.domain.port.out.HouseholdProfileRepositoryPort;
import pl.voltflow.domain.port.out.ScheduleExportPort;
import pl.voltflow.domain.port.out.SolarForecastPort;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainPortsTest {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 1);

    @Test
    void optimizeScheduleCommandValidatesInputs() {
        UUID profileId = UUID.randomUUID();
        Either<DomainError, OptimizeScheduleCommand> valid = OptimizeScheduleCommand.of(
                profileId,
                DATE,
                OptimizationMode.LOWEST_COST
        );
        assertThat(valid.isRight()).isTrue();
        assertThat(valid.get().householdProfileId()).isEqualTo(profileId);
        assertThat(valid.get().mode()).isEqualTo(OptimizationMode.LOWEST_COST);

        assertThat(OptimizeScheduleCommand.of(null, DATE, OptimizationMode.LOWEST_COST).isLeft()).isTrue();
        assertThat(OptimizeScheduleCommand.of(profileId, null, OptimizationMode.LOWEST_COST).isLeft()).isTrue();
        assertThat(OptimizeScheduleCommand.of(profileId, DATE, null).isLeft()).isTrue();

        assertThatThrownBy(() -> new OptimizeScheduleCommand(null, DATE, OptimizationMode.GRID_RELIEF))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void compareScenariosCommandSupportsStorageVsNoStorageVariants() {
        HouseholdProfile withStorage = sampleProfileWithStorage();
        HouseholdProfile withoutStorage = withStorage.withoutEnergyStorage();

        Either<DomainError, ScenarioVariant> baseline = ScenarioVariant.of(
                "Without storage",
                withoutStorage,
                OptimizationMode.LOWEST_COST
        );
        Either<DomainError, ScenarioVariant> alternative = ScenarioVariant.of(
                "With storage",
                withStorage,
                OptimizationMode.LOWEST_COST
        );

        assertThat(baseline.isRight()).isTrue();
        assertThat(alternative.isRight()).isTrue();

        Either<DomainError, CompareScenariosCommand> command = CompareScenariosCommand.of(
                DATE,
                baseline.get(),
                alternative.get()
        );
        assertThat(command.isRight()).isTrue();
        assertThat(command.get().baseline().profile().energyStorage().isEmpty()).isTrue();
        assertThat(command.get().alternative().profile().energyStorage().isDefined()).isTrue();

        assertThat(ScenarioVariant.of(" ", withStorage, OptimizationMode.LOWEST_COST).isLeft()).isTrue();
        assertThat(CompareScenariosCommand.of(null, baseline.get(), alternative.get()).isLeft()).isTrue();
        assertThat(CompareScenariosCommand.of(DATE, null, alternative.get()).isLeft()).isTrue();
    }

    @Test
    void inboundAndOutboundPortsWorkCleanlyWithInMemoryStubs() {
        HouseholdProfile profile = sampleProfileWithStorage();

        ExchangeRatePort exchangeRatePort = date -> ExchangeRate.eurToPln(new BigDecimal("4.2500"), date);
        EnergyMarketPort marketPort = date -> Either.right(List.of());
        SolarForecastPort solarPort = (loc, pv, date) -> Either.right(List.of());
        HouseholdProfileRepositoryPort profileRepo = new HouseholdProfileRepositoryPort() {
            @Override
            public Either<DomainError, HouseholdProfile> save(HouseholdProfile p) {
                return Either.right(p);
            }

            @Override
            public Either<DomainError, Option<HouseholdProfile>> findById(UUID id) {
                return Either.right(id.equals(profile.id()) ? Option.some(profile) : Option.none());
            }

            @Override
            public Either<DomainError, List<HouseholdProfile>> findAll() {
                return Either.right(List.of(profile));
            }

            @Override
            public Either<DomainError, Void> deleteById(UUID id) {
                return Either.right(null);
            }
        };
        ScheduleExportPort exportPort = (schedule, format) -> ExportedSchedule.of(
                "test." + format.fileExtension(),
                format,
                "ok".getBytes(StandardCharsets.UTF_8)
        );
        ExportScheduleUseCase exportUseCase = (scheduleId, format) -> ExportedSchedule.of(
                scheduleId + "." + format.fileExtension(),
                format,
                "{}".getBytes(StandardCharsets.UTF_8)
        );

        Either<DomainError, ExchangeRate> rate = exchangeRatePort.fetchEurToPlnRate(DATE);
        assertThat(rate.isRight()).isTrue();
        assertThat(rate.get().rate()).isEqualByComparingTo("4.2500");

        assertThat(marketPort.fetchDailyPrices(DATE).get()).isEmpty();
        assertThat(solarPort.fetchDailyIrradiance(profile.location(), profile.pvInstallation().get(), DATE).get())
                .isEmpty();
        assertThat(profileRepo.save(profile).get()).isEqualTo(profile);
        assertThat(profileRepo.findById(profile.id()).get().isDefined()).isTrue();
        assertThat(profileRepo.findAll().get()).containsExactly(profile);

        Either<DomainError, ExportedSchedule> exported = exportUseCase.export(UUID.randomUUID(), ExportFormat.JSON);
        assertThat(exported.isRight()).isTrue();
        assertThat(exported.get().format()).isEqualTo(ExportFormat.JSON);
        assertThat(exportPort).isNotNull();
    }

    private static HouseholdProfile sampleProfileWithStorage() {
        GeoLocation location = GeoLocation.of(52.23, 21.01).get();
        PvInstallation pv = PvInstallation.of(new BigDecimal("6.0"), new BigDecimal("0.85"), 35, 180).get();
        EnergyStorage storage = EnergyStorage.of(
                new BigDecimal("10.0"),
                new BigDecimal("5.0"),
                new BigDecimal("5.0"),
                new BigDecimal("10"),
                new BigDecimal("90"),
                new BigDecimal("30"),
                new BigDecimal("0.90")
        ).get();
        DistributionTariff tariff = DistributionTariff.FlatTariff.of("G11", new BigDecimal("0.35")).get();
        return HouseholdProfile.of(
                UUID.randomUUID(),
                "Port Test Home",
                location,
                new BigDecimal("0.35"),
                Option.some(pv),
                Option.some(storage),
                Option.none(),
                List.of(),
                tariff,
                VatRate.PL_STANDARD
        ).get();
    }
}
