# VoltFlow

Aplikacja webowa do optymalizacji domowego zużycia energii elektrycznej oraz fotowoltaiki (PV) na kolejne 24 godziny w granulacji 15-minutowej (**96 slotów na dobę**).

VoltFlow łączy w czasie rzeczywistym dane z trzech zewnętrznych API (**PSE**, **Open-Meteo**, **NBP**), przelicza ceny energii z uwzględnieniem taryf dystrybucyjnych (`G11` / `G12` / `G12w`) oraz podatku VAT, generuje optymalny harmonogram pracy magazynu energii, ładowarki EV i urządzeń domowych, a następnie zapisuje historię w PostgreSQL i udostępnia eksport do CSV/JSON.

---

## Kluczowe funkcjonalności

1. **Integracja z rynkiem energii (PSE API v2)** — pobieranie 15-minutowych cen RCE oraz statusów obciążenia sieci z *Kompasu Energetycznego PSE* (`RECOMMENDED_USE`, `NORMAL`, `SAVING_RECOMMENDED`, `SAVING_REQUIRED`).
2. **Prognoza produkcji z PV (Open-Meteo)** — wyliczanie uzysku energii na podstawie prognozy nasłonecznienia oraz parametrów instalacji (moc `kWp`, sprawność, nachylenie i azymut dachu).
3. **Przeliczanie kosztów i walut (NBP XML)** — rozliczenie net-billing (zakup: `(RCE + dystrybucja) * (1 + VAT)`, eksport: `max(0, RCE)`) oraz przeliczanie kosztów na EUR.
4. **Konfigurator profilu domu** — lokalizacja, zużycie bazowe, instalacja PV, magazyn energii (`kWh`, moce ładowania/rozładowania, `SoC min/max/init`, sprawność round-trip), przerywalna ładowarka EV, nieprzerywalne urządzenia domowe (np. pralka, zmywarka) oraz taryfy `FLAT` (`G11`) i `ZONE` (`G12`/`G12w`).
5. **Optymalizacja 24h w 3 trybach:**
   - `LOWEST_COST` — minimalizacja kosztu zakupu energii,
   - `MAX_SELF_CONSUMPTION` — maksymalizacja zużycia własnego z PV,
   - `GRID_RELIEF` — odciążenie sieci i unikanie godzin szczytu PSE.
6. **Wykrywanie cen ujemnych i zalecenia** — automatyczna identyfikacja okien z ujemnym RCE oraz generowanie zaleceń (`CHARGE_BATTERY`, `CHARGE_EV`, `SHIFT_APPLIANCE`, `INCREASE_CONSUMPTION`).
7. **Porównywarka scenariuszy** — zestawienie kosztów i autokonsumpcji dla tego samego dnia (np. *z magazynem energii vs bez magazynu* lub różne tryby optymalizacji).
8. **Historia i statystyki (PostgreSQL + Flyway)** — zapisywanie zoptymalizowanych dni oraz obliczanie statystyk: **średnia, mediana, min, max**.
9. **Eksport harmonogramów** — pobieranie gotowego planu 96 slotów do formatu **CSV** (UTF-8, RFC 4180) lub **JSON**.
10. **Interfejs użytkownika** — responsywny dashboard w stylu *MarineX* z przełącznikiem motywu **Dark / Light**, własnym kalendarzem (`DatePicker`) i interaktywnymi wykresami **Recharts**.

---

## Stack technologiczny

| Warstwa | Technologie |
|---|---|
| **Backend** | Java 21, Spring Boot 4.2.0, Spring Data JPA, Hibernate 7, Flyway, Vavr (`Either` / `Try` / `Option`), Resilience4j (Retry + Circuit Breaker), Caffeine Cache, springdoc-openapi (Swagger UI), Jackson 3 |
| **Baza danych** | PostgreSQL 16 (migracje Flyway `V1`, `V2`) |
| **Frontend** | React 19, TypeScript, Vite 8, Recharts 3, Lucide Icons, Oxlint |
| **Testy i jakość** | JUnit 5, AssertJ, WireMock, MockMvc, `DomainArchitectureTest`, GitHub Actions CI |
| **Konteneryzacja** | Docker, Docker Compose, Nginx (reverse proxy `/api/` → backend) |

---

## Architektura

Backend realizuje **architekturę heksagonalną (Ports & Adapters)** opisaną szczegółowo w [ARCHITECTURE.md](./ARCHITECTURE.md):

- `pl.voltflow.domain` — **czysta Java 21 + Vavr** (zero zależności od Springa, JPA i Jacksona — weryfikowane automatycznie przez `DomainArchitectureTest`). Zawiera niemutowalne modele (`record`, `sealed interface`), porty (`port/in`, `port/out`) oraz 5 czystych serwisów domenowych.
- `pl.voltflow.application` — orkiestracja przypadków użycia i silnik optymalizacji 24h (czysta Java 21).
- `pl.voltflow.infrastructure` — adaptery HTTP (PSE, Open-Meteo, NBP), persystencja PostgreSQL/Flyway, eksport CSV/JSON, kontrolery REST, globalna obsługa błędów RFC 7807 `ProblemDetail` i konfiguracja CORS.

---

## Szybki start

### Opcja A: Cała aplikacja jedną komendą (Docker Compose)

Wymagany wyłącznie **Docker Desktop**:

```bash
docker compose up --build
```

Po uruchomieniu:
- Frontend: **http://localhost:5173** *(Nginx serwuje build produkcyjny i proxuje `/api/*` do backendu)*
- Backend API: **http://localhost:8080**
- Swagger UI (OpenAPI 3): **http://localhost:8080/swagger-ui.html**
- PostgreSQL: `localhost:5432` (baza: `voltflow`, użytkownik: `voltflow`)

Zatrzymanie kontenerów:

```bash
docker compose down
```

### Opcja B: Tryb deweloperski (z Hot Reload)

Wymagania: **Java 21**, **Node.js 22+**, **Docker Desktop**.

1. **Baza danych (PostgreSQL):**
   ```bash
   docker compose up -d postgres
   ```
2. **Backend (port 8080):**
   ```bash
   cd backend
   ./mvnw spring-boot:run
   ```
3. **Frontend (port 5173):**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

> **Uwaga (macOS):** Jeśli na porcie `5432` działa lokalny PostgreSQL (np. zainstalowany przez Homebrew), zatrzymaj go (`brew services stop postgresql@17`), aby ruch trafiał do kontenera `voltflow-db`.

---

## Główne endpointy REST (`/api/v1`)

| Metoda | Endpoint | Opis |
|---|---|---|
| `GET`, `POST` | `/api/v1/profiles` | Lista profili domu / utworzenie nowego profilu (`201 Created`) |
| `GET`, `PUT` | `/api/v1/profiles/{id}` | Szczegóły profilu / aktualizacja profilu |
| `POST` | `/api/v1/schedules/optimize` | Generowanie i zapis harmonogramu 24h (96 slotów) |
| `GET` | `/api/v1/schedules/{id}` | Odczyt zapisanego harmonogramu |
| `GET` | `/api/v1/schedules?profileId=&from=&to=` | Historia zapisanych harmonogramów w zakresie dat |
| `POST` | `/api/v1/schedules/compare` | Porównanie dwóch scenariuszy (np. z magazynem vs bez) |
| `GET` | `/api/v1/schedules/{id}/export?format=CSV\|JSON` | Eksport harmonogramu do pliku CSV lub JSON |
| `GET` | `/api/v1/market/prices?date=&profileId=` | Ceny RCE, dystrybucja, VAT, EUR, statusy PSE i okna cen ujemnych |
| `GET` | `/api/v1/statistics?profileId=&from=&to=` | Statystyki historyczne (`average`, `median`, `min`, `max`) |

Błędy zwracane są w standardzie **RFC 7807 `ProblemDetail`**.

---

## Testy i weryfikacja

### Backend (201 testów: domena, architektura, silnik, WireMock, REST, PostgreSQL)

Wymagany uruchomiony kontener `postgres` (`docker compose up -d postgres`):

```bash
cd backend
./mvnw test
```

### Frontend (lint + kontrola typów + build produkcyjny)

```bash
cd frontend
npm run lint && npm run build
```

---

## Zasady pracy z Gitem

- Nie pushujemy bezpośrednio na `main` (aktywna ochrona branchy + CI).
- Praca odbywa się na branchach (`feature/...`, `fix/...`, `chore/...`) z commitami w formacie **Conventional Commits** i Pull Requestami.
