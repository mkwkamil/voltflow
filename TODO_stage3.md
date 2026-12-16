# VoltFlow — Etap 3 (Faza 3): `feature/optimization-engine` & `feature/rest-api` (TODO)

> **Kontekst:** Fazy 1 (`feature/domain-core`) i 2 (`feature/persistence-flyway` + `feature/external-apis`) są ukończone. Mamy kompletny rdzeń domenowy, persystencję PostgreSQL/Flyway oraz wszystkich 3 klientów zewnętrznych API (PSE, Open-Meteo, NBP) z Resilience4j.
>
> W **Etapie 3** spinamy cały backend w działający produkt na **dwóch niezależnych, bezkonfliktowych ścieżkach**:
> - **Ścieżka A — `feature/optimization-engine`:** silnik optymalizacji 24h (3 tryby: `LOWEST_COST`, `MAX_SELF_CONSUMPTION`, `GRID_RELIEF`), wszystkie przypadki użycia i lekkie query use case'y w `pl.voltflow.application.usecase` (100% czysta Java 21 bez adnotacji Springa!), `DomainConfig` + `ApplicationConfig` oraz testy jednostkowe + `ApplicationArchitectureTest`.
> - **Ścieżka B — `feature/rest-api`:** adapter eksportu CSV/JSON (`ScheduleExportPort`), kontrolery REST `/api/v1/*`, DTO z walidacją `jakarta.validation`, globalny handler błędów RFC 7807 `ProblemDetail`, konfiguracja CORS (`WebConfig`) oraz testy MockMvc / jednostkowe.
>
> Pełna specyfikacja projektu znajduje się w `REQUIREMENTS.txt`, a zasady architektury w [ARCHITECTURE.md](./ARCHITECTURE.md).

---

## Zasady bezkonfliktowej pracy równoległej (dla zespołu i agentów AI)

1. **Ścisła czystość warstw:**
   - **`pl.voltflow.domain`**: zamrożone z Fazy 1 (jedyny planowany dodatek to 2 lekkie interfejsy zapytań `GetScheduleQuery` i `GetMarketPricesQuery` w `pl.voltflow.domain.port.in`, dzięki którym kontrolery REST zachowają w 100% czystą architekturę heksagonalną bez wywoływania `port.out`!).
   - **`pl.voltflow.application`**: **CZYSTA JAVA 21 + Vavr** — **absolutny zakaz** `@Service`, `@Component`, `@Transactional` i innych importów `org.springframework.*` (pilnowane nowym `ApplicationArchitectureTest`). Wiring beanów odbywa się wyłącznie w `pl.voltflow.infrastructure.config`.
   - **`pl.voltflow.infrastructure`**: tu siedzą kontrolery REST, Jackson, `ProblemDetail`, `jakarta.validation`, CORS i klasy `@Configuration`.
2. **Zero konfliktów między Ścieżką A i Ścieżką B (100% rozłączne pliki!):**
   - **Ścieżka A (`feature/optimization-engine`)** dotyka wyłącznie:
     - `backend/src/main/java/pl/voltflow/application/usecase/**`
     - `backend/src/main/java/pl/voltflow/infrastructure/config/DomainConfig.java` oraz `ApplicationConfig.java`
     - `backend/src/test/java/pl/voltflow/application/**`
     - checkboxów w **Ścieżce A (`Kroki A1–A6`)** w tym pliku.
   - **Ścieżka B (`feature/rest-api`)** dotyka wyłącznie:
     - `backend/src/main/java/pl/voltflow/infrastructure/adapter/out/export/**`
     - `backend/src/main/java/pl/voltflow/infrastructure/adapter/in/web/**`
     - `backend/src/main/java/pl/voltflow/infrastructure/config/WebConfig.java` oraz `ExportConfig.java`
     - `backend/src/test/java/pl/voltflow/infrastructure/adapter/in/web/**` oraz `.../out/export/**`
     - checkboxów w **Ścieżce B (`Kroki B1–B6`)** w tym pliku.
   - **Uwaga o kolejności startu:** Jeśli obie osoby chcą pracować w 100% równolegle, najpierw wrzućcie na `main` ten plik `TODO_stage3.md` (oraz 2 drobne interfejsy `GetScheduleQuery` i `GetMarketPricesQuery` w `domain/port/in`), a potem każdy odbija swój branch z aktualnego `main`:
     ```bash
     git checkout main && git pull origin main
     # Osoba 1:
     git checkout -b feature/optimization-engine
     # Osoba 2:
     git checkout -b feature/rest-api
     ```

---

# ŚCIEŻKA A — Branch `feature/optimization-engine`

### [x] Krok A1: Dwa lekkie porty zapytań (`GetScheduleQuery`, `GetMarketPricesQuery`) + `ApplicationArchitectureTest`
- [x] **A1.1** Dodaj w `pl.voltflow.domain.port.in` (czysta Java 21 + Vavr, bez Springa):
  - `GetScheduleQuery.java`:
    - `Either<DomainError, Option<DailySchedule>> findById(UUID scheduleId);`
    - `Either<DomainError, List<DailySchedule>> findByProfileAndDateRange(UUID householdProfileId, LocalDate from, LocalDate to);`
  - `GetMarketPricesQuery.java`:
    - rekord wynikowy `MarketPricesView(LocalDate date, ExchangeRate exchangeRate, List<CalculatedPriceSlot> slots, List<NegativePriceWindow> negativePriceWindows)`
    - `Either<DomainError, MarketPricesView> getDailyPrices(LocalDate date, DistributionTariff tariff, VatRate vatRate);`
- [x] **A1.2** `backend/src/test/java/pl/voltflow/application/ApplicationArchitectureTest.java`:
  - skanuje `src/main/java/pl/voltflow/application` (analogicznie do `DomainArchitectureTest`) i weryfikuje zero importów z `org.springframework.`, `jakarta.persistence.`, `com.fasterxml.jackson.`, `jakarta.validation.`.

---

### [ ] Krok A2: Silnik optymalizacji 24h — `ScheduleOptimizer` (`pl.voltflow.application.usecase`)
- [ ] **A2.1** `ScheduleOptimizer.java` (czysta, deterministyczna, bezstanowa klasa w `pl.voltflow.application.usecase`):
  - wejście: `HouseholdProfile profile`, `LocalDate date`, `OptimizationMode mode`, `List<CalculatedPriceSlot> priceSlots` (96), `List<PvProductionSlot> pvSlots` (96, lub 96 zer gdy brak PV), `ExchangeRate exchangeRate`, `List<NegativePriceRecommendation> recommendations`,
  - realizuje 3 etapy planowania dla każdego z 3 trybów:
    1. **Nieprzerywalne urządzenia (`Appliance`):** wyszukuje optymalny ciągły blok `durationSlots` w oknie `[earliestStartSlot, latestEndSlot]` (wg funkcji kosztu wybranego trybu: najniższy koszt krańcowy netto dla `LOWEST_COST`, maksymalne pokrycie nadwyżką PV dla `MAX_SELF_CONSUMPTION`, minimalizacja nakładania na godziny szczytu `SAVING_REQUIRED`/`SAVING_RECOMMENDED` i preferencja `RECOMMENDED_USE` dla `GRID_RELIEF`).
    2. **Przerywalna ładowarka EV (`EvCharger`):** sortuje dozwolone sloty `[earliestStartSlot, latestEndSlot]` wg priorytetu trybu i przydziela energię do `maxChargePerSlotKwh()` aż do osiągnięcia `targetEnergyKwh` (w ostatnim slocie może przydzielić ułamek mocy).
    3. **Magazyn energii (`EnergyStorage`):** symulacja slot po slocie (`0..95`) z poszanowaniem `minSocPercent <= SoC <= maxSocPercent`, limitów `maxChargePerSlotKwh()` / `maxDischargePerSlotKwh()` oraz strat `roundTripEfficiency`:
       - `LOWEST_COST`: magazynuje nadwyżki PV + ładuje z sieci w najtańszych / ujemnych slotach, rozładowuje w najdroższych (gdy różnica cen pokrywa straty sprawności),
       - `MAX_SELF_CONSUMPTION`: maksymalnie ładuje z nadwyżek PV i rozładowuje przy każdym deficycie (brak arbitrażu z sieci),
       - `GRID_RELIEF`: ładuje z PV lub poza szczytem (`RECOMMENDED_USE`/`NORMAL`) i rozładowuje w godzinach szczytu (`SAVING_REQUIRED` / `SAVING_RECOMMENDED`), zbijając `peakHoursImportKwh`.
  - dla każdego slotu wylicza ścisły bilans energetyczny (`gridImport`, `gridExport`) oraz koszty `importCostPln`, `exportRevenuePln`, `netCostPln`, `netCostEur` (net-billing z `CalculatedPriceSlot`), budując pełny `DailySchedule.of(...)`.
- [ ] **A2.2** Testy jednostkowe `backend/src/test/java/pl/voltflow/application/usecase/ScheduleOptimizerTest.java`:
  - weryfikacja bilansu energetycznego w każdym z 96 slotów i ograniczeń SoC baterii (`minSoc <= soc <= maxSoc`),
  - sprawdzenie ciągłości pracy `Appliance` i pełnego naładowania `EvCharger == targetEnergyKwh`,
  - porównanie 3 trybów na tym samym dniu:
    - `LOWEST_COST` daje najniższy (lub równy) `netCostPln`,
    - `MAX_SELF_CONSUMPTION` daje najwyższy (lub równy) `selfConsumptionRatio`,
    - `GRID_RELIEF` daje najniższy (lub równy) `peakHoursImportKwh`,
  - scenariusz bez PV, bez magazynu i bez EV (samo `baseLoadKw` + pralka) oraz scenariusz z ujemnymi cenami RCE.

---

### [ ] Krok A3: `OptimizeScheduleService` i `CompareScenariosService` (`pl.voltflow.application.usecase`)
- [ ] **A3.1** `OptimizeScheduleService.java` implementujący `OptimizeScheduleUseCase`:
  - orkiestruje: `HouseholdProfileRepositoryPort.findById` (brak -> `NotFoundError`) -> `EnergyMarketPort.fetchDailyPrices` -> `ExchangeRatePort.fetchEurToPlnRate` -> opcjonalnie `SolarForecastPort.fetchDailyIrradiance` + `PvProductionCalculator` (gdy brak PV -> 96 slotów `0 kWh`) -> `EnergyPriceCalculator` -> `NegativePriceAdvisor` -> `ScheduleOptimizer` -> `ScheduleRepositoryPort.save`.
- [ ] **A3.2** `CompareScenariosService.java` implementujący `CompareScenariosUseCase`:
  - pobiera dane rynkowe i kurs EUR/PLN **raz** dla `command.date()`, uruchamia `ScheduleOptimizer` dla obu wariantów (`baseline` i `alternative` — bez zapisywania w bazie danych!) i zwraca wynik z `ScenarioComparator.compare(...)`.
- [ ] **A3.3** Testy jednostkowe `OptimizeScheduleServiceTest.java` i `CompareScenariosServiceTest.java` (lekkie stuby portów w pamięci — bez Springa i bez bazy, weryfikujące happy path, brak profilu `NotFoundError`, propagację błędu `ExternalDataError` z PSE/NBP/Open-Meteo oraz porównanie „bez magazynu vs z magazynem”).

---

### [ ] Krok A4: Pozostałe Use Case'y i Query Use Case'y (`pl.voltflow.application.usecase`)
- [ ] **A4.1** `ManageHouseholdProfileService.java` (implementuje `ManageHouseholdProfileUseCase` -> deleguje do `HouseholdProfileRepositoryPort`).
- [ ] **A4.2** `GetHistoricalStatsService.java` (implementuje `GetHistoricalStatsUseCase` -> pobiera harmonogramy z `ScheduleRepositoryPort.findByProfileAndDateRange` i liczy statystyki w `HistoricalStatisticsCalculator`).
- [ ] **A4.3** `ExportScheduleService.java` (implementuje `ExportScheduleUseCase` -> pobiera harmonogram z `ScheduleRepositoryPort.findById`, brak -> `NotFoundError`, wywołuje `ScheduleExportPort.export`).
- [ ] **A4.4** `GetScheduleService.java` (implementuje `GetScheduleQuery`) oraz `GetMarketPricesService.java` (implementuje `GetMarketPricesQuery` -> `EnergyMarketPort` + `ExchangeRatePort` + `EnergyPriceCalculator` + `NegativePriceAdvisor.findNegativeWindows`).
- [ ] **A4.5** Testy jednostkowe `ApplicationServicesTest.java` pokrywające powyższe 5 serwisów (happy path + `NotFoundError` + propagacja błędów).

---

### [ ] Krok A5: Wiring beanów Springa (`DomainConfig`, `ApplicationConfig`) i finalizacja `feature/optimization-engine`
- [ ] **A5.1** `pl.voltflow.infrastructure.config.DomainConfig.java`:
  - `@Configuration` rejestrująca beany wszystkich 5 czystych serwisów domenowych (`EnergyPriceCalculator`, `PvProductionCalculator`, `NegativePriceAdvisor`, `ScenarioComparator`, `HistoricalStatisticsCalculator`).
- [ ] **A5.2** `pl.voltflow.infrastructure.config.ApplicationConfig.java`:
  - `@Configuration` rejestrująca `ScheduleOptimizer` oraz wszystkie Use Case'y (`OptimizeScheduleUseCase`, `CompareScenariosUseCase`, `GetHistoricalStatsUseCase`, `ManageHouseholdProfileUseCase`, `GetScheduleQuery`, `GetMarketPricesQuery`, a `ExportScheduleUseCase` warunkowo lub po obecności `ScheduleExportPort` — np. `@ConditionalOnBean(ScheduleExportPort.class)`, dzięki czemu aplikacja wstaje także przed zmergowaniem Ścieżki B!).
- [ ] **A5.3** Usunięcie `backend/src/main/java/pl/voltflow/application/usecase/.gitkeep` i uruchomienie testów:
  ```bash
  cd backend && ./mvnw test -Dtest="pl.voltflow.domain.**,pl.voltflow.application.**"
  ```










---

# ŚCIEŻKA B — Branch `feature/rest-api`

### [x] Krok B1: Adapter eksportu CSV i JSON (`pl.voltflow.infrastructure.adapter.out.export` -> `ScheduleExportPort`)
- [x] **B1.1** `ScheduleExportAdapter.java` implementujący `ScheduleExportPort`:
  - **CSV (UTF-8):** nagłówek:
    `slot_index,start_time,end_time,pv_kwh,base_load_kwh,appliances_kwh,ev_kwh,battery_charge_kwh,battery_discharge_kwh,battery_soc_pct,grid_import_kwh,grid_export_kwh,net_cost_pln,net_cost_eur,grid_status,active_appliances`
    + 96 wierszy z poprawnym escapowaniem CSV, nazwa pliku `voltflow-schedule-{date}-{mode}.csv`.
  - **JSON:** serializacja pełnego harmonogramu przez Jackson (`ObjectMapper`), nazwa pliku `voltflow-schedule-{date}-{mode}.json`.
- [x] **B1.2** `pl.voltflow.infrastructure.config.ExportConfig.java` (`@Configuration` rejestrująca bean `ScheduleExportPort`).
- [x] **B1.3** Test jednostkowy `ScheduleExportAdapterTest.java` (weryfikacja nagłówka, 97 linii CSV, poprawności JSON i nazwy pliku).

---

### [x] Krok B2: Globalna obsługa błędów RFC 7807 (`ProblemDetail`) i CORS (`pl.voltflow.infrastructure.adapter.in.web.error` & `config`)
- [x] **B2.1** `DomainErrorHttpMapper.java` + `GlobalExceptionHandler.java` (`@RestControllerAdvice`):
  - wyczerpujący `switch` po `sealed interface DomainError` -> RFC 7807 `ProblemDetail`:
    - `ValidationError` -> `400 Bad Request` (z polem `field`)
    - `NotFoundError` -> `404 Not Found` (z `resource`, `identifier`)
    - `PricingError` / `SolarForecastError` / `ScheduleError` / `StatisticsError` -> `422 Unprocessable Entity`
    - `ExternalDataError` -> `502 Bad Gateway` (lub `503 Service Unavailable` gdy CircuitBreaker jest `OPEN`, z polem `source`)
  - obsługa `MethodArgumentNotValidException` (błędy `@Valid` z `jakarta.validation`) -> `400 Bad Request` z listą błędnych pól w `ProblemDetail`.
- [x] **B2.2** `pl.voltflow.infrastructure.config.WebConfig.java`:
  - konfiguracja CORS (`WebMvcConfigurer`) zezwalająca na origin `http://localhost:5173` (oraz konfigurowalne przez `voltflow.cors.allowed-origins`), metody `GET, POST, PUT, DELETE, OPTIONS` i nagłówek `Content-Disposition` (dla pobierania plików CSV/JSON na froncie).

---

### [x] Krok B3: Kontroler profili domu (`HouseholdProfileController` — `/api/v1/profiles`)
- [x] **B3.1** DTO request/response (`CreateOrUpdateProfileRequest` z adnotacjami `@NotBlank`, `@NotNull`, `@DecimalMin`, `@Valid`, `ProfileResponse`) + mapper `ProfileWebMapper`.
- [x] **B3.2** `HouseholdProfileController.java`:
  - `GET /api/v1/profiles` -> lista profili (`200 OK`)
  - `GET /api/v1/profiles/{id}` -> szczegóły profilu (`200 OK` lub `404 ProblemDetail`)
  - `POST /api/v1/profiles` -> utworzenie nowego profilu (`201 Created` + `Location`)
  - `PUT /api/v1/profiles/{id}` -> aktualizacja istniejącego profilu (`200 OK`)
- [x] **B3.3** Testy MockMvc `HouseholdProfileControllerTest.java` (sukcesy `200`/`201`, walidacja `@Valid` -> `400 ProblemDetail`, brak profilu -> `404 ProblemDetail`).

---

### [x] Krok B4: Kontroler harmonogramów, porównywarki i eksportu (`ScheduleController` — `/api/v1/schedules`)
- [x] **B4.1** DTO request/response (`OptimizeScheduleRequest`, `CompareScenariosRequest` — w tym wygodny tryb porównania „profil z magazynem vs bez magazynu” lub 2 tryby, `DailyScheduleResponse`, `ScenarioComparisonResponse`) + `ScheduleWebMapper`.
- [x] **B4.2** `ScheduleController.java`:
  - `POST /api/v1/schedules/optimize` -> wywołuje `OptimizeScheduleUseCase` (`201 Created`)
  - `GET /api/v1/schedules/{id}` -> wywołuje `GetScheduleQuery.findById` (`200 OK` / `404`)
  - `GET /api/v1/schedules?profileId=&from=&to=` -> wywołuje `GetScheduleQuery.findByProfileAndDateRange` (`200 OK`)
  - `POST /api/v1/schedules/compare` -> wywołuje `CompareScenariosUseCase` (`200 OK`)
  - `GET /api/v1/schedules/{id}/export?format=CSV|JSON` -> wywołuje `ExportScheduleUseCase` (`200 OK`, nagłówek `Content-Disposition: attachment; filename="..."` oraz odpowiedni `Content-Type`).
- [x] **B4.3** Testy MockMvc `ScheduleControllerTest.java` (optymalizacja, odczyt, historia, porównywarka, pobieranie pliku CSV/JSON z weryfikacją nagłówków, mapowanie błędów domenowych na `ProblemDetail`).

---

### [x] Krok B5: Kontroler rynku energii i statystyk (`MarketController` & `StatisticsController`)
- [x] **B5.1** `MarketController.java`:
  - `GET /api/v1/market/prices?date=YYYY-MM-DD` (opcjonalnie `&profileId=...`, z domyślną taryfą G11 i VAT 23% gdy brak `profileId`) -> wywołuje `GetMarketPricesQuery` (`200 OK`).
- [x] **B5.2** `StatisticsController.java`:
  - `GET /api/v1/statistics?profileId=...&from=YYYY-MM-DD&to=YYYY-MM-DD` -> wywołuje `GetHistoricalStatsUseCase` (`200 OK`, pusta historia -> `422 ProblemDetail`).
- [x] **B5.3** Testy MockMvc `MarketAndStatisticsControllerTest.java`.

---

### [x] Krok B6: Finalizacja `feature/rest-api` i pełna weryfikacja
- [x] **B6.1** Usuń `backend/src/main/java/pl/voltflow/infrastructure/adapter/in/web/.gitkeep`.
- [x] **B6.2** Uruchom pełny zestaw testów:
  ```bash
  cd backend && ./mvnw test -Dtest="pl.voltflow.domain.**,pl.voltflow.infrastructure.adapter.in.web.**,pl.voltflow.infrastructure.adapter.out.export.**"
  ```
  oraz (po zmergowaniu obu ścieżek Fazy 3 i przy włączonym `docker compose up -d`) pełne `cd backend && ./mvnw test`, potwierdzając, że cały backend wstaje od zera z pełnym łańcuchem REST -> Application -> Domain -> Persistence & External APIs!
- [ ] **Post-merge cleanup (po zmergowaniu `feature/optimization-engine` do `main`):** Usuń tymczasowe adnotacje `@ConditionalOnBean(...)` (oznaczone komentarzem `// TODO(stage3-merge)`) z 4 kontrolerów: `HouseholdProfileController`, `ScheduleController`, `MarketController`, `StatisticsController`. Dodano je tymczasowo, aby `feature/rest-api` przechodziło CI (`BackendApplicationTests`) przed mergem Ścieżki A.
