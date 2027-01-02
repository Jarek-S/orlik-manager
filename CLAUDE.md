# Orlik Manager — zasady projektu

Platforma do zarządzania grupami grającymi w piłkę (mecze, zgłoszenia, składy, metryki, automatyczny dobór składów). Domena `orlik.net.pl`, pakiet `pl.net.orlik`, `artifactId` `orlik-manager`.

## Dokumentacja — źródło prawdy

Dokumentacja jest w **osobnym repozytorium** `../orlik-manager-docs` (obok tego, pliki w jego głównym katalogu; od 2026-11-25, wcześniej `docs/`). Przed zmianą czytaj odpowiedni dokument; decyzje podjęte w rozmowie dopisuj do niego (z datą). Commit dokumentacji robimy w tamtym repozytorium — osobno, na to samo polecenie „commituj”.

| Plik | Co |
|---|---|
| `koncepcja.md` | czym jest platforma, reguły biznesowe, otwarte pytania |
| `model-danych.md` | logiczny model danych, konwencje bazy, integracja z notatnikiem (sekcja 10) |
| `technologia.md` | wybory technologiczne, wersje, moduły, konwencje kodu, testy, wdrożenie |
| `plan-prac.md` | plan w fazach — **odhaczaj** ukończone pozycje (`- [x]`); 🔶 = decyzja użytkownika, nie podejmuj jej sam |
| `demo.md` | publiczna strona `/demo` i zestaw 20 fikcyjnych zawodników |
| `zapisy-gosci.md` | specyfikacja zapisów gości na mecze (2026-11-24) |
| `dostawcy-tozsamosci.md` | specyfikacja logowania gości i użytkowników przez Google / Facebooka (2026-11-24) |
| `szybka-lista.md` | specyfikacja trybu „szybka lista” bez konta (2026-11-24) |

Specyfikacje z 2026-11-24 obowiązują z poprawkami z rozstrzygnięć S1–S10 (`koncepcja.md`, sekcja 11) — przy sprzeczności specyfikacji z rozstrzygnięciem wygrywa rozstrzygnięcie.

Integracja z notatnikiem CoachPad: najpierw `~/AndroidStudioProjects/CoachPad/docs/dla-platformy.md`. Repozytoriów CoachPada nie zmieniaj bez pytania.

## Język

- Rozmowa i dokumentacja (`orlik-manager-docs`) — po polsku.
- Kod, identyfikatory, komentarze, nazwy tabel i kolumn, komunikaty commitów — po angielsku.
- Teksty w interfejsie — przez Transloco (PL / EN / DE), nigdy na sztywno w szablonie. Wyjątek: dokumenty prawne (`features/legal/`, polityka prywatności i regulamin) — osobny szablon na każdy język, dane usługodawcy w `legal-details.ts`; zmiana dokumentu = wszystkie trzy języki i nowa data.

## Sposób pracy

- Małe kroki: po każdym kroku projekt się buduje, a testy przechodzą.
- **Gałęzie (od 2026-12-04):** praca i commity na `develop`; `main` = to, co idzie na produkcję. Wydanie: pull request `develop` → `main` (merge robi użytkownik po zielonym CI), potem nowy hash w `ORLIK_VERSION` na serwerze. Repozytorium dokumentacji — tylko `main`.
- **Commit tylko na wyraźne polecenie** („commituj”) — po kroku podsumuj zmiany i zaproponuj komunikat (jedno zdanie po angielsku), potem czekaj. Bez stopki `Co-Authored-By`.
- Nie zmieniaj `.idea/` ani konfiguracji IDE.
- Sekrety (hasła, klucze Google / Facebooka) tylko w `.env` / lokalnie — nigdy w repozytorium; w repozytorium `.env.example`.
- Nowe narzędzia tłumacz przez analogię do Javy / Mavena / Angulara.

## Backend — konwencje

- Java 25, Spring Boot 4.2.x, Spring MVC + wątki wirtualne (bez WebFlux), jeden moduł Maven.
- **Moduły Spring Modulith według funkcji** (`account`, `group`, `invitation`, `catalog`, `skill`, `pitch`, `match`, `quicklist`, `selection`, `rating`, `stats`, `integration.notebook`, `common`) — lista i kierunek zależności w `technologia.md`, sekcja 6. Główny pakiet modułu = jego publiczne API; `internal` (encje, repozytoria, mappery), `graphql` (kontrolery, rekordy wejścia / wyjścia). **Żaden moduł rdzenia nie zależy od `integration`.** Reakcje między modułami — zdarzenia aplikacyjne. Test `ApplicationModules.of(OrlikManagerApplication.class).verify()` musi przechodzić.
- **Bez Lomboka.** DTO, typy wejściowe GraphQL i obiekty wartości — rekordy. Encje JPA: adnotacje na polach, `protected` konstruktor bez argumentów + publiczny z wymaganymi polami, gettery tylko tam, gdzie potrzebne, **metody domenowe zamiast setterów**, `equals` / `hashCode` po `id` albo wcale.
- Klucze UUID v7 (`@UuidGenerator(style = VERSION_7)`). **`Clock` jako bean** (`common.TimeConfiguration`) — `Instant.now(clock)`, nigdy `Instant.now()` / `LocalDate.now()` bez zegara. Obie zasady sprawdza `ConventionTests` (ArchUnit); kolejne reguły, których Modulith nie zna, dopisywać tam.
- Schemat tylko przez **Liquibase (changelogi SQL)**; Hibernate `ddl-auto=validate`. Wyliczenia jako `varchar` + `CHECK`, czasy `timestamptz`, wartości metryk `numeric(7,4)`, pola audytowe i `version` w encjach edytowanych przez ludzi; nic z historią nie jest kasowane fizycznie.
- **GraphQL schema-first:** plik `.graphqls` w każdym module. Ścisły kontrakt: jawne typy wejściowe, MapStruct z `unmappedTargetPolicy = ERROR`, nieznane pola / wersje formatu odrzucane. Błędy domenowe → błędy GraphQL z **kodem** (jeden `DataFetcherExceptionResolver`).
- **Dostęp bez logowania:** `/graphql` przyjmuje żądania bez tokenu, ale pole główne bez dyrektywy `@anonymous` w schemacie dostaje wtedy `UNAUTHENTICATED` (`common.graphql.AnonymousAccessInstrumentation`) — `@anonymous` tylko świadomie (szybka lista). Przeglądarka bez konta: `@ContextValue(name = Visitor.CONTEXT_KEY) Visitor` (ciasteczko `orlik_browser`, w bazie tylko SHA-256; `identifyBrowser()` tylko przy akcji, o którą ktoś prosi). Publiczne formularze: `HumanCheck` (Turnstile) i `RateLimiter`.
- **Zadania w tle:** `@Scheduled` + `@SchedulerLock` (ShedLock, tabela `shedlock`) — jedno uruchomienie naraz na wszystkich instancjach; każdy obiekt w osobnej transakcji (błąd jednego nie zatrzymuje reszty). W testach harmonogram wyłączony (`orlik.jobs.enabled=false`) — test przesuwa dane w czasie w bazie i sam wywołuje metodę zadania.
- **Keycloak tylko dostawcą tożsamości:** z JWT bierzemy `sub`, `email`, `email_verified` (+ `given_name` tylko jako domyślna nazwa wyświetlana nowej tożsamości). Role (owner / admin / zawodnik, selektor, operator) są w bazie platformy; reguły dostępu w jednym komponencie (`GroupAccess`).

## Frontend — konwencje

Angular 22 (`@angular/build`, bez webpacka), Tailwind 4 jako jedyny system stylów, Spartan UI + Angular CDK, Apollo + graphql-codegen (typy ze schematu), sygnały zamiast NgRx, `angular-auth-oidc-client` (nie `keycloak-angular`), Transloco, Vitest, Playwright, angular-eslint + Prettier. Styl ze wspólnych zasobów CoachPada (nocny stadion, szklane panele, granat, akcent `#7FC0FF`).

## Testy

- Jednostkowe (czysty JUnit) dla logiki domenowej i algorytmu doboru.
- Modułowe: `@ApplicationModuleTest` + Testcontainers Postgres (kontenery współdzielone).
- API: `HttpGraphQlTester` ze sztucznym JWT — sprawdzaj też uprawnienia (admin, selektor, obcy).
- Kilka testów z prawdziwym Keycloakiem (Testcontainers).

## Polecenia

**Środowisko lokalne** (PostgreSQL + Keycloak + Mailpit):

- pierwszy raz: `cp .env.example .env` i ustawić hasła,
- `docker compose up -d` / `docker compose down` (dane zostają w wolumenie `postgres-data`; `down -v` je kasuje — skrypt `docker/postgres/init-databases.sh` tworzy bazy i użytkowników tylko przy pustym wolumenie),
- kontenery `orlik-postgres`, `orlik-keycloak`, `orlik-mailpit`,
- PostgreSQL: `localhost:5432` (baza `orlik`, użytkownik `orlik`; baza `keycloak` tylko dla użytkownika `keycloak`),
- Keycloak: `http://localhost:8080`, konsola `/admin`,
- Mailpit (przechwytuje całą pocztę, nic nie wychodzi na zewnątrz): skrzynka `http://localhost:8025`, SMTP `localhost:1025` (w sieci compose `mailpit:1025`),
- backend lokalnie na porcie **8081** (8080 zajmuje Keycloak).

**Realm `orlik`** — `docker/keycloak/import/orlik-realm.json` (źródło prawdy konfiguracji Keycloaka; zmiany w konsoli przenosić do pliku). Importowany przy starcie **tylko, gdy realmu jeszcze nie ma** — po zmianie pliku: usunąć realm w konsoli i zrestartować Keycloaka (`docker compose restart keycloak`) albo `docker compose down -v`. Placeholdery `${VAR:domyślna}` z `.env` (adres frontendu, Google / Facebook, SMTP). Klient `orlik-web` (publiczny, PKCE S256), token z `aud = orlik-api`. Klient `orlik-backend` (konto serwisowe, tylko `manage-users`): backend usuwa nim użytkownika usuniętego konta; sekret `ORLIK_BACKEND_CLIENT_SECRET` w `.env`, bez wartości domyślnej. Rejestracja e-mailem: formularz z samym e-mailem (bez imienia, nazwiska i hasła — profil użytkownika w `components` realmu) → link z e-maila → ustawienie hasła (Keycloak 26.8); polityka haseł: min. 10 znaków. Wygląd stron logowania: motyw `docker/keycloak/themes/orlik` (`loginTheme`; dziedziczy po `keycloak.v2` — tylko CSS, kilka tekstów i `footer.ftl`, bez kopiowania szablonów formularzy; obrazy, ikony, czcionka i kolory to kopie z `frontend/` — zmieniać razem; zmiany widać po odświeżeniu strony). Użytkownicy testowi (tylko dev, `orlik-users-0.json`): `anna@example.com` / `anna-orlik-dev`, `jan@example.com` / `jan-orlik-dev`.

**Backend** (katalog `backend/`, Maven Wrapper — globalny Maven niepotrzebny):

- `./mvnw verify` — build i wszystkie testy (Testcontainers potrzebuje działającego Dockera; Postgres z testów jest osobny, nie ten z `docker compose`),
- `./mvnw spring-boot:run` — aplikacja na `http://localhost:8081` (wymaga `docker compose up -d`); hasło bazy czyta z `.env` w katalogu repozytorium (`spring.config.import`),
- migracje: `src/main/resources/db/changelog/changes/NNNN-opis.sql` (formatted SQL, jeden plik na zmianę; master tylko `includeAll`) — nigdy nie zmieniać pliku już zastosowanego, tylko dodać nowy.

**Frontend** (katalog `frontend/`, Node z `.nvmrc` — `nvm use`):

- `npm ci` — instalacja zależności z `package-lock.json` (jak `mvn dependency:resolve` z przypiętymi wersjami),
- `npm start` — serwer deweloperski na `http://localhost:4200`; `/graphql` przekazuje do backendu na `:8081` (`proxy.conf.json`, jedna domena jak na produkcji — ciasteczko szybkiej listy działa tak samo); po zmianie `proxy.conf.json` albo `angular.json` uruchomić ponownie,
- `npm test` — testy Vitest (`npm test -- --watch=false` jednorazowo), `npm run build` — build produkcyjny do `dist/`,
- `npm run codegen` — typy TypeScript i dokumenty zapytań ze schematu backendu (`../backend/src/main/resources/graphql/*.graphqls`) do plików `*.generated.ts` obok każdego `*.graphql` (jeden na plik, żeby strona ładowała tylko swoje zapytania; fragment musi być w tym samym pliku co jego użycie; poza gitem, jak `target/generated-sources`); uruchamia się samo przed `start`, `build` i `test` — po zmianie schematu backendu przy działającym `ng serve` uruchomić ręcznie. Zapytania frontendu: pliki `*.graphql` obok komponentów,
- `npm run lint` — angular-eslint (jak Checkstyle: TypeScript i szablony, z regułami dostępności; `*.generated.ts` pominięte),
- `npm run e2e` — testy Playwright (`e2e/`) w Chromium na całym lokalnym stosie: wymaga `docker compose up -d`, backend i `ng serve` uruchamia sam albo używa już działających (muszą być na bieżącym kodzie); logują się użytkownicy testowi realmu; szybka lista używa prawdziwego widżetu Turnstile z testowymi kluczami Cloudflare (potrzebny internet). Pierwszy raz: `npx playwright install chromium` (przeglądarka do `~/.cache/ms-playwright`). Raport z błędami: `npx playwright show-report`,
- `npm run storybook` — Storybook 10 (`@storybook/angular-vite`, bez webpacka) na `http://localhost:6006`: komponenty osobno, z danymi z atrapy Apollo, bez backendu i logowania; język z paska narzędzi, zakładka Accessibility (axe). Stories obok komponentów (`*.stories.ts`), konfiguracja w `.storybook/`; `npm run build-storybook` — statyczna wersja do `storybook-static/`,
- `npm run format` / `npm run format:check` — Prettier,
- komponenty Spartana: `npm i --no-save @spartan-ng/cli@1.10.0 && npx ng g @spartan-ng/cli:ui <nazwa>` (generator nie jest zależnością projektu).

**CI** (GitHub Actions, `.github/workflows/ci.yml`): przy pushu na `develop` i `main` i każdym PR backend `./mvnw verify` i frontend (format, lint, testy, build, Storybook), potem E2E; na `main` po zielonych testach obrazy `ghcr.io/jarek-s/orlik-backend` i `orlik-web` (tagi: hash commita i `main`).

**Produkcja** (`deploy/`, na serwerze `/opt/orlik`, `ssh ovh-orlik`; polecenia na serwerze wykonuje użytkownik): `compose.yml` (Caddy, frontend, backend, PostgreSQL — bez Keycloaka do czasu kont), `Caddyfile` (HTTPS, nagłówki, `/graphql` i boty podglądu → backend), `.env.example`, `init-databases.sh` (dowiązanie do `docker/postgres/`). Kopie zapasowe: `backup.sh` / `restore.sh` (restic → Scaleway, sekrety w `backup.env` na serwerze), codziennie przez `orlik-backup.timer`; retencji nie wydłużać bez sprawdzenia polityki prywatności (30 dni). Wersja = `ORLIK_VERSION` w `.env` serwera; `sudo docker compose pull && sudo docker compose up -d`. Porty publikuje tylko Caddy (Docker omija `ufw`); bez dyrektywy `log` w Caddyfile (polityka prywatności). Obrazy: `backend/Dockerfile`, `frontend/Dockerfile` (budowany z katalogu głównego, Caddy na `:8080`, `frontend/Caddyfile`). Lokalna próba produkcji: zbudować obrazy z tagiem `local`, Compose z nakładką na `localhost` pod osobną nazwą projektu. Dependabot (`.github/dependabot.yml`) otwiera co tydzień PR z aktualizacjami do `develop`; wersje obrazów w testach backendu (Java) poprawiać razem z `docker-compose.yml`.

## Wersje infrastruktury

PostgreSQL `postgres:18.7-alpine`, Keycloak `quay.io/keycloak/keycloak:26.8.4-2`, Mailpit `axllent/mailpit:v1.35.1` (tylko dev i testy) — obrazy zawsze przypięte do wersji poprawkowej, nigdy `latest`.
