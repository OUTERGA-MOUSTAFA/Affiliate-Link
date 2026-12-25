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
  <img src="https://img.shields.io/badge/coverage-91.8%25-brightgreen" alt="Couverture 91.8 %">
  <img src="https://img.shields.io/badge/quality%20gate-passed-brightgreen?logo=sonarqube" alt="Quality Gate Passed">
  <img src="https://img.shields.io/badge/Testcontainers-2.0.5-2496ED?logo=docker" alt="Testcontainers 2.0.5">
</p>

<h1 align="center">AffiliateLink — Plateforme d'affiliation</h1>

<p align="center">
  <a href="Readme.en.md">🇬🇧 English version</a>
</p>

Plateforme d'affiliation **AffiliateLink**, organisée en modules **Spring Modulith**.

- Le module **profile** gère l'identité des acteurs (publishers et advertisers) et leur cycle de validation par un administrateur.
- Le module **offer** permet à un advertiser actif de publier des offres, puis de lancer des campagnes qui fixent la période, le budget et le modèle de rémunération des publishers (CPC, CPL ou CPA).

Les deux modules sont indépendants : ils communiquent uniquement par leurs **API publiques** ou par des **événements**, jamais en accédant aux classes ou aux tables de l'autre.

Le projet est protégé par **239 tests automatisés** (unitaires, repository, contrôleur, module et intégration complète), une mesure de couverture **JaCoCo** et une analyse **SonarQube** : voir [Tests](#tests) et [Qualité du code](#qualité-du-code).

L'API est sécurisée par **Spring Security** et des **tokens JWT** : authentification sans session, droits par rôle et par propriété, erreurs au format ProblemDetail. Voir [Sécurité](#sécurité).

L'application est préparée pour la **production** : configuration externalisée et validée au démarrage, profils `dev` / `test` / `prod`, logs JSON sans donnée personnelle, Actuator, six métriques métier et observabilité OpenTelemetry (métriques, traces et logs reliés dans Grafana). Voir [Configuration](#configuration), [Observabilité](#observabilité-opentelemetry) et [Déploiement](#déploiement).

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Règles de gestion](#règles-de-gestion)
- [Stack technique](#stack-technique)
- [Architecture](#architecture)
- [Communication entre modules](#communication-entre-modules)
- [Modèle de données](#modèle-de-données)
- [Démarrage rapide](#démarrage-rapide)
- [Configuration](#configuration)
- [Profils Spring](#profils-spring)
- [Logs](#logs)
- [Actuator](#actuator)
- [Métriques métier](#métriques-métier)
- [Observabilité (OpenTelemetry)](#observabilité-opentelemetry)
- [Déploiement](#déploiement)
- [API](#api)
- [Transactions](#transactions)
- [Dépannage](#dépannage)
- [Tests](#tests)
- [Qualité du code](#qualité-du-code)
- [Décisions de conception](#décisions-de-conception)
- [Sécurité](#sécurité)
- [Limites connues](#limites-connues)

## Fonctionnalités

**Module profile**

- Création de compte **publisher** (email, prénom, nom, niche, bio, pays)
- Création de compte **advertiser** (email, raison sociale, secteur, site web)
- Consultation d'un profil par identifiant, et de la liste des publishers / advertisers
- Validation, suspension et réactivation d'un compte par un administrateur
- Publication de l'événement `ProfileSuspended` à la suspension d'un compte

**Module offer**

- Création et modification d'une **offre** (titre, description, URL de destination, niche, mots-clés)
- **Recherche** d'offres par critères optionnels combinables (niche, advertiser, tag, mot-clé dans le titre), paginée et triée
- Consultation d'une offre avec ses campagnes
- Création d'une **campagne** (nom, dates, budget, modèle de rémunération et montant)
- Activation, mise en pause, réactivation et clôture d'une campagne
- Liste des campagnes, filtrable par statut
- Mise en pause automatique des campagnes d'un advertiser suspendu, et notification des publishers

## Règles de gestion

### Profils

| Règle | Description |
|---|---|
| Email unique | Un même email ne peut pas servir à un publisher **et** à un advertiser |
| Niches disponibles | `BEAUTY`, `TECH`, `GAMING`, `TRAVEL`, `LIFESTYLE`, `FOOD`, `SPORT` |
| Statut par défaut | Tout nouveau compte est créé avec le statut `PENDING` |
| Suppression | Un compte n'est jamais supprimé, uniquement suspendu |

```
PENDING ──activate()──▶ ACTIVE ──suspend()──▶ SUSPENDED
                           ▲                      │
                           └──────reactivate()────┘
```

Toute autre transition lève une `InvalidStatusTransitionException` (HTTP 409). Cette logique est portée par l'entité `Profile`, pas par les contrôleurs.

### Offres

| Règle | Description |
|---|---|
| Advertiser actif | Seul un advertiser **existant et actif** peut créer une offre (404 s'il n'existe pas, 409 s'il n'est pas actif) |
| Modification | Elle revérifie que l'advertiser est toujours actif ; l'`advertiserId` d'une offre ne change jamais |
| Tags | Enregistrés en **minuscules**, **jamais dupliqués**, **partagés** entre les offres (un tag existant est réutilisé) |
| Niche | Valeur de l'enum `Niche` (même liste que pour les profils) |

### Campagnes

| Règle | Description |
|---|---|
| Statut initial | Une campagne est créée en `DRAFT` |
| Dates et budget | `endDate` strictement postérieure à `startDate` ; `budget` strictement positif |
| Date de fin dépassée | La campagne ne peut pas être activée |
| Une seule campagne active par offre | Activer une campagne met automatiquement en pause celle qui était active sur la même offre |
| Suspension d'un advertiser | Toutes ses campagnes actives passent en `PAUSED` |

**Modèles de rémunération**

| Modèle | Signification | Montant attendu |
|---|---|---|
| `CPC` | Paiement par clic | Montant fixe en euros, > 0 |
| `CPL` | Paiement par inscription (lead) | Montant fixe en euros, > 0 |
| `CPA_FIXED` | Paiement par vente, montant fixe | Montant fixe en euros, > 0 |
| `CPA_PERCENT` | Paiement par vente, pourcentage | Pourcentage > 0 et ≤ 100 |

**Transitions de statut** (portées par l'entité `Campaign` : `activate()`, `pause()`, `end()`)

```
DRAFT ──▶ ACTIVE ◀──▶ PAUSED
             │           │
             └──▶ ENDED ◀┘        (ENDED : aucune sortie)
```

| Statut actuel | Transitions autorisées |
|---|---|
| `DRAFT` | `ACTIVE` |
| `ACTIVE` | `PAUSED`, `ENDED` |
| `PAUSED` | `ACTIVE`, `ENDED` |
| `ENDED` | aucune |

Toute autre transition lève une `InvalidStatusTransitionException` (HTTP 409).

## Stack technique

| Composant | Technologie |
|---|---|
| Langage | Java 17 |
| Framework | Spring Boot 4.1.2 (Spring Framework 7) |
| Architecture modulaire | Spring Modulith 2.1.1 (`core`, `jpa`, `test`) |
| Persistance | Spring Data JPA / Hibernate ORM 7 |
| Base de données | PostgreSQL 18 |
| Migrations | Flyway (`spring-boot-starter-flyway` + `flyway-database-postgresql`) |
| Mapping entité ↔ DTO | MapStruct 1.6.3 |
| Validation | Bean Validation (Jakarta) |
| Logging | SLF4J / Logback : texte en `dev`, JSON ECS en `prod` (console + fichier avec rotation), champs structurés (`addKeyValue`) |
| Environnement local | Docker Compose : PostgreSQL et `grafana/otel-lgtm` (démarrés automatiquement en profil `dev`) |
| Build | Maven (wrapper inclus) |
| Tests | JUnit Jupiter, Mockito, AssertJ, Spring Boot Test, Spring Modulith Test |
| Tests d'intégration | Testcontainers 2.0.5 (PostgreSQL 18 dans Docker), Awaitility |
| Couverture | JaCoCo 0.8.13 (seuil : 60 % des lignes) |
| Qualité | SonarQube Community Build (Docker, en local) |
| Supervision | Spring Boot Actuator (health, liveness, readiness, info, metrics) |
| Métriques | Micrometer, export OTLP |
| Traces et logs | `spring-boot-starter-opentelemetry`, appender Logback OpenTelemetry `2.28.0-alpha` |
| Visualisation | `grafana/otel-lgtm` 0.44.0 (Grafana, Prometheus, Loki, Tempo) |
| Intégration continue | GitHub Actions (`.github/workflows/ci.yml`), `Jenkinsfile` |
| Déploiement | Service systemd utilisateur, reverse proxy Caddy (TLS automatique) |

## Architecture

Organisation **par domaine** (package-by-feature). Chaque sous-package direct du package principal est un **module** Spring Modulith.

```
com.affiliateLink
├── common                               (module ouvert, partagé)
│   ├── GlobalExceptionHandler           (@RestControllerAdvice → ProblemDetail)
│   ├── Niche                            (enum partagé profile / offer)
│   ├── ResourceNotFoundException        → 404
│   ├── ConflictException                → 409
│   ├── DuplicateEmailException          → 409
│   └── InvalidStatusTransitionException → 409
│
├── profile
│   ├── ProfileApi                       ◀ API publique
│   ├── AdvertiserInfo                   ◀ record public
│   ├── ProfileSuspended                 ◀ événement public
│   └── internal                         (interdit aux autres modules)
│       ├── controller   PublisherController, AdvertiserController, AdminProfileController
│       ├── dto          PublisherCreateRequest/Response, AdvertiserCreateRequest/Response, StatusUpdateRequest
│       ├── entity       Profile (abstraite), Publisher, Advertiser, ProfileStatus
│       ├── repository   ProfileRepository, PublisherRepository, AdvertiserRepository
│       └── service      PublisherService, AdvertiserService, AdminProfileService, ProfileApiImpl
│
└── offer
    ├── OfferApi                         ◀ API publique
    ├── CampaignInfo                     ◀ record public
    └── internal                         (interdit aux autres modules)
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

**Règle d'or** : seules les classes situées à la **racine** d'un module sont visibles des autres modules. Tout ce qui est dans `internal` est privé. Cette règle est vérifiée automatiquement par `ModularityTest` (`ApplicationModules.of(...).verify()`) : le build échoue si un module accède à l'`internal` d'un autre, ou en cas de dépendance circulaire.

Chaque couche a une responsabilité précise :

- **Controller** : expose l'API REST, délègue tout au service
- **Service** : orchestre la logique métier, expose une **interface** et une implémentation (`...Impl`)
- **Entity** : porte les règles métier invariantes (statut par défaut, transitions, bornes des montants)
- **Mapper** : conversions entité ↔ DTO générées à la compilation par MapStruct
- **DTO** : seuls objets exposés par l'API (des `record`) — les entités JPA ne sont jamais sérialisées directement

## Communication entre modules

Deux mécanismes, et uniquement ceux-là :

| Mécanisme | Quand | Exemple |
|---|---|---|
| **Appel direct** via l'API publique | On a besoin d'une réponse immédiate | `offer` appelle `ProfileApi.isActive(id)` |
| **Événement** de domaine | On informe sans connaître les destinataires | `profile` publie `ProfileSuspended` |

```
┌──────────── module profile ────────────┐        ┌───────────── module offer ─────────────┐
│                                        │        │                                        │
│  ProfileApi ◀──── appel synchrone ─────┼────────┼── OfferService / CampaignService       │
│   • getAdvertiser(id)                  │        │    (l'advertiser existe-t-il ? actif ?)│
│   • isActive(id)                       │        │                                        │
│   • getActivePublisherEmails()         │        │                                        │
│                                        │        │                                        │
│  AdminProfileService                   │        │  ProfileSuspendedListener              │
│   suspend ─▶ ProfileSuspended ─────────┼─ event ┼─▶ met en PAUSED les campagnes ACTIVE   │
│                    │                   │        │                                        │
│                    └───────────────────┼─ event ┼─▶ PublisherNotificationListener        │
│                                        │        │    notifie les publishers actifs       │
└────────────────────────────────────────┘        │                                        │
                                                  │  OfferApi ◀── futur module affiliate   │
                                                  │   • getCampaign(id)                    │
                                                  └────────────────────────────────────────┘
```

### API publiques

| API | Méthode | Retour |
|---|---|---|
| `ProfileApi` | `getAdvertiser(Long id)` | `Optional<AdvertiserInfo>` — jamais l'entité `Advertiser` |
| `ProfileApi` | `isActive(Long id)` | `boolean` — `true` seulement si l'advertiser existe et est `ACTIVE` |
| `ProfileApi` | `getActivePublisherEmails()` | `List<String>` |
| `OfferApi` | `getCampaign(Long campaignId)` | `Optional<CampaignInfo>` — prévue pour le futur module `affiliate` |

`CampaignInfo` expose `payoutModel` et `status` sous forme de `String` pour ne pas dépendre des enums internes du module.

### Événements

`ProfileSuspended(Long profileId)` est publié par `AdminProfileService` quand un compte passe à `SUSPENDED` (et uniquement dans ce cas : l'activation n'en publie aucun).

Deux listeners, dans le module `offer`, annotés `@ApplicationModuleListener` :

1. **`ProfileSuspendedListener`** : passe en `PAUSED` toutes les campagnes `ACTIVE` des offres de l'advertiser suspendu.
2. **`PublisherNotificationListener`** : demande aux publishers actifs d'arrêter de partager les liens, via l'interface `NotificationSender` (implémentée aujourd'hui par `LogNotificationSender`).

`@ApplicationModuleListener` garantit que le listener s'exécute **après le commit** de la transaction du module `profile`, dans **sa propre transaction**, de façon **asynchrone** (`@EnableAsync`). Les deux listeners sont **séparés volontairement** : l'échec d'une notification ne doit jamais empêcher la mise en pause des campagnes.

### Registre d'événements

Grâce à `spring-modulith-starter-jpa`, chaque événement est enregistré dans la table `event_publication` (migration `V4`), dans la même transaction que la suspension. Un événement dont un listener a échoué reste non complété (`completion_date` nul) : il n'est donc pas perdu.

## Modèle de données

Héritage JPA en stratégie **JOINED** pour les profils ; un schéma relationnel classique pour les offres. Chaque module possède **ses propres tables**, préfixées par son nom.

```
profile_profiles (id, email UNIQUE, status, created_at)
        │
        ├── profile_publishers (id FK, first_name, last_name, niche, bio, country)
        └── profile_advertisers (id FK, company_name, sector, website)

offer_offers (id, advertiser_id, title, description, landing_url, niche, created_at)
        │ 1                                  
        │                offer_offer_tags (offer_id, tag_id)        PK composite
        │ N ◀──────────────────────────────────────────────────▶ offer_tags (id, name UNIQUE)
        ▼
offer_campaigns (id, offer_id FK, name, start_date, end_date, budget,
                 payout_model, payout_value, status)
```

| Migration | Contenu |
|---|---|
| `V1` – `V3` | `profile_profiles`, `profile_publishers`, `profile_advertisers` |
| `V4` | `event_publication` (registre d'événements Modulith) |
| `V5` | `offer_offers` |
| `V6` | `offer_campaigns` |
| `V7` | `offer_tags` |
| `V8` | `offer_offer_tags` (table de jointure) |
| `V9` | Suppression de la contrainte d'unicité sur le prénom des publishers |

Points clés :

- **`advertiser_id` est un simple `BIGINT`, sans clé étrangère** vers `profile_advertisers` : le module `offer` ne touche jamais aux tables de `profile`. L'existence et l'état de l'advertiser sont vérifiés via `ProfileApi`.
- Montants en `NUMERIC(12,2)` (`BigDecimal`), dates en `DATE` (`LocalDate`), enums stockés en texte.
- Contraintes `CHECK` en base (budget > 0, `end_date > start_date`, pourcentage ≤ 100, valeurs d'enums) en complément de la validation applicative.
- **Index unique partiel** `uq_offer_one_active_campaign ON offer_campaigns (offer_id) WHERE status = 'ACTIVE'` : la base garantit qu'une offre n'a jamais deux campagnes actives, même en cas d'accès concurrents.
- Relations JPA : `Offer` 1—N `Campaign` (bidirectionnelle, `Campaign` est le côté propriétaire) ; `Offer` N—N `Tag` (`Offer` est le côté propriétaire).

Les tables sont créées et versionnées via Flyway (`src/main/resources/db/migration`), avec Hibernate en mode `ddl-auto: validate` — aucune modification de schéma n'est faite au runtime. Une migration déjà appliquée ne doit jamais être modifiée : toute correction passe par une nouvelle version.

## Démarrage rapide

### Prérequis

- JDK 17+
- Docker Desktop (lancé)

### Lancer l'application

**1. Préparer les secrets locaux.** En profil `dev`, Spring lit le fichier `.env` à la racine du projet (`spring.config.import` dans `application-dev.yml`). Ce fichier est ignoré par Git.

```powershell
Copy-Item .env.example .env      # puis remplir les valeurs (voir Configuration)
```

**2. Démarrer.**

```bash
./mvnw spring-boot:run
```

Le plugin Maven active le profil `dev`. Spring Boot démarre alors les services de `docker-compose.yml` avant l'application : **PostgreSQL** et **`grafana/otel-lgtm`** (les conteneurs restent démarrés après l'arrêt : `lifecycle-management: start-only`). Flyway applique les migrations au démarrage (`V1` à `V17`).

| Adresse | Contenu |
|---|---|
| `http://localhost:8080/api` | L'API |
| `http://localhost:8080/actuator/health` | État de l'application |
| `http://localhost:3000` | Grafana : métriques, logs et traces (local uniquement) |

### Vérifier la base de données

```bash
docker exec -it affiliatelink-postgres-1 psql -U postgres -d affiliatelink
```

```sql
\dt
SELECT event_type, completion_date FROM event_publication;
```

## Configuration

**Principe.** Une valeur qui change d'un environnement à l'autre, ou une règle métier qu'on peut vouloir ajuster, est lue dans la configuration, jamais écrite dans le code. Chaque propriété peut être remplacée par une variable d'environnement, sans recompiler : `affiliate.attribution-window` devient `AFFILIATE_ATTRIBUTION_WINDOW` (majuscules, `.` et `-` remplacés par `_`).

### Variables d'environnement

`.env.example` donne la liste à copier. Aucune valeur secrète n'est versionnée.

| Variable | Propriété | Valeur par défaut | Obligatoire en prod | Format et contrôle |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | profil actif | — | Oui (`prod`) | `dev`, `prod` (voir [Profils Spring](#profils-spring)) |
| `DB_URL` | `spring.datasource.url` | dev : `jdbc:postgresql://127.0.0.1:5433/affiliatelink` | Oui | URL JDBC |
| `DB_USERNAME` | `spring.datasource.username` | dev : `postgres` | Oui | |
| `DB_PASSWORD` | `spring.datasource.password` | — | Oui | secret ; lu aussi par `docker-compose.yml` |
| `JWT_SECRET` | `jwt.secret` | — | Oui | secret, Base64, au moins 32 octets (256 bits) |
| `JWT_ACCESS_EXPIRATION` | `jwt.access-expiration` | `15m` | Non | durée |
| `JWT_REFRESH_EXPIRATION` | `jwt.refresh-expiration` | `7d` | Non | durée |
| `JWT_REFRESH_PURGE_CRON` | `jwt.refresh-purge-cron` | `0 0 3 * * *` | Non | expression cron |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin.*` | vides : aucun admin créé | Pour gérer les profils | mot de passe de 10 caractères minimum |
| `AFFILIATE_IP_SECRET` | `affiliate.ip-secret` | — | Oui | secret, Base64, au moins 32 octets (clé HMAC des IP) |
| `AFFILIATE_BILLABLE_CLICK_WINDOW` | `affiliate.billable-click-window` | `10m` | Non | durée, au moins 1 minute |
| `AFFILIATE_ATTRIBUTION_WINDOW` | `affiliate.attribution-window` | `30d` | Non | durée, au moins 1 jour |
| `AFFILIATE_POSTBACK_RATE_LIMIT_PER_MINUTE` | `affiliate.postback.rate-limit-per-minute` | `5` | Non | entier de 1 à 100 000 |
| `OTEL_TRACES_ENDPOINT` | `management.opentelemetry.tracing.export.otlp.endpoint` | — | Oui | ex. `http://localhost:4318/v1/traces` |
| `OTEL_LOGS_ENDPOINT` | `management.opentelemetry.logging.export.otlp.endpoint` | — | Oui | ex. `http://localhost:4318/v1/logs` |
| `OTEL_METRICS_ENDPOINT` | `management.otlp.metrics.export.url` | — | Oui | ex. `http://localhost:4318/v1/metrics` |

Les durées s'écrivent `10m`, `30d` ou au format ISO `PT10M`.

### Règles métier validées au démarrage

Les règles du module affiliate sont regroupées dans deux records `@ConfigurationProperties` annotés `@Validated` : `AffiliateProperties` (`affiliate.*`) et `PostbackProperties` (`affiliate.postback.*`). Ils remplacent les `@Value` dispersés : une seule classe décrit la configuration du module, avec des types (`Duration`, `int`) et des contraintes.

| Propriété | Contrainte |
|---|---|
| `affiliate.ip-secret` | non vide (et au moins 32 octets, contrôlé par `IpHasher`) |
| `affiliate.billable-click-window` | présente, au moins 1 minute |
| `affiliate.attribution-window` | présente, au moins 1 jour |
| `affiliate.postback.rate-limit-per-minute` | entre 1 et 100 000 |

Une valeur absente ou absurde **empêche l'application de démarrer**, avec un message qui nomme le champ : l'erreur apparaît au déploiement, pas au premier postback. Le secret n'apparaît jamais dans `toString()`.

Changer une règle sans recompiler :

```powershell
$env:AFFILIATE_ATTRIBUTION_WINDOW = "45d"
./mvnw spring-boot:run
```

```bash
java -jar app.war --affiliate.attribution-window=45d
```

Avec `AFFILIATE_ATTRIBUTION_WINDOW=2h`, l'application refuse de démarrer (`attributionWindow` doit être d'au moins 1 jour).

### `docker-compose.yml`

Démarré automatiquement en profil `dev`. Docker Compose lit `DB_PASSWORD` dans le même fichier `.env`.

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
    image: grafana/otel-lgtm:0.44.0     # version fixe, jamais latest
    ports:
      - "3000:3000"   # Grafana
      - "4318:4318"   # OTLP HTTP

volumes:
  affiliatelink-data:
```

Pendant les tests, ni la base de `application.yml` ni `docker-compose.yml` ne sont utilisés : Testcontainers fournit un PostgreSQL 18 jetable.

### `docker-compose.sonar.yml`

SonarQube Community, pour l'analyse de qualité en local (voir [Analyse SonarQube](#analyse-sonarqube-locale)). Il est volontairement **séparé** de `docker-compose.yml` : sinon Spring Boot démarrerait SonarQube (environ 2 Go de RAM) à chaque lancement de l'application.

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

## Profils Spring

Le même artefact (`app.war`) tourne partout ; seul le profil change, avec la variable `SPRING_PROFILES_ACTIVE`. Spring lit `application.yml`, puis `application-<profil>.yml` par-dessus, puis les variables d'environnement, qui l'emportent.

| | `dev` | `test` | `prod` |
|---|---|---|---|
| Activation | `./mvnw spring-boot:run` (plugin Maven) | automatique pour tous les tests | `SPRING_PROFILES_ACTIVE=prod` |
| Secrets | fichier `.env` | valeurs de test (`src/test/resources`) | variables d'environnement uniquement |
| Base | Docker Compose (port 5433) | Testcontainers | `DB_URL` |
| Logs | texte lisible, `DEBUG` pour l'application | texte | JSON (ECS), console et fichier |
| Export OTLP | vers `grafana/otel-lgtm` (automatique) | désactivé | endpoints `OTEL_*` |
| Traces échantillonnées | 100 % | — | 10 % |
| Métriques envoyées | toutes les 10 s | — | toutes les minutes |
| Actuator | port 8080 | port 8080 | port 8081 (interne) |

- **`application.yml`** ne contient ni secret ni adresse de développement : les secrets s'écrivent `${VAR}` **sans valeur par défaut**. En `prod`, une variable oubliée arrête le démarrage au lieu de se rabattre en silence sur `localhost`.
- **Profil `test`** : `src/test/resources/config/application.yml` contient seulement `spring.profiles.active: test`. Il n'est que dans le classpath des tests, donc le profil s'applique à Maven, à la CI et à l'IDE, sans `@ActiveProfiles` à répéter. Les valeurs sont dans `src/test/resources/application-test.yml`, hors du JAR.
- **Pas de `spring.profiles.default`** : cette valeur serait embarquée dans l'artefact, et un serveur sans `SPRING_PROFILES_ACTIVE` tournerait en `dev` (avec `.env` et Docker Compose). Le profil `dev` est donné par le plugin Maven, qui ne touche que `spring-boot:run`.

## Logs

| Profil | Sortie |
|---|---|
| `dev`, `test` | texte lisible dans la console |
| `prod` | JSON au format **ECS** dans la console et dans `logs/affiliatelink.log` (rotation : 10 Mo par fichier, 30 jours, 1 Go au total), et envoi vers Loki en OTLP |

Le format JSON est activé par configuration (`logging.structured.format`), sans XML. Exemple de ligne en production :

```json
{"@timestamp":"2026-12-22T16:52:08.884Z","log":{"level":"INFO","logger":"com.affiliateLink.profile.internal.security.InitialAdminRunner"},"service":{"name":"affiliatelink","version":"0.0.1-SNAPSHOT","environment":"prod"},"message":"Admin initial déjà présent : rien à faire","event":"admin_initial.present","ecs":{"version":"8.11"}}
```

### Écrire un log

Un logger par classe, et l'API fluente de SLF4J : un message lisible, plus des **champs** qui deviennent des clés JSON filtrables.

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

- **`event`** est la clé stable pour chercher : `{service_name="affiliatelink"} | event = "postback.refuse"` dans Loki.
- Le message garde ses valeurs (`{}`) pour rester lisible en `dev`, où la console texte n'affiche pas les champs.
- `resultat` et `raison` prennent **les mêmes valeurs que les tags des métriques** : un log et une courbe parlent la même langue.

| Niveau | Usage |
|---|---|
| `INFO` | Événement métier normal (connexion, clic, commission validée, campagne mise en pause) |
| `WARN` | Refus ou situation suspecte (postback refusé, limite de débit, refresh token réutilisé) |
| `ERROR` | Erreur inattendue (500), avec la stack trace |
| `DEBUG` | Détail technique, en `dev` seulement |

### Événements journalisés

| Module | `event` |
|---|---|
| profile | `login.reussi`, `login.refuse`, `auth.refusee`, `session.renouvelee`, `logout`, `logout.partout`, `refresh_token.reutilise`, `profil.suspendu`, `profil.statut_change`, `advertiser.cree`, `publisher.cree`, `admin_initial.cree` |
| offer | `offre.creee`, `offre.modifiee`, `campagne.creee`, `campagne.statut_change`, `campagne.pause` (`cause` : `budget_epuise`, `advertiser_suspendu`, `remplacement`), `notification.envoyee` |
| affiliate | `participation.creee`, `clic.enregistre` (`DEBUG`), `clic.sans_commission`, `postback.accepte`, `postback.doublon`, `postback.refuse` (+ `raison`), `postback.limite`, `commission.reservee`, `commission.validee`, `commission.refusee`, `budget.epuise` |
| common | `requete.conflit`, `erreur.inattendue` |

### Données jamais journalisées (loi 09-08)

Ni adresse IP (même hachée), ni email, ni mot de passe, ni token, ni `orderId`, ni code d'affiliation, ni `clickId`. Seuls des identifiants techniques sont écrits (`profileId`, `campaignId`, `conversionId`…). `NoPersonalDataInLogsIT` parcourt un scénario complet et vérifie qu'aucune de ces valeurs n'apparaît dans la sortie.

## Actuator

| Endpoint | Accès | Rôle |
|---|---|---|
| `/actuator/health` | public (statut seul) | `UP` / `DOWN` ; détails (base, disque) pour un ADMIN |
| `/actuator/health/liveness` | public | Le processus est-il vivant ? Si `DOWN`, l'orchestrateur le redémarre |
| `/actuator/health/readiness` | public | Peut-il recevoir du trafic ? Inclut la base ; si `OUT_OF_SERVICE`, le trafic est retenu |
| `/actuator/info` | ADMIN | nom, description, version et date de build, contact, développeur |
| `/actuator/metrics` | ADMIN | métriques, dont les métriques métier |

Seuls `health`, `info` et `metrics` sont exposés en HTTP ; tout autre chemin sous `/actuator` répond `401` sans token et `404` pour un ADMIN.

- **Liveness sans la base** : redémarrer l'application ne répare pas PostgreSQL ; inclure la base ferait boucler les redémarrages.
- **Readiness avec la base** : sans base, l'application ne peut pas répondre, le trafic doit attendre.
- **Version** : le goal `build-info` du `spring-boot-maven-plugin` écrit `META-INF/build-info.properties` au build ; la version vient donc du `pom.xml`.
- **En `prod`**, l'Actuator écoute sur le port **8081** (`management.server.port`), jamais exposé sur Internet.

```bash
curl -i http://localhost:8081/actuator/health/readiness        # prod, depuis le serveur
curl -i http://localhost:8080/actuator/info                    # dev : 401
curl -i -H "Authorization: Bearer $ADMIN_TOKEN" http://localhost:8080/actuator/info
```

## Métriques métier

Six métriques **Micrometer**, définies dans `AffiliateMetrics` (module affiliate) et `OfferMetrics` (module offer). Les services appellent une méthode (`metrics.clic(facturable)`) sans connaître les noms ni les tags.

| Métrique | Type | Tags (valeurs fixes) | Enregistrée dans |
|---|---|---|---|
| `affiliate.clics` | Counter | `facturable` : `true`, `false` | `ClickServiceImpl` |
| `affiliate.postbacks` | Timer | `resultat` : `accepte`, `doublon`, `refuse` ; `raison` : `CLIC_INCONNU`, `AUTRE_MARQUE`, `FENETRE_DEPASSEE`, `TYPE_INCOMPATIBLE`, `BUDGET_EPUISE`, `AUCUNE` | `PostbackServiceImpl`, à chaque sortie (y compris les refus) |
| `affiliate.postbacks.limites` | Counter | — | `PostbackRateLimiter`, à chaque `429` |
| `affiliate.commissions` | Counter | `modele` : `CPC`, `CPL`, `CPA` | `CommissionRecorder` |
| `affiliate.commissions.decisions` | Counter | `decision` : `validee`, `refusee` | `CommissionReviewServiceImpl` |
| `affiliate.campagnes.pauses` | Counter | `cause` : `budget_epuise`, `advertiser_suspendu` | `CampaignLifecycle`, seul point de mise en pause |

- **Cardinalité** : chaque combinaison de tags est une série en mémoire. Les tags ne prennent donc que des valeurs d'enum, **jamais un identifiant** (un tag `orderId` créerait une série par commande).
- **`modele`** : `CPA_FIXED` et `CPA_PERCENT` sont regroupés en `CPA`.
- **`campagnes.pauses`** : seules les pauses automatiques sont comptées ; une pause manuelle ou un remplacement ne l'est pas.

Consulter une métrique : `GET /actuator/metrics/affiliate.clics` (ADMIN). Dans Prometheus, les noms deviennent `affiliate_clics_total`, `affiliate_postbacks_seconds_count`, `affiliate_postbacks_seconds_bucket`… (`management.otlp.metrics.export.base-time-unit: seconds`, la convention Prometheus).

## Observabilité (OpenTelemetry)

```
Application ──OTLP HTTP :4318──► grafana/otel-lgtm
  ├─ métriques (Micrometer)               ├─ Prometheus  (métriques)
  ├─ traces (Micrometer Tracing → OTel)   ├─ Tempo       (traces)
  └─ logs (appender Logback OTel)         ├─ Loki        (logs)
                                          └─ Grafana :3000
```

- **`spring-boot-starter-opentelemetry`** apporte le SDK OpenTelemetry, Micrometer Tracing et les exporteurs OTLP. `service.name` vient de `spring.application.name` ; `deployment.environment` du profil.
- **Appender Logback** (`opentelemetry-logback-appender-1.0`, version `2.28.0-alpha`, alignée sur le SDK 1.62.0 fourni par Spring Boot) : installé par code dans `OpenTelemetryLogbackInstaller`, sans `logback-spring.xml`. Les champs `addKeyValue` deviennent des attributs dans Loki, et chaque log porte l'identifiant de sa trace.
- **Corrélation** : Micrometer Tracing place le `traceId` et le `spanId` de la requête dans chaque log. On passe d'une trace à ses logs, et inversement.
- **Pas de donnée personnelle dans les traces** : `ObservabilityConfig` retire l'attribut `http.url` des requêtes serveur (il contiendrait le code d'affiliation de `/api/r/{code}`). Le template `uri` reste.
- **Par profil** : en `dev`, Spring Boot détecte l'image `grafana/otel-lgtm` de `docker-compose.yml` et y envoie tout sans configuration. En `prod`, les endpoints viennent des variables `OTEL_*`. En `test`, l'export est désactivé.

### Grafana

- **dev** : `http://localhost:3000`.
- **prod** : Grafana écoute sur `127.0.0.1` du serveur. Y accéder par un tunnel SSH, puis ouvrir `http://localhost:3000` :

  ```powershell
  ssh -L 3000:localhost:3000 <utilisateur>@<serveur>
  ```

Dans **Explore** :

| Source | Requête | Résultat |
|---|---|---|
| Prometheus | `{__name__=~"affiliate_.*", service_name="affiliatelink"}` | toutes les métriques métier |
| Loki | `{service_name="affiliatelink"} \| event = "postback.refuse"` | les refus de postback |
| Tempo | Search → service `affiliatelink` | les traces ; **Logs for this span** ouvre les logs de la requête |

### Tableau de bord

Le tableau de bord est versionné dans `docs/grafana/affiliatelink-dashboard.json` (Dashboards → New → **Import**).

| Panneau | Requête PromQL |
|---|---|
| Clics par minute | `sum by (facturable) (increase(affiliate_clics_total{service_name="affiliatelink"}[1m]))` |
| Postbacks par résultat | `sum by (resultat) (increase(affiliate_postbacks_seconds_count{service_name="affiliatelink"}[5m]))` |
| Refus par raison | `sum by (raison) (increase(affiliate_postbacks_seconds_count{service_name="affiliatelink", resultat="refuse"}[$__range]))` |
| Latence p95 d'un postback | `histogram_quantile(0.95, sum by (le) (rate(affiliate_postbacks_seconds_bucket{service_name="affiliatelink"}[5m])))` |
| Postbacks limités (429) | `sum(increase(affiliate_postbacks_limites_total{service_name="affiliatelink"}[$__range]))` |
| Commissions par modèle | `sum by (modele) (increase(affiliate_commissions_total{service_name="affiliatelink"}[$__range]))` |
| Décisions | `sum by (decision) (increase(affiliate_commissions_decisions_total{service_name="affiliatelink"}[$__range]))` |
| Pauses automatiques | `sum by (cause) (increase(affiliate_campagnes_pauses_total{service_name="affiliatelink"}[$__range]))` |
| Logs des refus (Loki) | `{service_name="affiliatelink"} \| event = "postback.refuse"` |

`increase(...)` mesure ce qui a été ajouté sur la période : un compteur est cumulatif et repart de zéro à chaque redémarrage.

### Suivre un postback de bout en bout

1. Envoyer un clic, puis un postback accepté, le même postback à nouveau, et un postback sur un clic trop ancien.
2. Attendre l'export (10 s en `dev`, 1 min en `prod`) : les courbes du tableau de bord bougent.
3. Tempo : ouvrir la trace de `POST /api/postbacks` et ses spans.
4. **Logs for this span** : Loki affiche `postback.refuse` avec `raison=FENETRE_DEPASSEE`, pour cette requête seulement.

## Déploiement

Le serveur de formation héberge plusieurs applications. Chacune a son sous-domaine et son port.

```
Internet ──HTTPS 443──► Caddy (partagé, géré par root : TLS automatique)
                          │ reverse_proxy
                          ▼
                 127.0.0.1:8103  API Spring Boot        ◄── service systemd utilisateur
                 127.0.0.1:8081  Actuator                    java -Xmx384m -jar app.war
          ┌───────────────┬──────────────────┐
          ▼               ▼                  ▼
  PostgreSQL 17     OTLP :4318          Grafana :3000
  127.0.0.1:5403    (grafana/otel-lgtm, Docker, 127.0.0.1)
  (Docker)
```

Tout écoute sur `127.0.0.1` : Caddy est la seule entrée depuis Internet.

### Fichiers (`deploy/`)

| Fichier | Rôle |
|---|---|
| `deploy/affiliatelink.service` | Service systemd utilisateur : redémarrage automatique (`Restart=always`), lancement au démarrage du serveur |
| `deploy/caddy/Caddyfile` | Bloc du Caddyfile partagé : TLS automatique et routage du sous-domaine vers `127.0.0.1:8103` |

Caddy ajoute les en-têtes `X-Forwarded-For` et `X-Forwarded-Proto` ; avec `SERVER_FORWARD_HEADERS_STRATEGY`, Spring connaît l'IP réelle du visiteur (pour le clic facturable) et sait que la requête était en HTTPS.

### Installation

```bash
mkdir -p ~/affiliatelink ~/.config/systemd/user/affiliatelink.service.d
cp deploy/affiliatelink.service ~/.config/systemd/user/
nano ~/affiliatelink/.env && chmod 600 ~/affiliatelink/.env       # secrets, jamais dans Git
sudo loginctl enable-linger "$USER"     # le service survit à la déconnexion SSH
systemctl --user daemon-reload
systemctl --user enable --now affiliatelink
```

Les endpoints OTLP sont dans un drop-in, `~/.config/systemd/user/affiliatelink.service.d/otel.conf` :

```ini
[Service]
Environment=OTEL_TRACES_ENDPOINT=http://localhost:4318/v1/traces
Environment=OTEL_LOGS_ENDPOINT=http://localhost:4318/v1/logs
Environment=OTEL_METRICS_ENDPOINT=http://localhost:4318/v1/metrics
```

`grafana/otel-lgtm`, lié à `127.0.0.1` uniquement (sinon Grafana serait public, et sans mot de passe) :

```bash
docker run -d --name lgtm --restart unless-stopped \
  -p 127.0.0.1:3000:3000 -p 127.0.0.1:4318:4318 \
  grafana/otel-lgtm:0.44.0
```

### Redéployer

Sur le poste de développement (PowerShell) :

```powershell
./mvnw clean verify                     # tests puis WAR
scp ".\target\affiliateLink-0.0.1-SNAPSHOT.war" <utilisateur>@<serveur>:~/affiliatelink/app.war.new
```

Sur le serveur :

```bash
cd ~/affiliatelink
cp app.war app.war.bak                  # version précédente, pour revenir en arrière
mv app.war.new app.war                  # remplacement en une opération
systemctl --user restart affiliatelink
curl -i http://localhost:8081/actuator/health/readiness     # 200 {"status":"UP"} après le démarrage
```

Le WAR est copié sous un nom temporaire : si systemd redémarre l'application pendant la copie, il lit encore l'ancien fichier, complet.

**Revenir en arrière** : `mv app.war.bak app.war && systemctl --user restart affiliatelink`.

## API

### Module offer

| Méthode | Endpoint | Description | Réponses |
|---|---|---|---|
| `POST` | `/api/offres` | Créer une offre | `201` / `400` / `404` / `409` |
| `GET` | `/api/offres` | Rechercher des offres (paginé, trié) | `200` / `400` |
| `GET` | `/api/offres/{id}` | Consulter une offre avec ses campagnes | `200` / `404` |
| `PUT` | `/api/offres/{id}` | Modifier une offre | `200` / `400` / `404` / `409` |
| `POST` | `/api/offres/{id}/campaigns` | Créer une campagne (en `DRAFT`) | `201` / `400` / `404` / `409` |
| `GET` | `/api/campaigns?status=` | Lister les campagnes (filtre optionnel) | `200` / `400` |
| `PATCH` | `/api/campaigns/{id}/status` | Changer le statut d'une campagne | `204` / `400` / `404` / `409` |
| POST | `/api/advertisers`, `/api/publishers` | Public | profil + `password` | 201, profil PENDING |
| POST | `/api/auth/login` | Public | `{email, password}` | 200 `{accessToken, refreshToken, tokenType, expiresIn}` |
| POST | `/api/auth/refresh` | Public | `{refreshToken}` | 200 nouvelle paire (l'ancien refresh token est révoqué) |
| POST | `/api/auth/logout` | Authentifié | `{refreshToken}` | 204, ce refresh token est révoqué |
| POST | `/api/auth/logout-all` | Authentifié | — | 204, tous les refresh tokens du profil sont révoqués |
### Module profile

| Méthode | Endpoint | Réponses |
|---|---|---|
| `POST` | `/api/publishers` | `201` / `400` / `409` |
| `GET` | `/api/publishers` | `200` |
| `GET` | `/api/publishers/{id}` | `200` / `404` |
| `POST` | `/api/advertisers` | `201` / `400` / `409` |
| `GET` | `/api/advertisers` | `200` |
| `GET` | `/api/advertisers/{id}` | `200` / `404` |
| `PATCH` | `/api/admin/profiles/{id}/status` | `204` / `400` / `404` / `409` |

### Exemple — créer une offre

```http
POST /api/offres
Content-Type: application/json

{
  "advertiserId": 1,
  "title": "Pro VPN",
  "description": "VPN rapide et sécurisé",
  "landingUrl": "https://vpn.example.com",
  "niche": "TECH",
  "tags": ["VPN", "Security", " vpn "]
}
```

Réponse `201 Created` — les tags sont normalisés et dédupliqués :

```json
{
  "id": 1,
  "advertiserId": 1,
  "title": "Pro VPN",
  "description": "VPN rapide et sécurisé",
  "landingUrl": "https://vpn.example.com",
  "niche": "TECH",
  "createdAt": "2026-11-10T10:15:00Z",
  "tags": ["vpn", "security"],
  "campaigns": []
}
```

### Exemple — créer puis activer une campagne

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

La campagne est créée avec le statut `DRAFT`. Pour l'activer :

```http
PATCH /api/campaigns/1/status
Content-Type: application/json

{ "status": "ACTIVE" }
```

Si une autre campagne était déjà `ACTIVE` sur la même offre, elle passe automatiquement en `PAUSED`.

### Recherche d'offres

`GET /api/offres?niche=&advertiserId=&tag=&keyword=&page=&size=&sort=`

| Paramètre | Description |
|---|---|
| `niche` | Valeur de l'enum `Niche` |
| `advertiserId` | Offres d'un advertiser |
| `tag` | Offres portant ce tag (insensible à la casse) |
| `keyword` | Mot-clé contenu dans le titre (insensible à la casse) |
| `page` | Numéro de page, **à partir de 0** |
| `size` | Taille de page |
| `sort` | `champ,asc` ou `champ,desc` |

- Tous les critères sont **optionnels** et **combinables** ; sans critère, toutes les offres sont renvoyées.
- Champs triables : `id`, `title`, `niche`, `createdAt`, `advertiserId`. Tout autre champ → `400`.
- Sans `sort`, le tri par défaut est `createdAt` décroissant (les plus récentes d'abord), pour un ordre stable entre les pages.

```json
{
  "content": [ { "id": 3, "title": "Pro VPN", "niche": "TECH", "tags": ["vpn"] } ],
  "page": 0,
  "size": 10,
  "totalElements": 95,
  "totalPages": 10
}
```

La recherche est construite dynamiquement avec des **`Specification`** JPA (`OfferSpecifications`) : chaque critère fourni ajoute une condition, les critères absents sont ignorés.

### Codes d'erreur

Toutes les erreurs sont centralisées dans un unique `@RestControllerAdvice` (`GlobalExceptionHandler`, module `common`).

| Code | Cas |
|---|---|
| `400` | Validation Bean Validation, JSON illisible ou valeur d'enum inconnue, paramètre invalide (`?niche=XYZ`), champ de tri non autorisé |
| `404` | Offre, campagne, profil ou advertiser inexistant |
| `409` | Advertiser non actif, email déjà utilisé, transition de statut interdite, conflit d'intégrité |
| `500` | Erreur inattendue : détail dans les logs uniquement, message générique côté client |

Format des erreurs : **`ProblemDetail`** (RFC 9457), avec `Content-Type: application/problem+json`.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Advertiser is not active",
  "instance": "/api/offres"
}
```

Pour une erreur de validation, `detail` liste les champs fautifs (`email: must be a well-formed email address; ...`). Pour une erreur `500`, le client reçoit seulement `Internal server error`.

## Transactions

- `@Transactional(readOnly = true)` sur **chaque service** (lectures optimisées), `@Transactional` sur chaque méthode qui écrit.
- **Activation d'une campagne atomique** : mise en pause de l'ancienne campagne active (`saveAndFlush`, pour que l'écriture précède l'activation et respecte l'index unique), puis activation de la nouvelle. Si une étape échoue (ex. date de fin dépassée), tout est annulé : l'ancienne campagne reste active.
- La **suspension d'un compte** et l'**enregistrement de l'événement** dans `event_publication` se font dans la même transaction.
- Les listeners de `ProfileSuspended` s'exécutent **après le commit**, chacun dans **sa propre transaction**.
- Les exceptions métier héritent de `RuntimeException`, condition pour que Spring annule la transaction.

Les règles de journalisation sont décrites dans [Logs](#logs).

## Dépannage

**`PostgreSQL Database directory appears to contain a database; Skipping initialization`**
Un volume Docker existant contient des données d'une tentative précédente. Supprimer le volume (`docker volume rm affiliatelink_affiliatelink-data`) pour repartir d'un état propre.

**`Unsupported Database: PostgreSQL X.X`**
Vérifier la présence de la dépendance `flyway-database-postgresql` dans `pom.xml`, en plus de `spring-boot-starter-flyway`.

**PostgreSQL 18 et le volume de données**
Depuis l'image `postgres:18`, monter le volume sur `/var/lib/postgresql` (et non `/var/lib/postgresql/data`) — l'image gère elle-même le sous-dossier versionné.

**`Migration checksum mismatch for migration version N`**
Une migration déjà appliquée a été modifiée (typiquement : un fichier créé vide pendant que l'application tournait, puis rempli). Ne jamais modifier une migration appliquée : créer une nouvelle version. En développement, si la migration avait été appliquée *vide*, supprimer sa ligne de `flyway_schema_history` pour que Flyway la rejoue.

**`Unresolved compilation problem` / `TestMapper cannot be resolved`**
Une classe `*MapperImpl` générée par MapStruct est restée dans `target/classes` alors que l'interface a été supprimée. Lancer `./mvnw clean compile` (et, dans VS Code, `Java: Clean Java Language Server Workspace`).

**`Unresolved compilation problems` pendant `./mvnw verify`, alors que le code compile**
Ce message vient du compilateur de VS Code (Eclipse JDT), jamais de `javac` : VS Code a recompilé dans `target/` en même temps que Maven. Relancer la commande ; si l'erreur revient, désactiver `Java: Build Automatically` (ou fermer VS Code) pendant le build.

**`./mvnw test -Dtest=ModularityTest` échoue (`depends on non-exposed type`)**
Un module utilise une classe de l'`internal` d'un autre. Un listener doit vivre dans le module qui **réagit** à l'événement (ici `offer`), et n'importer que la racine de l'autre module.

**`Query validation failed for '...'` au démarrage**
Spring Data valide chaque `@Query` au démarrage : une requête JPQL invalide empêche tout le contexte de se charger, et fait échouer tous les tests qui démarrent Spring. Vérifier la forme `SELECT c FROM Campaign c WHERE ...`, le nom exact de l'entité et des champs, et les paramètres nommés écrits sans espace (`:status`).

**Tests : `Connection to 127.0.0.1:5433 refused`**
Un test qui démarre Spring utilise la base de `application.yml` au lieu de Testcontainers. Lui ajouter `@Import(PostgresTestConfiguration.class)`, ou le faire hériter de `AbstractIntegrationTest`.

**Tests : `Could not find a valid Docker environment`**
Testcontainers a besoin de Docker : démarrer Docker Desktop avant `./mvnw verify`.

**`'build.plugins.plugin.version' ... must be a valid version but is '${jacoco.version}'`**
La propriété `jacoco.version` manque dans les `<properties>` du `pom.xml`.

**PowerShell : `-Dsonar : Le terme «-Dsonar» n'est pas reconnu`**
La commande proposée par SonarQube est écrite pour bash : le `\` de fin de ligne n'existe pas en PowerShell. Passer le token par la variable `SONAR_TOKEN` et lancer une seule ligne (voir [Analyse SonarQube](#analyse-sonarqube-locale)).

**Prod : `Could not resolve placeholder 'OTEL_TRACES_ENDPOINT'` (ou `OTEL_LOGS_ENDPOINT`, `OTEL_METRICS_ENDPOINT`)**
Une variable obligatoire manque au service. Vérifier `systemctl --user show affiliatelink -p Environment` (drop-in `otel.conf`), puis `daemon-reload` et `restart`.

**Prod : `Driver org.postgresql.Driver claims to not accept jdbcUrl, ${DB_URL}`**
`DB_URL` manque dans le `.env` du serveur. Les propriétés liées par `@ConfigurationProperties` gardent le texte `${DB_URL}` au lieu d'échouer tout de suite : l'erreur apparaît plus loin, au premier accès à la base. Même cause pour `password authentication failed for user "${DB_USERNAME}"`. Lister les noms présents sans afficher les valeurs : `cut -d= -f1 ~/affiliatelink/.env`.

**`Failed to export logs` / `Failed to publish metrics … Connection refused` vers `localhost:4318`**
`grafana/otel-lgtm` n'est pas démarré : `docker ps --filter name=lgtm`. L'application continue de fonctionner et l'export reprend dès que le conteneur répond.

**`Failed to publish metrics … HTTP/1.1 header parser received no bytes` (de temps en temps)**
Le client HTTP réutilise une connexion que le collecteur vient de fermer pour inactivité. L'envoi suivant passe par une nouvelle connexion et, les compteurs étant cumulatifs, aucune valeur n'est perdue.

**Grafana : « No data »**
Attendre un export (10 s en `dev`, 1 min en `prod`) après des requêtes. Vérifier les noms avec `{__name__=~"affiliate_.*"}` : les durées sont en secondes (`affiliate_postbacks_seconds_count`).

**Postman : `401` sur une route publique, avec `"instance": "/api/api/..."`**
`baseurl` se termine déjà par `/api` : écrire `{{baseurl}}/advertisers`, pas `{{baseurl}}/api/advertisers`. Une route inconnue répond `401` (et non `404`) sans token, car la sécurité passe avant le routage.

**Windows : `curl -i` demande un paramètre `Uri`**
Dans Windows PowerShell, `curl` est un alias d'`Invoke-WebRequest` : utiliser `curl.exe`.

## Tests

Le brief 4 ajoute un **filet de sécurité** : des tests automatisés qui vérifient les règles métier à chaque build, à tous les niveaux de l'application.

### Lancer les tests

```bash
./mvnw test       # tests unitaires (*Test) : quelques secondes, sans Docker
```

```bash
./mvnw verify     # unitaires + intégration (*IT) + rapport JaCoCo + seuil de couverture
```

`./mvnw clean verify` passe sur un poste qui dispose **uniquement de Java 17 et de Docker** :

- pas de Maven à installer : le wrapper `mvnw` le télécharge ;
- pas de PostgreSQL local : **Testcontainers** démarre un PostgreSQL 18 jetable (`PostgresTestConfiguration`, `@ServiceConnection`) ;
- `docker-compose.yml` n'a pas besoin d'être démarré.

### Convention de nommage

| Suffixe | Exécuté par | Phase Maven | Contenu |
|---|---|---|---|
| `*Test` | Surefire | `test` | Tests sans Spring ni base de données |
| `*IT` | Failsafe | `integration-test` | Tests qui démarrent Spring et/ou PostgreSQL |

Classes d'appui partagées (sans test propre) : `AbstractIntegrationTest` (base des tests d'intégration complets), `OfferModuleSupportTest` (base des tests du module offer), `PostgresTestConfiguration` (conteneur PostgreSQL) et `ProblemDetailMatchers` (assertions sur le contenu des erreurs).

### Pyramide des tests

| Niveau | Outils | Classes | Tests |
|---|---|---|---|
| Unitaire | JUnit, Mockito, AssertJ | 14 | 58 |
| Repository et migrations | `@DataJpaTest`, Testcontainers | 6 | 62 |
| Contrôleur | `@WebMvcTest`, `@MockitoBean` | 5 | 60 |
| Mapper | `@SpringJUnitConfig` | 1 | 3 |
| Module | `@ApplicationModuleTest`, Testcontainers | 3 | 14 |
| Intégration complète | `@SpringBootTest`, MockMvc, Testcontainers | 4 | 42 |
| **Total** | | **33** | **239** |

### Détail par niveau

**Unitaire (`*Test`)** : sans Spring ni base, dépendances mockées avec Mockito.

| Classe | Ce qui est vérifié |
|---|---|
| `CampaignTransitionTest` | Toutes les transitions de statut d'une campagne, autorisées et interdites (`@ParameterizedTest`) |
| `CampaignEndDateTest` | Une campagne dont la date de fin est dépassée ne peut pas être activée |
| `CampaignCreateRequestTest` | Règles de rémunération (montant > 0, pourcentage ≤ 100) et `endDate` après `startDate` |
| `TagTest` | Normalisation des tags (minuscules, sans espaces) |
| `AdvertiserServiceImplTest` | Profil créé en `PENDING`, email déjà utilisé refusé sans aucun `save`, profil inexistant |
| `CampaignServiceTest` | Création de campagne (advertiser actif ou non, offre inexistante) et activation exclusive |
| `OfferServiceTest` | Modification d'une offre, offre inexistante, advertiser non actif |
| `ProfileApiImplTest`, `OfferApiImplTest` | API publiques des modules |
| `ProfileSuspendedListenerTest`, `PublisherNotificationListenerTest` | Listeners de `ProfileSuspended` |
| `LogNotificationSenderTest` | Envoi (journalisé) des notifications |
| `GlobalExceptionHandlerTest` | Traduction des exceptions en `ProblemDetail` |
| `ModularityTest` | `ApplicationModules.of(...).verify()` : aucun accès à un `internal`, aucune dépendance circulaire |

**Repository et migrations (`*IT`)** : `@DataJpaTest` sur un vrai PostgreSQL 18.

| Classe | Ce qui est vérifié |
|---|---|
| `OfferSpecificationsIT` | Recherche d'offres : chaque critère seul, une combinaison, aucun critère |
| `OfferPaginationIT` | Pagination et tri des offres |
| `CampaignRepositoryIT` | Requêtes sur les campagnes |
| `TagRepositoryIT` | Tags uniques et partagés entre les offres |
| `ProfileRepositoriesIT` | Requêtes sur les profils |
| `MigrationsIT` | Migrations Flyway : schéma et contraintes de la base |

**Contrôleur (`*IT`)** : `@WebMvcTest`, un test par contrôleur, services remplacés par `@MockitoBean`.

`AdvertiserControllerIT`, `PublisherControllerIT`, `AdminProfileControllerIT`, `OfferControllerIT` et `CampaignControllerIT` vérifient les codes `201`, `400`, `404` et `409`, avec le contenu du `ProblemDetail` pour chaque erreur.

**Module (`*IT`)** : `@ApplicationModuleTest`, un module démarré seul.

| Classe | Ce qui est vérifié |
|---|---|
| `ProfileModuleIT` | La suspension publie `ProfileSuspended` ; l'activation n'en publie aucun |
| `OfferModuleIT` | Écoute de `ProfileSuspended` dans le module offer, `ProfileApi` étant remplacée par un mock |
| `OfferEventRegistryIT` | Registre d'événements : un listener en échec laisse l'événement non complété |

**Intégration complète (`*IT`)** : `@SpringBootTest`, parcours de bout en bout, sans mock.

| Classe | Parcours |
|---|---|
| `AdvertiserRegistrationIT` | Inscription d'un advertiser puis consultation de son profil ; double inscription avec le même email (`409`, rien n'est créé) |
| `CampaignJourneyIT` | Création d'une offre et de deux campagnes, activations successives : la première passe en `PAUSED` |
| `OfferSearchIT` | Recherche paginée et triée, critères seuls et combinés |
| `AdvertiserSuspensionIT` | Suspension d'un advertiser : ses campagnes actives passent en `PAUSED`, les autres ne bougent pas |

### Tests de la mise en production

| Classe | Ce qui est vérifié |
|---|---|
| `AffiliatePropertiesTest` | Durées lues dans leur format humain (`10m`, `30d`) ; une fenêtre absente ou trop courte empêche le démarrage ; le secret n'apparaît pas dans `toString()` |
| `PostbackPropertiesTest` | Limite de débit lue depuis la propriété et depuis la variable d'environnement ; limite absente ou absurde refusée |
| `LoggingProfilesTest` | Niveaux de logs par profil : `prod` sans `DEBUG` et sécurité silencieuse, `dev` détaillé, défaut sûr sans profil |
| `NoPersonalDataInLogsIT` | Un parcours complet ne laisse aucune donnée personnelle dans les logs |
| `ModularityTest` | Les métriques et l'observabilité respectent les frontières des modules |

### Règles suivies

- **Given / When / Then** dans chaque test, et un nom de méthode qui décrit le comportement attendu (ex. `registeringTwiceWithTheSameEmailIsRefusedAndCreatesNothing`).
- **Tests indépendants** : la base est vidée avant chaque test d'intégration complet (`TRUNCATE ... RESTART IDENTITY CASCADE` dans `AbstractIntegrationTest`), et les emails sont générés (`UUID`) quand l'unicité compte.
- **Listeners asynchrones** : les tests attendent l'effet avec **Awaitility**, sans `Thread.sleep`, et sans `@Transactional` sur le test (sinon le listener, qui s'exécute après le commit, ne serait jamais appelé).

## Qualité du code

### Couverture — JaCoCo

`./mvnw verify` génère le rapport dans `target/site/jacoco/index.html` (ainsi que `jacoco.xml`, lu par SonarQube). Le plugin JaCoCo :

- instrumente **les deux** familles de tests (`prepare-agent` alimente Surefire et Failsafe) ;
- **fait échouer le build** si moins de **60 % des lignes** sont couvertes (règle `check`, compteur `LINE`) ;
- exclut la classe principale, la configuration, les DTO et le code généré par MapStruct (le projet n'utilise pas Lombok).

| Exclusion JaCoCo (`.class`) | Exclusion SonarQube (`.java`) |
|---|---|
| `**/AffiliateLinkApplication.class` | `**/AffiliateLinkApplication.java` |
| `**/*Config*.class` | `**/*Config*.java` |
| `**/dto/**` | `**/dto/**` |
| `**/*MapperImpl.class` | `**/*MapperImpl.java` |

**Résultat : 93,2 % des lignes couvertes** (seuil exigé : 60 %).

### Analyse SonarQube (locale)

1. Démarrer SonarQube (avec Docker Desktop lancé), puis attendre `SonarQube is operational` dans les logs du conteneur :

   ```bash
   docker compose -f docker-compose.sonar.yml up -d
   ```

2. Ouvrir `http://localhost:9000` (première connexion : `admin` / `admin`, puis changer le mot de passe).
3. Créer un projet local avec la clé **`affiliatelink`** (celle du `pom.xml`), puis générer un **token**.
4. Lancer l'analyse. Les paramètres `sonar.*` sont déjà dans le `pom.xml` : seul le token est à fournir.

   ```bash
   export SONAR_TOKEN=<votre_token>
   ./mvnw clean verify sonar:sonar
   ```

   En PowerShell :

   ```powershell
   $env:SONAR_TOKEN="<votre_token>"
   .\mvnw.cmd clean verify sonar:sonar
   ```

5. Arrêter SonarQube, sans `-v` pour conserver les analyses :

   ```bash
   docker compose -f docker-compose.sonar.yml down
   ```

> Le token est un secret : il ne doit apparaître ni dans le `pom.xml`, ni dans un fichier versionné.

**Résultat de la dernière analyse**

| Indicateur | Valeur |
|---|---|
| Quality Gate | ✅ **Passed** (toutes les conditions respectées) |
| Issues (code global) | 2 |
| Duplications | 0,0 % |
| Couverture | 91,8 % |

![Tableau de bord SonarQube du projet AffiliateLink](docs/images/sonarqube-overview.png)

La couverture affichée par SonarQube (91,8 %) diffère un peu de celle de JaCoCo (93,2 %) : SonarQube combine la couverture des **lignes** et celle des **conditions** (les deux branches d'un `if`), alors que la règle JaCoCo ne compte que les lignes.

## Décisions de conception

- **Pas de clé étrangère entre modules.** `offer_offers.advertiser_id` est un simple identifiant : les modules restent indépendants, y compris au niveau de la base. Contrepartie : l'intégrité est garantie par le service (via `ProfileApi`) et non par la base.
- **API publique = interface + record.** Les autres modules ne voient jamais d'entité ni d'enum interne (`AdvertiserInfo`, `CampaignInfo`) : les entités peuvent évoluer sans casser les consommateurs.
- **Événement pour réagir, appel direct pour interroger.** `profile` ne connaît pas `offer` : il annonce un fait (`ProfileSuspended`).
- **Deux listeners distincts** pour la même suspension : une panne d'envoi de notification ne bloque pas la mise en pause des campagnes.
- **Garde-fou en base** pour « une seule campagne active par offre » (index unique partiel), en plus de la logique applicative.
- **Interfaces de service et `NotificationSender`** : principe ouvert/fermé. Un envoi d'email réel pourra remplacer `LogNotificationSender` sans modifier le listener.
- **`Specification` plutôt que Querydsl** : fournie par Spring Data JPA, sans génération de code supplémentaire.
- **Liste blanche des champs de tri** : un tri sur un champ inconnu renvoie `400` au lieu d'une erreur serveur.
- **MapStruct** pour toutes les conversions entité ↔ DTO ; les champs qui nécessitent la base (tags, campagnes) sont renseignés dans le service.
- **`@ConfigurationProperties` validés plutôt que `@Value`** : une classe par module décrit sa configuration, et une valeur invalide empêche le démarrage au lieu de casser le premier appel.
- **Profil `test` activé par `config/application.yml`** (classpath des tests) plutôt que `@ActiveProfiles` sur chaque classe : impossible d'oublier une classe.
- **Message de log lisible + champ `event` stable** : la console texte de `dev` n'affiche pas les champs ; `event` sert de clé de recherche en JSON.
- **Appender OpenTelemetry installé par code** : la configuration reste en YAML, sans `logback-spring.xml`.
- **Métriques centralisées** dans `AffiliateMetrics` et `OfferMetrics` : noms et tags au même endroit, valeurs d'enum seulement.
- **Pauses comptées dans `CampaignLifecycle`** : c'est le seul point qui fait sortir une campagne de l'état `ACTIVE`.

## Sécurité

> **En bref.** L'API est protégée par **Spring Security** et des **tokens JWT**, sans session côté serveur.
> Un utilisateur se connecte avec son email et son mot de passe et reçoit deux tokens : un **access token** (15 min)
> à envoyer avec chaque requête, et un **refresh token** (7 jours, à usage unique) qui permet d'en obtenir un nouveau.
> Les droits sont vérifiés à deux niveaux : **le rôle** (`ADVERTISER`, `PUBLISHER`, `ADMIN`) et **la propriété**
> (un advertiser ne modifie que ses propres offres et campagnes).

### Ce qui a été mis en place

| Besoin | Solution |
|---|---|
| Prouver son identité | Connexion par email et mot de passe ; mots de passe hachés avec **BCrypt** |
| Rester connecté sans session | **JWT** signé en HS256 (bibliothèque jjwt) ; API *stateless* |
| Limiter l'impact d'un token volé | Access token de 15 min ; refresh token à usage unique, stocké haché ; si un ancien refresh token est réutilisé, toute la session est révoquée |
| Limiter les actions selon le rôle | Règles par route (`SecurityConfig`) et par méthode (`@PreAuthorize`) |
| Empêcher d'agir sur les données d'un autre | Contrôle de propriété côté serveur (`OfferSecurity`). Corrige la faille trouvée en recette : une offre pouvait être créée au nom d'une autre marque en changeant `advertiserId` ([OWASP API1:2023 – BOLA](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/)) |
| Des erreurs exploitables par un client | 401 et 403 au format **ProblemDetail** ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)) |
| Protéger les données personnelles | Aucun secret dans le dépôt ; ni mot de passe, ni token, ni email dans les logs (loi 09-08) |

Ce que la sécurité a ajouté au projet :

- **Dépendances** : `spring-boot-starter-security`, `jjwt-api`, `jjwt-impl`, `jjwt-jackson`.
- **Migrations** : `V10` (mot de passe dans `profile_profiles`), `V11` (table `profile_refresh_tokens`), `V12` (table `profile_admins`).
- **Code** : tout est dans `profile/internal/security`. Seuls `CurrentProfile(id, role)` et `Role` sont publics.

### Lancer le projet avec la sécurité

**1. Définir les variables d'environnement.** En profil `dev`, copier `.env.example` en `.env` : Spring le lit au démarrage
(`spring.config.import` dans `application-dev.yml`). Les variables du terminal ou de l'IDE restent prioritaires.
En `prod`, seules les variables d'environnement comptent (voir [Déploiement](#déploiement)).

| Variable | Rôle | Valeur par défaut | Obligatoire |
|---|---|---|---|
| `JWT_SECRET` | Clé de signature des tokens, encodée en Base64, d'au moins 32 octets (256 bits) | — | Oui |
| `DB_PASSWORD` | Mot de passe PostgreSQL (lu aussi par `docker-compose.yml`) | — | Oui |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | Administrateur créé au premier démarrage (mot de passe de 10 caractères minimum) | vides : aucun admin créé | Pour gérer les profils |
| `DB_URL` | URL JDBC de la base | dev : `jdbc:postgresql://127.0.0.1:5433/affiliatelink` | En `prod` |
| `DB_USERNAME` | Utilisateur PostgreSQL | dev : `postgres` | En `prod` |
| `JWT_ACCESS_EXPIRATION` | Durée de vie de l'access token | `15m` | Non |
| `JWT_REFRESH_EXPIRATION` | Durée de vie du refresh token | `7d` | Non |
| `JWT_REFRESH_PURGE_CRON` | Purge des refresh tokens expirés | `0 0 3 * * *` (chaque nuit à 3 h) | Non |

Générer une clé avec OpenSSL (Git Bash, macOS, Linux) :

```bash
openssl rand -base64 32
```

Ou avec PowerShell, sans OpenSSL :

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

**2. Lancer l'application** dans le même terminal.

PowerShell :

```powershell
$env:JWT_SECRET = "<clé générée>"
$env:DB_PASSWORD = "<mot de passe de la base>"
$env:ADMIN_EMAIL = "admin@affiliatelink.local"
$env:ADMIN_PASSWORD = "<au moins 10 caractères>"
.\mvnw.cmd spring-boot:run
```

Bash :

```bash
export JWT_SECRET="<clé générée>" DB_PASSWORD="<mot de passe de la base>"
export ADMIN_EMAIL=admin@affiliatelink.local ADMIN_PASSWORD="<au moins 10 caractères>"
./mvnw spring-boot:run
```

Au démarrage, le message `Admin initial créé (id=…)` confirme la création de l'administrateur.
Si `JWT_SECRET` est absente ou trop courte, l'application refuse de démarrer : c'est voulu.
Aucun secret n'est versionné : `.env` est dans `.gitignore`.

### Premier parcours : de l'inscription à une requête protégée

Les exemples utilisent `curl` (Git Bash, macOS ou Linux). Remplacez les valeurs entre `< >`.

**1. Un advertiser s'inscrit** (route publique). Son profil est créé en `PENDING` : il ne peut pas encore se connecter.

```bash
curl -X POST http://localhost:8080/api/advertisers \
  -H "Content-Type: application/json" \
  -d '{"email":"contact@acme.ma","password":"motdepasse-solide","nomEntreprise":"Acme","secteur":"TECH"}'
```

**2. L'administrateur se connecte** et récupère son access token.

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@affiliatelink.local","password":"<ADMIN_PASSWORD>"}'
```

```json
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...", "refreshToken": "...", "tokenType": "Bearer", "expiresIn": 900 }
```

**3. L'administrateur active le profil** (réponse `204`).

```bash
curl -X PATCH http://localhost:8080/api/admin/profiles/<id de l'advertiser>/status \
  -H "Authorization: Bearer <accessToken de l'admin>" \
  -H "Content-Type: application/json" \
  -d '{"status":"ACTIVE"}'
```

**4. L'advertiser se connecte** (même requête qu'à l'étape 2, avec ses identifiants), puis appelle une route protégée.

```bash
curl http://localhost:8080/api/profiles/me \
  -H "Authorization: Bearer <accessToken de l'advertiser>"
```

```json
{ "id": 2, "email": "contact@acme.ma", "role": "ADVERTISER", "status": "ACTIVE", "createdAt": "..." }
```

**5. Quand l'access token expire** (réponse `401`), le client demande une nouvelle paire de tokens.
L'ancien refresh token ne fonctionne plus après cet appel.

```bash
curl -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refreshToken>"}'
```

### Endpoints d'authentification

| Méthode | Route | Accès | Corps | Réponse |
|---|---|---|---|---|
| POST | `/api/advertisers`, `/api/publishers` | Public | données d'inscription | `201`, profil `PENDING` |
| POST | `/api/auth/login` | Public | `{email, password}` | `200` `{accessToken, refreshToken, tokenType, expiresIn}` |
| POST | `/api/auth/refresh` | Public | `{refreshToken}` | `200` nouvelle paire ; l'ancien refresh token est révoqué |
| POST | `/api/auth/logout` | Authentifié | `{refreshToken}` | `204` : révoque ce refresh token |
| POST | `/api/auth/logout-all` | Authentifié | — | `204` : révoque tous les refresh tokens du profil |

### Durée des tokens

- **Access token : 15 min.** JWT signé qui contient l'id du profil (`sub`), son rôle et ses dates (`iat`, `exp`). Aucune donnée personnelle : le contenu d'un JWT est lisible sans la clé.
- **Refresh token : 7 jours.** Valeur opaque, stockée hachée en base, remplacée à chaque usage (rotation).
- **Réutilisation d'un refresh token déjà utilisé** : tous les tokens du profil sont révoqués.

Pourquoi ces durées : 15 minutes limitent l'usage d'un access token volé, qui ne peut pas être révoqué.
7 jours évitent de redemander le mot de passe à un utilisateur actif. La rotation rend chaque refresh token
à usage unique, ce qui permet de détecter un vol ([RFC 9700 §4.14](https://datatracker.ietf.org/doc/html/rfc9700#section-4.14)).

### Comment une requête est vérifiée : la chaîne de filtres

Chaque requête traverse une suite de filtres avant d'atteindre le contrôleur.
Le `JwtAuthenticationFilter` établit **qui** fait la requête ; l'`AuthorizationFilter` et `@PreAuthorize` décident **si elle en a le droit**.

![Chaîne de filtres Spring Security d'AffiliateLink](docs/chaine-de-filtres.png)

1. Le **`JwtAuthenticationFilter`** lit l'en-tête `Authorization: Bearer <token>`, vérifie la signature et l'expiration, puis place le profil (`CurrentProfile(id, role)`) dans le `SecurityContext`. Il ne répond jamais lui-même : si le token est absent ou invalide, la requête continue en anonyme.
2. L'**`AuthorizationFilter`** applique les règles par route de `SecurityConfig`. En cas de refus, il lève une exception que l'**`ExceptionTranslationFilter`**, placé juste avant lui, transforme en `401` (anonyme) ou en `403` (connecté, mais sans le droit).
3. Dans le contrôleur, **`@PreAuthorize`** vérifie le rôle et la propriété. Un refus devient un `403` via `GlobalExceptionHandler`.

Ordre réel des filtres, tel que Spring Security l'affiche au démarrage :

| # | Filtre | Rôle dans AffiliateLink |
|---|---|---|
| 1 | `DisableEncodeUrlFilter` | N'écrit jamais d'identifiant de session dans les URL |
| 2 | `WebAsyncManagerIntegrationFilter` | Transmet le contexte de sécurité aux traitements asynchrones |
| 3 | `SecurityContextHolderFilter` | Prépare un `SecurityContext` vide pour la requête (rien n'est gardé entre deux requêtes) |
| 4 | `HeaderWriterFilter` | Ajoute les en-têtes de sécurité (`X-Content-Type-Options`, `Cache-Control`…) |
| 5 | `LogoutFilter` | Déconnexion par défaut sur `/logout`, non utilisée : la déconnexion passe par `/api/auth/logout` |
| 6 | **`JwtAuthenticationFilter`** | **Notre filtre** : lit le Bearer et remplit le `SecurityContext` |
| 7 | `RequestCacheAwareFilter` | Sans effet ici (pas de session) |
| 8 | `SecurityContextHolderAwareRequestFilter` | Expose l'utilisateur via l'API Servlet (`request.isUserInRole()`…) |
| 9 | `AnonymousAuthenticationFilter` | Si personne n'est authentifié, marque la requête comme anonyme |
| 10 | `SessionManagementFilter` | Applique la politique `STATELESS` |
| 11 | `ExceptionTranslationFilter` | Transforme un refus en `401` (`ProblemDetailAuthenticationEntryPoint`) ou `403` (`ProblemDetailAccessDeniedHandler`) |
| 12 | `AuthorizationFilter` | Applique les règles `authorizeHttpRequests` de `SecurityConfig` |

`CsrfFilter`, `BasicAuthenticationFilter` et `UsernamePasswordAuthenticationFilter` n'apparaissent pas : ils sont désactivés dans `SecurityConfig`
(API sans cookie ni formulaire de connexion). Le filtre JWT est ajouté avec `addFilterBefore(…, UsernamePasswordAuthenticationFilter.class)` :
il prend donc la place qu'aurait occupée ce filtre, juste après le `LogoutFilter`.

Pour afficher cette liste au démarrage : `logging.level.org.springframework.security.web.DefaultSecurityFilterChain=DEBUG`.

### Qui a le droit de faire quoi

| Méthode | Route | Qui | Vérifié par |
|---|---|---|---|
| POST | `/api/auth/login`, `/api/auth/refresh` | Public | `permitAll()` dans `SecurityConfig` |
| POST | `/api/advertisers`, `/api/publishers` | Public (inscription) | `permitAll()` dans `SecurityConfig` |
| POST | `/api/auth/logout`, `/api/auth/logout-all` | Connecté | `anyRequest().authenticated()` |
| GET | `/api/profiles/me` | Connecté | `@PreAuthorize("isAuthenticated()")` |
| GET | `/api/advertisers`, `/api/publishers` | ADMIN | `@PreAuthorize("hasRole('ADMIN')")` |
| GET | `/api/advertisers/{id}`, `/api/publishers/{id}` | ADMIN, ou le profil lui-même | `@PreAuthorize("hasRole('ADMIN') or #id == principal.id()")` |
| PATCH | `/api/admin/profiles/{id}/status` | ADMIN | Règle d'URL `/api/admin/**` dans `SecurityConfig` |
| POST | `/api/offres` | ADVERTISER (l'offre lui est rattachée d'après son token) | `@PreAuthorize("hasRole('ADVERTISER')")` |
| PUT | `/api/offres/{id}` | ADMIN, ou l'advertiser propriétaire | `@offerSecurity.isOfferOwner` |
| GET | `/api/offres`, `/api/offres/{id}` | Connecté | `@PreAuthorize("isAuthenticated()")` |
| POST | `/api/offres/{offerId}/campaigns` | ADVERTISER propriétaire de l'offre | `@offerSecurity.isOfferOwner` |
| PATCH | `/api/campaigns/{id}/status` | ADMIN, ou l'advertiser propriétaire | `@offerSecurity.isCampaignOwner` |
| GET | `/api/campaigns` | Connecté ; un advertiser ne voit que ses propres campagnes | `@PreAuthorize` + filtre dans `CampaignServiceImpl` |

Deux règles s'appliquent partout :

- **L'identifiant du propriétaire vient toujours du token**, jamais du corps de la requête : c'est la correction de la faille de recette.
- **404 ou 403** : une ressource inexistante renvoie `404` ; une ressource qui appartient à quelqu'un d'autre renvoie `403`.

### Erreurs 401 et 403

`401` signifie « je ne sais pas qui vous êtes » ; `403` signifie « je sais qui vous êtes, mais vous n'avez pas ce droit ».

| Situation | Statut | `detail` |
|---|---|---|
| Pas de token, token expiré, falsifié ou mal formé | `401` | Authentification refusée |
| Email inconnu ou mot de passe incorrect (même message dans les deux cas, pour ne pas révéler si un email existe) | `401` | Authentification refusée |
| Refresh token inconnu, expiré ou déjà utilisé | `401` | Authentification refusée |
| Connexion d'un profil `PENDING` ou `SUSPENDED` | `403` | Profil non actif |
| Connecté, mais rôle ou propriété insuffisants | `403` | Accès refusé |

Toutes ces erreurs ont le même format, qu'elles viennent de la chaîne de filtres ou d'un contrôleur :

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "Accès refusé"
}
```

### Pourquoi la sécurité est dans le module `profile`

Résumé de la décision d'architecture. Version complète : [ADR-001](docs/adr-001-securite-dans-profile.md).

**Contexte.** L'API était ouverte : un testeur a publié une offre au nom d'une autre marque en changeant `advertiserId`,
et n'importe qui pouvait suspendre un profil. Il fallait ajouter une authentification JWT et des autorisations
par rôle et par propriété, sans casser les règles de Spring Modulith. `Profile` contenait déjà l'`email` (unique) et le `status`.

**Décision.**

- Pas de modèle `User` séparé : le mot de passe (BCrypt) est ajouté à `Profile`, et le rôle vient de `getRole()` (Advertiser, Publisher, Admin).
- L'administrateur est un profil comme les autres : `Admin extends Profile`.
- Toute la sécurité est dans `profile/internal/security`, invisible des autres modules.
- Seuls `CurrentProfile(id, role)` et `Role` sont publics.
- Le module `offer` lit l'utilisateur courant avec `@AuthenticationPrincipal` et vérifie lui-même la propriété de ses données (`OfferSecurity`).

**Alternatives étudiées.**

| Option | Avantages | Inconvénients | Verdict |
|---|---|---|---|
| Sécurité dans `profile` | Le profil possède déjà l'email, le statut et le mot de passe ; tout reste dans `internal` ; aucun nouveau module | `profile` porte plus de responsabilités | **Retenue** |
| Module `security` séparé | Séparation nette entre le métier et la sécurité | Il devrait lire l'entité `Profile`, qui est interne : il faudrait l'exposer ou dupliquer les données | Rejetée |
| Sécurité dans `common` | Accessible depuis tous les modules | `common` devrait connaître `Profile`, alors que `profile` dépend déjà de `common` : cycle `profile → common → profile`, interdit par Spring Modulith | Rejetée |

**Conséquences.**

- *Positives* : un seul endroit à lire pour comprendre la sécurité ; une API publique minimale (`CurrentProfile`, `Role`) ; chaque module garde ses propres règles de propriété ; la vérification des modules (`ModularityTest`) reste valide.
- *Négatives (limites assumées)* : un access token ne peut pas être révoqué avant son expiration, 15 minutes au plus (voir [Limites connues](#limites-connues)).
- *Évolution possible* : si l'application est découpée en plusieurs services, confier l'émission des tokens à un serveur d'autorisation et transformer chaque service en *resource server* OAuth2.

### Ajouter une route protégée

Pour un développeur qui reprend le projet :

1. **Par défaut, une nouvelle route exige un access token valide** (`anyRequest().authenticated()`). Rien à faire pour une route « connecté seulement ».
2. **Route publique** : l'ajouter aux `permitAll()` de `SecurityConfig`. À réserver à l'inscription et à la connexion.
3. **Réserver à un rôle** : `@PreAuthorize("hasRole('ADMIN')")` sur la méthode du contrôleur.
4. **Réserver au propriétaire** : ajouter une méthode au bean de sécurité du module (modèle : `OfferSecurity`) et l'appeler depuis `@PreAuthorize`. La méthode renvoie `false` si l'utilisateur est absent (*fail closed*).
5. **Connaître l'utilisateur courant** : paramètre `@AuthenticationPrincipal CurrentProfile current`. Ne jamais lire l'identifiant du propriétaire dans le corps de la requête.
6. **Depuis un autre module**, n'utiliser que `com.affiliateLink.profile.CurrentProfile` et `Role`, jamais une classe de `profile.internal`.
7. **Tester au moins trois cas** : sans token (`401`), avec le token d'un autre utilisateur (`403`), avec le token du propriétaire (`200`). Modèle : `ProfileByIdAccessIT`.

Exemple tiré de `OfferController` :

```java
@PutMapping("/{id}")
@PreAuthorize("hasRole('ADMIN') or @offerSecurity.isOfferOwner(#id, principal)")
public OfferResponse update(@PathVariable Long id, @Valid @RequestBody OfferUpdateRequest request) {
    return offerService.update(id, request);
}
```

### Tests de sécurité

| Ce qui est vérifié | Classes de test |
|---|---|
| Règles par route (`401` / `403`) | `SecurityRulesIT` |
| Filtre JWT | `JwtAuthenticationFilterTest` |
| Connexion, renouvellement, déconnexion | `AuthControllerIT`, `AuthServiceTest`, `RefreshFlowIT`, `AdminLoginIT` |
| Rôles et propriété | `AdvertiserAccessIT`, `PublisherAccessIT`, `ProfileByIdAccessIT`, `ProfileListAccessIT`, `OfferOwnershipIT`, `OfferReadAccessIT`, `CampaignListFilteringIT` |
| Non-régression de la faille de recette | `OfferOwnershipRegressionIT` |
| Suspension d'un profil | `AdvertiserSuspensionIT` |
| Consultation de son propre profil | `MeIT` |

## Limites connues

- **L'access token reste valide après une déconnexion** : un JWT est vérifié sans
  consulter la base, il ne peut donc pas être révoqué. Après `/api/auth/logout`
  (ou `/logout-all`, ou une suspension), l'access token déjà émis fonctionne
  jusqu'à son expiration, **au plus 15 minutes**. Le refresh token, lui, est
  révoqué immédiatement : la session ne peut plus être prolongée. Une liste de
  tokens révoqués consultée à chaque requête supprimerait cette fenêtre, au prix
  d'un accès base par requête ; la durée courte de l'access token est le compromis retenu.
- **Renouvellements simultanés** : si le client envoie deux `/api/auth/refresh` en
  parallèle avec le même refresh token, le second est vu comme une réutilisation et
  révoque toute la session. Le client doit n'effectuer qu'un renouvellement à la fois.
- **Notification des publishers** : tant que le module `affiliate` n'existe pas, aucun lien n'unit un publisher à une campagne. La notification est donc destinée à **tous les publishers actifs**, et elle se limite à un message dans les logs.
- La réactivation d'un advertiser ne réactive **pas** automatiquement ses campagnes : elles restent en `PAUSED` et l'advertiser les réactive explicitement.
- `OfferApi` est volontairement minimale (une seule méthode) : elle anticipe le futur module `affiliate`.
- **Réactivation d'une campagne pendant une suspension** : `CampaignServiceImpl.changeStatus()` ne vérifie pas que l'advertiser est actif. Un advertiser suspendu peut donc remettre en `ACTIVE` une campagne passée en `PAUSED` (`PATCH /api/campaigns/{id}/status`).
- **Métrique `affiliate.postbacks{resultat="accepte"}` enregistrée avant le COMMIT** : si la transaction échouait au commit (rare), le postback serait compté sans exister. La correction serait d'enregistrer dans `TransactionSynchronization.afterCommit`.
- **Logs émis avant l'installation de l'appender OpenTelemetry** (tout début du démarrage) : ils restent dans la console et le fichier, mais n'arrivent pas dans Loki.
- **`grafana/otel-lgtm`** est prévu pour le développement et la démonstration : stockage dans le conteneur (perdu à sa suppression), Grafana sans authentification par défaut. D'où sa liaison à `127.0.0.1` et l'accès par tunnel SSH.
- **Appender Logback OpenTelemetry en version `alpha`** : il n'existe pas de version stable.
- **Serveur de formation partagé** : la mémoire est partagée entre plusieurs applications ; le démarrage prend 1 à 2 minutes et une partie de la JVM peut passer en swap.

### Sources

Chaque choix de sécurité et la documentation consultée pour le justifier.

| Choix | Source | Ce que nous en avons retenu |
|---|---|---|
| Chaîne de filtres, position du filtre JWT | [Spring Security – Servlet Architecture](https://docs.spring.io/spring-security/reference/servlet/architecture.html) | `DelegatingFilterProxy`, `FilterChainProxy`, `SecurityFilterChain`, rôle de l'`ExceptionTranslationFilter` (401 / 403) |
| Règles d'accès par route | [Spring Security – Authorize HttpServletRequests](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html) | `requestMatchers`, `hasRole`, `AuthorizationFilter` |
| Autorisation par méthode et propriété | [Spring Security – Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html) | `@EnableMethodSecurity`, `@PreAuthorize` avec un bean (`@offerSecurity`) |
| Hachage des mots de passe (BCrypt) | [Spring Security – Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) · [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) | Fonction de hachage lente et salée, jamais de stockage réversible |
| API stateless, pas de session | [Spring Security – Session Management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html) | `SessionCreationPolicy.STATELESS`, CSRF désactivé pour une API sans cookie |
| Format du JWT (claims `sub`, `iat`, `exp`) | [RFC 7519 – JSON Web Token](https://datatracker.ietf.org/doc/html/rfc7519) | Claims standards, pas de donnée personnelle dans le payload (simplement encodé, pas chiffré) |
| En-tête `Authorization: Bearer` | [RFC 6750 – Bearer Token Usage](https://datatracker.ietf.org/doc/html/rfc6750) | Format de l'en-tête et réponse 401 |
| Taille de la clé HS256 | [OWASP JSON Web Token Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/JSON_Web_Token_Cheat_Sheet.html) | Clé d'au moins 256 bits, refus de l'algorithme `none` |
| Refresh token : rotation et détection de réutilisation | [RFC 9700 – OAuth 2.0 Security Best Current Practice, §4.14](https://datatracker.ietf.org/doc/html/rfc9700#section-4.14) | Rotation à chaque usage, révocation de la famille en cas de réutilisation |
| Format d'erreur `ProblemDetail` | [RFC 9457 – Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457) (remplace la RFC 7807) | Champs `type`, `title`, `status`, `detail`, `instance` |
| Message de connexion générique | [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html) | Même message pour un email inconnu et un mauvais mot de passe |
| Propriété des données (bug du staging) | [OWASP API Security Top 10 – API1:2023 BOLA](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/) · [OWASP IDOR Prevention Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html) | Ne jamais faire confiance à un identifiant envoyé par le client, vérifier la propriété côté serveur |
| Secrets hors du repository | [OWASP Secrets Management Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Secrets_Management_Cheat_Sheet.html) | Variables d'environnement, `.env` ignoré par Git |
| Logs sans données personnelles | [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html) · [CNDP – loi 09-08](https://www.cndp.ma) | Ne jamais loguer mots de passe, tokens, emails |
| Sécurité placée dans `profile` | [Spring Modulith – Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html) | API publique = package racine, `internal` caché, pas de cycle entre modules |
| Révocation via `ProfileSuspended` | [Spring Modulith – Working with Application Events](https://docs.spring.io/spring-modulith/reference/events.html) | Événements entre modules traités après le commit |
| Bibliothèque JWT | [jjwt (geeksforgeeks)](https://www.geeksforgeeks.org/springboot/spring-boot-3-0-jwt-authentication-with-spring-security-using-mysql-database/) | Génération et validation des tokens signés |


---

<p align="center"><sub>Sprint 3 — Briefs 3 & 4 · AffiliateLink · OUTERGA MOUSTAFA</sub></p>