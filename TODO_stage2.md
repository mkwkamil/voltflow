# VoltFlow — Etap 2 (Faza 2): `feature/external-apis` & `feature/persistence-flyway` (TODO)

> **Kontekst:** Faza 1 (`feature/domain-core`) została w 100% ukończona i zmergowana do `main`. Mamy zamrożony, przetestowany kontrakt warstwy `pl.voltflow.domain` (chroniony przez `DomainArchitectureTest`).
> W **Etapie 2** pracujemy **równolegle w 2 osoby na dwóch osobnych branchach** odbitych od `main`:
> - **Ścieżka A — `feature/external-apis` (Osoba 1):** klienci zewnętrznych API (NBP XML, Open-Meteo JSON, PSE JSON + Kompas Energetyczny) + Resilience4j (`CircuitBreaker`, `Retry`, Fallback) + testy WireMock.
> - **Ścieżka B — `feature/persistence-flyway` (Osoba 2):** migracje SQL Flyway (`V1`, `V2`), encje JPA, repozytoria Spring Data, mappery `Entity <-> Domain`, adaptery PostgreSQL + testy integracyjne (`ddl-auto: validate`).
>
> Pełna specyfikacja całego projektu znajduje się w `REQUIREMENTS.txt`, a zasady architektury w [ARCHITECTURE.md](./ARCHITECTURE.md).

---

## Zasady bezkonfliktowej pracy równoległej (dla zespołu i agentów AI)

1. **Zamrożona domena i zakres zmian:**
   - **NIE modyfikujemy pakietu `pl.voltflow.domain`** — implementujemy wyłącznie porty wyjściowe (`pl.voltflow.domain.port.out.*`) w warstwie `infrastructure`.
   - **NIE modyfikujemy jeszcze** warstw `pl.voltflow.application`, `pl.voltflow.infrastructure.adapter.in.web`, `frontend`.
2. **Zero konfliktów między osobami (100% rozłączne pliki!):**
   - **NIE trzeba zmieniać `backend/pom.xml` w żadnej ze ścieżek** — wszystkie potrzebne zależności są już na `main` (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-flyway`, `flyway-database-postgresql`, `postgresql`, `vavr:0.10.5`, `resilience4j-circuitbreaker:2.2.0`, `resilience4j-retry:2.2.0`, `wiremock-standalone:3.9.2` oraz standardowy `javax.xml` z JDK 21).
   - **Ścieżka A (`feature/external-apis`)** dotyka wyłącznie:
     - `backend/src/main/java/pl/voltflow/infrastructure/adapter/out/external/**`
     - `backend/src/main/java/pl/voltflow/infrastructure/config/ExternalApisConfig.java`
     - `backend/src/main/resources/application.yml` (sekcja `voltflow.external.*` + usunięcie zbędnego `application.yaml`)
     - `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/external/**`
     - checkboxów wyłącznie w **Ścieżce A (`Kroki A1–A5`)** w tym pliku.
   - **Ścieżka B (`feature/persistence-flyway`)** dotyka wyłącznie:
     - `backend/src/main/resources/db/migration/V1__*.sql`, `V2__*.sql` (bez edycji `application.yml` — `datasource` i `ddl-auto: validate` są już skonfigurowane!)
     - `backend/src/main/java/pl/voltflow/infrastructure/adapter/out/persistence/**`
     - `backend/src/main/java/pl/voltflow/infrastructure/config/PersistenceConfig.java`
     - `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/persistence/**`
     - checkboxów wyłącznie w **Ścieżce B (`Kroki B1–B6`)** w tym pliku.
3. **Jak wystartować z Git Flow:**
   - Najpierw wrzućcie ten plik `TODO_stage2.md` na `main` (szybki PR `docs: add detailed stage 2 TODO checklist`), a potem każdy odbija swój branch z aktualnego `main`:
     ```bash
     git checkout main && git pull origin main
     # Osoba 1:
     git checkout -b feature/external-apis
     # Osoba 2:
     git checkout -b feature/persistence-flyway
     ```
   - Po ukończeniu każdego kroku uruchom testy przypisane do danego kroku, zaznacz wykonane checkboxy z `- [ ]` na `- [x]` i zrób commit w formacie Conventional Commits (`feat(external): ...`, `feat(persistence): ...`, `test(...): ...`).

---

# ŚCIEŻKA A — Branch `feature/external-apis` (Osoba 1)

> **Ważna uwaga techniczna dla Ścieżki A:**
> W `backend/pom.xml` znajdują się moduły `resilience4j-circuitbreaker:2.2.0` oraz `resilience4j-retry:2.2.0` (czyste biblioteki core, bez `resilience4j-spring-boot3` i Spring AOP). Dlatego **używamy Resilience4j programistycznie** (`CircuitBreakerRegistry`, `RetryRegistry`, `CircuitBreaker.decorateSupplier`, `Retry.decorateSupplier`), a **nie** adnotacji `@CircuitBreaker` / `@Retry`. Dzięki temu testy WireMock działają błyskawicznie bez podnoszenia pełnego `@SpringBootTest` i bazy PostgreSQL!

---

### [ ] Krok A1: Konfiguracja `ExternalApisProperties` i wspólny wykonawca Resilience4j (`pl.voltflow.infrastructure.adapter.out.external.common`)
- [ ] **A1.1** Konfiguracja w `backend/src/main/resources/application.yml` + porządek z duplikatem:
  - usuń pusty/duplikujący plik `backend/src/main/resources/application.yaml` (pozostawiając `application.yml`),
  - dopisz w `application.yml` sekcję `voltflow.external`:
    - `pse.base-url: https://api.raporty.pse.pl`
    - `open-meteo.base-url: https://api.open-meteo.com`
    - `nbp.base-url: https://api.nbp.pl`
    - `connect-timeout: 3s`, `read-timeout: 5s`
    - parametry `resilience.retry` (`max-attempts: 3`, `wait-duration: 200ms`) oraz `resilience.circuit-breaker` (`sliding-window-size: 10`, `minimum-number-of-calls: 5`, `failure-rate-threshold: 50`, `wait-duration-in-open-state: 10s`).
- [ ] **A1.2** `ExternalApisProperties.java` w `pl.voltflow.infrastructure.adapter.out.external.common`:
  - rekord/klasa `@ConfigurationProperties(prefix = "voltflow.external")` z sensownymi wartościami domyślnymi dla URL-i, timeoutów oraz parametrów `Retry` i `CircuitBreaker` (łatwe do nadpisania portem WireMocka w testach).
- [ ] **A1.3** `ResilientCallExecutor.java` w `pl.voltflow.infrastructure.adapter.out.external.common`:
  - komponent opakowujący wywołania zewnętrzne w Resilience4j `CircuitBreaker` + `Retry` (osobne nazwane instancje `"pse"`, `"open-meteo"`, `"nbp"` z rejestrów) oraz Vavr `Try` -> `Either<DomainError, T>`,
  - ponawia (`Retry`) błędy sieciowe/timeouty i błędy serwera HTTP `5xx`, ale **nie ponawia** błędów klienckich `4xx` (np. `404` w NBP),
  - wszystkie nieobsłużone błędy połączenia, wyczerpane próby `Retry` oraz otwarty obwód (`CallNotPermittedException`) mapuje na `Either.left(new DomainError.ExternalDataError(source, message))`.
- [ ] **A1.4** Test jednostkowy `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/external/common/ResilientCallExecutorTest.java`:
  - weryfikacja ponowienia (`Retry`) przy przejściowej awarii (np. 2 rzuty wyjątku sieciowego/5xx, 3. wywołanie zwraca sukces),
  - brak ponawiania dla błędu klienckiego `4xx`,
  - otwarcie `CircuitBreaker` po serii błędów i natychmiastowe zwracanie `Either.left(ExternalDataError)` bez wywoływania dostawcy.
  - Weryfikacja: `cd backend && ./mvnw test -Dtest="pl.voltflow.domain.**,pl.voltflow.infrastructure.adapter.out.external.**"`.

---

### [ ] Krok A2: Klient NBP (XML) + weekendowy fallback `404` (`pl.voltflow.infrastructure.adapter.out.external.nbp` -> `ExchangeRatePort`)
- [ ] **A2.1** `NbpXmlParser.java`:
  - bezpieczny parser XML oparty na standardowym `javax.xml.parsers.DocumentBuilderFactory` z **włączoną ochroną przed XXE** (`FEATURE_SECURE_PROCESSING`, `disallow-doctype-decl = true`, wyłączone external entities),
  - parsuje odpowiedź Tabeli A NBP (`<ExchangeRatesSeries><Rates><Rate><EffectiveDate>YYYY-MM-DD</EffectiveDate><Mid>4.3125</Mid></Rate></Rates></ExchangeRatesSeries>`),
  - zwraca `Either<DomainError, ExchangeRate>` przez `ExchangeRate.eurToPln(mid, effectiveDate)` (błędny/pusty XML -> `Either.left(new DomainError.ExternalDataError("NBP", ...))`).
- [ ] **A2.2** `NbpExchangeRateAdapter.java` implementujący `ExchangeRatePort`:
  - używa Spring `RestClient` + `ResilientCallExecutor` (instancja `"nbp"`),
  - dla `fetchEurToPlnRate(LocalDate date)`:
    1. odpytuje `GET /api/exchangerates/rates/a/eur/{date}/?format=xml`,
    2. **kluczowy przypadek brzegowy:** NBP nie publikuje tabel w weekendy i święta (oraz dla daty jutrzejszej / przed południem) i zwraca `404 Not Found` — w przypadku `404` adapter automatycznie wykonuje fallback na `GET /api/exchangerates/rates/a/eur/last/1/?format=xml` i zwraca ostatni opublikowany kurs z jego rzeczywistą `effectiveDate` z XML-a!
- [ ] **A2.3** Testy WireMock `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/external/nbp/NbpExchangeRateAdapterWireMockTest.java`:
  - dzień roboczy `200 OK` -> poprawny `ExchangeRate` (`EUR -> PLN`, pełna precyzja 4 miejsc np. `4.3125`),
  - weekend / przyszła data: `404 Not Found` na `/rates/a/eur/2026-06-14/?format=xml` -> automatyczny fallback na `/rates/a/eur/last/1/?format=xml` -> `200 OK` z piątkową `effectiveDate` (`2026-06-12`),
  - przejściowy `500 Internal Server Error` -> `Retry` -> `200 OK`,
  - uszkodzony XML oraz seria błędów otwierająca `CircuitBreaker` -> `Either.left(ExternalDataError("NBP", ...))`.

---

### [ ] Krok A3: Klient Open-Meteo (JSON, granulacja 15-min) (`pl.voltflow.infrastructure.adapter.out.external.openmeteo` -> `SolarForecastPort`)
- [ ] **A3.1** `OpenMeteoForecastResponse.java`:
  - niemutowalne rekordy DTO (`@JsonIgnoreProperties(ignoreUnknown = true)`) dla struktury JSON odpowiedzi `/v1/forecast`, sekcja `minutely_15` (`List<String> time`, `List<BigDecimal> global_tilted_irradiance`, `List<BigDecimal> shortwave_radiation`).
- [ ] **A3.2** `OpenMeteoSolarForecastAdapter.java` implementujący `SolarForecastPort`:
  - waliduje argumenty nie-null (`location`, `pvInstallation`, `date`),
  - przelicza azymut z konwencji domenowej (`0..360°`, gdzie `180° = południe`, `90° = wschód`, `270° = zachód`) na konwencję Open-Meteo (`-180..180°`, gdzie `0° = południe`, `-90° = wschód`, `+90° = zachód`): `openMeteoAzimuth = pvInstallation.azimuthDegrees() - 180`,
  - wywołuje `GET /v1/forecast` z parametrami: `latitude`, `longitude`, `minutely_15=global_tilted_irradiance,shortwave_radiation`, `tilt={tiltDegrees}`, `azimuth={openMeteoAzimuth}`, `start_date={date}`, `end_date={date}`, `timezone=Europe/Warsaw`,
  - jeśli `global_tilted_irradiance` zawiera komplet wartości, mapuje na `SolarIrradianceSlot` z `IrradianceType.GLOBAL_TILTED`; w przeciwnym razie robi fallback na `shortwave_radiation` z `IrradianceType.HORIZONTAL` (wartości `< 0` docina do `0`),
  - normalizuje wynik do dokładnie **96 slotów** o indeksach `0..95` dla zadanej `date`.
- [ ] **A3.3** Testy WireMock `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/external/openmeteo/OpenMeteoSolarForecastAdapterWireMockTest.java`:
  - pełne 96 slotów `global_tilted_irradiance` (`IrradianceType.GLOBAL_TILTED`) + asercja WireMock na query params (w tym konwersję azymutu `180 -> 0` oraz `90 -> -90`),
  - fallback na `shortwave_radiation` (`IrradianceType.HORIZONTAL`), gdy `global_tilted_irradiance` jest `null`/nieobecne,
  - błąd `503 Service Unavailable` + `Retry`, pusty/uszkodzony JSON -> `Either.left(ExternalDataError("OPEN_METEO", ...))`.

---

### [ ] Krok A4: Klient PSE (JSON: RCE 15-min + Kompas Energetyczny) (`pl.voltflow.infrastructure.adapter.out.external.pse` -> `EnergyMarketPort`)
- [ ] **A4.1** Rekordy DTO odpowiedzi PSE API v2 (`@JsonIgnoreProperties(ignoreUnknown = true)`):
  - wrapper kolekcji `{"value": [...]}` dla:
    - `/api/rce-pln` (pola m.in. `rce_pln` jako `BigDecimal` w `PLN/MWh` — obsługuje wartości ujemne, `business_date`, znacznik czasu/okresu `dtime` / `udtczas` / `period`),
    - `/api/pdgsz` (Kompas Energetyczny — godzinowy kod `usage_fcst`: `0 -> RECOMMENDED_USE`, `1 -> NORMAL`, `2 -> SAVING_RECOMMENDED`, `3 -> SAVING_REQUIRED` oraz godzina/znacznik czasu).
- [ ] **A4.2** `PseEnergyMarketAdapter.java` implementujący `EnergyMarketPort`:
  - pobiera ceny RCE dla `business_date eq 'YYYY-MM-DD'` oraz statusy Kompasu Energetycznego `/api/pdgsz` dla tej samej daty,
  - rozwija godzinowe statusy Kompasu na 4 odpowiadające im kwadranse (`hour * 4 .. hour * 4 + 3`),
  - **graceful degradation dla Kompasu:** jeśli endpoint `/api/pdgsz` zwróci błąd, `404` lub pustą listę `value` (np. PSE jeszcze nie opublikowało Kompasu na kolejny dzień), a ceny RCE są dostępne — przypisuje brakującym slotom bezpieczny status `GridLoadStatus.NORMAL`, zamiast blokować całą optymalizację; natomiast awaria `/api/rce-pln` lub pusta lista cen zwraca `Either.left(ExternalDataError("PSE", ...))`,
  - **normalizacja DST do 96 slotów:** jeśli dla doby zmiany czasu PSE zwróci 92 sloty (powielenie brakujących 4 slotów z sąsiedniej godziny) lub 100 slotów (przycięcie do 96), adapter normalizuje wyjście tak, aby domena zawsze otrzymała dokładnie 96 obiektów `EnergyPriceSlot` o indeksach `0..95`.
- [ ] **A4.3** Testy WireMock `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/external/pse/PseEnergyMarketAdapterWireMockTest.java`:
  - pełne 96 slotów RCE (w tym ujemne ceny RCE!) połączone z 24 godzinami Kompasu Energetycznego (`0..3`),
  - fallback statusu sieci do `GridLoadStatus.NORMAL`, gdy `/api/pdgsz` zwraca `500` lub pustą listę `{"value": []}`,
  - normalizacja dób 92-slotowej i 100-slotowej (DST) do dokładnie 96 slotów `0..95`,
  - błędy `500`/timeout na `/api/rce-pln` -> `Retry` oraz otwarcie `CircuitBreaker` -> `Either.left(ExternalDataError("PSE", ...))`.

---

### [ ] Krok A5: Konfiguracja Springa (`ExternalApisConfig`) i finalizacja `feature/external-apis`
- [ ] **A5.1** `ExternalApisConfig.java` w `pl.voltflow.infrastructure.config`:
  - `@Configuration`, `@EnableConfigurationProperties(ExternalApisProperties.class)`,
  - rejestruje `CircuitBreakerRegistry`, `RetryRegistry`, `ResilientCallExecutor`, skonfigurowane z timeoutami instancje `RestClient` oraz beany portów: `ExchangeRatePort`, `SolarForecastPort`, `EnergyMarketPort`.
- [ ] **A5.2** Porządki i pełna weryfikacja Ścieżki A:
  - usuń `backend/src/main/java/pl/voltflow/infrastructure/adapter/out/external/.gitkeep`,
  - uruchom wszystkie testy domenowe i zewnętrznych API:
    ```bash
    cd backend && ./mvnw test -Dtest="pl.voltflow.domain.**,pl.voltflow.infrastructure.adapter.out.external.**"
    ```
  - (opcjonalnie przy włączonym `docker compose up -d`) uruchom pełne `cd backend && ./mvnw test`, potwierdzając że `BackendApplicationTests` ładuje kontekst Springa z nowymi beanami bez błędów.










---

# ŚCIEŻKA B — Branch `feature/persistence-flyway` (Osoba 2)

> **Ważna uwaga techniczna dla Ścieżki B:**
> W `application.yml` ustawione jest `spring.jpa.hibernate.ddl-auto: validate`. Oznacza to, że Hibernate przy starcie porównuje każdą encję `@Entity` (nazwy tabel, kolumn, nullowalność i typy `NUMERIC(precision, scale)`) ze schematem utworzonym przez migracje SQL **Flyway**. Każda niezgodność typu w SQL vs JPA wywali start aplikacji — dlatego używamy czystych, znormalizowanych tabel SQL (bez zależnych od wersji Jacksona mapperów JSONB) oraz jawnych `@Column(precision = ..., scale = ...)`.
> **Nie edytuj `application.yml` ani `pom.xml`** — wszystkie ustawienia bazy są już gotowe na `main`!

---

### [x] Krok B1: Migracje bazodanowe Flyway (`backend/src/main/resources/db/migration/`)
- [x] **B1.1** `V1__create_household_profiles.sql`:
  - tabela `household_profiles`:
    - `id UUID PRIMARY KEY`
    - `name VARCHAR(255) NOT NULL`
    - `latitude NUMERIC(10, 6) NOT NULL`, `longitude NUMERIC(10, 6) NOT NULL`
    - `base_load_kw NUMERIC(12, 4) NOT NULL`
    - opcjonalne kolumny PV (`NULL` gdy `Option.none()`): `pv_peak_power_kwp NUMERIC(12, 4)`, `pv_efficiency NUMERIC(8, 4)`, `pv_tilt_degrees INTEGER`, `pv_azimuth_degrees INTEGER`
    - opcjonalne kolumny magazynu energii (`NULL` gdy `Option.none()`): `storage_capacity_kwh NUMERIC(12, 4)`, `storage_max_charge_kw NUMERIC(12, 4)`, `storage_max_discharge_kw NUMERIC(12, 4)`, `storage_min_soc NUMERIC(8, 4)`, `storage_max_soc NUMERIC(8, 4)`, `storage_initial_soc NUMERIC(8, 4)`, `storage_efficiency NUMERIC(8, 4)`
    - opcjonalne kolumny ładowarki EV (`NULL` gdy `Option.none()`): `ev_max_power_kw NUMERIC(12, 4)`, `ev_target_energy_kwh NUMERIC(12, 4)`, `ev_earliest_start_slot INTEGER`, `ev_latest_end_slot INTEGER`
    - taryfa dystrybucyjna i VAT: `tariff_type VARCHAR(32) NOT NULL` (`FLAT` lub `ZONE`), `tariff_name VARCHAR(128) NOT NULL`, `tariff_default_rate NUMERIC(12, 4) NOT NULL`, `vat_rate NUMERIC(8, 4) NOT NULL`
    - `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`, `updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
  - tabela `household_tariff_windows` (dla okien `ZoneTariff`):
    - `id BIGSERIAL PRIMARY KEY`
    - `household_profile_id UUID NOT NULL REFERENCES household_profiles(id) ON DELETE CASCADE`
    - `start_slot INTEGER NOT NULL`, `end_slot INTEGER NOT NULL`, `rate_pln_per_kwh NUMERIC(12, 4) NOT NULL`
  - tabela `household_appliances`:
    - `id BIGSERIAL PRIMARY KEY`
    - `household_profile_id UUID NOT NULL REFERENCES household_profiles(id) ON DELETE CASCADE`
    - `appliance_id VARCHAR(128) NOT NULL`, `name VARCHAR(255) NOT NULL`, `power_kw NUMERIC(12, 4) NOT NULL`, `duration_slots INTEGER NOT NULL`, `earliest_start_slot INTEGER NOT NULL`, `latest_end_slot INTEGER NOT NULL`
    - `CONSTRAINT uq_household_appliance UNIQUE (household_profile_id, appliance_id)`
- [x] **B1.2** `V2__create_daily_schedules.sql`:
  - tabela `daily_schedules`:
    - `id UUID PRIMARY KEY`
    - `household_profile_id UUID NOT NULL REFERENCES household_profiles(id) ON DELETE CASCADE`
    - `schedule_date DATE NOT NULL`
    - `optimization_mode VARCHAR(32) NOT NULL`
    - pola `ScheduleSummary`: `total_pv_production_kwh NUMERIC(14, 4) NOT NULL`, `total_consumption_kwh NUMERIC(14, 4) NOT NULL`, `total_grid_import_kwh NUMERIC(14, 4) NOT NULL`, `total_grid_export_kwh NUMERIC(14, 4) NOT NULL`, `self_consumption_ratio NUMERIC(8, 4) NOT NULL`, `peak_hours_import_kwh NUMERIC(14, 4) NOT NULL`, `total_import_cost_pln NUMERIC(14, 2) NOT NULL`, `total_export_revenue_pln NUMERIC(14, 2) NOT NULL`, `net_cost_pln NUMERIC(14, 2) NOT NULL`, `net_cost_eur NUMERIC(14, 2) NOT NULL`
    - `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
    - indeks `CREATE INDEX idx_daily_schedules_profile_date ON daily_schedules (household_profile_id, schedule_date);`
  - tabela `schedule_slots`:
    - `id BIGSERIAL PRIMARY KEY`
    - `daily_schedule_id UUID NOT NULL REFERENCES daily_schedules(id) ON DELETE CASCADE`
    - `slot_index INTEGER NOT NULL`
    - pola energetyczne (`NUMERIC(12, 4) NOT NULL`): `pv_production_kwh`, `base_load_kwh`, `appliances_load_kwh`, `ev_charge_kwh`, `battery_charge_kwh`, `battery_discharge_kwh`, `battery_soc_percent`, `grid_import_kwh`, `grid_export_kwh`
    - pola finansowe (`NUMERIC(14, 2) NOT NULL`): `import_cost_pln`, `export_revenue_pln`, `net_cost_pln`, `net_cost_eur`
    - `grid_load_status VARCHAR(32) NOT NULL`
    - `active_appliances TEXT NOT NULL DEFAULT ''`
    - `CONSTRAINT uq_schedule_slot_index UNIQUE (daily_schedule_id, slot_index)`
  - tabela `schedule_recommendations` (dla `List<NegativePriceRecommendation>`):
    - `id BIGSERIAL PRIMARY KEY`
    - `daily_schedule_id UUID NOT NULL REFERENCES daily_schedules(id) ON DELETE CASCADE`
    - `recommendation_order INTEGER NOT NULL`
    - `recommendation_type VARCHAR(32) NOT NULL` (`CHARGE_STORAGE`, `CHARGE_EV`, `SHIFT_APPLIANCE`, `INCREASE_CONSUMPTION`)
    - `window_date DATE NOT NULL`, `start_slot INTEGER NOT NULL`, `end_slot INTEGER NOT NULL`, `min_rce_pln_per_kwh NUMERIC(12, 4) NOT NULL`, `avg_rce_pln_per_kwh NUMERIC(12, 4) NOT NULL`, `slot_count INTEGER NOT NULL`
    - pola wariantowe (nullable): `recommended_charge_kwh NUMERIC(12, 4)`, `appliance_id VARCHAR(128)`, `appliance_name VARCHAR(255)`
    - `message TEXT NOT NULL`
- [x] **B1.3** Usuń `backend/src/main/resources/db/migration/.gitkeep`.

---

### [ ] Krok B2: Encje JPA, repozytorium i mapper dla `HouseholdProfile` (`pl.voltflow.infrastructure.adapter.out.persistence.profile`)
- [ ] **B2.1** Encje JPA:
  - `HouseholdProfileEntity.java`, `HouseholdTariffWindowEntity.java`, `HouseholdApplianceEntity.java` z relacjami `@OneToMany(mappedBy = ..., cascade = CascadeType.ALL, orphanRemoval = true)` i dokładnymi adnotacjami `@Column(precision = ..., scale = ...)` pasującymi 1:1 do `V1__create_household_profiles.sql` (nigdy nie nakładaj adnotacji JPA na rekordy z `domain`!).
- [ ] **B2.2** `SpringDataHouseholdProfileRepository.java` (`extends JpaRepository<HouseholdProfileEntity, UUID>`).
- [ ] **B2.3** `HouseholdProfilePersistenceMapper.java`:
  - dwukierunkowa konwersja `HouseholdProfile <-> HouseholdProfileEntity` (oraz pomocnicza metoda aktualizująca istniejącą encję zarządzaną przez Hibernate przy `save`, tak aby `orphanRemoval = true` czysto podmieniał okna taryfowe i urządzenia bez konfliktu `UNIQUE`),
  - poprawne mapowanie Vavr `Option<PvInstallation>`, `Option<EnergyStorage>`, `Option<EvCharger>` oraz `DistributionTariff` (`FlatTariff` vs `ZoneTariff`).

---

### [ ] Krok B3: Adapter `JpaHouseholdProfileRepositoryAdapter` + testy jednostkowe mappera
- [ ] **B3.1** `JpaHouseholdProfileRepositoryAdapter.java` implementujący `HouseholdProfileRepositoryPort`:
  - metody `save(HouseholdProfile)`, `findById(UUID)`, `findAll()`,
  - używa `@Transactional` (w warstwie `infrastructure` jest to w 100% dozwolone i wskazane!) oraz Vavr `Try`, mapując błędy bazy danych na `Either.left(new DomainError.ExternalDataError("POSTGRESQL", ...))`, a brak rekordu w `findById` na `Either.right(Option.none())`.
- [ ] **B3.2** Szybki test jednostkowy `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/persistence/profile/HouseholdProfilePersistenceMapperTest.java` (bez bazy danych):
  - round-trip `Domain -> Entity -> Domain` dla pełnego profilu (PV + magazyn + EV + 2 urządzenia + taryfa strefowa G12),
  - round-trip dla minimalnego profilu (`Option.none()` dla PV/magazynu/EV, pusta lista urządzeń, taryfa płaska G11).

---

### [ ] Krok B4: Encje JPA, repozytorium i mapper dla `DailySchedule` (`pl.voltflow.infrastructure.adapter.out.persistence.schedule`)
- [ ] **B4.1** Encje JPA:
  - `DailyScheduleEntity.java`, `ScheduleSlotEntity.java`, `ScheduleRecommendationEntity.java` z relacjami `@OneToMany(..., cascade = CascadeType.ALL, orphanRemoval = true)` i typami kolumn zgodnymi 1:1 z `V2__create_daily_schedules.sql`.
- [ ] **B4.2** `SpringDataDailyScheduleRepository.java` (`extends JpaRepository<DailyScheduleEntity, UUID>`):
  - metoda `List<DailyScheduleEntity> findByHouseholdProfileIdAndScheduleDateBetweenOrderByScheduleDateAsc(UUID householdProfileId, LocalDate from, LocalDate to)`.
- [ ] **B4.3** `DailySchedulePersistenceMapper.java`:
  - dwukierunkowe mapowanie `DailySchedule <-> DailyScheduleEntity`:
    - 96 obiektów `ScheduleSlot` (wraz z kodowaniem/dekodowaniem `List<String> activeAppliances` do kolumny `active_appliances`),
    - `ScheduleSummary` (`Money.pln(...)`, `Money.eur(...)`),
    - wyczerpujący `switch` po `sealed interface NegativePriceRecommendation` mapujący wszystkie 4 warianty (`ChargeStorage`, `ChargeEv`, `ShiftAppliance`, `IncreaseConsumption`) z zachowaniem kolejności `recommendation_order`.

---

### [ ] Krok B5: Adapter `JpaScheduleRepositoryAdapter`, `PersistenceConfig` i testy jednostkowe mappera
- [ ] **B5.1** `JpaScheduleRepositoryAdapter.java` implementujący `ScheduleRepositoryPort`:
  - metody `save(DailySchedule)`, `findById(UUID)`, `findByProfileAndDateRange(UUID householdProfileId, LocalDate from, LocalDate to)`,
  - walidacja argumentów (np. `from != null && to != null && !from.isAfter(to)` -> w razie błędu `Either.left(ValidationError)`), obsługa wyjątków bazy przez Vavr `Try` -> `Either.left(new DomainError.ExternalDataError("POSTGRESQL", ...))`.
- [ ] **B5.2** `PersistenceConfig.java` w `pl.voltflow.infrastructure.config`:
  - `@Configuration` rejestrująca beany `HouseholdProfileRepositoryPort` oraz `ScheduleRepositoryPort`,
  - usunięcie `backend/src/main/java/pl/voltflow/infrastructure/adapter/out/persistence/.gitkeep`.
- [ ] **B5.3** Szybki test jednostkowy `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/persistence/schedule/DailySchedulePersistenceMapperTest.java`:
  - round-trip `Domain -> Entity -> Domain` pełnego 96-slotowego `DailySchedule` zawierającego aktywne urządzenia, ujemny koszt netto oraz wszystkie 4 warianty `NegativePriceRecommendation`.

---

### [ ] Krok B6: Testy integracyjne z PostgreSQL i Flyway (`ddl-auto: validate`)
- [ ] **B6.1** `HouseholdProfileRepositoryIntegrationTest.java` w `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/persistence/profile/`:
  - test integracyjny ze Spring Boot + Flyway + PostgreSQL (`docker compose up -d` lokalnie oraz serwis `postgres` w GitHub Actions CI):
    - weryfikuje, że Flyway wykonuje migracje `V1` i `V2`, a Hibernate przechodzi `ddl-auto: validate`,
    - testuje zapis profilu, odczyt po `id` (`Option.some`), brak profilu (`Option.none`), aktualizację istniejącego profilu (zmiana listy urządzeń i okien taryfowych G12 -> G11 bez błędów kluczy unikalnych) oraz `findAll()`.
- [ ] **B6.2** `ScheduleRepositoryIntegrationTest.java` w `backend/src/test/java/pl/voltflow/infrastructure/adapter/out/persistence/schedule/`:
  - testuje zapis pełnego 96-slotowego `DailySchedule` z rekomendacjami cen ujemnych (powiązanego z zapisanym `HouseholdProfile`),
  - odczyt `findById` (dokładne odtworzenie 96 slotów `0..95`, podsumowania i rekomendacji),
  - filtrowanie historii `findByProfileAndDateRange(profileId, from, to)` dla kilku zapisanych dni (z pominięciem dni spoza zakresu).
- [ ] **B6.3** Pełna weryfikacja Ścieżki B:
  ```bash
  docker compose up -d
  cd backend && ./mvnw test
  ```
  Wszystkie testy (w tym `DomainArchitectureTest`, testy jednostkowe mapperów, testy integracyjne repozytoriów oraz `BackendApplicationTests`) muszą zakończyć się `BUILD SUCCESS`.
