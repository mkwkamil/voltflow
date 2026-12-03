# VoltFlow — Architektura i zasady projektu

## 1. Cel projektu
VoltFlow to aplikacja webowa do optymalizacji domowego zużycia energii elektrycznej i fotowoltaiki (OZE). Łączy dane z zewnętrznych API (PSE, Open-Meteo, NBP) i pozwala użytkownikowi planować pracę urządzeń w najtańszych/najbardziej słonecznych oknach czasowych.

## 2. Stack technologiczny
- **Backend:** Java 21, Spring Boot 4.2.0, Maven, PostgreSQL 16 (Docker), Flyway, Vavr (`Either`/`Try`), Resilience4j (`CircuitBreaker`/`Retry`), WireMock.
- **Frontend:** React, TypeScript, Vite, Recharts, Lucide Icons.
- **CI/CD:** GitHub Actions (`.github/workflows/ci.yml`).

## 3. Architektura Heksagonalna (ŚCISŁE ZASADY)
Kod backendu w `pl.voltflow` jest podzielony na 3 warstwy:
- `domain/` (`model`, `port/in`, `port/out`, `service`) — **CZYSTA JAVA 21**. Zakaz importów ze Springa (`org.springframework.*`), JPA (`jakarta.persistence.*`) i Jacksona. Używamy rekordów, `sealed interface`, niemutowalnych obiektów i Vavr (`Either`, `Try`).
- `application/` (`usecase`) — **CZYSTA JAVA 21**. Orkiestracja przypadków użycia na bazie portów z `domain`. Zakaz adnotacji Springa (wiring robimy w `infrastructure/config`).
- `infrastructure/` (`adapter/in/web`, `adapter/out/persistence`, `adapter/out/external`, `config`) — tutaj siedzi cały Spring Boot, kontrolery REST, encje JPA, repozytoria, klienci HTTP, Resilience4j i konfiguracja beanów.

## 4. Zewnętrzne API
1. **PSE (Polskie Sieci Elektroenergetyczne):** godzinowe ceny energii (RCE).
2. **Open-Meteo:** prognoza nasłonecznienia i produkcji PV dla podanych współrzędnych.
3. **NBP:** kursy walut (`?format=json`) do przeliczania kosztów (PLN/EUR).

## 5. Podział na Feature Branche (Git Flow)
Każda funkcjonalność powstaje na osobnym branchu od `main` i trafia do `main` wyłącznie przez Pull Request z zielonym CI i Code Review:
1. `feature/domain-core` — model domenowy, porty, czyste reguły obliczania kosztów i okien ładowania.
2. `feature/external-apis` — klienci PSE, Open-Meteo, NBP + Resilience4j (Circuit Breaker, Retry, Fallback) + testy WireMock.
3. `feature/persistence-flyway` — migracje SQL (Flyway), encje JPA, adaptery bazy danych.
4. `feature/optimization-engine` — przypadki użycia optymalizacji zużycia i harmonogramowania urządzeń (programowanie funkcyjne).
5. `feature/rest-api` — kontrolery REST, walidacja, globalna obsługa błędów (ProblemDetail).
6. `feature/frontend-dashboard` — wykresy cen i prognoz (Recharts), symulator kosztów, panel urządzeń.
