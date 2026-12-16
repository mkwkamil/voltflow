# VoltFlow — Faza 4: Frontend (React 19 + TypeScript + Vite + Recharts)

> **Status projektu:** Backend (Fazy 1–3: Domain Core, Persistence/Flyway, External APIs, Optimization Engine, REST API + Export) jest w 100% ukończony i zweryfikowany (**201/201 testów**, `BUILD SUCCESS`).
>
> **Cel Fazy 4:** Zbudowanie pełnej, czytelnej i responsywnej aplikacji webowej VoltFlow komunikującej się z backendem REST (`/api/v1/...`), pokrywającej wszystkie 10 wymagań biznesowych.
>
> **Stack (już zainstalowany w `frontend/package.json`):**
> - React `19.3` + TypeScript `7` + Vite `8.4`
> - Wykresy: `recharts` `3.11`
> - Ikony: `lucide-react` `1.87`
> - Linter: `oxlint` (`npm run lint`), build: `npm run build` (`tsc -b && vite build`)

---

## Strategia podziału na 2 osoby (Zero konfliktów)

Aby dwie osoby mogły pracować równolegle bez konfliktów w plikach:
1. **Najpierw szybki Krok 0 (1 osoba, branch `feature/frontend-foundation` -> PR do `main`):**
   Wspólne typy TypeScript (1:1 z DTO backendu), klient HTTP (`fetch` + obsługa RFC 7807 `ProblemDetail` + pobieranie CSV/JSON), design system (CSS variables) i szkielet nawigacji (`App.tsx` + `Layout.tsx`) z 5 zakładkami.
2. **Następnie 2 całkowicie rozłączne ścieżki równoległe:**
   - **Osoba 1 — Ścieżka A (`feature/frontend-dashboard`):** katalogi `src/features/dashboard/` i `src/features/market/` (Optymalizacja 24h, wykresy 96 slotów, alerty ujemnych cen, eksport CSV/JSON, rynek cen PSE + Kompas Energetyczny).
   - **Osoba 2 — Ścieżka B (`feature/frontend-profiles-analytics`):** katalogi `src/features/profiles/`, `src/features/compare/`, `src/features/history/` (Konfigurator profilu domu, porównywarka scenariuszy z/bez magazynu, historia i statystyki średnia/mediana/min/max).

---

## Kontrakt z backendem (`/api/v1`)

| Endpoint | Metoda | Opis |
|---|---|---|
| `/api/v1/profiles` | `GET`, `POST` | Lista profili domu / utworzenie profilu (`201 Created`) |
| `/api/v1/profiles/{id}` | `GET`, `PUT` | Szczegóły profilu / aktualizacja profilu |
| `/api/v1/schedules/optimize` | `POST` | Uruchomienie optymalizacji 24h (`LOWEST_COST`, `MAX_SELF_CONSUMPTION`, `GRID_RELIEF`) |
| `/api/v1/schedules/{id}` | `GET` | Odczyt konkretnego harmonogramu (96 slotów + zalecenia) |
| `/api/v1/schedules?profileId=&from=&to=` | `GET` | Historia zapisanych harmonogramów w zakresie dat |
| `/api/v1/schedules/compare` | `POST` | Porównanie 2 scenariuszy (np. z magazynem vs bez magazynu) |
| `/api/v1/schedules/{id}/export?format=CSV\|JSON` | `GET` | Pobranie pliku CSV lub JSON (`Content-Disposition`) |
| `/api/v1/market/prices?date=&profileId=` | `GET` | 96 slotów cen RCE, dystrybucji, VAT, EUR, statusów PSE i okien cen ujemnych |
| `/api/v1/statistics?profileId=&from=&to=` | `GET` | Statystyki historyczne (`average`, `median`, `min`, `max`) |

> **Obsługa błędów:** Backend zwraca błędy w standardzie RFC 7807 `ProblemDetail` (`title`, `status`, `detail`, opcjonalnie `field` / `errors`). Frontend wyświetla je w jednolitym komponencie `ErrorBanner`.

---

## Krok 0: Fundament Frontendu (`feature/frontend-foundation`)

### [x] Krok 0.1: Typy TypeScript i klient API (`src/api/`)
- [x] **0.1.1** `frontend/src/api/types.ts` — pełne interfejsy TS zgodne 1:1 z DTO backendu:
  - `HouseholdProfile`, `SaveProfileRequest`, `GeoLocation`, `PvInstallation`, `EnergyStorage`, `EvCharger`, `Appliance`, `DistributionTariff`, `TariffWindow`
  - `OptimizationMode`, `GridLoadStatus`, `DailySchedule`, `ScheduledSlot`, `NegativePriceRecommendation`, `OptimizeScheduleRequest`
  - `CompareScenariosRequest`, `ScenarioComparison`
  - `MarketPricesResponse`, `PriceSlot`, `NegativePriceWindow`
  - `HistoricalStatistics`, `MetricStats`
  - `ProblemDetail` (RFC 7807)
- [x] **0.1.2** `frontend/src/api/client.ts` — klient HTTP na bazie `fetch`:
  - bazowy URL z `import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080'`,
  - typowana klasa błędu `ApiError` parsująca `ProblemDetail`,
  - funkcje dla wszystkich 9 endpointów + helper `downloadScheduleExport(scheduleId, format)` pobierający plik z nagłówka `Content-Disposition`.

### [ ] Krok 0.2: Design system, Layout i nawigacja (`src/styles/`, `src/components/`, `src/App.tsx`)
- [ ] **0.2.1** `frontend/src/styles/tokens.css` + `frontend/src/index.css` — spójne zmienne CSS (paleta energetyczna, kolory statusów PSE: zielony/niebieski/pomarańczowy/czerwony, karty, tabele, responsywny grid, formularze, stany ładowania).
- [ ] **0.2.2** `frontend/src/components/ErrorBanner.tsx` i `frontend/src/components/LoadingState.tsx` — wspólne komponenty błędów `ProblemDetail` i loaderów.
- [ ] **0.2.3** `frontend/src/components/Layout.tsx` + `frontend/src/App.tsx`:
  - pasek nawigacji z 5 zakładkami: **Dashboard (24h)**, **Rynek i PSE**, **Porównywarka**, **Historia i Statystyki**, **Profil domu**,
  - górny pasek kontekstu: selektor aktywnego profilu domu (ładowany z `GET /api/v1/profiles`) oraz selektor daty (domyślnie jutro/dziś),
  - podpięcie placeholderów dla obu ścieżek, weryfikacja `npm run lint` i `npm run build`.

---

## Ścieżka A: Dashboard 24h, Optymalizacja i Rynek PSE (`feature/frontend-dashboard`)

### [ ] Krok A1: Panel optymalizacji 24h i karty KPI (`src/features/dashboard/`)
- [ ] **A1.1** `DashboardPage.tsx` — selektor trybu optymalizacji (`LOWEST_COST`, `MAX_SELF_CONSUMPTION`, `GRID_RELIEF`), przycisk **Optymalizuj 24h** (`POST /api/v1/schedules/optimize`) z obsługą stanu ładowania i błędów.
- [ ] **A1.2** `ScheduleKpiCards.tsx` — karty podsumowania dobowego:
  - koszt netto w **PLN** i **EUR** (wg kursu NBP),
  - produkcja z PV (`kWh`) i wskaźnik autokonsumpcji (`%`),
  - pobór z sieci i eksport do sieci (`kWh`).
- [ ] **A1.3** Przyciski eksportu **Pobierz CSV** i **Pobierz JSON** (`GET /api/v1/schedules/{id}/export?format=...`).

### [ ] Krok A2: Wykresy 24h (96 slotów 15-min) w Recharts (`src/features/dashboard/`)
- [ ] **A2.1** `EnergyFlowChart.tsx` — wykres złożony (`ComposedChart` / `AreaChart`) dla 96 kwadransów:
  - produkcja PV, zużycie bazowe + urządzenia + EV, pobór i eksport z sieci,
  - czytelny tooltip z godziną (`00:00`–`23:45`), aktywnymi urządzeniami i kosztem kwadransa.
- [ ] **A2.2** `BatterySocChart.tsx` — wykres poziomu naładowania magazynu energii (`SoC %`) oraz mocy ładowania/rozładowania (wyświetlany, gdy profil ma magazyn energii).
- [ ] **A2.3** `ScheduleTable.tsx` — rozwijana/filtrowalna tabela 96 slotów (opcjonalnie filtr „tylko aktywne urządzenia” / „tylko godziny szczytu”).

### [ ] Krok A3: Alerty cen ujemnych i zalecenia (`src/features/dashboard/`)
- [ ] **A3.1** `RecommendationsPanel.tsx` — czytelne karty dla każdego wariantu `NegativePriceRecommendation` (`CHARGE_BATTERY`, `CHARGE_EV`, `SHIFT_APPLIANCE`, `INCREASE_CONSUMPTION`) z oknem czasowym, minimalną ceną RCE i konkretnym opisem zalecenia.

### [ ] Krok A4: Widok Rynku Energii i Kompasu PSE (`src/features/market/`)
- [ ] **A4.1** `MarketPricesPage.tsx` — pobiera `GET /api/v1/market/prices?date=...&profileId=...`, wyświetla kurs EUR/PLN z NBP (wraz z datą tabeli) oraz baner wykrytych okien cen ujemnych.
- [ ] **A4.2** `MarketPriceChart.tsx` — wykres 15-minutowych cen w Recharts:
  - linia ceny giełdowej RCE (`PLN/kWh`) oraz ceny zakupu brutto (`RCE + dystrybucja + VAT`),
  - kolorowe tło/badge'e statusów Kompasu Energetycznego PSE (`RECOMMENDED_USE`, `NORMAL`, `SAVING_RECOMMENDED`, `SAVING_REQUIRED`),
  - linia odniesienia `0 PLN/kWh` wyraźnie podkreślająca ujemne ceny.

---

## Ścieżka B: Profil Domu, Porównywarka i Statystyki (`feature/frontend-profiles-analytics`)

### [ ] Krok B1: Konfigurator Profilu Domu (`src/features/profiles/`)
- [ ] **B1.1** `ProfilesPage.tsx` — lista zapisanych profili + wybór profilu do edycji + przycisk „Nowy profil”.
- [ ] **B1.2** `ProfileForm.tsx` — formularz z walidacją przed wysłaniem i obsługą błędów pól z `ProblemDetail`:
  - dane podstawowe: nazwa profilu, lokalizacja (`latitude`, `longitude`, np. preset Warszawa/Kraków/Gdańsk), zużycie bazowe `baseLoadKw`, stawka VAT (domyślnie `23%`),
  - przełączana sekcja **Instalacja PV** (`peakPowerKwp`, `efficiency`, `tiltDegrees`, `azimuthDegrees`),
  - przełączana sekcja **Magazyn energii** (`capacityKwh`, `maxChargePowerKw`, `maxDischargePowerKw`, `minSocPercent`, `maxSocPercent`, `initialSocPercent`, `roundTripEfficiency`),
  - przełączana sekcja **Ładowarka EV** (`maxPowerKw`, `targetEnergyKwh`, `earliestStartSlot`, `latestEndSlot`),
  - sekcja **Taryfa dystrybucyjna**: wybór `FLAT` (G11 — jedna stawka) lub `ZONE` (G12/G12w — stawka domyślna + dynamiczna lista okien taryfowych),
  - sekcja **Urządzenia domowe**: dodawanie/usuwanie urządzeń (`name`, `powerKw`, `durationSlots`, `earliestStartSlot`, `latestEndSlot`).

### [ ] Krok B2: Porównywarka Scenariuszy (`src/features/compare/`)
- [ ] **B2.1** `CompareScenariosPage.tsx` — konfigurator porównania (`POST /api/v1/schedules/compare`):
  - szybki przycisk **„Z magazynem vs Bez magazynu”** (domyślny scenariusz biznesowy) oraz możliwość porównania dwóch dowolnych trybów (`LOWEST_COST` vs `MAX_SELF_CONSUMPTION` vs `GRID_RELIEF`),
  - karty różnic i oszczędności: oszczędność w **PLN**, **EUR**, **%**, zmiana autokonsumpcji (punkty procentowe) i poboru z sieci (`kWh`).
- [ ] **B2.2** `ComparisonChart.tsx` — wykres słupkowy w Recharts porównujący oba scenariusze (koszt netto PLN/EUR, pobór z sieci, eksport, autokonsumpcja).

### [ ] Krok B3: Historia i Statystyki Historyczne (`src/features/history/`)
- [ ] **B3.1** `HistoryStatsPage.tsx` — wybór zakresu dat (`from` – `to`, domyślnie ostatnie 30 dni) i równoległe pobranie `GET /api/v1/schedules` oraz `GET /api/v1/statistics`.
- [ ] **B3.2** `StatisticsSummaryCards.tsx` — tabela/karty metryk (`average`, `median`, `min`, `max`) dla: kosztu netto PLN, kosztu netto EUR, autokonsumpcji `%`, produkcji PV `kWh`, poboru z sieci `kWh` (z czytelnym stanem pustym, gdy brak historii dla zakresu).
- [ ] **B3.3** `HistoryTableAndChart.tsx` — wykres trendu kosztów i produkcji PV dzień po dniu (Recharts) + tabela zapisanych dni z szybkimi przyciskami eksportu **CSV / JSON**.

---

## Finalizacja Fazy 4 (Integracja i Weryfikacja E2E)

### [ ] Krok F1: Spięcie widoków i weryfikacja końcowa
- [ ] **F1.1** Podpięcie wszystkich 5 gotowych widoków w `App.tsx` (zastąpienie placeholderów po mergu Ścieżki A i Ścieżki B).
- [ ] **F1.2** Weryfikacja jakości kodu:
  ```bash
  cd frontend && npm run lint && npm run build
  ```
- [ ] **F1.3** Test ręczny End-to-End z uruchomionym backendem (`docker compose up -d` + `./mvnw spring-boot:run`) i frontendem (`npm run dev` na `http://localhost:5173`):
  - utworzenie profilu domu (PV + magazyn + EV + pralka + G12),
  - wygenerowanie harmonogramu w 3 trybach i pobranie CSV/JSON,
  - sprawdzenie cen PSE i Kompasu Energetycznego,
  - porównanie scenariusza z magazynem vs bez magazynu,
  - sprawdzenie historii i statystyk (średnia, mediana, min, max).
