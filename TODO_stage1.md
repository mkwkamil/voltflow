# VoltFlow — Etap 1: `feature/domain-core` (TODO)

> **Kontekst:** Ten plik śledzi postęp prac nad **Etapem 1** projektu VoltFlow wyłącznie na branchu `feature/domain-core`.
> Pełna specyfikacja całego projektu znajduje się w [REQUIREMENTS.txt](./REQUIREMENTS.txt), a zasady architektury w [ARCHITECTURE.md](./ARCHITECTURE.md).

---

## Zasady pracy z tym plikiem (dla zespołu i agentów AI)

1. **Zakres prac:** pracujemy **wyłącznie** w pakiecie `pl.voltflow.domain` (`model`, `port/in`, `port/out`, `service`) oraz w czystych testach jednostkowych w `backend/src/test/java/pl/voltflow/domain`. **Nie modyfikujemy** jeszcze warstw `application`, `infrastructure`, `frontend` ani migracji Flyway.
2. **Ścisłe reguły architektury:**
   - Czysta Java 21 + biblioteka **Vavr** (`Either`, `Option`, `Try`).
   - **Bezwzględny zakaz** importów z `org.springframework.*`, `jakarta.persistence.*`, `com.fasterxml.jackson.*`, `jakarta.validation.*` w `pl.voltflow.domain`.
   - Niemutowalne obiekty (`record`), `sealed interface`, kolekcje kopiowane defensywnie (`List.copyOf`), `BigDecimal` z `RoundingMode.HALF_UP` do obliczeń finansowych i energetycznych.
   - Podwójna ochrona niezmienników w rekordach: publiczne fabryki `of(...) -> Either<DomainError, T>` (walidacja bez wyjątków) + konstruktor kompaktowy pilnujący twardych niezmienników i kopiowania kolekcji.
3. **Workflow zespołu (GitHub + 2 osoby + agenty AI):**
   - Każdy z 10 kroków poniżej jest zaprojektowany tak, aby po jego ukończeniu projekt w pełni się kompilował i przechodził testy domenowe:
     ```bash
     cd backend && ./mvnw test -Dtest="pl.voltflow.domain.**"
     ```
   - Po ukończeniu kroku i przejściu testów zmień odpowiednie checkboxy z `- [ ]` na `- [x]` i zrób commit w formacie Conventional Commits (np. `feat(domain): implement common model types and errors`).
   - W dowolnym momencie po `git push origin feature/domain-core` druga osoba może zrobić `git pull`, przekazać swojemu agentowi AI pliki `TODO_stage1.md` oraz `REQUIREMENTS.txt` i kontynuować od pierwszego niezaznaczonego kroku (`- [ ]`).

---

## Lista kroków do wykonania

### [x] Krok 1: Typy wspólne i hierarchia błędów (`pl.voltflow.domain.model.common`)
- [x] **1.1** `Currency.java` — `enum Currency { PLN, EUR }`.
- [x] **1.2** `DomainError.java` — `sealed interface DomainError` z metodą `String message()` i rekordami wariantów:
  - `ValidationError(String field, String message)`
  - `PricingError(String message)`
  - `SolarForecastError(String message)`
  - `ScheduleError(String message)`
  - `StatisticsError(String message)`
  - `ExternalDataError(String source, String message)`
  - `NotFoundError(String resource, String identifier, String message)`
- [x] **1.3** `Money.java` — `record Money(BigDecimal amount, Currency currency)`:
  - wspiera wartości **dodatnie, zerowe i ujemne** (np. przychód przewyższający koszt w net-billingu, ujemne ceny RCE, ujemne oszczędności w komparatorze),
  - normalizacja skali w konstruktorze kompaktowym do `2` miejsc po przecinku (`RoundingMode.HALF_UP`), zakaz `null`,
  - stałe/fabryki: `Money.pln(BigDecimal)`, `Money.eur(BigDecimal)`, `Money.zero(Currency)`,
  - metody: `add(Money)`, `subtract(Money)` (walidacja zgodności waluty zwracająca `Either<DomainError, Money>` lub spójny kontrakt), `multiply(BigDecimal)`, `convertTo(Currency target, BigDecimal rate)` (`Either<DomainError, Money>`).
- [x] **1.4** `TimeSlot.java` — `record TimeSlot(LocalDate date, int index)`:
  - stałe: `SLOTS_PER_DAY = 96`, `SLOT_DURATION_HOURS = new BigDecimal("0.25")`,
  - walidacja `date != null` oraz `index` w zakresie `0..95` (fabryka `Either<DomainError, TimeSlot> of(LocalDate, int)` + konstruktor kompaktowy),
  - metody: `LocalTime startTime()` (`00:00`..`23:45`), `LocalTime endTime()` (`00:15`..`00:00` dla slotu `95`).
- [x] **1.5** `GeoLocation.java` — `record GeoLocation(BigDecimal latitude, BigDecimal longitude)` z fabryką `of(...) -> Either<DomainError, GeoLocation>` (`latitude ∈ [-90, 90]`, `longitude ∈ [-180, 180]`) oraz konstruktorem kompaktowym.
- [x] **1.6** Test jednostkowy `backend/src/test/java/pl/voltflow/domain/model/common/CommonModelTest.java` (weryfikacja `Money` w tym kwot ujemnych i niezgodnych walut, `TimeSlot` `0..95`, `GeoLocation`, `Either.left` dla błędnych wartości).

---

### [x] Krok 2: Model rynku energii, taryf i rekomendacji (`pl.voltflow.domain.model.market`)
- [x] **2.1** `GridLoadStatus.java` — `enum GridLoadStatus { RECOMMENDED_USE, NORMAL, SAVING_RECOMMENDED, SAVING_REQUIRED }` + metoda `boolean isPeakHour()` (`true` dla `SAVING_RECOMMENDED` i `SAVING_REQUIRED`).
- [x] **2.2** `EnergyPriceSlot.java` — `record EnergyPriceSlot(TimeSlot slot, BigDecimal rcePlnPerMwh, GridLoadStatus gridLoadStatus)` + fabryka `of(...) -> Either<DomainError, EnergyPriceSlot>` (`rcePlnPerMwh` może być ujemne!).
- [x] **2.3** `TariffWindow.java` i `DistributionTariff.java`:
  - `record TariffWindow(int startSlot, int endSlot, BigDecimal ratePlnPerKwh)` (`0 <= startSlot <= endSlot <= 95`, `ratePlnPerKwh >= 0`),
  - `sealed interface DistributionTariff permits FlatTariff, ZoneTariff` z metodą `BigDecimal rateFor(TimeSlot slot)`:
    - `FlatTariff(String name, BigDecimal ratePlnPerKwh)` (np. G11),
    - `ZoneTariff(String name, BigDecimal defaultRatePlnPerKwh, List<TariffWindow> windows)` (np. G12/G12w; walidacja braku nakładających się okien, defensywne `List.copyOf`).
- [x] **2.4** `VatRate.java` (`rate ∈ [0, 1]`, stała `PL_STANDARD = new VatRate(new BigDecimal("0.23"))`, metoda `BigDecimal applyTo(BigDecimal netAmount)`) oraz `ExchangeRate.java` (`Currency from`, `Currency to`, `BigDecimal rate > 0`, `LocalDate effectiveDate`, metody konwersji PLN <-> EUR).
- [x] **2.5** `CalculatedPriceSlot.java` — wynik przeliczenia slotu: `slot`, `gridLoadStatus`, `rcePlnPerKwh`, `distributionPlnPerKwh`, `importPriceNetPlnPerKwh`, `importPriceGrossPlnPerKwh`, `importPriceGrossEurPerKwh`, `exportPricePlnPerKwh`, `exportPriceEurPerKwh` + metoda `boolean isNegativeRce()`.
- [x] **2.6** `NegativePriceWindow.java` (`date`, `startSlot`, `endSlot`, `minRcePlnPerKwh`, `avgRcePlnPerKwh`, `slotCount`) oraz `sealed interface NegativePriceRecommendation` z wariantami: `ChargeStorage`, `ChargeEv`, `ShiftAppliance`, `IncreaseConsumption`.
- [x] **2.7** Test jednostkowy `backend/src/test/java/pl/voltflow/domain/model/market/MarketModelTest.java` (taryfy `FlatTariff`/`ZoneTariff`, wykrywanie nakładających się okien, `VatRate`, `ExchangeRate`, `GridLoadStatus.isPeakHour()`).

---

### [x] Krok 3: Model fotowoltaiki i profilu domu (`pl.voltflow.domain.model.pv` oraz `pl.voltflow.domain.model.household`)
- [x] **3.1** Model PV w `pl.voltflow.domain.model.pv`:
  - `IrradianceType.java` — `enum IrradianceType { GLOBAL_TILTED, HORIZONTAL }` (zapobiega podwójnemu skalowaniu nachylenia/azymutu przy danych GTI z Open-Meteo),
  - `PvInstallation.java` (`peakPowerKwp > 0`, `efficiency ∈ (0, 1]`, `tiltDegrees ∈ [0, 90]`, `azimuthDegrees ∈ [0, 360]`),
  - `SolarIrradianceSlot.java` (`TimeSlot slot`, `BigDecimal irradianceWm2 >= 0`, `IrradianceType irradianceType`),
  - `PvProductionSlot.java` (`TimeSlot slot`, `BigDecimal powerKw`, `BigDecimal energyKwh`).
- [x] **3.2** `EnergyStorage.java` (`capacityKwh > 0`, `maxChargePowerKw > 0`, `maxDischargePowerKw > 0`, `0 <= minSocPercent <= initialSocPercent <= maxSocPercent <= 100`, `roundTripEfficiency ∈ (0, 1]`, metoda pomocnicza `usableHeadroomKwh()` dla ładowania od `initialSocPercent` do `maxSocPercent`).
- [x] **3.3** `EvCharger.java` (przerywalne ładowanie: `maxPowerKw > 0`, `targetEnergyKwh > 0`, `0 <= earliestStartSlot <= latestEndSlot <= 95`, walidacja wykonalności: `(latestEndSlot - earliestStartSlot + 1) * maxPowerKw * 0.25 >= targetEnergyKwh`).
- [x] **3.4** `Appliance.java` (nieprzerywalny blok pracy: `id`, `name`, `powerKw > 0`, `durationSlots >= 1`, `0 <= earliestStartSlot <= latestEndSlot <= 95`, walidacja `latestEndSlot - earliestStartSlot + 1 >= durationSlots`).
- [x] **3.5** `HouseholdProfile.java` (`UUID id`, `String name`, `GeoLocation location`, `BigDecimal baseLoadKw >= 0`, `Option<PvInstallation> pvInstallation`, `Option<EnergyStorage> energyStorage`, `Option<EvCharger> evCharger`, `List<Appliance> appliances`, `DistributionTariff distributionTariff`, `VatRate vatRate`) + metody pomocnicze do porównywania scenariuszy: `withoutEnergyStorage()`, `withEnergyStorage(EnergyStorage)`.
- [x] **3.6** Test jednostkowy `backend/src/test/java/pl/voltflow/domain/model/household/HouseholdAndPvModelTest.java` (walidacja niezmienników PV, magazynu, wykonalności okien EV i urządzeń, `withoutEnergyStorage()` / `withEnergyStorage(...)`).

---

### [x] Krok 4: Model harmonogramu 24h, eksportu i analityki (`pl.voltflow.domain.model.schedule` oraz `pl.voltflow.domain.model.analytics`)
- [x] **4.1** `OptimizationMode.java` (`LOWEST_COST`, `MAX_SELF_CONSUMPTION`, `GRID_RELIEF`), `ExportFormat.java` (`CSV`, `JSON`), `ExportedSchedule.java` (`fileName`, `format`, `byte[] content` z defensywnym klonowaniem tablicy bajtów).
- [x] **4.2** `ScheduleSlot.java` (pełny stan pojedynczego kwadransa: `slot`, `pvProductionKwh`, `baseLoadKwh`, `appliancesLoadKwh`, `evChargeKwh`, `batteryChargeKwh`, `batteryDischargeKwh`, `batterySocPercent`, `gridImportKwh`, `gridExportKwh`, `importCostPln`, `exportRevenuePln`, `netCostPln`, `netCostEur`, `gridLoadStatus`, `List<String> activeAppliances`).
- [x] **4.3** `ScheduleSummary.java` + statyczny agregator `ScheduleSummary.fromSlots(List<ScheduleSlot> slots)` wyliczający spójnie sumy energii, `peakHoursImportKwh`, `selfConsumptionRatio` (`0` gdy `totalPvProductionKwh == 0`), koszty importu, przychód z eksportu oraz `netCostPln` i `netCostEur`.
- [x] **4.4** `DailySchedule.java` (`id`, `householdProfileId`, `date`, `mode`, `List<ScheduleSlot> slots` — twarda walidacja dokładnie 96 slotów o indeksach `0..95` dla tej samej daty, `ScheduleSummary summary`, `List<NegativePriceRecommendation> recommendations`).
- [x] **4.5** `ScenarioComparison.java`, `MetricStats.java`, `HistoricalStatistics.java` w `pl.voltflow.domain.model.analytics` (`daysCount >= 1`, `fromDate <= toDate`).
- [x] **4.6** Test jednostkowy `backend/src/test/java/pl/voltflow/domain/model/schedule/ScheduleAndAnalyticsModelTest.java` (walidacja 96 slotów w `DailySchedule`, poprawne agregowanie w `ScheduleSummary.fromSlots`, brak dzielenia przez zero przy `pvProduction == 0`).

---

### [x] Krok 5: Porty wejściowe i wyjściowe (`pl.voltflow.domain.port.in` oraz `pl.voltflow.domain.port.out`)
- [x] **5.1** Porty wejściowe (`pl.voltflow.domain.port.in`):
  - `OptimizeScheduleUseCase` + `OptimizeScheduleCommand(UUID householdProfileId, LocalDate date, OptimizationMode mode)`
  - `CompareScenariosUseCase` + `ScenarioVariant(String label, HouseholdProfile profile, OptimizationMode mode)` + `CompareScenariosCommand(LocalDate date, ScenarioVariant baseline, ScenarioVariant alternative)`
  - `GetHistoricalStatsUseCase` (`Either<DomainError, HistoricalStatistics> getStatistics(UUID householdProfileId, LocalDate from, LocalDate to)`)
  - `ExportScheduleUseCase` (`Either<DomainError, ExportedSchedule> export(UUID scheduleId, ExportFormat format)`)
  - `ManageHouseholdProfileUseCase` (`save`, `findById`, `findAll`)
- [x] **5.2** Porty wyjściowe (`pl.voltflow.domain.port.out`):
  - `EnergyMarketPort` (`fetchDailyPrices(LocalDate)`)
  - `SolarForecastPort` (`fetchDailyIrradiance(GeoLocation, PvInstallation, LocalDate)`)
  - `ExchangeRatePort` (`fetchEurToPlnRate(LocalDate)`)
  - `ScheduleRepositoryPort` (`save`, `findById`, `findByProfileAndDateRange`)
  - `HouseholdProfileRepositoryPort` (`save`, `findById`, `findAll`)
  - `ScheduleExportPort` (`export(DailySchedule, ExportFormat)`)
- [x] **5.3** Weryfikacja kompilacji wszystkich portów (`cd backend && ./mvnw test-compile`).

---

### [x] Krok 6: Serwis `EnergyPriceCalculator` + testy (`pl.voltflow.domain.service`)
- [x] **6.1** Implementacja `EnergyPriceCalculator.java`:
  - walidacja kompletności 96 slotów `0..95` dla jednej daty oraz kursu `EUR -> PLN`,
  - przeliczenie `rcePlnPerKwh = rcePlnPerMwh / 1000` (skala 4, `RoundingMode.HALF_UP`),
  - `importNet = rcePlnPerKwh + tariff.rateFor(slot)`, `importGross = vatRate.applyTo(importNet)`,
  - `exportPln = max(0, rcePlnPerKwh)` (net-billing z zerowaniem przy cenach ujemnych),
  - konwersja `importPriceGrossEurPerKwh` i `exportPriceEurPerKwh` wg `ExchangeRate`.
- [x] **6.2** Testy `EnergyPriceCalculatorTest.java`: taryfa płaska G11, strefowa G12, ceny dodatnie/zerowe/ujemne (weryfikacja `export == 0` dla `RCE < 0` oraz silnie ujemnego RCE), przeliczenie EUR, niekompletna lista slotów (`!= 96`) lub duplikat indeksu -> `Either.left(PricingError)`.

---

### [ ] Krok 7: Serwis `PvProductionCalculator` + testy (`pl.voltflow.domain.service`)
- [ ] **7.1** Implementacja `PvProductionCalculator.java`:
  - walidacja 96 slotów `SolarIrradianceSlot`,
  - dla `IrradianceType.GLOBAL_TILTED`: współczynnik orientacji `1.0`,
  - dla `IrradianceType.HORIZONTAL`: deterministyczny współczynnik orientacji z `tiltDegrees` (optymalnie ~`35°`) i `azimuthDegrees` (optymalnie `180°` południe),
  - `powerKw = min(peakPowerKwp, peakPowerKwp * (irradianceWm2 / 1000) * efficiency * k_orient)`, `energyKwh = powerKw * 0.25` (skala 4, `RoundingMode.HALF_UP`).
- [ ] **7.2** Testy `PvProductionCalculatorTest.java`: pełne słońce STC `1000 W/m²`, noc `0 W/m²`, porównanie dachu południowego vs północnego/wschodniego dla `HORIZONTAL`, brak podwójnego skalowania dla `GLOBAL_TILTED`, ucięcie mocy powyżej `peakPowerKwp` (np. `1300 W/m²`), niekompletne dane -> `Either.left(SolarForecastError)`.

---

### [ ] Krok 8: Serwis `NegativePriceAdvisor` + testy (`pl.voltflow.domain.service`)
- [ ] **8.1** Implementacja `NegativePriceAdvisor.java`:
  - wyszukiwanie slotów z `rcePlnPerKwh < 0` i łączenie sąsiednich indeksów w `List<NegativePriceWindow>`,
  - generowanie `List<NegativePriceRecommendation>` na bazie `HouseholdProfile`:
    - `ChargeStorage` (gdy jest magazyn z dostępnym miejscem `usableHeadroomKwh`),
    - `ChargeEv` (gdy okno ładowarki EV przecina okno cen ujemnych),
    - `ShiftAppliance` (dla urządzeń, których okno pracy nakłada się na okno cen ujemnych),
    - `IncreaseConsumption` (fallback, gdy brak powyższych).
- [ ] **8.2** Testy `NegativePriceAdvisorTest.java`: brak cen ujemnych (pusta lista), jedno ciągłe okno, dwa rozłączne okna w ciągu dnia, profil z magazynem + EV + pralką, goły profil bez PV/magazynu/EV (fallback `IncreaseConsumption`).

---

### [ ] Krok 9: Serwis `ScenarioComparator` + testy (`pl.voltflow.domain.service`)
- [ ] **9.1** Implementacja `ScenarioComparator.java`:
  - walidacja zgodności dat obu harmonogramów (`baseline.date().equals(alternative.date())`, inaczej `Either.left(ScheduleError)`),
  - wyliczenie `savingsPln`, `savingsEur`, `savingsPercent` (`0.00` gdy `baseline.netCostPln <= 0`), `selfConsumptionDelta`, `gridImportDeltaKwh`, `peakHoursImportDeltaKwh`.
- [ ] **9.2** Testy `ScenarioComparatorTest.java`: scenariusz z magazynem tańszy od bazowego, scenariusz alternatywny droższy (ujemne `savingsPln` i `savingsPercent`), koszt bazowy równy `0.00 PLN` i ujemny (brak `ArithmeticException`), niezgodne daty -> `Either.left(ScheduleError)`.

---

### [ ] Krok 10: Serwis `HistoricalStatisticsCalculator`, test czystości architektury i finalizacja (`pl.voltflow.domain.service`)
- [ ] **10.1** Implementacja `HistoricalStatisticsCalculator.java`:
  - pusta lista -> `Either.left(StatisticsError)`,
  - wyliczenie `MetricStats(average, median, min, max)` dla 5 metryk (`netCostPln`, `netCostEur`, `selfConsumptionRatio`, `pvProductionKwh`, `gridImportKwh`) oraz `daysCount`, `fromDate`, `toDate`.
- [ ] **10.2** Testy `HistoricalStatisticsCalculatorTest.java`: nieparzysta liczba dni (np. 5), parzysta liczba dni (np. 4 — średnia dwóch środkowych), 1 dzień, ujemne koszty netto z net-billingu, pusta lista -> `Either.left(StatisticsError)`.
- [ ] **10.3** Test czystości warstwy `backend/src/test/java/pl/voltflow/domain/DomainArchitectureTest.java` skanujący wszystkie pliki `.java` w `src/main/java/pl/voltflow/domain` i weryfikujący brak jakichkolwiek importów z `org.springframework.`, `jakarta.persistence.`, `com.fasterxml.jackson.`, `jakarta.validation.`.
- [ ] **10.4** Usunięcie zbędnych plików `.gitkeep` w zapełnionych katalogach `backend/src/main/java/pl/voltflow/domain/**` oraz uruchomienie pełnego zestawu testów domenowych (`cd backend && ./mvnw test -Dtest="pl.voltflow.domain.**"`).
