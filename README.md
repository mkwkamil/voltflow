# VoltFlow

Optymalizator domowego zużycia energii i fotowoltaiki (Java 21 + Spring Boot + React/TS).
Szczegóły architektury i podział zadań znajdziesz w pliku [ARCHITECTURE.md](./ARCHITECTURE.md).

## Wymagania lokalne
- Java 21
- Node.js 22+
- Docker Desktop

## Jak uruchomić projekt lokalnie

1. **Baza danych (PostgreSQL):**

    docker compose up -d

2. **Backend (port 8080):**

    cd backend
    ./mvnw spring-boot:run

3. **Frontend (port 5173):**

    cd frontend
    npm install
    npm run dev

## Zasady pracy z Gitem
- Nie pushujemy bezpośrednio na `main`.
- Tworzymy branch `feature/nazwa-zadania`, robimy commity w formacie Conventional Commits (`feat:`, `fix:`, `test:`, `chore:`) i otwieramy Pull Request.
