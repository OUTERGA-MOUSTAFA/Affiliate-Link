<p align="center">
  <img src="https://img.shields.io/badge/Java-17-orange?logo=openjdk" alt="Java 17">
  <img src="https://img.shields.io/badge/Spring%20Boot-4.1.2-brightgreen?logo=spring" alt="Spring Boot 4.1.2">
  <img src="https://img.shields.io/badge/Spring%20Modulith-2.1.1-6DB33F?logo=spring" alt="Spring Modulith 2.1.1">
  <img src="https://img.shields.io/badge/PostgreSQL-18-blue?logo=postgresql" alt="PostgreSQL 18">
  <img src="https://img.shields.io/badge/Flyway-12-red?logo=flyway" alt="Flyway">
  <img src="https://img.shields.io/badge/MapStruct-1.6.3-orange" alt="MapStruct 1.6.3">
  <img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="License MIT">
</p>
<p align="center">
  <img src="https://img.shields.io/badge/tests-239%20passed-brightgreen?logo=junit5" alt="239 tests">
  <img src="https://img.shields.io/badge/coverage-91.8%25-brightgreen" alt="Coverage 91.8%">
  <img src="https://img.shields.io/badge/quality%20gate-passed-brightgreen?logo=sonarqube" alt="Quality Gate Passed">
  <img src="https://img.shields.io/badge/Testcontainers-2.0.5-2496ED?logo=docker" alt="Testcontainers 2.0.5">
</p>

<h1 align="center">AffiliateLink — Affiliate Platform</h1>

<p align="center">
  <a href="./README.md">🇫🇷 Version française</a>
</p>

**AffiliateLink** affiliate platform, organized into **Spring Modulith** modules.

- The **profile** module manages the identity of every actor (publishers and advertisers) and their validation lifecycle, handled by an administrator.
- The **offer** module lets an active advertiser publish offers, then launch campaigns that set the period, budget and payout model for publishers (CPC, CPL or CPA).

The two modules are independent: they communicate only through their **public APIs** or through **events**, never by accessing the other's classes or tables.

The project is protected by **239 automated tests** (unit, repository, controller, module and full integration), **JaCoCo** coverage measurement and a **SonarQube** analysis: see [Tests](#tests) and [Code quality](#code-quality).

The API is secured by **Spring Security** and **JWT tokens**: session-less authentication, role- and ownership-based permissions, errors in ProblemDetail format. See [Security](#security).

The application is prepared for **production**: externalized configuration validated at startup, `dev` / `test` / `prod` profiles, JSON logs without personal data, Actuator, six business metrics and OpenTelemetry observability (metrics, traces and logs linked in Grafana). See [Configuration](#configuration), [Observability](#observability-opentelemetry) and [Deployment](#deployment).

## Table of contents

- [Features](#features)
- [Business rules](#business-rules)
- [Tech stack](#tech-stack)
- [Architecture](#architecture)
- [Communication between modules](#communication-between-modules)
- [Data model](#data-model)
- [Quick start](#quick-start)
- [Configuration](#configuration)
- [Spring profiles](#spring-profiles)
- [Logs](#logs)
- [Actuator](#actuator)
- [Business metrics](#business-metrics)
- [Observability (OpenTelemetry)](#observability-opentelemetry)
- [Deployment](#deployment)
- [API](#api)
- [Transactions](#transactions)
- [Troubleshooting](#troubleshooting)
- [Tests](#tests)
- [Code quality](#code-quality)
- [Design decisions](#design-decisions)
- [Security](#security)
- [Known limitations](#known-limitations)

## Features

**Profile module**

- Create a **publisher** account (email, first name, last name, niche, bio, country)
- Create an **advertiser** account (email, company name, sector, website)
- Retrieve a profile by identifier, and list all publishers / advertisers
- Validate, suspend and reactivate an account as an administrator
- Publish the `ProfileSuspended` event when an account is suspended

**Offer module**

- Create and update an **offer** (title, description, landing page URL, niche, keywords)
- **Search** offers by optional, combinable criteria (niche, advertiser, tag, keyword in the title), paginated and sorted
- Retrieve an offer together with its campaigns
- Create a **campaign** (name, dates, budget, payout model and amount)
- Activate, pause, reactivate and end a campaign
- List campaigns, filterable by status
- Automatically pause the campaigns of a suspended advertiser, and notify publishers

## Business rules

### Profiles

| Rule | Description |
|---|---|
| Unique email | The same email cannot be used by both a publisher and an advertiser |
| Available niches | `BEAUTY`, `TECH`, `GAMING`, `TRAVEL`, `LIFESTYLE`, `FOOD`, `SPORT` |
| Default status | Every new account is created with status `PENDING` |
| Deletion | An account is never deleted, only suspended |

```
PENDING ──activate()──▶ ACTIVE ──suspend()──▶ SUSPENDED
                           ▲                      │
                           └──────reactivate()────┘
```

Any other transition throws an `InvalidStatusTransitionException` (HTTP 409). This logic lives in the `Profile` entity, not in the controllers.

### Offers

| Rule | Description |
|---|---|
| Active advertiser | Only an **existing and active** advertiser can create an offer (404 if it does not exist, 409 if it is not active) |
| Update | It re-checks that the advertiser is still active; an offer's `advertiserId` never changes |
| Tags | Stored in **lowercase**, **never duplicated**, **shared** between offers (an existing tag is reused) |
| Niche | Value of the `Niche` enum (same list as for profiles) |

### Campaigns

| Rule | Description |
|---|---|
| Initial status | A campaign is created as `DRAFT` |
| Dates and budget | `endDate` strictly after `startDate`; `budget` strictly positive |
| Past end date | The campaign cannot be activated |
| One active campaign per offer | Activating a campaign automatically pauses the one that was active on the same offer |
| Advertiser suspension | All of its active campaigns become `PAUSED` |

**Payout models**

| Model | Meaning | Expected amount |
|---|---|---|
| `CPC` | Pay per click | Fixed amount in euros, > 0 |
| `CPL` | Pay per sign-up (lead) | Fixed amount in euros, > 0 |
| `CPA_FIXED` | Pay per sale, fixed amount | Fixed amount in euros, > 0 |
| `CPA_PERCENT` | Pay per sale, percentage | Percentage > 0 and ≤ 100 |

**Status transitions** (owned by the `Campaign` entity: `activate()`, `pause()`, `end()`)

```
DRAFT ──▶ ACTIVE ◀──▶ PAUSED
             │           │
             └──▶ ENDED ◀┘        (ENDED: no way out)
```

| Current status | Allowed transitions |
|---|---|
| `DRAFT` | `ACTIVE` |
| `ACTIVE` | `PAUSED`, `ENDED` |
| `PAUSED` | `ACTIVE`, `ENDED` |
| `ENDED` | none |

Any other transition throws an `InvalidStatusTransitionException` (HTTP 409).

## Tech stack

| Component | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.2 (Spring Framework 7) |
| Modular architecture | Spring Modulith 2.1.1 (`core`, `jpa`, `test`) |
| Persistence | Spring Data JPA / Hibernate ORM 7 |
| Database | PostgreSQL 18 |
| Migrations | Flyway (`spring-boot-starter-flyway` + `flyway-database-postgresql`) |
| Entity ↔ DTO mapping | MapStruct 1.6.3 |
| Validation | Bean Validation (Jakarta) |
| Logging | SLF4J / Logback: text in `dev`, ECS JSON in `prod` (console + rolling file), structured fields (`addKeyValue`) |
| Local environment | Docker Compose: PostgreSQL and `grafana/otel-lgtm` (started automatically in the `dev` profile) |
| Build | Maven (wrapper included) |
| Tests | JUnit Jupiter, Mockito, AssertJ, Spring Boot Test, Spring Modulith Test |
| Integration tests | Testcontainers 2.0.5 (PostgreSQL 18 in Docker), Awaitility |
| Coverage | JaCoCo 0.8.13 (threshold: 60% of lines) |
| Quality | SonarQube Community Build (Docker, local) |
| Monitoring | Spring Boot Actuator (health, liveness, readiness, info, metrics) |
| Metrics | Micrometer, OTLP export |
| Traces and logs | `spring-boot-starter-opentelemetry`, OpenTelemetry Logback appender `2.28.0-alpha` |
| Visualization | `grafana/otel-lgtm` 0.44.0 (Grafana, Prometheus, Loki, Tempo) |
| Continuous integration | GitHub Actions (`.github/workflows/ci.yml`), `Jenkinsfile` |
| Deployment | systemd user service, Caddy reverse proxy (automatic TLS) |

## Architecture

Organized **by feature** (package-by-feature). Every direct sub-package of the main package is a Spring Modulith **module**.

```
com.affiliateLink
├── common                               (open, shared module)
│   ├── GlobalExceptionHandler           (@RestControllerAdvice → ProblemDetail)
│   ├── Niche                            (enum shared by profile / offer)
│   ├── ResourceNotFoundException        → 404
│   ├── ConflictException                → 409
│   ├── DuplicateEmailException          → 409
│   └── InvalidStatusTransitionException → 409
│
├── profile
│   ├── ProfileApi                       ◀ public API
│   ├── AdvertiserInfo                   ◀ public record
│   ├── ProfileSuspended                 ◀ public event
│   └── internal                         (forbidden to other modules)
│       ├── controller   PublisherController, AdvertiserController, AdminProfileController
│       ├── dto          PublisherCreateRequest/Response, AdvertiserCreateRequest/Response, StatusUpdateRequest
│       ├── entity       Profile (abstract), Publisher, Advertiser, ProfileStatus
│       ├── repository   ProfileRepository, PublisherRepository, AdvertiserRepository
│       └── service      PublisherService, AdvertiserService, AdminProfileService, ProfileApiImpl
│
└── offer
    ├── OfferApi                         ◀ public API
    ├── CampaignInfo                     ◀ public record
    └── internal                         (forbidden to other modules)
        ├── controller   OfferController, CampaignController
        ├── dto          OfferCreateRequest, OfferUpdateRequest, OfferResponse, OfferSummaryResponse,
        │                CampaignCreateRequest, CampaignResponse, CampaignStatusUpdateRequest, PageResponse
        ├── entity       Offer, Campaign, Tag, PayoutModel, CampaignStatus
        ├── mapper       OfferMapper, CampaignMapper (MapStruct)
        ├── repository   OfferRepository, OfferSpecifications, CampaignRepository, TagRepository
        ├── service      OfferService / OfferServiceImpl, CampaignService / CampaignServiceImpl,
        │                OfferApiImpl, NotificationSender / LogNotificationSender
        └── listener     ProfileSuspendedListener, PublisherNotificationListener
```

**Golden rule**: only the classes at the **root** of a module are visible to other modules. Everything inside `internal` is private. This rule is enforced automatically by `ModularityTest` (`ApplicationModules.of(...).verify()`): the build fails if a module reaches into another module's `internal` package, or if there is a circular dependency.

Each layer has a single responsibility:

- **Controller**: exposes the REST API, delegates everything to the service
- **Service**: orchestrates business logic, exposes an **interface** and an implementation (`...Impl`)
- **Entity**: owns the invariant business rules (default status, transitions, amount bounds)
- **Mapper**: entity ↔ DTO conversions generated at compile time by MapStruct
- **DTO**: the only objects exposed by the API (`record`s) — JPA entities are never serialized directly

## Communication between modules

Two mechanisms, and only these:

| Mechanism | When | Example |
|---|---|---|
| **Direct call** through the public API | An immediate answer is needed | `offer` calls `ProfileApi.isActive(id)` |
| Domain **event** | Announce something without knowing who listens | `profile` publishes `ProfileSuspended` |

```
┌──────────── profile module ────────────┐        ┌───────────── offer module ─────────────┐
│                                        │        │                                        │
│  ProfileApi ◀──── synchronous call ────┼────────┼── OfferService / CampaignService       │
│   • getAdvertiser(id)                  │        │    (does the advertiser exist? active?)│
│   • isActive(id)                       │        │                                        │
│   • getActivePublisherEmails()         │        │                                        │
│                                        │        │                                        │
│  AdminProfileService                   │        │  ProfileSuspendedListener              │
│   suspend ─▶ ProfileSuspended ─────────┼─ event ┼─▶ sets ACTIVE campaigns to PAUSED      │
│                    │                   │        │                                        │
│                    └───────────────────┼─ event ┼─▶ PublisherNotificationListener        │
│                                        │        │    notifies active publishers          │
└────────────────────────────────────────┘        │                                        │
                                                  │  OfferApi ◀── future affiliate module  │
                                                  │   • getCampaign(id)                    │
                                                  └────────────────────────────────────────┘
```

### Public APIs

| API | Method | Returns |
|---|---|---|
| `ProfileApi` | `getAdvertiser(Long id)` | `Optional<AdvertiserInfo>` — never the `Advertiser` entity |
| `ProfileApi` | `isActive(Long id)` | `boolean` — `true` only if the advertiser exists and is `ACTIVE` |
| `ProfileApi` | `getActivePublisherEmails()` | `List<String>` |
| `OfferApi` | `getCampaign(Long campaignId)` | `Optional<CampaignInfo>` — meant for the future `affiliate` module |

`CampaignInfo` exposes `payoutModel` and `status` as `String` so it does not depend on the module's internal enums.

### Events

`ProfileSuspended(Long profileId)` is published by `AdminProfileService` when an account becomes `SUSPENDED` (and only then: activation publishes nothing).

Two listeners, in the `offer` module, annotated with `@ApplicationModuleListener`:

1. **`ProfileSuspendedListener`**: sets every `ACTIVE` campaign of the suspended advertiser's offers to `PAUSED`.
2. **`PublisherNotificationListener`**: asks active publishers to stop sharing the links, through the `NotificationSender` interface (currently implemented by `LogNotificationSender`).

`@ApplicationModuleListener` guarantees that the listener runs **after the commit** of the `profile` module's transaction, in **its own transaction**, **asynchronously** (`@EnableAsync`). The two listeners are **deliberately separate**: a failing notification must never prevent the campaigns from being paused.

### Event registry

Thanks to `spring-modulith-starter-jpa`, every event is stored in the `event_publication` table (migration `V4`), in the same transaction as the suspension. An event whose listener failed stays incomplete (`completion_date` is null): it is not lost.

## Data model

JPA inheritance with the **JOINED** strategy for profiles; a classic relational schema for offers. Each module owns **its own tables**, prefixed with its name.

```
profile_profiles (id, email UNIQUE, status, created_at)
        │
        ├── profile_publishers (id FK, first_name, last_name, niche, bio, country)
        └── profile_advertisers (id FK, company_name, sector, website)

offer_offers (id, advertiser_id, title, description, landing_url, niche, created_at)
        │ 1
        │                offer_offer_tags (offer_id, tag_id)        composite PK
        │ N ◀──────────────────────────────────────────────────▶ offer_tags (id, name UNIQUE)
        ▼
offer_campaigns (id, offer_id FK, name, start_date, end_date, budget,
                 payout_model, payout_value, status)
```

| Migration | Content |
|---|---|
| `V1` – `V3` | `profile_profiles`, `profile_publishers`, `profile_advertisers` |
| `V4` | `event_publication` (Modulith event registry) |
| `V5` | `offer_offers` |
| `V6` | `offer_campaigns` |
| `V7` | `offer_tags` |
| `V8` | `offer_offer_tags` (join table) |
| `V9` | Drops the unique constraint on the publishers' first name |

Key points:

- **`advertiser_id` is a plain `BIGINT`, with no foreign key** to `profile_advertisers`: the `offer` module never touches the `profile` tables. The advertiser's existence and state are checked through `ProfileApi`.
- Amounts are `NUMERIC(12,2)` (`BigDecimal`), dates are `DATE` (`LocalDate`), enums are stored as text.
- Database `CHECK` constraints (budget > 0, `end_date > start_date`, percentage ≤ 100, enum values) complement the application-level validation.
- **Partial unique index** `uq_offer_one_active_campaign ON offer_campaigns (offer_id) WHERE status = 'ACTIVE'`: the database guarantees an offer never has two active campaigns, even under concurrent access.
- JPA relationships: `Offer` 1—N `Campaign` (bidirectional, `Campaign` is the owning side); `Offer` N—N `Tag` (`Offer` is the owning side).

Tables are created and versioned through Flyway (`src/main/resources/db/migration`), with Hibernate in `ddl-auto: validate` mode — no schema change is ever made at runtime. A migration that has already been applied must never be edited: any fix goes into a new version.

## Quick start

### Prerequisites

- JDK 17+
- Docker Desktop (running)

### Run the application

**1. Prepare the local secrets.** In the `dev` profile, Spring reads the `.env` file at the project root (`spring.config.import` in `application-dev.yml`). This file is ignored by Git.

```powershell
Copy-Item .env.example .env      # then fill in the values (see Configuration)
```

**2. Start.**

```bash
./mvnw spring-boot:run
```

The Maven plugin activates the `dev` profile. Spring Boot then starts the services of `docker-compose.yml` before the application: **PostgreSQL** and **`grafana/otel-lgtm`** (the containers keep running after the application stops: `lifecycle-management: start-only`). Flyway applies the migrations on startup (`V1` to `V17`).

| Address | Content |
|---|---|
| `http://localhost:8080/api` | The API |
| `http://localhost:8080/actuator/health` | Application health |
| `http://localhost:3000` | Grafana: metrics, logs and traces (local only) |

### Inspect the database

```bash
docker exec -it affiliatelink-postgres-1 psql -U postgres -d affiliatelink
```

```sql
\dt
SELECT event_type, completion_date FROM event_publication;
```

## Configuration

**Principle.** A value that changes from one environment to another, or a business rule that may need adjusting, is read from the configuration, never written in the code. Every property can be overridden by an environment variable, without recompiling: `affiliate.attribution-window` becomes `AFFILIATE_ATTRIBUTION_WINDOW` (upper case, `.` and `-` replaced by `_`).

### Environment variables

`.env.example` gives the list to copy. No secret value is versioned.

| Variable | Property | Default | Required in prod | Format and check |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | active profile | — | Yes (`prod`) | `dev`, `prod` (see [Spring profiles](#spring-profiles)) |
| `DB_URL` | `spring.datasource.url` | dev: `jdbc:postgresql://127.0.0.1:5433/affiliatelink` | Yes | JDBC URL |
| `DB_USERNAME` | `spring.datasource.username` | dev: `postgres` | Yes | |
| `DB_PASSWORD` | `spring.datasource.password` | — | Yes | secret; also read by `docker-compose.yml` |
| `JWT_SECRET` | `jwt.secret` | — | Yes | secret, Base64, at least 32 bytes (256 bits) |
| `JWT_ACCESS_EXPIRATION` | `jwt.access-expiration` | `15m` | No | duration |
| `JWT_REFRESH_EXPIRATION` | `jwt.refresh-expiration` | `7d` | No | duration |
| `JWT_REFRESH_PURGE_CRON` | `jwt.refresh-purge-cron` | `0 0 3 * * *` | No | cron expression |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin.*` | empty: no admin created | To manage profiles | password of at least 10 characters |
| `AFFILIATE_IP_SECRET` | `affiliate.ip-secret` | — | Yes | secret, Base64, at least 32 bytes (HMAC key for IPs) |
| `AFFILIATE_BILLABLE_CLICK_WINDOW` | `affiliate.billable-click-window` | `10m` | No | duration, at least 1 minute |
| `AFFILIATE_ATTRIBUTION_WINDOW` | `affiliate.attribution-window` | `30d` | No | duration, at least 1 day |
| `AFFILIATE_POSTBACK_RATE_LIMIT_PER_MINUTE` | `affiliate.postback.rate-limit-per-minute` | `5` | No | integer from 1 to 100,000 |
| `OTEL_TRACES_ENDPOINT` | `management.opentelemetry.tracing.export.otlp.endpoint` | — | Yes | e.g. `http://localhost:4318/v1/traces` |
| `OTEL_LOGS_ENDPOINT` | `management.opentelemetry.logging.export.otlp.endpoint` | — | Yes | e.g. `http://localhost:4318/v1/logs` |
| `OTEL_METRICS_ENDPOINT` | `management.otlp.metrics.export.url` | — | Yes | e.g. `http://localhost:4318/v1/metrics` |

Durations are written `10m`, `30d` or in ISO format `PT10M`.

### Business rules validated at startup

The rules of the affiliate module are grouped in two `@ConfigurationProperties` records annotated with `@Validated`: `AffiliateProperties` (`affiliate.*`) and `PostbackProperties` (`affiliate.postback.*`). They replace scattered `@Value` annotations: a single class describes the module's configuration, with types (`Duration`, `int`) and constraints.

| Property | Constraint |
|---|---|
| `affiliate.ip-secret` | not blank (and at least 32 bytes, checked by `IpHasher`) |
| `affiliate.billable-click-window` | present, at least 1 minute |
| `affiliate.attribution-window` | present, at least 1 day |
| `affiliate.postback.rate-limit-per-minute` | between 1 and 100,000 |

A missing or absurd value **prevents the application from starting**, with a message that names the field: the error shows up at deployment, not on the first postback. The secret never appears in `toString()`.

Changing a rule without recompiling:

```powershell
$env:AFFILIATE_ATTRIBUTION_WINDOW = "45d"
./mvnw spring-boot:run
```

```bash
java -jar app.war --affiliate.attribution-window=45d
```

With `AFFILIATE_ATTRIBUTION_WINDOW=2h`, the application refuses to start (`attributionWindow` must be at least 1 day).

### `docker-compose.yml`

Started automatically in the `dev` profile. Docker Compose reads `DB_PASSWORD` from the same `.env` file.

```yaml
services:
  postgres:
    image: postgres:18
    environment:
      POSTGRES_DB: affiliatelink
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    ports:
      - "5433:5432"
    volumes:
      - affiliatelink-data:/var/lib/postgresql

  lgtm:
    image: grafana/otel-lgtm:0.44.0     # fixed version, never latest
    ports:
      - "3000:3000"   # Grafana
      - "4318:4318"   # OTLP HTTP

volumes:
  affiliatelink-data:
```

During tests, neither the `application.yml` database nor `docker-compose.yml` is used: Testcontainers provides a throwaway PostgreSQL 18.

### `docker-compose.sonar.yml`

SonarQube Community, for local quality analysis (see [SonarQube analysis](#sonarqube-analysis-local)). It is deliberately **separate** from `docker-compose.yml`: otherwise Spring Boot would start SonarQube (about 2 GB of RAM) every time the application starts.

```yaml
name: affiliatelink-sonar

services:
  sonarqube:
    image: sonarqube:community
    container_name: affiliatelink-sonarqube
    ports:
      - "9000:9000"
    environment:
      SONAR_ES_BOOTSTRAP_CHECKS_DISABLE: "true"
    volumes:
      - sonarqube_data:/opt/sonarqube/data
      - sonarqube_extensions:/opt/sonarqube/extensions
      - sonarqube_logs:/opt/sonarqube/logs

volumes:
  sonarqube_data:
  sonarqube_extensions:
  sonarqube_logs:
```

## Spring profiles

The same artifact (`app.war`) runs everywhere; only the profile changes, through the `SPRING_PROFILES_ACTIVE` variable. Spring reads `application.yml`, then `application-<profile>.yml` on top of it, then the environment variables, which win.

| | `dev` | `test` | `prod` |
|---|---|---|---|
| Activation | `./mvnw spring-boot:run` (Maven plugin) | automatic for every test | `SPRING_PROFILES_ACTIVE=prod` |
| Secrets | `.env` file | test values (`src/test/resources`) | environment variables only |
| Database | Docker Compose (port 5433) | Testcontainers | `DB_URL` |
| Logs | readable text, `DEBUG` for the application | text | JSON (ECS), console and file |
| OTLP export | to `grafana/otel-lgtm` (automatic) | disabled | `OTEL_*` endpoints |
| Sampled traces | 100% | — | 10% |
| Metrics sent | every 10 s | — | every minute |
| Actuator | port 8080 | port 8080 | port 8081 (internal) |

- **`application.yml`** contains neither secrets nor development addresses: secrets are written `${VAR}` **with no default value**. In `prod`, a forgotten variable stops the startup instead of silently falling back to `localhost`.
- **`test` profile**: `src/test/resources/config/application.yml` contains only `spring.profiles.active: test`. It is only on the test classpath, so the profile applies to Maven, the CI and the IDE, without repeating `@ActiveProfiles`. The values live in `src/test/resources/application-test.yml`, outside the JAR.
- **No `spring.profiles.default`**: this value would be embedded in the artifact, and a server without `SPRING_PROFILES_ACTIVE` would run in `dev` (with `.env` and Docker Compose). The `dev` profile comes from the Maven plugin, which only affects `spring-boot:run`.

## Logs

| Profile | Output |
|---|---|
| `dev`, `test` | readable text in the console |
| `prod` | **ECS** JSON in the console and in `logs/affiliatelink.log` (rotation: 10 MB per file, 30 days, 1 GB in total), and sent to Loki over OTLP |

The JSON format is enabled through configuration (`logging.structured.format`), without XML. A production line:

```json
{"@timestamp":"2026-12-22T16:52:08.884Z","log":{"level":"INFO","logger":"com.affiliateLink.profile.internal.security.InitialAdminRunner"},"service":{"name":"affiliatelink","version":"0.0.1-SNAPSHOT","environment":"prod"},"message":"Admin initial déjà présent : rien à faire","event":"admin_initial.present","ecs":{"version":"8.11"}}
```

### Writing a log

One logger per class, and the SLF4J fluent API: a readable message, plus **fields** that become filterable JSON keys.

```java
log.atWarn()
        .setMessage("Postback refusé : {}")
        .addArgument(raison)
        .addKeyValue("event", "postback.refuse")
        .addKeyValue("resultat", "refuse")
        .addKeyValue("raison", raison)
        .addKeyValue("advertiserId", advertiserId)
        .log();
```

- **`event`** is the stable search key: `{service_name="affiliatelink"} | event = "postback.refuse"` in Loki.
- The message keeps its values (`{}`) to stay readable in `dev`, where the text console does not display the fields.
- `resultat` and `raison` take **the same values as the metric tags**: a log line and a graph speak the same language.

| Level | Usage |
|---|---|
| `INFO` | Normal business event (login, click, validated commission, paused campaign) |
| `WARN` | Refusal or suspicious situation (refused postback, rate limit, reused refresh token) |
| `ERROR` | Unexpected error (500), with the stack trace |
| `DEBUG` | Technical detail, in `dev` only |

### Logged events

| Module | `event` |
|---|---|
| profile | `login.reussi`, `login.refuse`, `auth.refusee`, `session.renouvelee`, `logout`, `logout.partout`, `refresh_token.reutilise`, `profil.suspendu`, `profil.statut_change`, `advertiser.cree`, `publisher.cree`, `admin_initial.cree` |
| offer | `offre.creee`, `offre.modifiee`, `campagne.creee`, `campagne.statut_change`, `campagne.pause` (`cause`: `budget_epuise`, `advertiser_suspendu`, `remplacement`), `notification.envoyee` |
| affiliate | `participation.creee`, `clic.enregistre` (`DEBUG`), `clic.sans_commission`, `postback.accepte`, `postback.doublon`, `postback.refuse` (+ `raison`), `postback.limite`, `commission.reservee`, `commission.validee`, `commission.refusee`, `budget.epuise` |
| common | `requete.conflit`, `erreur.inattendue` |

### Data never logged (Moroccan law 09-08)

No IP address (not even hashed), email, password, token, `orderId`, affiliate code or `clickId`. Only technical identifiers are written (`profileId`, `campaignId`, `conversionId`…). `NoPersonalDataInLogsIT` runs a full scenario and checks that none of these values appears in the output.

## Actuator

| Endpoint | Access | Role |
|---|---|---|
| `/actuator/health` | public (status only) | `UP` / `DOWN`; details (database, disk) for an ADMIN |
| `/actuator/health/liveness` | public | Is the process alive? If `DOWN`, the orchestrator restarts it |
| `/actuator/health/readiness` | public | Can it receive traffic? Includes the database; if `OUT_OF_SERVICE`, traffic is held back |
| `/actuator/info` | ADMIN | name, description, version and build date, contact, developer |
| `/actuator/metrics` | ADMIN | metrics, including the business metrics |

Only `health`, `info` and `metrics` are exposed over HTTP; any other path under `/actuator` answers `401` without a token and `404` for an ADMIN.

- **Liveness without the database**: restarting the application does not fix PostgreSQL; including the database would make restarts loop.
- **Readiness with the database**: without a database the application cannot answer, so traffic must wait.
- **Version**: the `build-info` goal of the `spring-boot-maven-plugin` writes `META-INF/build-info.properties` at build time; the version therefore comes from `pom.xml`.
- **In `prod`**, the Actuator listens on port **8081** (`management.server.port`), never exposed to the Internet.

```bash
curl -i http://localhost:8081/actuator/health/readiness        # prod, from the server
curl -i http://localhost:8080/actuator/info                    # dev: 401
curl -i -H "Authorization: Bearer $ADMIN_TOKEN" http://localhost:8080/actuator/info
```

## Business metrics

Six **Micrometer** metrics, defined in `AffiliateMetrics` (affiliate module) and `OfferMetrics` (offer module). Services call a method (`metrics.clic(facturable)`) without knowing the names or tags.

| Metric | Type | Tags (fixed values) | Recorded in |
|---|---|---|---|
| `affiliate.clics` | Counter | `facturable`: `true`, `false` | `ClickServiceImpl` |
| `affiliate.postbacks` | Timer | `resultat`: `accepte`, `doublon`, `refuse`; `raison`: `CLIC_INCONNU`, `AUTRE_MARQUE`, `FENETRE_DEPASSEE`, `TYPE_INCOMPATIBLE`, `BUDGET_EPUISE`, `AUCUNE` | `PostbackServiceImpl`, at every exit (refusals included) |
| `affiliate.postbacks.limites` | Counter | — | `PostbackRateLimiter`, on every `429` |
| `affiliate.commissions` | Counter | `modele`: `CPC`, `CPL`, `CPA` | `CommissionRecorder` |
| `affiliate.commissions.decisions` | Counter | `decision`: `validee`, `refusee` | `CommissionReviewServiceImpl` |
| `affiliate.campagnes.pauses` | Counter | `cause`: `budget_epuise`, `advertiser_suspendu` | `CampaignLifecycle`, the only place that pauses a campaign |

- **Cardinality**: each combination of tags is a series in memory. Tags therefore only take enum values, **never an identifier** (an `orderId` tag would create one series per order).
- **`modele`**: `CPA_FIXED` and `CPA_PERCENT` are grouped as `CPA`.
- **`campagnes.pauses`**: only automatic pauses are counted; a manual pause or a replacement is not.

Reading a metric: `GET /actuator/metrics/affiliate.clics` (ADMIN). In Prometheus, the names become `affiliate_clics_total`, `affiliate_postbacks_seconds_count`, `affiliate_postbacks_seconds_bucket`… (`management.otlp.metrics.export.base-time-unit: seconds`, the Prometheus convention).

## Observability (OpenTelemetry)

```
Application ──OTLP HTTP :4318──► grafana/otel-lgtm
  ├─ metrics (Micrometer)                 ├─ Prometheus  (metrics)
  ├─ traces (Micrometer Tracing → OTel)   ├─ Tempo       (traces)
  └─ logs (OTel Logback appender)         ├─ Loki        (logs)
                                          └─ Grafana :3000
```

- **`spring-boot-starter-opentelemetry`** brings the OpenTelemetry SDK, Micrometer Tracing and the OTLP exporters. `service.name` comes from `spring.application.name`; `deployment.environment` from the profile.
- **Logback appender** (`opentelemetry-logback-appender-1.0`, version `2.28.0-alpha`, aligned with the SDK 1.62.0 provided by Spring Boot): installed in code by `OpenTelemetryLogbackInstaller`, without `logback-spring.xml`. The `addKeyValue` fields become attributes in Loki, and every log carries the identifier of its trace.
- **Correlation**: Micrometer Tracing puts the request's `traceId` and `spanId` in every log. You go from a trace to its logs, and back.
- **No personal data in traces**: `ObservabilityConfig` removes the `http.url` attribute from server requests (it would contain the affiliate code of `/api/r/{code}`). The `uri` template stays.
- **Per profile**: in `dev`, Spring Boot detects the `grafana/otel-lgtm` image in `docker-compose.yml` and sends everything there without configuration. In `prod`, the endpoints come from the `OTEL_*` variables. In `test`, export is disabled.

### Grafana

- **dev**: `http://localhost:3000`.
- **prod**: Grafana listens on the server's `127.0.0.1`. Reach it through an SSH tunnel, then open `http://localhost:3000`:

  ```powershell
  ssh -L 3000:localhost:3000 <user>@<server>
  ```

In **Explore**:

| Source | Query | Result |
|---|---|---|
| Prometheus | `{__name__=~"affiliate_.*", service_name="affiliatelink"}` | all business metrics |
| Loki | `{service_name="affiliatelink"} \| event = "postback.refuse"` | refused postbacks |
| Tempo | Search → service `affiliatelink` | traces; **Logs for this span** opens the request's logs |

### Dashboard

The dashboard is versioned in `docs/grafana/affiliatelink-dashboard.json` (Dashboards → New → **Import**).

| Panel | PromQL query |
|---|---|
| Clicks per minute | `sum by (facturable) (increase(affiliate_clics_total{service_name="affiliatelink"}[1m]))` |
| Postbacks by result | `sum by (resultat) (increase(affiliate_postbacks_seconds_count{service_name="affiliatelink"}[5m]))` |
| Refusals by reason | `sum by (raison) (increase(affiliate_postbacks_seconds_count{service_name="affiliatelink", resultat="refuse"}[$__range]))` |
| Postback p95 latency | `histogram_quantile(0.95, sum by (le) (rate(affiliate_postbacks_seconds_bucket{service_name="affiliatelink"}[5m])))` |
| Rate-limited postbacks (429) | `sum(increase(affiliate_postbacks_limites_total{service_name="affiliatelink"}[$__range]))` |
| Commissions by model | `sum by (modele) (increase(affiliate_commissions_total{service_name="affiliatelink"}[$__range]))` |
| Decisions | `sum by (decision) (increase(affiliate_commissions_decisions_total{service_name="affiliatelink"}[$__range]))` |
| Automatic pauses | `sum by (cause) (increase(affiliate_campagnes_pauses_total{service_name="affiliatelink"}[$__range]))` |
| Refusal logs (Loki) | `{service_name="affiliatelink"} \| event = "postback.refuse"` |

`increase(...)` measures what was added over the period: a counter is cumulative and restarts from zero at each restart.

### Following a postback end to end

1. Send a click, then an accepted postback, the same postback again, and a postback on a click that is too old.
2. Wait for the export (10 s in `dev`, 1 min in `prod`): the dashboard graphs move.
3. Tempo: open the trace of `POST /api/postbacks` and its spans.
4. **Logs for this span**: Loki shows `postback.refuse` with `raison=FENETRE_DEPASSEE`, for this request only.

## Deployment

The training server hosts several applications. Each one has its own subdomain and port.

```
Internet ──HTTPS 443──► Caddy (shared, managed by root: automatic TLS)
                          │ reverse_proxy
                          ▼
                 127.0.0.1:8103  Spring Boot API        ◄── systemd user service
                 127.0.0.1:8081  Actuator                    java -Xmx384m -jar app.war
          ┌───────────────┬──────────────────┐
          ▼               ▼                  ▼
  PostgreSQL 17     OTLP :4318          Grafana :3000
  127.0.0.1:5403    (grafana/otel-lgtm, Docker, 127.0.0.1)
  (Docker)
```

Everything listens on `127.0.0.1`: Caddy is the only entry point from the Internet.

### Files (`deploy/`)

| File | Role |
|---|---|
| `deploy/affiliatelink.service` | systemd user service: automatic restart (`Restart=always`), start at server boot |
| `deploy/caddy/Caddyfile` | Block of the shared Caddyfile: automatic TLS and routing of the subdomain to `127.0.0.1:8103` |

Caddy adds the `X-Forwarded-For` and `X-Forwarded-Proto` headers; with `SERVER_FORWARD_HEADERS_STRATEGY`, Spring knows the visitor's real IP (for billable clicks) and that the request was HTTPS.

### Installation

```bash
mkdir -p ~/affiliatelink ~/.config/systemd/user/affiliatelink.service.d
cp deploy/affiliatelink.service ~/.config/systemd/user/
nano ~/affiliatelink/.env && chmod 600 ~/affiliatelink/.env       # secrets, never in Git
sudo loginctl enable-linger "$USER"     # the service survives the SSH logout
systemctl --user daemon-reload
systemctl --user enable --now affiliatelink
```

The OTLP endpoints are in a drop-in, `~/.config/systemd/user/affiliatelink.service.d/otel.conf`:

```ini
[Service]
Environment=OTEL_TRACES_ENDPOINT=http://localhost:4318/v1/traces
Environment=OTEL_LOGS_ENDPOINT=http://localhost:4318/v1/logs
Environment=OTEL_METRICS_ENDPOINT=http://localhost:4318/v1/metrics
```

`grafana/otel-lgtm`, bound to `127.0.0.1` only (otherwise Grafana would be public, and without a password):

```bash
docker run -d --name lgtm --restart unless-stopped \
  -p 127.0.0.1:3000:3000 -p 127.0.0.1:4318:4318 \
  grafana/otel-lgtm:0.44.0
```

### Redeploying

On the development machine (PowerShell):

```powershell
./mvnw clean verify                     # tests, then the WAR
scp ".\target\affiliateLink-0.0.1-SNAPSHOT.war" <user>@<server>:~/affiliatelink/app.war.new
```

On the server:

```bash
cd ~/affiliatelink
cp app.war app.war.bak                  # previous version, to roll back
mv app.war.new app.war                  # replaced in a single operation
systemctl --user restart affiliatelink
curl -i http://localhost:8081/actuator/health/readiness     # 200 {"status":"UP"} once started
```

The WAR is copied under a temporary name: if systemd restarts the application during the copy, it still reads the old, complete file.

**Rolling back**: `mv app.war.bak app.war && systemctl --user restart affiliatelink`.

## API

### Offer module

| Method | Endpoint | Description | Responses |
|---|---|---|---|
| `POST` | `/api/offres` | Create an offer | `201` / `400` / `404` / `409` |
| `GET` | `/api/offres` | Search offers (paginated, sorted) | `200` / `400` |
| `GET` | `/api/offres/{id}` | Get an offer with its campaigns | `200` / `404` |
| `PUT` | `/api/offres/{id}` | Update an offer | `200` / `400` / `404` / `409` |
| `POST` | `/api/offres/{id}/campaigns` | Create a campaign (as `DRAFT`) | `201` / `400` / `404` / `409` |
| `GET` | `/api/campaigns?status=` | List campaigns (optional filter) | `200` / `400` |
| `PATCH` | `/api/campaigns/{id}/status` | Change a campaign's status | `204` / `400` / `404` / `409` |

### Profile module

| Method | Endpoint | Responses |
|---|---|---|
| `POST` | `/api/publishers` | `201` / `400` / `409` |
| `GET` | `/api/publishers` | `200` |
| `GET` | `/api/publishers/{id}` | `200` / `404` |
| `POST` | `/api/advertisers` | `201` / `400` / `409` |
| `GET` | `/api/advertisers` | `200` |
| `GET` | `/api/advertisers/{id}` | `200` / `404` |
| `PATCH` | `/api/admin/profiles/{id}/status` | `204` / `400` / `404` / `409` |

### Example — create an offer

```http
POST /api/offres
Content-Type: application/json

{
  "advertiserId": 1,
  "title": "Pro VPN",
  "description": "Fast and secure VPN",
  "landingUrl": "https://vpn.example.com",
  "niche": "TECH",
  "tags": ["VPN", "Security", " vpn "]
}
```

`201 Created` response — tags are normalized and de-duplicated:

```json
{
  "id": 1,
  "advertiserId": 1,
  "title": "Pro VPN",
  "description": "Fast and secure VPN",
  "landingUrl": "https://vpn.example.com",
  "niche": "TECH",
  "createdAt": "2026-11-10T10:15:00Z",
  "tags": ["vpn", "security"],
  "campaigns": []
}
```

### Example — create, then activate a campaign

```http
POST /api/offres/1/campaigns
Content-Type: application/json

{
  "name": "Winter Sale",
  "startDate": "2026-11-10",
  "endDate": "2027-01-31",
  "budget": 1000.00,
  "payoutModel": "CPC",
  "payoutValue": 0.50
}
```

The campaign is created with status `DRAFT`. To activate it:

```http
PATCH /api/campaigns/1/status
Content-Type: application/json

{ "status": "ACTIVE" }
```

If another campaign was already `ACTIVE` on the same offer, it automatically becomes `PAUSED`.

### Offer search

`GET /api/offres?niche=&advertiserId=&tag=&keyword=&page=&size=&sort=`

| Parameter | Description |
|---|---|
| `niche` | Value of the `Niche` enum |
| `advertiserId` | Offers of one advertiser |
| `tag` | Offers carrying this tag (case-insensitive) |
| `keyword` | Keyword contained in the title (case-insensitive) |
| `page` | Page number, **starting at 0** |
| `size` | Page size |
| `sort` | `field,asc` or `field,desc` |

- Every criterion is **optional** and they can be **combined**; with no criterion, all offers are returned.
- Sortable fields: `id`, `title`, `niche`, `createdAt`, `advertiserId`. Any other field → `400`.
- Without `sort`, the default order is `createdAt` descending (most recent first), for a stable order across pages.

```json
{
  "content": [ { "id": 3, "title": "Pro VPN", "niche": "TECH", "tags": ["vpn"] } ],
  "page": 0,
  "size": 10,
  "totalElements": 95,
  "totalPages": 10
}
```

The search is built dynamically with JPA **`Specification`**s (`OfferSpecifications`): each supplied criterion adds a condition, missing criteria are ignored.

### Error codes

All errors are centralized in a single `@RestControllerAdvice` (`GlobalExceptionHandler`, `common` module).

| Code | Cases |
|---|---|
| `400` | Bean Validation failure, unreadable JSON or unknown enum value, invalid parameter (`?niche=XYZ`), unsupported sort field |
| `404` | Unknown offer, campaign, profile or advertiser |
| `409` | Inactive advertiser, email already used, forbidden status transition, integrity conflict |
| `500` | Unexpected error: details in the logs only, generic message for the client |

Error format: **`ProblemDetail`** (RFC 9457), with `Content-Type: application/problem+json`.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Advertiser is not active",
  "instance": "/api/offres"
}
```

For a validation error, `detail` lists the invalid fields (`email: must be a well-formed email address; ...`). For a `500` error, the client only receives `Internal server error`.

## Transactions

- `@Transactional(readOnly = true)` on **every service** (optimized reads), `@Transactional` on every method that writes.
- **Atomic campaign activation**: pausing the previously active campaign (`saveAndFlush`, so the write precedes the activation and respects the unique index), then activating the new one. If a step fails (e.g. past end date), everything is rolled back: the previous campaign stays active.
- Suspending an account and **storing the event** in `event_publication` happen in the same transaction.
- `ProfileSuspended` listeners run **after the commit**, each in **its own transaction**.
- Business exceptions extend `RuntimeException`, which is what makes Spring roll the transaction back.

The logging rules are described in [Logs](#logs).

## Troubleshooting

**`PostgreSQL Database directory appears to contain a database; Skipping initialization`**
An existing Docker volume still holds data from a previous attempt. Remove the volume (`docker volume rm affiliatelink_affiliatelink-data`) to start from a clean state.

**`Unsupported Database: PostgreSQL X.X`**
Check that the `flyway-database-postgresql` dependency is present in `pom.xml`, alongside `spring-boot-starter-flyway`.

**PostgreSQL 18 and the data volume**
Starting with the `postgres:18` image, mount the volume on `/var/lib/postgresql` (not `/var/lib/postgresql/data`) — the image manages the versioned subdirectory itself.

**`Migration checksum mismatch for migration version N`**
An already-applied migration was modified (typically: a file created empty while the application was running, then filled in). Never edit an applied migration: create a new version. In development, if the migration had been applied *empty*, delete its row from `flyway_schema_history` so Flyway replays it.

**`Unresolved compilation problem` / `TestMapper cannot be resolved`**
A MapStruct-generated `*MapperImpl` class is still in `target/classes` although the interface was deleted. Run `./mvnw clean compile` (and, in VS Code, `Java: Clean Java Language Server Workspace`).

**`Unresolved compilation problems` during `./mvnw verify`, although the code compiles**
This message comes from VS Code's compiler (Eclipse JDT), never from `javac`: VS Code recompiled into `target/` at the same time as Maven. Run the command again; if the error comes back, turn off `Java: Build Automatically` (or close VS Code) during the build.

**`./mvnw test -Dtest=ModularityTest` fails (`depends on non-exposed type`)**
A module uses a class from another module's `internal` package. A listener must live in the module that **reacts** to the event (here `offer`) and only import the root of the other module.

**`Query validation failed for '...'` at startup**
Spring Data validates every `@Query` at startup: an invalid JPQL query prevents the whole context from loading, and makes every test that starts Spring fail. Check the `SELECT c FROM Campaign c WHERE ...` shape, the exact entity and field names, and named parameters written without a space (`:status`).

**Tests: `Connection to 127.0.0.1:5433 refused`**
A test that starts Spring uses the `application.yml` database instead of Testcontainers. Add `@Import(PostgresTestConfiguration.class)` to it, or make it extend `AbstractIntegrationTest`.

**Tests: `Could not find a valid Docker environment`**
Testcontainers needs Docker: start Docker Desktop before `./mvnw verify`.

**`'build.plugins.plugin.version' ... must be a valid version but is '${jacoco.version}'`**
The `jacoco.version` property is missing from the `pom.xml` `<properties>`.

**PowerShell: `-Dsonar : The term '-Dsonar' is not recognized`**
The command suggested by SonarQube is written for bash: the trailing `\` does not exist in PowerShell. Pass the token through the `SONAR_TOKEN` variable and run a single line (see [SonarQube analysis](#sonarqube-analysis-local)).

**Prod: `Could not resolve placeholder 'OTEL_TRACES_ENDPOINT'` (or `OTEL_LOGS_ENDPOINT`, `OTEL_METRICS_ENDPOINT`)**
A required variable is missing from the service. Check `systemctl --user show affiliatelink -p Environment` (drop-in `otel.conf`), then `daemon-reload` and `restart`.

**Prod: `Driver org.postgresql.Driver claims to not accept jdbcUrl, ${DB_URL}`**
`DB_URL` is missing from the server's `.env`. Properties bound through `@ConfigurationProperties` keep the text `${DB_URL}` instead of failing right away: the error shows up later, on the first database access. Same cause for `password authentication failed for user "${DB_USERNAME}"`. List the names present without displaying the values: `cut -d= -f1 ~/affiliatelink/.env`.

**`Failed to export logs` / `Failed to publish metrics … Connection refused` to `localhost:4318`**
`grafana/otel-lgtm` is not running: `docker ps --filter name=lgtm`. The application keeps working and the export resumes as soon as the container answers.

**`Failed to publish metrics … HTTP/1.1 header parser received no bytes` (now and then)**
The HTTP client reuses a connection that the collector has just closed for inactivity. The next export uses a new connection and, since the counters are cumulative, no value is lost.

**Grafana: "No data"**
Wait for an export (10 s in `dev`, 1 min in `prod`) after sending requests. Check the names with `{__name__=~"affiliate_.*"}`: durations are in seconds (`affiliate_postbacks_seconds_count`).

**Postman: `401` on a public route, with `"instance": "/api/api/..."`**
`baseurl` already ends with `/api`: write `{{baseurl}}/advertisers`, not `{{baseurl}}/api/advertisers`. An unknown route answers `401` (not `404`) without a token, because security runs before routing.

**Windows: `curl -i` asks for a `Uri` parameter**
In Windows PowerShell, `curl` is an alias of `Invoke-WebRequest`: use `curl.exe`.

## Tests

Brief 4 adds a **safety net**: automated tests that check the business rules on every build, at every level of the application.

### Running the tests

```bash
./mvnw test       # unit tests (*Test): a few seconds, no Docker
```

```bash
./mvnw verify     # unit + integration (*IT) + JaCoCo report + coverage threshold
```

`./mvnw clean verify` passes on a machine that **only has Java 17 and Docker**:

- no Maven to install: the `mvnw` wrapper downloads it;
- no local PostgreSQL: **Testcontainers** starts a throwaway PostgreSQL 18 (`PostgresTestConfiguration`, `@ServiceConnection`);
- `docker-compose.yml` does not need to be running.

### Naming convention

| Suffix | Run by | Maven phase | Content |
|---|---|---|---|
| `*Test` | Surefire | `test` | Tests without Spring or a database |
| `*IT` | Failsafe | `integration-test` | Tests that start Spring and/or PostgreSQL |

Shared support classes (no tests of their own): `AbstractIntegrationTest` (base of the full integration tests), `OfferModuleSupportTest` (base of the offer module tests), `PostgresTestConfiguration` (PostgreSQL container) and `ProblemDetailMatchers` (assertions on error content).

### Test pyramid

| Level | Tools | Classes | Tests |
|---|---|---|---|
| Unit | JUnit, Mockito, AssertJ | 14 | 58 |
| Repository and migrations | `@DataJpaTest`, Testcontainers | 6 | 62 |
| Controller | `@WebMvcTest`, `@MockitoBean` | 5 | 60 |
| Mapper | `@SpringJUnitConfig` | 1 | 3 |
| Module | `@ApplicationModuleTest`, Testcontainers | 3 | 14 |
| Full integration | `@SpringBootTest`, MockMvc, Testcontainers | 4 | 42 |
| **Total** | | **33** | **239** |

### Details by level

**Unit (`*Test`)**: no Spring, no database, dependencies mocked with Mockito.

| Class | What it checks |
|---|---|
| `CampaignTransitionTest` | Every campaign status transition, allowed and forbidden (`@ParameterizedTest`) |
| `CampaignEndDateTest` | A campaign whose end date has passed cannot be activated |
| `CampaignCreateRequestTest` | Payout rules (amount > 0, percentage ≤ 100) and `endDate` after `startDate` |
| `TagTest` | Tag normalization (lowercase, no spaces) |
| `AdvertiserServiceImplTest` | Profile created as `PENDING`, email already used refused without any `save`, unknown profile |
| `CampaignServiceTest` | Campaign creation (active or inactive advertiser, unknown offer) and exclusive activation |
| `OfferServiceTest` | Offer update, unknown offer, inactive advertiser |
| `ProfileApiImplTest`, `OfferApiImplTest` | Public module APIs |
| `ProfileSuspendedListenerTest`, `PublisherNotificationListenerTest` | `ProfileSuspended` listeners |
| `LogNotificationSenderTest` | Sending (logging) notifications |
| `GlobalExceptionHandlerTest` | Translating exceptions into `ProblemDetail` |
| `ModularityTest` | `ApplicationModules.of(...).verify()`: no access to an `internal` package, no circular dependency |

**Repository and migrations (`*IT`)**: `@DataJpaTest` on a real PostgreSQL 18.

| Class | What it checks |
|---|---|
| `OfferSpecificationsIT` | Offer search: each criterion alone, a combination, no criterion |
| `OfferPaginationIT` | Offer pagination and sorting |
| `CampaignRepositoryIT` | Campaign queries |
| `TagRepositoryIT` | Tags are unique and shared between offers |
| `ProfileRepositoriesIT` | Profile queries |
| `MigrationsIT` | Flyway migrations: schema and database constraints |

**Controller (`*IT`)**: `@WebMvcTest`, one test per controller, services replaced with `@MockitoBean`.

`AdvertiserControllerIT`, `PublisherControllerIT`, `AdminProfileControllerIT`, `OfferControllerIT` and `CampaignControllerIT` check the `201`, `400`, `404` and `409` codes, with the `ProblemDetail` content for every error.

**Module (`*IT`)**: `@ApplicationModuleTest`, one module started on its own.

| Class | What it checks |
|---|---|
| `ProfileModuleIT` | Suspension publishes `ProfileSuspended`; activation publishes nothing |
| `OfferModuleIT` | Listening to `ProfileSuspended` in the offer module, with `ProfileApi` replaced by a mock |
| `OfferEventRegistryIT` | Event registry: a failing listener leaves the event incomplete |

**Full integration (`*IT`)**: `@SpringBootTest`, end-to-end journeys, no mocks.

| Class | Journey |
|---|---|
| `AdvertiserRegistrationIT` | An advertiser registers, then their profile is retrieved; registering twice with the same email (`409`, nothing is created) |
| `CampaignJourneyIT` | Create an offer and two campaigns, successive activations: the first one becomes `PAUSED` |
| `OfferSearchIT` | Paginated and sorted search, single and combined criteria |
| `AdvertiserSuspensionIT` | Suspending an advertiser: its active campaigns become `PAUSED`, the others do not change |

### Production-readiness tests

| Class | What is checked |
|---|---|
| `AffiliatePropertiesTest` | Durations read in their human format (`10m`, `30d`); a missing or too-short window prevents startup; the secret does not appear in `toString()` |
| `PostbackPropertiesTest` | Rate limit read from the property and from the environment variable; missing or absurd limit refused |
| `LoggingProfilesTest` | Log levels per profile: `prod` without `DEBUG` and quiet security, detailed `dev`, safe default without a profile |
| `NoPersonalDataInLogsIT` | A full scenario leaves no personal data in the logs |
| `ModularityTest` | Metrics and observability respect the module boundaries |

### Rules followed

- **Given / When / Then** in every test, and a method name that describes the expected behavior (e.g. `registeringTwiceWithTheSameEmailIsRefusedAndCreatesNothing`).
- **Independent tests**: the database is emptied before each full integration test (`TRUNCATE ... RESTART IDENTITY CASCADE` in `AbstractIntegrationTest`), and emails are generated (`UUID`) when uniqueness matters.
- **Asynchronous listeners**: tests wait for the effect with **Awaitility**, without `Thread.sleep`, and without `@Transactional` on the test (otherwise the listener, which runs after the commit, would never be called).

## Code quality

### Coverage — JaCoCo

`./mvnw verify` generates the report in `target/site/jacoco/index.html` (plus `jacoco.xml`, read by SonarQube). The JaCoCo plugin:

- instruments **both** test families (`prepare-agent` feeds Surefire and Failsafe);
- **fails the build** if fewer than **60% of lines** are covered (`check` rule, `LINE` counter);
- excludes the main class, configuration, DTOs and MapStruct-generated code (the project does not use Lombok).

| JaCoCo exclusion (`.class`) | SonarQube exclusion (`.java`) |
|---|---|
| `**/AffiliateLinkApplication.class` | `**/AffiliateLinkApplication.java` |
| `**/*Config*.class` | `**/*Config*.java` |
| `**/dto/**` | `**/dto/**` |
| `**/*MapperImpl.class` | `**/*MapperImpl.java` |

**Result: 93.2% of lines covered** (required threshold: 60%).

### SonarQube analysis (local)

1. Start SonarQube (with Docker Desktop running), then wait for `SonarQube is operational` in the container logs:

   ```bash
   docker compose -f docker-compose.sonar.yml up -d
   ```

2. Open `http://localhost:9000` (first login: `admin` / `admin`, then change the password).
3. Create a local project with the key **`affiliatelink`** (the one in `pom.xml`), then generate a **token**.
4. Run the analysis. The `sonar.*` parameters are already in `pom.xml`: only the token has to be provided.

   ```bash
   export SONAR_TOKEN=<your_token>
   ./mvnw clean verify sonar:sonar
   ```

   In PowerShell:

   ```powershell
   $env:SONAR_TOKEN="<your_token>"
   .\mvnw.cmd clean verify sonar:sonar
   ```

5. Stop SonarQube, without `-v` to keep the analyses:

   ```bash
   docker compose -f docker-compose.sonar.yml down
   ```

> The token is a secret: it must appear neither in `pom.xml` nor in any versioned file.

**Latest analysis result**

| Metric | Value |
|---|---|
| Quality Gate | ✅ **Passed** (all conditions met) |
| Issues (overall code) | 2 |
| Duplications | 0.0% |
| Coverage | 91.8% |

![SonarQube dashboard of the AffiliateLink project](docs/images/sonarqube-overview.png)

The coverage shown by SonarQube (91.8%) differs slightly from JaCoCo's (93.2%): SonarQube combines **line** coverage and **condition** coverage (both branches of an `if`), whereas the JaCoCo rule only counts lines.

## Design decisions

- **No foreign key between modules.** `offer_offers.advertiser_id` is a plain identifier: the modules stay independent, including at database level. Trade-off: integrity is guaranteed by the service (through `ProfileApi`), not by the database.
- **Public API = interface + record.** Other modules never see an entity or an internal enum (`AdvertiserInfo`, `CampaignInfo`): entities can evolve without breaking consumers.
- **Event to react, direct call to query.** `profile` does not know `offer`: it announces a fact (`ProfileSuspended`).
- **Two distinct listeners** for the same suspension: a notification outage does not block pausing the campaigns.
- **Database safeguard** for "one active campaign per offer" (partial unique index), on top of the application logic.
- **Service interfaces and `NotificationSender`**: open/closed principle. A real email sender can replace `LogNotificationSender` without touching the listener.
- **`Specification` rather than Querydsl**: provided by Spring Data JPA, no extra code generation.
- **Sort-field whitelist**: sorting on an unknown field returns `400` instead of a server error.
- **MapStruct** for every entity ↔ DTO conversion; fields that need the database (tags, campaigns) are filled in by the service.
- **Validated `@ConfigurationProperties` rather than `@Value`**: one class per module describes its configuration, and an invalid value prevents startup instead of breaking the first call.
- **`test` profile activated by `config/application.yml`** (test classpath) rather than `@ActiveProfiles` on each class: no class can be forgotten.
- **Readable log message + stable `event` field**: the `dev` text console does not display the fields; `event` is the search key in JSON.
- **OpenTelemetry appender installed in code**: the configuration stays in YAML, without `logback-spring.xml`.
- **Centralized metrics** in `AffiliateMetrics` and `OfferMetrics`: names and tags in one place, enum values only.
- **Pauses counted in `CampaignLifecycle`**: it is the only place that takes a campaign out of the `ACTIVE` state.

## Security

> **In short.** The API is protected by **Spring Security** and **JWT tokens**, with no server-side session.
> A user logs in with their email and password and receives two tokens: an **access token** (15 min)
> to send with every request, and a **refresh token** (7 days, single use) used to obtain a new one.
> Permissions are checked at two levels: **the role** (`ADVERTISER`, `PUBLISHER`, `ADMIN`) and **ownership**
> (an advertiser only changes their own offers and campaigns).

### What was put in place

| Need | Solution |
|---|---|
| Prove one's identity | Login with email and password; passwords hashed with **BCrypt** |
| Stay logged in without a session | **JWT** signed with HS256 (jjwt library); *stateless* API |
| Limit the impact of a stolen token | 15-minute access token; single-use refresh token, stored hashed; if an old refresh token is reused, the whole session is revoked |
| Restrict actions by role | Rules per route (`SecurityConfig`) and per method (`@PreAuthorize`) |
| Prevent acting on someone else's data | Server-side ownership check (`OfferSecurity`). Fixes the flaw found during acceptance testing: an offer could be created on behalf of another brand by changing `advertiserId` ([OWASP API1:2023 – BOLA](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/)) |
| Errors a client can act on | 401 and 403 in **ProblemDetail** format ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)) |
| Protect personal data | No secret in the repository; no password, token or email in the logs (law 09-08) |

What security added to the project:

- **Dependencies**: `spring-boot-starter-security`, `jjwt-api`, `jjwt-impl`, `jjwt-jackson`.
- **Migrations**: `V10` (password in `profile_profiles`), `V11` (`profile_refresh_tokens` table), `V12` (`profile_admins` table).
- **Code**: everything lives in `profile/internal/security`. Only `CurrentProfile(id, role)` and `Role` are public.

### Running the project with security

**1. Set the environment variables.** In the `dev` profile, copy `.env.example` to `.env`: Spring reads it at startup
(`spring.config.import` in `application-dev.yml`). Variables from the terminal or the IDE still take precedence.
In `prod`, only environment variables count (see [Deployment](#deployment)).

| Variable | Role | Default | Required |
|---|---|---|---|
| `JWT_SECRET` | Token signing key, Base64-encoded, at least 32 bytes (256 bits) | — | Yes |
| `DB_PASSWORD` | PostgreSQL password (also read by `docker-compose.yml`) | — | Yes |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | Administrator created on first startup (password of at least 10 characters) | empty: no admin created | To manage profiles |
| `DB_URL` | JDBC URL of the database | dev: `jdbc:postgresql://127.0.0.1:5433/affiliatelink` | In `prod` |
| `DB_USERNAME` | PostgreSQL user | dev: `postgres` | In `prod` |
| `JWT_ACCESS_EXPIRATION` | Access token lifetime | `15m` | No |
| `JWT_REFRESH_EXPIRATION` | Refresh token lifetime | `7d` | No |
| `JWT_REFRESH_PURGE_CRON` | Purge of expired refresh tokens | `0 0 3 * * *` (every night at 3 a.m.) | No |

Generate a key with OpenSSL (Git Bash, macOS, Linux):

```bash
openssl rand -base64 32
```

Or with PowerShell, without OpenSSL:

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

**2. Start the application** in the same terminal.

PowerShell:

```powershell
$env:JWT_SECRET = "<generated key>"
$env:DB_PASSWORD = "<database password>"
$env:ADMIN_EMAIL = "admin@affiliatelink.local"
$env:ADMIN_PASSWORD = "<at least 10 characters>"
.\mvnw.cmd spring-boot:run
```

Bash:

```bash
export JWT_SECRET="<generated key>" DB_PASSWORD="<database password>"
export ADMIN_EMAIL=admin@affiliatelink.local ADMIN_PASSWORD="<at least 10 characters>"
./mvnw spring-boot:run
```

At startup, the message `Admin initial créé (id=…)` confirms that the administrator was created.
If `JWT_SECRET` is missing or too short, the application refuses to start: this is intended.
No secret is versioned: `.env` is in `.gitignore`.

### First walkthrough: from registration to a protected request

The examples use `curl` (Git Bash, macOS or Linux). Replace the values between `< >`.

**1. An advertiser registers** (public route). Their profile is created as `PENDING`: they cannot log in yet.

```bash
curl -X POST http://localhost:8080/api/advertisers \
  -H "Content-Type: application/json" \
  -d '{"email":"contact@acme.ma","password":"motdepasse-solide","nomEntreprise":"Acme","secteur":"TECH"}'
```

**2. The administrator logs in** and gets their access token.

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@affiliatelink.local","password":"<ADMIN_PASSWORD>"}'
```

```json
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...", "refreshToken": "...", "tokenType": "Bearer", "expiresIn": 900 }
```

**3. The administrator activates the profile** (response `204`).

```bash
curl -X PATCH http://localhost:8080/api/admin/profiles/<advertiser id>/status \
  -H "Authorization: Bearer <admin accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"status":"ACTIVE"}'
```

**4. The advertiser logs in** (same request as step 2, with their credentials), then calls a protected route.

```bash
curl http://localhost:8080/api/profiles/me \
  -H "Authorization: Bearer <advertiser accessToken>"
```

```json
{ "id": 2, "email": "contact@acme.ma", "role": "ADVERTISER", "status": "ACTIVE", "createdAt": "..." }
```

**5. When the access token expires** (response `401`), the client asks for a new pair of tokens.
The old refresh token no longer works after this call.

```bash
curl -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refreshToken>"}'
```

### Authentication endpoints

| Method | Route | Access | Body | Response |
|---|---|---|---|---|
| POST | `/api/advertisers`, `/api/publishers` | Public | registration data | `201`, `PENDING` profile |
| POST | `/api/auth/login` | Public | `{email, password}` | `200` `{accessToken, refreshToken, tokenType, expiresIn}` |
| POST | `/api/auth/refresh` | Public | `{refreshToken}` | `200` new pair; the old refresh token is revoked |
| POST | `/api/auth/logout` | Authenticated | `{refreshToken}` | `204`: revokes this refresh token |
| POST | `/api/auth/logout-all` | Authenticated | — | `204`: revokes every refresh token of the profile |

### Token lifetimes

- **Access token: 15 min.** Signed JWT containing the profile id (`sub`), its role and its dates (`iat`, `exp`). No personal data: the content of a JWT can be read without the key.
- **Refresh token: 7 days.** Opaque value, stored hashed in the database, replaced on every use (rotation).
- **Reuse of an already-used refresh token**: every token of the profile is revoked.

Why these durations: 15 minutes limit the use of a stolen access token, which cannot be revoked.
7 days avoid asking an active user for their password again. Rotation makes every refresh token
single-use, which makes theft detectable ([RFC 9700 §4.14](https://datatracker.ietf.org/doc/html/rfc9700#section-4.14)).

### How a request is checked: the filter chain

Every request goes through a series of filters before reaching the controller.
The `JwtAuthenticationFilter` establishes **who** is making the request; the `AuthorizationFilter` and `@PreAuthorize` decide **whether they are allowed to**.

![AffiliateLink Spring Security filter chain](docs/chaine-de-filtres.png)

1. The **`JwtAuthenticationFilter`** reads the `Authorization: Bearer <token>` header, checks the signature and the expiry, then puts the profile (`CurrentProfile(id, role)`) in the `SecurityContext`. It never answers by itself: if the token is missing or invalid, the request continues as anonymous.
2. The **`AuthorizationFilter`** applies the per-route rules of `SecurityConfig`. On refusal, it throws an exception that the **`ExceptionTranslationFilter`**, placed just before it, turns into a `401` (anonymous) or a `403` (logged in, but without the permission).
3. In the controller, **`@PreAuthorize`** checks the role and ownership. A refusal becomes a `403` through `GlobalExceptionHandler`.

Actual filter order, as Spring Security prints it at startup:

| # | Filter | Role in AffiliateLink |
|---|---|---|
| 1 | `DisableEncodeUrlFilter` | Never writes a session identifier into URLs |
| 2 | `WebAsyncManagerIntegrationFilter` | Passes the security context to asynchronous processing |
| 3 | `SecurityContextHolderFilter` | Prepares an empty `SecurityContext` for the request (nothing is kept between two requests) |
| 4 | `HeaderWriterFilter` | Adds the security headers (`X-Content-Type-Options`, `Cache-Control`…) |
| 5 | `LogoutFilter` | Default logout on `/logout`, unused: logout goes through `/api/auth/logout` |
| 6 | **`JwtAuthenticationFilter`** | **Our filter**: reads the Bearer and fills the `SecurityContext` |
| 7 | `RequestCacheAwareFilter` | No effect here (no session) |
| 8 | `SecurityContextHolderAwareRequestFilter` | Exposes the user through the Servlet API (`request.isUserInRole()`…) |
| 9 | `AnonymousAuthenticationFilter` | If nobody is authenticated, marks the request as anonymous |
| 10 | `SessionManagementFilter` | Applies the `STATELESS` policy |
| 11 | `ExceptionTranslationFilter` | Turns a refusal into a `401` (`ProblemDetailAuthenticationEntryPoint`) or a `403` (`ProblemDetailAccessDeniedHandler`) |
| 12 | `AuthorizationFilter` | Applies the `authorizeHttpRequests` rules of `SecurityConfig` |

`CsrfFilter`, `BasicAuthenticationFilter` and `UsernamePasswordAuthenticationFilter` do not appear: they are disabled in `SecurityConfig`
(API with no cookie and no login form). The JWT filter is added with `addFilterBefore(…, UsernamePasswordAuthenticationFilter.class)`:
it therefore takes the place that filter would have had, just after the `LogoutFilter`.

To print this list at startup: `logging.level.org.springframework.security.web.DefaultSecurityFilterChain=DEBUG`.

### Who can do what

| Method | Route | Who | Checked by |
|---|---|---|---|
| POST | `/api/auth/login`, `/api/auth/refresh` | Public | `permitAll()` in `SecurityConfig` |
| POST | `/api/advertisers`, `/api/publishers` | Public (registration) | `permitAll()` in `SecurityConfig` |
| POST | `/api/auth/logout`, `/api/auth/logout-all` | Logged in | `anyRequest().authenticated()` |
| GET | `/api/profiles/me` | Logged in | `@PreAuthorize("isAuthenticated()")` |
| GET | `/api/advertisers`, `/api/publishers` | ADMIN | `@PreAuthorize("hasRole('ADMIN')")` |
| GET | `/api/advertisers/{id}`, `/api/publishers/{id}` | ADMIN, or the profile itself | `@PreAuthorize("hasRole('ADMIN') or #id == principal.id()")` |
| PATCH | `/api/admin/profiles/{id}/status` | ADMIN | URL rule `/api/admin/**` in `SecurityConfig` |
| POST | `/api/offres` | ADVERTISER (the offer is attached to them based on their token) | `@PreAuthorize("hasRole('ADVERTISER')")` |
| PUT | `/api/offres/{id}` | ADMIN, or the owning advertiser | `@offerSecurity.isOfferOwner` |
| GET | `/api/offres`, `/api/offres/{id}` | Logged in | `@PreAuthorize("isAuthenticated()")` |
| POST | `/api/offres/{offerId}/campaigns` | ADVERTISER who owns the offer | `@offerSecurity.isOfferOwner` |
| PATCH | `/api/campaigns/{id}/status` | ADMIN, or the owning advertiser | `@offerSecurity.isCampaignOwner` |
| GET | `/api/campaigns` | Logged in; an advertiser only sees their own campaigns | `@PreAuthorize` + filter in `CampaignServiceImpl` |

Two rules apply everywhere:

- **The owner's identifier always comes from the token**, never from the request body: this is the fix for the acceptance-testing flaw.
- **404 or 403**: a resource that does not exist returns `404`; a resource that belongs to someone else returns `403`.

### 401 and 403 errors

`401` means "I don't know who you are"; `403` means "I know who you are, but you don't have this permission".

| Situation | Status | `detail` |
|---|---|---|
| No token, expired, forged or malformed token | `401` | Authentification refusée |
| Unknown email or wrong password (same message in both cases, so as not to reveal whether an email exists) | `401` | Authentification refusée |
| Unknown, expired or already-used refresh token | `401` | Authentification refusée |
| Login of a `PENDING` or `SUSPENDED` profile | `403` | Profil non actif |
| Logged in, but insufficient role or ownership | `403` | Accès refusé |

All these errors share the same format, whether they come from the filter chain or from a controller:

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "Accès refusé"
}
```

### Why security lives in the `profile` module

Summary of the architecture decision. Full version: [ADR-001](docs/adr-001-securite-dans-profile.md) (in French).

**Context.** The API was open: a tester published an offer on behalf of another brand by changing `advertiserId`,
and anyone could suspend a profile. JWT authentication and role- and ownership-based authorization had to be added
without breaking Spring Modulith's rules. `Profile` already held the (unique) `email` and the `status`.

**Decision.**

- No separate `User` model: the password (BCrypt) is added to `Profile`, and the role comes from `getRole()` (Advertiser, Publisher, Admin).
- The administrator is a profile like any other: `Admin extends Profile`.
- All of security lives in `profile/internal/security`, invisible to the other modules.
- Only `CurrentProfile(id, role)` and `Role` are public.
- The `offer` module reads the current user with `@AuthenticationPrincipal` and checks ownership of its own data itself (`OfferSecurity`).

**Alternatives considered.**

| Option | Pros | Cons | Verdict |
|---|---|---|---|
| Security in `profile` | The profile already holds the email, status and password; everything stays in `internal`; no new module | `profile` carries more responsibilities | **Chosen** |
| Separate `security` module | Clean split between business and security | It would have to read the `Profile` entity, which is internal: it would have to be exposed, or the data duplicated | Rejected |
| Security in `common` | Reachable from every module | `common` would have to know `Profile`, while `profile` already depends on `common`: a `profile → common → profile` cycle, forbidden by Spring Modulith | Rejected |

**Consequences.**

- *Positive*: a single place to read to understand security; a minimal public API (`CurrentProfile`, `Role`); each module keeps its own ownership rules; the module verification (`ModularityTest`) stays valid.
- *Negative (accepted limits)*: an access token cannot be revoked before it expires, 15 minutes at most (see [Known limitations](#known-limitations)).
- *Possible evolution*: if the application is split into several services, hand token issuing to an authorization server and turn each service into an OAuth2 *resource server*.

### Adding a protected route

For a developer taking over the project:

1. **By default, a new route requires a valid access token** (`anyRequest().authenticated()`). Nothing to do for a "logged-in only" route.
2. **Public route**: add it to the `permitAll()` of `SecurityConfig`. Keep this for registration and login.
3. **Restrict to a role**: `@PreAuthorize("hasRole('ADMIN')")` on the controller method.
4. **Restrict to the owner**: add a method to the module's security bean (model: `OfferSecurity`) and call it from `@PreAuthorize`. The method returns `false` if there is no user (*fail closed*).
5. **Get the current user**: parameter `@AuthenticationPrincipal CurrentProfile current`. Never read the owner's identifier from the request body.
6. **From another module**, only use `com.affiliateLink.profile.CurrentProfile` and `Role`, never a class from `profile.internal`.
7. **Test at least three cases**: without a token (`401`), with another user's token (`403`), with the owner's token (`200`). Model: `ProfileByIdAccessIT`.

Example taken from `OfferController`:

```java
@PutMapping("/{id}")
@PreAuthorize("hasRole('ADMIN') or @offerSecurity.isOfferOwner(#id, principal)")
public OfferResponse update(@PathVariable Long id, @Valid @RequestBody OfferUpdateRequest request) {
    return offerService.update(id, request);
}
```

### Security tests

| What is checked | Test classes |
|---|---|
| Per-route rules (`401` / `403`) | `SecurityRulesIT` |
| JWT filter | `JwtAuthenticationFilterTest` |
| Login, refresh, logout | `AuthControllerIT`, `AuthServiceTest`, `RefreshFlowIT`, `AdminLoginIT` |
| Roles and ownership | `AdvertiserAccessIT`, `PublisherAccessIT`, `ProfileByIdAccessIT`, `ProfileListAccessIT`, `OfferOwnershipIT`, `OfferReadAccessIT`, `CampaignListFilteringIT` |
| Non-regression of the acceptance-testing flaw | `OfferOwnershipRegressionIT` |
| Profile suspension | `AdvertiserSuspensionIT` |
| Reading one's own profile | `MeIT` |

## Known limitations

- **The access token stays valid after a logout**: a JWT is checked without
  querying the database, so it cannot be revoked. After `/api/auth/logout`
  (or `/logout-all`, or a suspension), the access token already issued keeps working
  until it expires, **15 minutes at most**. The refresh token, however, is
  revoked immediately: the session can no longer be extended. A list of
  revoked tokens checked on every request would remove this window, at the cost
  of a database access per request; the short access-token lifetime is the chosen trade-off.
- **Concurrent refreshes**: if the client sends two `/api/auth/refresh` calls in
  parallel with the same refresh token, the second is seen as a reuse and
  revokes the whole session. The client must perform only one refresh at a time.
- **Publisher notification**: until the `affiliate` module exists, nothing links a publisher to a campaign. The notification is therefore aimed at **all active publishers**, and it is limited to a log message.
- Reactivating an advertiser does **not** automatically reactivate its campaigns: they stay `PAUSED` and the advertiser reactivates them explicitly.
- `OfferApi` is deliberately minimal (a single method): it anticipates the future `affiliate` module.
- **Reactivating a campaign during a suspension**: `CampaignServiceImpl.changeStatus()` does not check that the advertiser is active. A suspended advertiser can therefore set a `PAUSED` campaign back to `ACTIVE` (`PATCH /api/campaigns/{id}/status`).
- **`affiliate.postbacks{resultat="accepte"}` metric recorded before the COMMIT**: if the transaction failed at commit (rare), the postback would be counted without existing. The fix would be to record it in `TransactionSynchronization.afterCommit`.
- **Logs emitted before the OpenTelemetry appender is installed** (very beginning of startup): they stay in the console and the file, but do not reach Loki.
- **`grafana/otel-lgtm`** is meant for development and demos: storage inside the container (lost when it is removed), Grafana without authentication by default. Hence its binding to `127.0.0.1` and access through an SSH tunnel.
- **OpenTelemetry Logback appender in an `alpha` version**: no stable version exists.
- **Shared training server**: memory is shared between several applications; startup takes 1 to 2 minutes and part of the JVM may be swapped out.

### Sources

Each security choice and the documentation consulted to justify it.

| Choice | Source | What we took from it |
|---|---|---|
| Filter chain, position of the JWT filter | [Spring Security – Servlet Architecture](https://docs.spring.io/spring-security/reference/servlet/architecture.html) | `DelegatingFilterProxy`, `FilterChainProxy`, `SecurityFilterChain`, role of the `ExceptionTranslationFilter` (401 / 403) |
| Per-route access rules | [Spring Security – Authorize HttpServletRequests](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html) | `requestMatchers`, `hasRole`, `AuthorizationFilter` |
| Method-level and ownership authorization | [Spring Security – Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html) | `@EnableMethodSecurity`, `@PreAuthorize` with a bean (`@offerSecurity`) |
| Password hashing (BCrypt) | [Spring Security – Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) · [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) | Slow, salted hash function, never reversible storage |
| Stateless API, no session | [Spring Security – Session Management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html) | `SessionCreationPolicy.STATELESS`, CSRF disabled for an API without cookies |
| JWT format (`sub`, `iat`, `exp` claims) | [RFC 7519 – JSON Web Token](https://datatracker.ietf.org/doc/html/rfc7519) | Standard claims, no personal data in the payload (only encoded, not encrypted) |
| `Authorization: Bearer` header | [RFC 6750 – Bearer Token Usage](https://datatracker.ietf.org/doc/html/rfc6750) | Header format and 401 response |
| HS256 key size | [OWASP JSON Web Token Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/JSON_Web_Token_Cheat_Sheet.html) | Key of at least 256 bits, `none` algorithm refused |
| Refresh token: rotation and reuse detection | [RFC 9700 – OAuth 2.0 Security Best Current Practice, §4.14](https://datatracker.ietf.org/doc/html/rfc9700#section-4.14) | Rotation on every use, revocation of the family on reuse |
| `ProblemDetail` error format | [RFC 9457 – Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457) (replaces RFC 7807) | `type`, `title`, `status`, `detail`, `instance` fields |
| Generic login message | [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html) | Same message for an unknown email and a wrong password |
| Data ownership (staging bug) | [OWASP API Security Top 10 – API1:2023 BOLA](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/) · [OWASP IDOR Prevention Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html) | Never trust an identifier sent by the client; check ownership on the server |
| Secrets out of the repository | [OWASP Secrets Management Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Secrets_Management_Cheat_Sheet.html) | Environment variables, `.env` ignored by Git |
| Logs without personal data | [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html) · [CNDP – law 09-08](https://www.cndp.ma) | Never log passwords, tokens or emails |
| Security placed in `profile` | [Spring Modulith – Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html) | Public API = root package, `internal` hidden, no cycle between modules |
| Revocation through `ProfileSuspended` | [Spring Modulith – Working with Application Events](https://docs.spring.io/spring-modulith/reference/events.html) | Cross-module events handled after the commit |
| JWT library | [jjwt (geeksforgeeks)](https://www.geeksforgeeks.org/springboot/spring-boot-3-0-jwt-authentication-with-spring-security-using-mysql-database/) | Generating and validating signed tokens |

---
