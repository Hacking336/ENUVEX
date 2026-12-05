# ENUVEX JSM — Complete Technical Defense Reviewer

**Project:** JSM — Job & Skills Matching System
**Organization:** ENUVEX
**Audience:** 2nd-year BSCS students defending the system before a technical panel
**Prepared:** 5 December 2026
**Repository state used for this reviewer:** `Hacking336/ENUVEX`, branch `main`, HEAD `3585457`
(deployed to Render at <https://enuvex.onrender.com>)

> This reviewer was written **after inspecting the repository**, not from a template. Every
> technical claim carries a path, class, method or configuration key so you can point at the
> evidence during the defense. Where something does **not** exist in the code, it says so.

---

## 0. How to read this document

### 0.1 Verification labels

| Label | Meaning |
| --- | --- |
| **[SRC]** VERIFIED IN SOURCE CODE | Read directly in the Java/JS/HTML/CSS/SQL/Dockerfile of this repository |
| **[DB]** VERIFIED IN DATABASE / MIGRATIONS | Read in `backend/src/main/resources/db/migration/V1–V9`, or confirmed against the deployed API |
| **[DOC]** VERIFIED IN DOCUMENTATION | Stated in `docs/final-release/*.md` and consistent with the code |
| **[CONCEPT]** CONCEPTUAL EXPLANATION | A general computer-science explanation, not a claim about our implementation |
| **[NOT IMPL]** NOT IMPLEMENTED | Checked; the feature or data structure does not exist in this codebase |
| **[CHECK]** NEEDS CONFIRMATION | Could not be verified from this environment, or differs between branches |

### 0.2 Where the evidence lives

| Area | Files |
| --- | --- |
| Backend code | `backend/src/main/java/com/jobskills/**` (18 controllers, 15 services, 15 repositories, 16 entities, 13 enums, ~50 DTOs) |
| Database schema | `backend/src/main/resources/db/migration/V1__create_tables.sql` … `V9__rate_limit_counters.sql` |
| Geographic reference | `backend/src/main/resources/geo/municipalities.geojson`, `barangays.geojson` |
| Frontend | `index.html`, `login.html`, `register.html`, `job-seeker/*.html`, `employer/*.html`, `admin/*.html`, `assets/**` (36 HTML pages, 8 shared JS modules, 6 stylesheets) |
| Build | `backend/pom.xml`, `Dockerfile`, `.dockerignore` |
| Tests | `backend/src/test/java/com/jobskills/**` (59 test methods) |
| Documentation | `docs/final-release/**` |
| Deployed state | Render service `ENUVEX`, Supabase project `ovkxwvrtvzqkmqyhdcuh` |

### 0.3 Table of contents

1. Understanding the whole system (what it is, users, scope, architecture, technologies)
2. Programming languages and technologies (Java, Spring Boot, JPA/Hibernate, PostgreSQL, Docker, others)
3. Database structure and data model (tables, keys, relationships, ERD, workflows)
4. Data structures actually used in the code
5. Queue and Priority Queue — what we have and what we do not have
6. Algorithms (matching, sorting, filtering, moderation, distance)
7. Mapping and geographic system (Leaflet, PSGC, pins, Near Me)
8. Application and moderation workflow (job lifecycle, statuses, authorization)
9. API and system communication (REST, endpoint map, request lifecycle)
10. Security and authentication (JWT, roles, ownership checks, rate limiting)
11. Deployment and system architecture (GitHub → Docker → Render → Supabase)
12. Testing and quality assurance (real numbers only)
13. Limitations, contradictions found, and future improvements
14. 85 defense questions with answers
15. Practice defense (15-minute script, one-page reviewer, glossary, comparison tables)

---

# PART 1 — UNDERSTAND THE WHOLE SYSTEM

## 1.1 What JSM is **[SRC]**

JSM (marketed as **ENUVEX**) is a **web-based job and skills matching system** for four
neighbouring municipalities of Camarines Norte: **Basud, Daet, Vinzons and Labo**.

It is one Spring Boot application that serves **both** the REST API (`/api/**`) and the static
frontend pages. A job seeker registers a structured profile, an employer posts vacancies, the
platform scores how well each vacancy fits each seeker with a **transparent weighted formula**,
and an administrator moderates employers, listings, reports and accounts.

Evidence:
- `backend/src/main/java/com/jobskills/Application.java` — Spring Boot entry point.
- `backend/src/main/java/com/jobskills/controller/PublicController.java` — `GET /api/health` returns `{"status":"UP","database":"UP"}` (verified live).
- `backend/pom.xml` `<description>`: *"Localized job marketplace and matching platform for Camarines Norte municipalities"*.

**Do not say "AI-powered".** There is no model, no training data, no inference call, no embedding,
no third-party AI service anywhere in the code. The match score is arithmetic over the values the
users themselves typed (see `MatchingEngine.java`). AI tools were used during *development*, not
inside the product.

## 1.2 The problem it solves **[DOC]**

In these municipalities hiring is informal — tarpaulins, Facebook posts, word of mouth. That causes:

| Problem | How JSM addresses it |
| --- | --- |
| Vacancies scattered across informal channels | One searchable, moderated listing board |
| Seeker cannot judge fit before applying | Deterministic match percentage with per-criterion explanation |
| Location ambiguity (which barangay? how far?) | PSGC municipality/barangay + map pin + Near Me radius |
| No application tracking | Application status lifecycle + immutable history timeline + interviews |
| Fake or misleading posts | Employer verification, job approval workflow, user reports, rule-based suspicious-listing flags, audit log |
| No employer visibility | Eight analytics endpoints + CSV export |

## 1.3 Target users **[SRC]** (role enum: `backend/src/main/java/com/jobskills/model/enums/UserType.java`)

| Role | `UserType` | What they do in the system |
| --- | --- | --- |
| Job seeker (unemployed, working student, fresh graduate) | `JOB_SEEKER` | Profile, search, map, match explanation, apply, track, withdraw, skills gap, save jobs, notifications, report a post |
| Employer (business owner/manager/staff) | `EMPLOYER` | Company profile, verification request, post/edit/close jobs, ranked applicants, status pipeline, interviews, analytics |
| Administrator (ENUVEX operator) | `ADMIN` | Verify employers, approve/reject/request changes on posts, handle reports, suspicious-listing review, suspend/restore accounts, audit log, learning resources |

Registration can only create `JOB_SEEKER` or `EMPLOYER` — `UserService.parseUserType()` rejects
`ADMIN` with *"Self-registration is only allowed as JOB_SEEKER or EMPLOYER."* **[SRC]**

## 1.4 Target geographical coverage **[SRC]**

`backend/src/main/java/com/jobskills/model/enums/Municipality.java` contains exactly four values:

```java
public enum Municipality { BASUD, DAET, VINZONS, LABO }
```

Verified live: `GET /api/municipalities` → `["BASUD","DAET","VINZONS","LABO"]` (5 Dec 2026).

| Municipality | PSGC code (`GeoService.COVERAGE`) | Barangays in the reference layer |
| --- | --- | --- |
| Basud | 0501601000 | 29 |
| Daet | 0501603000 | 25 |
| Labo | 0501606000 | 52 |
| Vinzons | 0501612000 | 19 |
| **Total** | | **125** |

The 125 barangays are counted from `backend/src/main/resources/geo/barangays.geojson` (125 features).

> **Careful answer for the panel:** Camarines Norte is the **province**, not a covered municipality.
> The system covers **four municipalities** of Camarines Norte. If a question says "five areas
> including Camarines Norte", correct it politely: the fifth item is the province the four belong to.

A post outside the coverage area **cannot** be created: the municipality field is an enum, and
`GeoService.validate()` also checks that the selected municipality/barangay code exists in the
bundled PSA PSGC GeoJSON.

## 1.5 Main objectives **[DOC + SRC]**

1. Role-based accounts and workspaces (three roles, one login page).
2. Structured seeker profiles and employer profiles.
3. Job posting with moderation (`ModerationStatus`), search and filtering.
4. Geographic search: municipality, barangay, PSGC codes, map view, radius search.
5. Deterministic, explainable job–seeker matching (five weighted criteria).
6. Application lifecycle with status history, interviews and notifications.
7. Skills-gap analysis, what-if simulation, career opportunities, learning resources.
8. Employer hiring analytics with CSV export.
9. Credibility controls: verification, moderation, reports, suspicious-listing rules, audit trail.
10. Security and operability: JWT, role separation, hardening headers, persistent rate limiting, health check.

## 1.6 Major modules (package view) **[SRC]**

| Module | Controllers | Services | Purpose |
| --- | --- | --- | --- |
| Accounts & profiles | `AuthController`, `ProfileController` | `UserService`, `JwtService` | Register, login, profile edit, photo/logo upload |
| Jobs | `JobController`, `SearchController` | `JobService` | Create/update/delete, search, filters, ranking, map payload, apply, save |
| Matching | `JobSeekerController`, `AdminMatchingController`, `DashboardController` | `MatchingEngine`, `AdminMatchingService` | Scores, recommendations, explanations, admin statistics |
| Applications | `ApplicationController` | `ApplicationService` | Status pipeline, timeline, interviews, withdrawal |
| Notifications | `NotificationController` | `NotificationService` | Persisted, deduplicated in-app inbox |
| Geography | `GeoController`, `AdminGeoController` | `GeoService` | Coverage, PSGC lists, boundaries, job counts, pin validation, distance |
| Moderation | `AdminController`, `ReportSubmissionController`, `ReportsController` | `ReportService`, `SuspiciousListingService` | Verification, approval, reports, flags, suspension, audit |
| Analytics & skills | `EmployerController`, `SkillsController` | `EmployerAnalyticsService`, `SkillsGapService`, `SkillsDemandService`, `SkillsAnalyticsService` | Funnel, response metrics, matching insights, CSV, skills gap |
| Files | `FilesController` | `UserService.saveFile()` + `UploadedFileRepository` | Images stored **in PostgreSQL**, not on disk |
| Platform | `PublicController`, `AdminController`, `ratelimit/*` | `RateLimiter`, `JdbcRateLimitStore` | Health, enums, rate limiting |

## 1.7 How users interact with the system **[SRC]**

1. Open `https://enuvex.onrender.com` → `index.html` (landing page).
2. `login.html` posts JSON to `POST /api/auth/login` via `assets/js/api.js` (`ApiClient.login`).
3. The API returns `{token, refreshToken, userType, fullName, verified, userId}`.
4. `ApiClient.setAuth()` stores them in `localStorage` (`jsm_token`, `jsm_refresh`, `jsm_user_type`, …).
5. The browser redirects to the role workspace: `job-seeker/dashboard.html`, `employer/dashboard.html`, `admin/dashboard.html`.
6. Every later call adds `Authorization: Bearer <token>` (`api.js`, header injection before `fetch`).
7. `JwtAuthenticationFilter` validates the token, reloads the account and fills the `SecurityContext`.
8. Controllers enforce roles (`@PreAuthorize`), services enforce ownership, repositories query PostgreSQL.
9. The frontend renders the JSON (escaping values before inserting into HTML).

## 1.8 How information moves: frontend → backend → database **[SRC]**

```mermaid
flowchart LR
  subgraph Browser
    A["HTML page<br/>(job-seeker / employer / admin)"]
    B["assets/js/api.js<br/>fetch + Bearer token"]
    C["assets/js/jsm-map.js<br/>Leaflet map"]
  end
  subgraph "Spring Boot process (one Docker container)"
    D["Filter chain<br/>RateLimitFilter → JwtAuthenticationFilter"]
    E["Controller<br/>/api/**"]
    F["Service<br/>(business rules)"]
    G["Repository<br/>Spring Data JPA"]
    H["Hibernate + HikariCP"]
  end
  subgraph "Supabase (managed PostgreSQL)"
    I[("schema enuv<br/>17 tables")]
  end
  A --> B --> D --> E --> F --> G --> H -->|"TLS, sslmode=require"| I
  F -->|"JSON DTO"| B --> A
  C -->|"GET /api/geo/*, /api/jobs/map"| D
```

A worked example (a seeker opening the job list):

```
page: job-seeker/jobs.html
 → ApiClient.get('/jobs?municipality=DAET&size=12')
 → JobController.searchJobs()                     (controller/JobController.java)
 → JobService.searchJobs()                        (service/JobService.java)
 → JobPostRepository.findAll(spec, pageable)      (repository/JobPostRepository.java)
 → SELECT ... FROM enuv.job_posts WHERE is_active = true AND moderation_status = 'APPROVED' ...
 → JobResponse DTO (+ match score if signed in)
 ← JSON: {content:[...], totalElements, ...}
```

## 1.9 Complete architecture diagram **[SRC]** (development and production)

```mermaid
flowchart TB
  Dev["Developer machine<br/>start.bat → mvn spring-boot:run"] -->|git push| GH["GitHub<br/>Hacking336/ENUVEX, branch main"]
  GH -->|webhook / auto-deploy| R["Render web service<br/>Docker build, free plan, Singapore"]
  R --> IMG["Docker image<br/>eclipse-temurin:21-jre + app.jar"]
  IMG --> APP["Spring Boot 3.4.2 app<br/>port from $PORT, static pages + /api"]
  APP -->|Flyway V1–V9 at startup| DB[("Supabase PostgreSQL 17<br/>pooler, schema enuv")]
  U["User's browser<br/>(desktop or phone)"] -->|HTTPS| APP
  U -->|"tiles: OpenStreetMap-compatible provider"| T["Tile server"]
  APP -->|"JSON API"| U
```

## 1.10 Every technology: what / why / where / how / if removed

| Technology | What it is **[CONCEPT]** | Why JSM uses it | Where it appears **[SRC]** | How it works here | If removed/replaced |
| --- | --- | --- | --- | --- | --- |
| **Java 21** | Statically typed, object-oriented JVM language | One language for the API, strong typing, mature ecosystem | `pom.xml` `<java.version>21</java.version>`; all `backend/src/main/java/**` | Compiled by Maven to bytecode, run by the JRE inside the container | Rewriting in another language means rebuilding the entire backend; no functional gain for this project |
| **Spring Boot 3.4.2** | Opinionated Spring framework with embedded server | Removes server wiring, gives DI, REST, security, validation, JPA integration | `pom.xml` parent; `Application.java`; every `@RestController` | One executable JAR starts Tomcat and scans beans | Plain Servlets would need manual routing, JSON, DI and transaction management |
| **Spring Security** | Authentication/authorization framework | Stateless JWT auth, role checks, headers | `config/SecurityConfig.java`, `config/JwtAuthenticationFilter.java`, `@PreAuthorize` | Filter chain: rate limit → JWT → URL rules → method security | Every endpoint would need hand-written token parsing and role checks (easy to get wrong) |
| **Spring Data JPA + Hibernate** | ORM + repository abstraction | Map Java objects to tables, avoid hand-written JDBC for CRUD | `model/*.java` (`@Entity`), `repository/*.java` | Hibernate generates SQL from entity mappings, HikariCP pools connections | Writing raw JDBC for 17 tables by hand: more code, more bugs |
| **PostgreSQL 17 (Supabase)** | Relational database | Relational data with foreign keys, transactions, constraints, indexes; hosted and backed up | `application.yml` datasource; `db/migration/*.sql` | Tables in schema `enuv`; `ddl-auto: validate` checks entities against the real schema | SQLite lacks concurrent writes/roles/network hosting; MySQL would work but requires rewriting migrations and losing Postgres-specific features (`BYTEA`, partial unique indexes, `ON CONFLICT`) |
| **Flyway** | Schema migration tool | Versioned, repeatable schema changes | `spring.flyway` config; V1–V9 | Runs at startup, records checksums in `flyway_schema_history`, applies only new versions | Without it, schema changes would be manual SQL against production (error-prone, unauditable) |
| **Docker** | Container packaging | Same runtime everywhere, no "works on my machine" | `Dockerfile`, `.dockerignore` | Multi-stage: Maven build → JRE runtime image | Render could run a native buildpack, but we would lose the explicit, reproducible build |
| **Maven** | Java build/dependency tool | Resolve dependencies, compile, package the JAR, embed frontend assets | `backend/pom.xml` | `mvn -B -f backend/pom.xml -DskipTests package` inside the build stage | Gradle would work but needs a rewrite of the POM, including resource copying |
| **JJWT 0.12.5** | JWT library | Sign and verify tokens | `service/JwtService.java` | HS256 with `JWT_SECRET` | Sessions with cookies would need a server-side session store and CSRF handling |
| **BCrypt** | Adaptive password hash | Slow-by-design password storage | `SecurityConfig.passwordEncoder()` | Cost 10; `passwordEncoder.encode/matches` | Storing plain or MD5 passwords would be a critical vulnerability |
| **HTML5 + CSS3 + vanilla JS** | The frontend | No build step, fast first load, easy for a student team to maintain and demo | 36 HTML pages, `assets/css/*.css` (6 files), `assets/js/*.js` (8 modules) | Pages fetch JSON and render it; shared modules for layout, maps, matching, inbox | A React/Vue rewrite adds a Node build step and doubles the tooling, with no new capability |
| **Leaflet 1.9.4 + markercluster 1.5.3** | Open-source map library | Map pins, boundaries, clustering, popups | `assets/js/jsm-map.js` (loaded dynamically from unpkg) | `L.map`, `L.tileLayer`, `L.geoJSON`, `L.marker`, `markerClusterGroup` | Google Maps needs an API key and billing; Leaflet + OSM is free |
| **OpenStreetMap tiles** | Free map imagery | Base layer for the maps | `application.yml` → `jsm.map.tile-url` (default `https://tile.openstreetmap.org/{z}/{x}/{y}.png`) | Tiles are configuration, so a deployment can switch provider | Removing tiles leaves the map blank; our pin logic still works (the page shows a "tiles could not be downloaded" notice) |
| **Render** | Managed hosting (PaaS) | Deploy the Docker image, TLS, auto-deploy from GitHub | Render service `ENUVEX` (Docker, `main`, health `/api/health`) | Every push to `main` triggers a build and deploy | Any host with Docker works; Render's free tier sleeps when idle |
| **Supabase** | Managed PostgreSQL | Database hosting, backups, connection pooler | Render env `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`; schema `enuv` | App connects over TLS through the pooler | A self-managed Postgres would need patching, backups and monitoring |
| **springdoc-openapi 2.8.0** | API documentation | Interactive API reference | `/api-docs`, `/swagger-ui.html` (**public** — a documented limitation) | Generates OpenAPI JSON from annotations | Without it, API discovery is manual |
| **Font Awesome + Google Fonts** | Icons and typography | UI consistency | `<link>`/`<i class="fas ...">` in pages | Loaded from CDN | Local hosting would remove the CDN dependency |
| **Capacitor 8 (`mobile/`)** | Web → native app shell | Packages the same pages as an Android/iOS app | `mobile/package.json`, `mobile/capacitor.config.json`, `mobile/android/**` | Pages inside the shell call `https://enuvex.onrender.com/api` (`api.js` `JSM_REMOTE_API`) | It is **not** a native rewrite; without it the app is still usable in a mobile browser |
| **JUnit 5 + Spring Boot Test + AssertJ** | Test frameworks | Prove matching, moderation, rate limiting, context boot | `backend/src/test/java/com/jobskills/**` | `mvn test` (59 tests) | No regression safety for the scoring rules |
| **GitHub Actions** | CI/automation | Keeps the free Render instance awake; build the Android app | `.github/workflows/keep-alive.yml`, `.github/workflows/android.yml` | `curl` health endpoint every 10 minutes | The instance sleeps and the first request takes 30–60 s |

**Explicitly not used [NOT IMPL]:** Node/Express, React/Vue/Angular, Redis, RabbitMQ/Kafka, WebSockets,
Elasticsearch, AI/ML services, payment gateways, email/SMS providers, Google Maps.
---

# PART 2 — PROGRAMMING LANGUAGES AND TECHNOLOGIES

## 2.1 Java

**What it is [CONCEPT]:** a class-based, object-oriented language that compiles to bytecode and runs
on the Java Virtual Machine (JVM). "Write once, run anywhere": the same `.jar` runs on any machine
with a Java 21 runtime — which is exactly what lets us build in one Docker stage and run in another.

**Why we use it:** the whole backend is Java (`backend/pom.xml`, `java.version` 21). It gives us
strong typing, the collections framework, and a huge standard library (`java.util`, `java.time`,
`java.math.BigDecimal`) plus the Spring ecosystem.

**Its role:** Java *is* the backend. Every controller, service, repository, entity, enum and DTO is
Java. The frontend is plain HTML/CSS/JS and talks to it over HTTP.

### OOP concepts, as actually used here

| Concept | Definition [CONCEPT] | Where in JSM [SRC] |
| --- | --- | --- |
| **Class** | Blueprint for objects | `com.jobskills.model.JobPost`, `service.MatchingEngine` |
| **Object** | An instance of a class | `JobPost saved = jobPostRepository.save(job);` |
| **Method** | Behaviour of a class | `MatchingEngine.calculateMatch(seeker, job)` |
| **Encapsulation** | Private state, public behaviour | `private final JobPostRepository jobPostRepository;` with Lombok getters/setters; `UserService.accessCodeMatches()` is `private` |
| **Inheritance** | One type extends another | `interface JobApplicationRepository extends JpaRepository<JobApplication, Long>` |
| **Interface** | Contract without implementation | `RateLimitStore` implemented by `JdbcRateLimitStore`; every `*Repository` is an interface |
| **Abstraction** | Hide details behind a simple type | Controllers never write SQL; they call a service method |
| **Polymorphism** | Same call, different implementation | `PasswordEncoder` (interface) → `BCryptPasswordEncoder` injected by Spring |
| **Composition** | "has-a" instead of "is-a" | `JobService` **has** a `MatchingEngine`, a `GeoService`, a `JobPostRepository` |
| **Enum** | Fixed set of constants | 13 enums: `UserType`, `ModerationStatus`, `ApplicationStatus`, `Municipality`, `EmploymentType`, … |
| **Record** | Immutable data carrier (Java 16+) | `GeoService.ResolvedLocation`, `RateLimiter.Decision`, `MatchingEngine.ExperienceRequirement` |
| **Annotation** | Metadata read by a framework | `@Entity`, `@Service`, `@RestController`, `@PreAuthorize`, `@Transactional` |
| **Generics** | Type parameters | `Page<JobResponse>`, `List<JobPost>`, `Optional<User>` |
| **Exception** | Error signal | `throw new IllegalArgumentException("Job not found")` → `GlobalExceptionHandler` → HTTP 400 |

### A real method, explained

`UserService.register()` (`service/UserService.java`):

```java
@Transactional                                            // one DB transaction
public AuthResponse register(RegisterRequest request, MultipartFile photo, MultipartFile logo) {
    String email = normalizeEmail(request.getEmail());     // trim + lowercase
    if (userRepository.existsByEmail(email)) {             // SELECT EXISTS
        throw new IllegalArgumentException("Email already registered");
    }
    UserType userType = parseUserType(request.getUserType());   // ADMIN is rejected here
    User user = User.builder()
        .email(email)
        .passwordHash(passwordEncoder.encode(request.getPassword()))   // BCrypt, never plain text
        .userType(userType)
        .build();
    user = userRepository.save(user);                      // INSERT INTO enuv.users
    ...
}
```

## 2.2 Spring Boot

**What it is [CONCEPT]:** Spring Boot is Spring packaged for production: an embedded Tomcat server,
auto-configuration, starter dependencies and an executable JAR. `@SpringBootApplication` triggers
component scanning, which finds every `@Component`, `@Service`, `@RestController`, `@Repository`
and `@Configuration` class.

**Why we use it:** one JAR (`app.jar`) serves both the API and the 36 HTML pages, so a single Render
service is enough; dependency injection keeps the layers testable; Spring Security gives role-based
access control without writing a filter framework.

### The layers, in our code **[SRC]**

| Layer | Annotation | Example | Job |
| --- | --- | --- | --- |
| Controller | `@RestController`, `@RequestMapping` | `controller/JobController.java` → `/api/jobs` | HTTP in/out, status codes, no business rules |
| Service | `@Service`, `@Transactional` | `service/JobService.java` | Business rules, validation, ownership, transactions |
| Repository | `interface ... extends JpaRepository` | `repository/JobPostRepository.java` | Query the database; no logic |
| Entity | `@Entity`, `@Table` | `model/JobPost.java` | Persistent object mapped to a row |
| DTO | plain class / record | `dto/JobResponse.java`, `dto/JobPostRequest.java` | API contract; keeps entities out of JSON |

### Dependency Injection **[SRC]**

```java
@Service
@RequiredArgsConstructor          // Lombok generates the constructor for final fields
public class JobService {
    private final JobPostRepository jobPostRepository;
    private final MatchingEngine matchingEngine;
    private final GeoService geoService;
    ...
}
```

Spring creates one instance of each bean and passes it in (constructor injection). We never write
`new JobService(...)` in production code. This is why `RateLimitStore` can be swapped for another
store, and why tests can pass a mock.

### REST + JSON **[SRC]**

```java
@RestController
@RequestMapping("/api/jobs")
public class JobController {
    @GetMapping
    public ResponseEntity<Page<JobResponse>> search(@ModelAttribute JobSearchRequest request) { ... }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> get(@PathVariable Long id) { ... }
}
```

Jackson converts the returned object to JSON. `JobController` is read-only and public:
`SecurityConfig` permits `GET /api/jobs` and `GET /api/jobs/**`.

### Security in Spring **[SRC]**

`config/SecurityConfig.java` builds one `SecurityFilterChain`:

```
RateLimitFilter  →  JwtAuthenticationFilter  →  URL authorization rules  →  @PreAuthorize  →  controller
```

- `SessionCreationPolicy.STATELESS` — no `HttpSession`; the token is the session.
- `HttpStatusEntryPoint(UNAUTHORIZED)` — missing/invalid token answers **401**, not 403.
- `@EnableMethodSecurity` + `@PreAuthorize("hasRole('ADMIN')")` on `AdminController` (class level).

### Authentication vs authorization in JSM **[SRC]**

| | Question | Where |
| --- | --- | --- |
| **Authentication** | *Who are you?* | `POST /api/auth/login` → `JwtService.generateToken()`; every later request's `Authorization: Bearer …` is verified by `JwtAuthenticationFilter` |
| **Authorization** | *What may you do?* | Role rules in `SecurityConfig`, `@PreAuthorize` on controllers, **and ownership checks in services** (e.g. `ApplicationService.requireJobOwner`) |

### Complete request lifecycle (one concrete call)

`PUT /api/applications/12/status` (an employer shortlists an applicant):

```
1. Browser: ApiClient.put('/applications/12/status', {status:'SHORTLISTED', message:'…'})
2. RateLimitFilter          – not a limited action, passed
3. JwtAuthenticationFilter  – verifies signature + expiry, reloads the user, checks isActive
4. SecurityConfig rules     – /api/applications/** requires authentication
5. @PreAuthorize            – must be EMPLOYER
6. ApplicationController    – takes the user id from SecurityUtils, never from the body
7. ApplicationService.updateStatus()
        requireJobOwner(job, employerId)  → ownership check
        TRANSITIONS table                 → is SUBMITTED → SHORTLISTED allowed?
        save new status, insert history row, notify the seeker (deduped)
8. Hibernate: UPDATE job_applications … ; INSERT INTO application_status_history … ;
               INSERT INTO notifications … ON CONFLICT DO NOTHING
9. Response: 200 ApplicationDetailDto (status, timeline, allowedNextStatuses)
```

## 2.3 Spring Data JPA / Hibernate

| Term | Meaning **[CONCEPT]** | In JSM **[SRC]** |
| --- | --- | --- |
| **JPA** | Java specification for mapping objects to relational tables | `spring-boot-starter-data-jpa` in `pom.xml` |
| **Hibernate** | The implementation of JPA that generates SQL | `spring.jpa.hibernate.dialect=PostgreSQLDialect`, `ddl-auto: validate` |
| **Entity** | A class mapped to a table | `@Entity @Table(name="job_posts") JobPost` |
| **Repository** | Interface with query methods implemented by Spring Data | `JobPostRepository extends JpaRepository<JobPost, Long>, JpaSpecificationExecutor<JobPost>` |
| **ORM** | Object-relational mapping | `job.getSalaryMin()` ↔ `job_posts.salary_min` |
| **Persistence context** | First-level cache of managed entities inside a transaction | a `JobPost` loaded in a `@Transactional` method is reused automatically |
| **Lazy loading** | Related rows loaded on demand | every `@ManyToOne` / `@OneToOne` is `fetch = FetchType.LAZY` |
| **Batch fetching** | Loads many lazy relations with `IN (...)` instead of N+1 queries | `hibernate.default_batch_fetch_size: 50` |
| **`ddl-auto: validate`** | Hibernate checks entities against the real schema but never changes it | set in `application.yml`; schema changes happen only through Flyway |

### Actual entities (16) **[SRC]**

`users`, `job_seeker_profiles`, `employer_profiles`, `job_posts`, `job_applications`, `saved_jobs`,
`notifications`, `application_status_history`, `application_interviews`, `uploaded_files`,
`learning_resources`, `skill_learning_interests`, `reports`, `suspicious_listings`, `audit_logs`,
`activity_log`.

### Entity relationship examples **[SRC]**

```java
// JobPost.java — many job posts belong to one employer profile
@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "employer_id", nullable = false)
@JsonIgnore
private EmployerProfile employer;

// JobSeekerProfile.java — exactly one profile per account
@OneToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "user_id", nullable = false)
@JsonIgnore
private User user;
```

`@JsonIgnore` prevents infinite JSON recursion (user → profile → user) and keeps account data out of
job responses.

### How a Java object becomes a row, and back

```
Java → SQL (insert)
  JobApplication entity built with the Lombok builder
  → INSERT INTO enuv.job_applications
        (job_seeker_id, job_post_id, application_status, match_percentage, applied_at, updated_at)
    VALUES (?, ?, 'SUBMITTED', 87.5, now(), now())

SQL → Java (select)
  SELECT * FROM enuv.job_posts WHERE is_active = true AND moderation_status = 'APPROVED'
  → each row is instantiated as a JobPost object
  → JobService maps the entity to a JobResponse DTO
```

**Why DTOs instead of entities in JSON?** Entities carry lazy relations and internal columns
(`password_hash`, `is_active`). `dto/JobPostRequest.java` documents the second reason: binding a
request straight onto the entity loses the builder defaults (`active = true`, `availablePositions = 1`).

## 2.4 PostgreSQL

**What it is [CONCEPT]:** an open-source relational database with ACID transactions, foreign keys,
constraints, indexes, schemas and rich SQL.

**Why a relational database (defend this):**
- The data is inherently relational: an application *belongs to* a seeker and a job; a job *belongs
  to* an employer; a notification *belongs to* a user. Foreign keys enforce those links.
- Money (`DECIMAL(10,2)`), statuses and timestamps need typed columns and constraints.
- Many users write at the same time (applications, statuses, notifications) → transactions.
- SQLite is embedded and single-writer, and is not built for a network-hosted multi-user app. MySQL
  would work, but our migrations already use PostgreSQL features: `BYTEA` (images), partial unique
  indexes (`… WHERE dismissed = FALSE`), `ON CONFLICT DO NOTHING`, and `BIGSERIAL`.

### The SQL vocabulary, mapped to our schema **[DB]**

| Concept | Definition [CONCEPT] | JSM example |
| --- | --- | --- |
| Table | Relation of rows and columns | `enuv.job_posts` |
| Row / record | One entity instance | One vacancy: id 54, "Restaurant Crew" |
| Column / attribute | One field | `job_posts.salary_min DECIMAL(10,2)` |
| Primary key | Unique row identifier | `job_posts.id BIGSERIAL PRIMARY KEY` |
| Natural key | A meaningful unique key | `uploaded_files.filename VARCHAR(255) PRIMARY KEY` |
| Foreign key | Column referencing another table's PK | `job_posts.employer_id REFERENCES employer_profiles(id)` |
| Unique constraint | No duplicates allowed | `CONSTRAINT unique_application UNIQUE (job_seeker_id, job_post_id)` |
| Check constraint | Row-level rule | `job_posts_pin_complete` (lat/lng both null, or both valid) |
| Index | Accelerates lookups | `idx_job_posts_active_municipality ON job_posts(is_active, municipality)` |
| Transaction | All-or-nothing unit of work | `@Transactional` on `UserService.register`, `ApplicationService.updateStatus` |
| Schema | Namespace of tables | `enuv` (keeps our tables away from Supabase's `auth`/`storage`) |

### Real SQL from our migrations **[DB]**

```sql
-- V1: one application per (seeker, job)
CREATE TABLE IF NOT EXISTS job_applications (
    id BIGSERIAL PRIMARY KEY,
    job_seeker_id BIGINT NOT NULL REFERENCES job_seeker_profiles(id) ON DELETE CASCADE,
    job_post_id   BIGINT NOT NULL REFERENCES job_posts(id)          ON DELETE CASCADE,
    applied_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    application_status VARCHAR(50) NOT NULL DEFAULT 'APPLIED',
    match_percentage DECIMAL(5,2),
    CONSTRAINT unique_application UNIQUE (job_seeker_id, job_post_id)
);

-- V4: a pin is either complete or absent
ALTER TABLE job_posts ADD CONSTRAINT job_posts_pin_complete CHECK (
    (latitude IS NULL AND longitude IS NULL)
    OR (latitude IS NOT NULL AND longitude IS NOT NULL
        AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
);

-- V8: only one *open* flag per rule per listing
CREATE UNIQUE INDEX uq_suspicious_listing_open_rule
    ON suspicious_listings(job_post_id, triggered_rule)
    WHERE dismissed = FALSE;
```

### Transactions in JSM **[SRC]**

Declared on service methods: `UserService.register()`, `JobService.createJob()`,
`ApplicationService.updateStatus()`, `NotificationService.notify()`. If a later step throws (for
example the history insert fails after the status update), the whole unit rolls back, so a status can
never exist without its history row.

## 2.5 Docker

| Term | Meaning **[CONCEPT]** |
| --- | --- |
| **Image** | A read-only, layered filesystem snapshot plus metadata (which command to run). Built once, never changes. |
| **Container** | A running instance of an image: image + writable layer + processes. |
| **Dockerfile** | The recipe that builds an image, one instruction per layer. |
| **Multi-stage build** | Several `FROM` stages in one file; only chosen artifacts move forward. Build tools never reach the final image. |
| **Registry** | Where images are stored (Render builds and stores ours). |

**Why Docker here:** the app needs Java 21, Maven and the frontend directories copied into the JAR.
Docker makes that reproducible on Render, on a laptop and on any future host — and keeps the
production image small (JRE only, not the JDK).

### Our Dockerfile, stage by stage **[SRC]** (`Dockerfile`)

```dockerfile
# ---------- stage 1: build ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src

COPY backend/pom.xml backend/pom.xml
RUN mvn -B -f backend/pom.xml dependency:go-offline      # cached dependency layer

COPY backend/src backend/src
COPY assets assets
COPY *.html ./
COPY job-seeker job-seeker
COPY employer employer
COPY admin admin

RUN mvn -B -f backend/pom.xml -DskipTests package        # → backend/target/*.jar

# ---------- stage 2: runtime ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app app \
    && chown -R app:app /app

COPY --from=build --chown=app:app /src/backend/target/*.jar app.jar

USER app
ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
```

| Instruction | Why it is there |
| --- | --- |
| `FROM maven:…temurin-21 AS build` | The build needs Maven **and** a JDK 21 |
| `COPY backend/pom.xml` + `dependency:go-offline` | Dependencies download in their own layer; editing a `.java` file does not re-download them |
| `COPY backend/src`, `assets`, `*.html`, role folders | `pom.xml` copies `../assets`, `../job-seeker`, `../employer`, `../admin` and root `*.html` into `static/`; the build context must therefore be the **repository root** (`docker build -t enuvex .`) |
| `-DskipTests package` | Tests need a database; they run locally/CI, not in the image build |
| `FROM eclipse-temurin:21-jre` | Runtime only — no compiler, smaller image |
| `groupadd/useradd`, `USER app` | The process runs **non-root** |
| `COPY --from=build … *.jar app.jar` | Only the executable JAR moves forward (`*.jar.original` does not match) |
| `ENV PORT=8080`, `MaxRAMPercentage=75` | Render injects `$PORT`; the JVM must stay inside the container memory limit |
| `ENTRYPOINT ["sh","-c","exec java $JAVA_OPTS -jar app.jar"]` | `sh -c` expands `$JAVA_OPTS`; `exec` replaces the shell so Java receives signals (clean shutdown) |

**Why multi-stage:** the final image contains no Maven, no JDK, no `~/.m2` cache and no source — only
a JRE and one JAR. Smaller image → faster pulls, smaller attack surface.

**`.dockerignore`** keeps secrets and junk out of the image: `.git`, `backend/.env`, `backend/.env.*`,
`**/target`, `**/*.md`, `mobile`, `**/node_modules`.

**Environment variables into the container:** the app reads them through Spring placeholders
(`${DB_URL}`, `${JWT_SECRET}`, …) in `application.yml`; Render stores the values in the service's
Environment tab. Nothing is baked into the image.

**Image vs container in one sentence:** the image is the **recipe and ingredients** (immutable); the
container is the **meal being served** (a running process). Render's free tier stops the container
when idle, which is exactly why uploaded images live in PostgreSQL
(`V2__store_uploads_in_database.sql`) instead of the container disk.

## 2.6 Other technologies found in the repository

| Item | Evidence **[SRC]** | Notes for the panel |
| --- | --- | --- |
| **HTML5** | 36 pages: root pages, 14 `job-seeker/*`, 10 `employer/*`, 10 `admin/*` | Semantic sections, forms, shared shell |
| **CSS3** | `assets/css/style.css` (1661 lines), `landing.css`, `auth.css`, `enuvex-role.css`, `jsm-map.css`, `assets/brand/brand.css` | Brand palette navy `#102B4C`, green `#2FA247`; responsive |
| **JavaScript (no framework)** | `assets/js/api.js`, `layout.js`, `role-app.js`, `jsm-map.js`, `jsm-match.js`, `jsm-inbox.js`, `landing.js`, `main.js` | `fetch`, `Promise`, `async/await`, `localStorage`, DOM APIs |
| **Maven** | `backend/pom.xml` | `spring-boot-maven-plugin`, compiler `release 21`, Lombok processor, `<resources>` copy frontend into `static/` |
| **JWT (JJWT 0.12.5)** | `service/JwtService.java` | HS256, claims `sub`, `userId`, `userType`, `iat`, `exp` |
| **Flyway** | `spring.flyway.*`, V1–V9 | `baseline-on-migrate`, `clean-disabled: true` |
| **Render** | `docs/final-release/INSTALLATION_AND_DEPLOYMENT.md`; live service | Docker web service, auto-deploy `main`, `$PORT`, free plan |
| **Supabase** | Render env `DB_URL`; `backend/.env.example` | PostgreSQL 17, schema `enuv`, TLS required |
| **Leaflet 1.9.4 / OSM** | `assets/js/jsm-map.js` (`LEAFLET_VERSION = '1.9.4'`, unpkg CDN) | Tiles come from `GET /api/geo/map-config` |
| **Lombok** | `@Getter @Setter @Builder @RequiredArgsConstructor` | `@Builder.Default` is **required** for non-null defaults (documented in `User`, `JobApplication`, `EmployerProfile`) |
| **HikariCP** | `spring.datasource.hikari` | Pool size 10, `minimum-idle: 2`, `connection-timeout: 30000` |
| **Jakarta Validation** | `spring-boot-starter-validation` | Bean validation on request bodies |
| **Capacitor 8** | `mobile/package.json`, `mobile/capacitor.config.json` | Wraps the same pages into an app; not a separate codebase |
| **GitHub Actions** | `.github/workflows/keep-alive.yml`, `android.yml` | Health ping every 10 minutes; Android build |
---

# PART 3 — DATABASE STRUCTURE AND DATA MODEL

Everything in this part is **[DB]** unless labelled otherwise: it comes from
`backend/src/main/resources/db/migration/V1`–`V9`, which are exactly what Flyway applies to the
Supabase database (schema `enuv`). 17 application tables + Flyway's own `flyway_schema_history`.

## 3.1 Table catalogue

### 3.1.1 `users` (V1)

| | |
| --- | --- |
| Purpose | One row per account, shared by all three roles |
| Primary key | `id BIGSERIAL` |
| Important columns | `email VARCHAR(255) UNIQUE NOT NULL`, `password_hash VARCHAR(255) NOT NULL`, `user_type VARCHAR(50) NOT NULL` (`JOB_SEEKER`/`EMPLOYER`/`ADMIN`), `is_active BOOLEAN DEFAULT TRUE`, `is_verified BOOLEAN DEFAULT FALSE`, `created_at`, `updated_at` |
| Foreign keys | none (it is the parent) |
| Relationships | 1:1 with `job_seeker_profiles` or `employer_profiles`; 1:N with `notifications`, `activity_log`, `reports`, `audit_logs` |
| Used by | Login, registration, role checks, suspension, notifications |

### 3.1.2 `job_seeker_profiles` (V1)

| | |
| --- | --- |
| Purpose | Structured seeker profile used by matching |
| Primary key | `id` |
| Foreign key | `user_id BIGINT UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE` |
| Important columns | `full_name`, `municipality VARCHAR(50) NOT NULL`, `barangay`, `education_level`, `course_field`, `work_experience TEXT`, `certifications TEXT`, `employment_type_preference`, `preferred_work_schedule`, `availability`, `expected_salary_min/max DECIMAL(10,2)`, `skills TEXT`, `profile_photo` |
| Relationships | 1:1 `users`; 1:N `job_applications`, `saved_jobs`, `skill_learning_interests` |
| Used by | Registration, profile page, matching engine, skills gap analysis |

### 3.1.3 `employer_profiles` (V1, `verification_status` added in V8)

| | |
| --- | --- |
| Purpose | Company profile and verification state |
| Primary key | `id` |
| Foreign key | `user_id BIGINT UNIQUE NOT NULL REFERENCES users(id) ON DELETE CASCADE` |
| Important columns | `business_name NOT NULL`, `employer_name NOT NULL`, `business_type NOT NULL`, `municipality NOT NULL`, `barangay`, `business_address TEXT`, `business_description TEXT`, `logo`, `verification_status VARCHAR(30) NOT NULL DEFAULT 'UNVERIFIED'` |
| Relationships | 1:1 `users`; 1:N `job_posts` |
| Used by | Employer profile, admin verification, job posting |

### 3.1.4 `job_posts` (V1, extended by V4 and V8)

| | |
| --- | --- |
| Purpose | A vacancy |
| Primary key | `id` |
| Foreign key | `employer_id BIGINT NOT NULL REFERENCES employer_profiles(id) ON DELETE CASCADE` |
| Important columns | `job_title NOT NULL`, `job_category NOT NULL`, `job_description TEXT NOT NULL`, `responsibilities TEXT NOT NULL`, `required_skills TEXT`, `education_requirement`, `experience_requirement`, `certifications TEXT`, `salary_min/max DECIMAL(10,2)`, `employment_type`, `work_schedule`, `available_positions INT DEFAULT 1`, `municipality NOT NULL`, `barangay`, `job_location`, `is_active BOOLEAN DEFAULT TRUE`, `latitude/longitude DOUBLE PRECISION`, `municipality_code VARCHAR(10)`, `barangay_code VARCHAR(10)`, `moderation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_REVIEW'` |
| Constraints | `job_posts_pin_complete` (V4): coordinates absent or both valid; `moderation_status` backfilled to `APPROVED` for pre-V8 rows, then made `NOT NULL` |
| Relationships | N:1 `employer_profiles`; 1:N `job_applications`, `saved_jobs`, `suspicious_listings` |
| Used by | Posting, search, map, matching, moderation, analytics |

### 3.1.5 `job_applications` (V1, statuses renamed in V6)

| | |
| --- | --- |
| Purpose | A seeker's application to a post |
| Primary key | `id` |
| Foreign keys | `job_seeker_id → job_seeker_profiles(id)`, `job_post_id → job_posts(id)`, both `ON DELETE CASCADE` |
| Important columns | `applied_at`, `application_status VARCHAR(50) NOT NULL DEFAULT 'SUBMITTED'`, `match_percentage DECIMAL(5,2)`, `updated_at` |
| Constraint | `unique_application (job_seeker_id, job_post_id)` — you cannot apply twice |
| Relationships | N:1 seeker and post; 1:N `application_status_history`; 1:1 `application_interviews` |
| Used by | Applications, applicant lists, analytics |

### 3.1.6 `saved_jobs` (V1)

`id`, `job_seeker_id`, `job_post_id`, `saved_at`; `unique_saved_job (job_seeker_id, job_post_id)`.
Bookmarks on the seeker dashboard.

### 3.1.7 `notifications` (V1, extended by V6)

`id`, `user_id → users(id)`, `message TEXT NOT NULL`, `title`, `type`, `link`, `reference_type`,
`reference_id`, `is_read BOOLEAN DEFAULT FALSE`, `read_at`, `dedupe_key`, `created_at`.
Unique index `uq_notifications_user_dedupe (user_id, dedupe_key)` — the database itself prevents a
duplicate notification for the same event.

### 3.1.8 `application_status_history` (V6)

`id`, `application_id → job_applications(id) ON DELETE CASCADE`, `previous_status`, `new_status`,
`event_type` (`SUBMITTED`, `STATUS_CHANGED`, `INTERVIEW_SCHEDULED`, `INTERVIEW_RESCHEDULED`,
`INTERVIEW_CANCELLED`, `WITHDRAWN`), `actor_user_id`, `actor_role`, `actor_name`, `message`,
`created_at`. Append-only: the service only inserts; there is no update or delete endpoint.

### 3.1.9 `application_interviews` (V6)

`id`, `application_id ... UNIQUE`, `interview_at NOT NULL`, `interview_type`, `location`,
`meeting_link`, `instructions`, `employer_message`, `status DEFAULT 'SCHEDULED'`, `created_by`,
timestamps. One row per application; a reschedule overwrites the row and records the change in the
history table.

### 3.1.10 `uploaded_files` (V2)

`filename VARCHAR(255) PRIMARY KEY`, `content_type`, `size_bytes INT NOT NULL`, `data BYTEA NOT NULL`,
`created_at TIMESTAMPTZ`. Profile photos and logos are stored **in the database**, because Render's
free filesystem is ephemeral. Served by `FilesController` at `/uploads/{filename}`.

### 3.1.11 `learning_resources` (V7) and `skill_learning_interests` (V7)

- `learning_resources`: admin-curated courses (`skill_name`, `skill_key`, `title`, `provider`, `url`,
  `cost`, `is_free`, `is_online`, `duration`, `description`, `availability`, `verified_at`,
  `is_active`).
- `skill_learning_interests`: a seeker's private "skills I want to learn" list
  (`seeker_profile_id → job_seeker_profiles`, `skill_name`, `skill_key`,
  `unique_learning_interest (seeker_profile_id, skill_key)`). It never edits the profile by itself.

### 3.1.12 `reports` (V8)

`id`, `reporter_id → users(id) NOT NULL`, `reported_target_type` (`JOB_POSTING`/`EMPLOYER`/`USER`),
`reported_target_id BIGINT`, `category` (`FRAUD_OR_SCAM`, `MISLEADING_INFORMATION`, `FAKE_EMPLOYER`,
…), `description TEXT NOT NULL`, `status DEFAULT 'OPEN'`, `admin_notes`, `resolved_by_admin_id`,
`resolved_at`, `is_duplicate`. A report never deletes or suspends anything by itself — an
administrator decides.

### 3.1.13 `suspicious_listings` (V8)

`id`, `job_post_id → job_posts(id) ON DELETE CASCADE`, `flagged_reason TEXT`, `triggered_rule`
(`DUPLICATE_TITLE`, `DUPLICATE_DESCRIPTION`, `SAME_TITLE_AND_LOCATION`, `MISSING_REQUIRED_INFORMATION`,
`REPEATED_REJECTED_LISTING`, `SUSPICIOUS_PAYMENT_REQUEST`), `status`, `flagged_at`, `dismissed`,
`dismissed_at`, `dismiss_reason`, `flagged_by_admin_id`. Partial unique index
`uq_suspicious_listing_open_rule` guarantees one live flag per rule per listing.

### 3.1.14 `audit_logs` (V8)

`id`, `action_type`, `admin_user_id → users(id) NOT NULL`, `target_type`, `target_id`, `reason`,
`previous_state`, `new_state`, `created_at`. Written by `AdminController.audit()` using the
administrator from the security context — never an id sent by the browser.

### 3.1.15 `activity_log` (V1)

`id`, `user_id` (nullable, `ON DELETE SET NULL`), `action_type`, `description`, `ip_address`,
`user_agent`, `created_at`.

### 3.1.16 `rate_limit_counters` (V9)

`bucket_key VARCHAR(200) PRIMARY KEY`, `window_start BIGINT`, `hits INT`, `updated_at`. Fixed-window
counters; stored in PostgreSQL so a restart does not reset the budget.

## 3.2 ERD **[DB]**

```mermaid
erDiagram
    USERS ||--o| JOB_SEEKER_PROFILES : "account has one seeker profile"
    USERS ||--o| EMPLOYER_PROFILES  : "account has one employer profile"
    EMPLOYER_PROFILES ||--o{ JOB_POSTS : "posts"
    JOB_SEEKER_PROFILES ||--o{ JOB_APPLICATIONS : "applies"
    JOB_POSTS ||--o{ JOB_APPLICATIONS : "receives"
    JOB_SEEKER_PROFILES ||--o{ SAVED_JOBS : "saves"
    JOB_POSTS ||--o{ SAVED_JOBS : "is saved"
    JOB_APPLICATIONS ||--o{ APPLICATION_STATUS_HISTORY : "has events"
    JOB_APPLICATIONS ||--o| APPLICATION_INTERVIEWS : "has interview"
    USERS ||--o{ NOTIFICATIONS : "receives"
    USERS ||--o{ REPORTS : "reports"
    JOB_POSTS ||--o{ SUSPICIOUS_LISTINGS : "can be flagged"
    USERS ||--o{ AUDIT_LOGS : "administrator writes"
    JOB_SEEKER_PROFILES ||--o{ SKILL_LEARNING_INTERESTS : "wants to learn"
    USERS ||--o{ ACTIVITY_LOG : "produces"

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar user_type
        boolean is_active
    }
    JOB_SEEKER_PROFILES {
        bigint id PK
        bigint user_id FK
        varchar municipality
        varchar barangay
        text skills
        text work_experience
    }
    EMPLOYER_PROFILES {
        bigint id PK
        bigint user_id FK
        varchar business_name
        varchar municipality
        varchar verification_status
    }
    JOB_POSTS {
        bigint id PK
        bigint employer_id FK
        varchar job_title
        varchar municipality
        varchar barangay_code
        double latitude
        double longitude
        varchar moderation_status
        boolean is_active
    }
    JOB_APPLICATIONS {
        bigint id PK
        bigint job_seeker_id FK
        bigint job_post_id FK
        varchar application_status
        decimal match_percentage
    }
    APPLICATION_STATUS_HISTORY {
        bigint id PK
        bigint application_id FK
        varchar new_status
        varchar event_type
        timestamp created_at
    }
    NOTIFICATIONS {
        bigint id PK
        bigint user_id FK
        varchar type
        varchar dedupe_key
        boolean is_read
    }
    REPORTS {
        bigint id PK
        bigint reporter_id FK
        varchar status
    }
    SUSPICIOUS_LISTINGS {
        bigint id PK
        bigint job_post_id FK
        varchar triggered_rule
    }
    AUDIT_LOGS {
        bigint id PK
        bigint admin_user_id FK
        varchar action_type
    }
```

**In simple language:** a `users` row is the login. It owns exactly one *profile* — either a seeker
profile or an employer profile. Employers own job posts. Seekers create applications to those posts.
Each application has an append-only history and at most one interview. Everything a person is told
about happens through `notifications`. Administrators write `audit_logs`, and users write `reports`
that an administrator resolves.

## 3.3 The ten concepts, using our own schema

1. **Primary key [DB]** — `job_posts.id BIGSERIAL PRIMARY KEY`. Every row has one unique id; `BIGSERIAL`
   is a sequence-backed 64-bit integer. `uploaded_files.filename` is a *natural* primary key.
2. **Foreign key [DB]** — `job_posts.employer_id REFERENCES employer_profiles(id)`. The database
   refuses a post whose employer does not exist.
3. **One-to-one [DB]** — `job_seeker_profiles.user_id BIGINT UNIQUE REFERENCES users(id)`: the `UNIQUE`
   makes it one-to-one, not one-to-many. Mapped in Java with `@OneToOne`.
4. **One-to-many [DB]** — one `employer_profiles` row has many `job_posts` rows
   (`JobPost.employer` is `@ManyToOne`). Also users → notifications, applications → history.
5. **Many-to-many [DB]** — the schema has **no direct many-to-many table**. It is modelled *through*
   two one-to-many relations: a seeker and a post are connected by `job_applications` (and by
   `saved_jobs`). This is the standard resolution of an M:N relationship with an associative table —
   and it is better here because the association carries data (`application_status`,
   `match_percentage`, `applied_at`).
6. **Normalization [CONCEPT + DB]** — the design is in third normal form for the entities we store:
   each table holds facts about one thing; `job_posts` does not repeat the employer's business name,
   it stores `employer_id`; `notifications` does not repeat the user's email. Deliberate
   denormalization exists in two places, both documented in the migrations: `actor_name` in
   `application_status_history` (so history needs no joins and survives a profile rename) and
   `municipality`/`barangay` text on `job_posts` next to the PSGC codes (so a post keeps its
   human-readable place even if the reference data changes).
7. **Referential integrity [DB]** — `ON DELETE CASCADE` on profiles→posts→applications→history means
   deleting an account removes its dependants cleanly; `ON DELETE SET NULL` on `audit_logs`-style
   references (e.g. `activity_log.user_id`) keeps history after a user is removed.
8. **Constraints [DB]** — `NOT NULL`, `UNIQUE`, `CHECK`, foreign keys, and defaults
   (`is_active DEFAULT TRUE`, `moderation_status DEFAULT 'PENDING_REVIEW'`).
9. **Indexing [DB]** — 30+ indexes across the migrations, e.g. `idx_job_posts_active_municipality`,
   `idx_job_applications_job`, `idx_notifications_user_read`, `idx_reports_status`,
   `idx_rate_limit_updated`. Rationale (V5): search and matching read `is_active`, `municipality`,
   `employment_type`, `salary_max`, and the filters group on the same columns.
10. **Transactions [SRC]** — `@Transactional` service methods wrap multi-table writes. Example:
    `ApplicationService.updateStatus()` writes `job_applications`, `application_status_history` and
    `notifications` in one transaction.

## 3.4 Example database workflows (real tables, real code)

**1. A job seeker registers** — `UserService.register()` **[SRC]**
```
BEGIN
  SELECT exists(email)                     → users
  INSERT INTO users (email, password_hash, user_type)      → id = 7
  INSERT INTO job_seeker_profiles (user_id, full_name, municipality, skills, …)
COMMIT
```
Uploaded photo → `INSERT INTO uploaded_files (filename, content_type, size_bytes, data)`.

**2. An employer registers** — same method, employer branch **[SRC]**
```
BEGIN
  INSERT INTO users (… user_type='EMPLOYER')
  INSERT INTO employer_profiles (… verification_status='UNVERIFIED')
  for each admin: INSERT INTO notifications (… dedupe_key='employer-7-verification')
COMMIT
```

**3. An employer posts a job** — `JobService.createJob()` **[SRC]**
```
INSERT INTO job_posts (employer_id, job_title, …, municipality, barangay_code, latitude, longitude,
                       moderation_status='PENDING_REVIEW', is_active=true)
→ SuspiciousListingService.evaluate(job) → possible INSERT INTO suspicious_listings
```
On the deployed `main` branch there is an extra step (`autoApproveIfClean`) — see §13.3.

**4. An administrator approves it** — `AdminController.approveJobPost()` **[SRC]**
```
UPDATE job_posts SET moderation_status='APPROVED'
INSERT INTO audit_logs (action_type='JOB_POST_APPROVED', prev='PENDING_REVIEW', new='APPROVED')
INSERT INTO notifications (employer, 'JOB_POST_APPROVED', dedupe_key='job-approved-54')
→ JobService.announceApprovedJob() → notifications to matching seekers (≥60 % match, max 50)
```

**5. A seeker applies** — `JobService.applyForJob()` **[SRC]**
```
SELECT job … (must be is_active AND moderation_status='APPROVED')
INSERT INTO job_applications (job_seeker_id, job_post_id, application_status='SUBMITTED',
                              match_percentage=<computed>)
INSERT INTO application_status_history (new_status='SUBMITTED', event_type='SUBMITTED', actor_role='JOB_SEEKER')
INSERT INTO notifications  (seeker  'APPLICATION_SUBMITTED', dedupe 'app-<id>-submitted')
INSERT INTO notifications  (employer 'APPLICATION_RECEIVED', dedupe 'app-<id>-received')
```
`unique_application` turns a double submission into a clean 400 ("Already applied for this job").

**6. An employer updates the status** — `ApplicationService.updateStatus()` **[SRC]**
```
check TRANSITIONS[current] contains target  (static EnumMap)
UPDATE job_applications SET application_status=…
INSERT INTO application_status_history (previous, new, 'STATUS_CHANGED', actor_role='EMPLOYER')
INSERT INTO notifications (seeker, 'APPLICATION_STATUS', dedupe 'app-<id>-h<historyId>')
```

**7. A notification is generated** — `NotificationService.notify()` **[SRC]**
```
INSERT INTO notifications (user_id, message, title, type, link, reference_type, reference_id,
                           is_read=false, dedupe_key)
VALUES (…)
ON CONFLICT (user_id, dedupe_key) DO NOTHING
```
The return value (`inserted > 0`) tells the caller whether it was a new notification, which is how
`announceApprovedJob()` stops after 50 real deliveries.

**8. An administrator reviews a report** — `AdminController` **[SRC]**
```
reporter:   INSERT INTO reports (reporter_id, reported_target_type, reported_target_id, category, description)
admin:      UPDATE reports SET status='UNDER_REVIEW' / 'RESOLVED' / 'DISMISSED',
                              admin_notes=…, resolved_by_admin_id=<token>, resolved_at=now()
            INSERT INTO audit_logs (action_type='REPORT_RESOLVED', …)
            INSERT INTO notifications (reporter, 'REPORT_RESOLVED', …)
```
---

# PART 4 — DATA STRUCTURES ACTUALLY USED

Method: searched every Java file for `PriorityQueue`, `ArrayDeque`, `LinkedList`, `Deque<`, `Stack<`,
`TreeMap`, `TreeSet`, `LinkedHashMap`, `Vector<`, `Queue`, and counted `ArrayList`, `HashMap`,
`HashSet`, `List<`, `Set<`, `Map<`, `Comparator`, `sorted(`.

## 4.1 Summary of what exists

| Structure | Count of references (Java) | Where it appears | Average/typical cost **[CONCEPT]** |
| --- | --- | --- | --- |
| `ArrayList` | 128 | almost every service | get O(1), add at end amortised O(1), remove middle O(n) |
| `List<…>` interface | 339 | DTOs, services | depends on implementation |
| `HashMap` | 91 | `ApplicationService` (history by application id), lookups | get/put O(1) average |
| `LinkedHashMap` | 20+ | `GeoService` caches, analytics aggregation, API response maps | O(1) with insertion order kept |
| `HashSet` | 13 | `MatchingEngine.normalizedSkills()`, `splitSkills()` de-duplication | add/contains O(1) average |
| `TreeMap` | 1 | `EmployerAnalyticsService` score distribution | O(log n), keys sorted |
| `TreeSet` | 1 | `SkillsGapService` (sorted municipality names) | O(log n), sorted, unique |
| `EnumMap` | 4 | `MatchingEngine.NEARBY`, `MatchingEngine.COMPATIBLE_TYPES`, `ApplicationService.TRANSITIONS` | array-backed map for enum keys — O(1), very memory efficient |
| `EnumSet` | 1 | allowed status transitions per state | bit-vector — O(1) contains |
| `Comparator` | 79 | sorting job lists, applicant lists, timelines | comparison-based sort O(n log n) |
| `Stream.sorted()` | 16 | ranking, analytics | O(n log n) |
| arrays (`double[]`, `long[]`) | several | `JobService.requireCoordinates()` returns `double[]`; `AdminGeoController` uses `long[]` counters | O(1) indexing |

**Not present [NOT IMPL]:** `LinkedList`, `Queue`, `Deque`, `ArrayDeque`, `PriorityQueue`, `Stack`,
`Vector`, any tree/heap structure written by hand.

## 4.2 ArrayList — the workhorse

```java
// MatchingEngine.calculateMatch(...)
List<MatchCriterionDto> criteria = new ArrayList<>();
criteria.add(skillsCriterion(seeker, job));
criteria.add(locationCriterion(seeker, job));
criteria.add(employmentTypeCriterion(seeker, job));
criteria.add(experienceCriterion(seeker, job));
criteria.add(salaryCriterion(seeker, job));
```

- **What it is [CONCEPT]:** a resizable array; elements are contiguous in memory.
- **Why here:** exactly five criteria are appended and then iterated in order. Index access is O(1),
  iteration is cache-friendly, and there is no insertion in the middle.
- **What it stores:** five `MatchCriterionDto` objects (key, weight, points, score, status, sentence).
- **Advantage:** fast iteration and indexing, low memory overhead.
- **Disadvantage:** inserting/removing in the middle is O(n) (array shifting); it grows by copying.
- **Complexity:** `add` amortised O(1), `get(i)` O(1), `contains` O(n).

Second example: `JobService.rankJobs()` builds `List<JobResponse> ranked` and cuts a page with
`ranked.subList(from, to)`.

## 4.3 HashMap — keyed lookups

```java
// ApplicationService.getSeekerApplications(...)
Map<Long, List<ApplicationStatusHistory>> historyByApplication = new HashMap<>();
for (JobApplication application : applications) {
    historyByApplication.put(application.getId(),
        historyRepository.findByApplicationIdOrderByCreatedAtAscIdAsc(application.getId()));
}
```

- **What it is [CONCEPT]:** an array of buckets indexed by `hashCode`, with collision handling.
- **Why here:** the seeker's application list needs the history of each application. Loading it per
  row would be N+1 queries; a map turns it into one lookup per application.
- **Stores:** application id → ordered list of history rows.
- **Advantage:** O(1) average lookup. **Disadvantage:** no order, and a bad `hashCode` degrades to O(n)
  (not an issue for `Long` keys).
- **Complexity:** `put`/`get` O(1) average, O(n) worst case.

`LinkedHashMap` is used where **insertion order must be preserved**, mostly for JSON payloads and
analytics buckets: `GeoService.municipalitiesByCode`, `AdminGeoController` job counts, and the
`Map<String,Object>` bodies returned by analytics endpoints. Without it, the JSON key order would be
unpredictable and the `scoreDistribution` table would not read from 0 % upward.

`TreeMap` appears once: `EmployerAnalyticsService` groups applicants by score band into
`Map<Integer, Long> scoreDistribution = new TreeMap<>()` so the chart is ordered by score, not by
insertion.

## 4.4 HashSet — de-duplication and membership

```java
// MatchingEngine.splitSkills(...)
Set<String> seen = new HashSet<>();
for (String part : raw.split("[,;\\n\\r•|]+")) {
    String key = normalizeSkill(cleaned);
    if (key.isEmpty() || !seen.add(key)) continue;   // duplicate skill → skipped
    skills.add(cleaned);
}
```

- **What it is [CONCEPT]:** a hash-table-backed set; membership without duplicates.
- **Why here:** an employer might type "Java, java, JAVA". `seen.add()` returns `false` for a value
  already present, so the required-skill list has no duplicate and the denominator of the skills
  score stays honest.
- **Also used:** `normalizedSkills()` builds the seeker's skill set, and the skills analysis services
  de-duplicate skill keys.
- **Advantage:** O(1) membership. **Disadvantage:** no order, no index access.
- **Complexity:** add/contains O(1) average.

`TreeSet` (one place): `SkillsGapService` collects municipality names into a sorted set so the report
is alphabetically ordered without a separate sort.

## 4.5 EnumMap / EnumSet — maps keyed by enums

```java
private static final Map<Municipality, List<Municipality>> NEARBY = new EnumMap<>(Municipality.class);

private static final Map<ApplicationStatus, Set<ApplicationStatus>> TRANSITIONS =
        new EnumMap<>(ApplicationStatus.class);
...
TRANSITIONS.put(ApplicationStatus.SUBMITTED,
    EnumSet.of(ApplicationStatus.REVIEWING, ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED));
```

- **Why:** enum keys are fixed and small, so `EnumMap` stores values in an array — faster and smaller
  than `HashMap`, and it cannot contain an invalid key.
- **In JSM:** the location adjacency table (`NEARBY`) and the application state machine
  (`TRANSITIONS`) are *data*, not `if` chains. That makes the rules readable, testable and impossible
  to forget in one place.

## 4.6 Sorting with Comparator — our ranking mechanism

```java
// JobService.rankingComparator(...) — best match first, newest first on a tie
return Comparator
    .comparingDouble((JobResponse r) -> r.getMatchPercentage() == null ? -1.0 : r.getMatchPercentage())
    .reversed()
    .thenComparing(JobResponse::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
```

- **What it is [CONCEPT]:** `Comparator` is an ordering strategy object; `List.sort()` / `Stream.sorted()`
  use a comparison sort (TimSort) — **O(n log n)**.
- **Why:** the score is computed in Java (it needs the seeker profile and five criteria), so it cannot
  be `ORDER BY` in SQL. With at most 1000 candidates (`MAX_RANKED_JOBS`) this is cheap.
- **Tie-breaking:** defined — `thenComparing(createdAt DESC)`; undisclosed salaries always sort last via
  `Comparator.nullsLast`.
- **Deterministic:** yes, for a fixed dataset — same profile + same posts ⇒ same order.

## 4.7 Structures we do NOT have (say this plainly)

| Structure | Status | Nearest thing in JSM |
| --- | --- | --- |
| Queue (FIFO) | **[NOT IMPL]** no `Queue` interface, no `ArrayDeque`, no `LinkedList` in the backend | Moderation "queue" is a **database query**: `jobPostRepository.countByModerationStatus(PENDING_REVIEW)` and a paged `findByModerationStatus(PENDING_REVIEW, pageable)` |
| PriorityQueue | **[NOT IMPL]** | Matching results are **sorted** with `Comparator`; nothing is a heap |
| Stack | **[NOT IMPL]** | No undo/parse stack; method call stack only |
| LinkedList | **[NOT IMPL]** | `ArrayList` is used instead |
| Heap / Tree | **[NOT IMPL]** (except `TreeMap`/`TreeSet` from the JDK, which are red-black trees) | `TreeMap` for ordered score buckets |
| Graph structure | **[NOT IMPL]** | The municipality adjacency (`NEARBY`) is a hard-coded adjacency *list*, but no graph traversal algorithm runs on it |

---

# PART 5 — QUEUE AND PRIORITY QUEUE

## 5.1 Queue **[CONCEPT]**

A **Queue** is a First-In-First-Out (FIFO) linear structure:
- **enqueue** (offer/add) at the **rear**,
- **dequeue** (poll/remove) from the **front**,
- `peek` reads the front without removing.
- Java `Queue` interface; `ArrayDeque` and `LinkedList` are the usual implementations;
  `PriorityQueue` is a *different* contract (see 5.2).
- **Real-life example:** a line at a barangay hall — the first to arrive is the first served.
- **Complexity:** enqueue O(1), dequeue O(1), peek O(1); searching O(n).

## 5.2 Does JSM implement a Queue? **[SRC]**

**No.** A repository-wide search for `Queue`, `Deque`, `ArrayDeque`, `LinkedList` in
`backend/src/main/java` returns **nothing**. There is no in-memory waiting line anywhere.

### What we *do* have: the moderation "pending queue"

The admin screen calls it a queue, but technically it is:

```
GET /api/admin/job-posts/pending-review
   → AdminController.getPendingReviewJobs()  → jobPostRepository.findByModerationStatus(PENDING_REVIEW, pageable)
   → SELECT * FROM enuv.job_posts WHERE moderation_status = 'PENDING_REVIEW' ORDER BY created_at DESC
```

| Candidate explanation | Is it what we do? |
| --- | --- |
| A real FIFO `Queue` object | **No** — there is no `Queue` in the code |
| A database query filtering `PENDING_REVIEW` | **Yes** — `countByModerationStatus` / `findByModerationStatus` |
| A list sorted by submission date | **Effectively yes** — the page is ordered by `created_at` (newest first), so an older pending post is reachable on a later page |
| A priority ordering | **No** — every pending post has the same priority |

**Truthful panel answer:**

> "We do not use a Queue data structure. The pending-review screen is a filtered query on the
> `job_posts` table (`moderation_status = 'PENDING_REVIEW'`), ordered by creation date and paginated.
> The semantics look FIFO because the query is ordered by `created_at`, but there is no enqueue or
> dequeue in memory. That is a deliberate choice: the queue must survive a restart and be visible to
> every administrator, so it lives in the database (durable, transactional) rather than in a Java
> collection that one instance would lose on redeploy."

## 5.3 Priority Queue **[CONCEPT]**

A **PriorityQueue** is an abstract data type where every element has a priority and the element with
the **highest priority** leaves first, regardless of arrival order. Java's `PriorityQueue` is a
**binary min-heap** by default (`peek`/`poll` return the *smallest* element; pass
`Comparator.reverseOrder()` for a max-heap).

| Operation | Binary heap cost |
| --- | --- |
| insert (`offer`) | O(log n) |
| peek highest priority | O(1) |
| remove highest priority (`poll`) | O(log n) |
| build from n elements (`heapify`) | O(n) |
| search arbitrary element | O(n) |

**Min-heap:** parent ≤ children; the root is the smallest. **Max-heap:** parent ≥ children; the root is
the largest. A **heap** is a complete binary tree stored in an array (`parent i → children 2i+1, 2i+2`).

**Real-life example:** a hospital emergency room — the most critical patient is seen first, not the
one who arrived first.

## 5.4 Does JSM implement a PriorityQueue? **[SRC]**

**No.** There is no `java.util.PriorityQueue`, no heap, and no custom priority structure anywhere in
the backend or frontend.

What exists instead, and why the distinction matters:

| Business need | What the code actually does | Distinction |
| --- | --- | --- |
| Rank jobs by match score | `JobService.rankJobs()` computes scores, then **sorts** the whole filtered list with `Comparator` (`MAX_RANKED_JOBS = 1000`, page cut afterwards) | Sorting is O(n log n) on a bounded list; a heap would only help if we needed the top-k of an unbounded stream. With ≤1000 candidates and pagination by offset, sorting is simpler and gives the **complete** ordered list, which pagination needs |
| Rank applicants | `ApplicationService.comparatorFor("match")` sorts applicants by `matchPercentage` descending | Same reason; the employer screen shows the full list, not just a top-1 |
| Pending moderation | a filtered, date-ordered SQL query | No priority field exists for posts; every pending post is equal |
| Notification delivery | a `dedupe_key` + `ON CONFLICT DO NOTHING` insert, capped at 50 recipients per post | Not a queue: it is a bounded loop over seekers, one insert each |

### The exact truthful answer (memorise this)

> "No — JSM does not implement a Queue or a PriorityQueue. Our moderation queue is a database query on
> `moderation_status = 'PENDING_REVIEW'`. Our match ranking is a sort, not a heap: the engine scores
> the filtered jobs and we order them with a `Comparator`, highest score first and newest first on a
> tie, then paginate. We could use a `PriorityQueue` for a top-k stream, but with a 1000-row cap and
> offset pagination a full sort is correct and simpler, and it keeps the whole ordering rather than
> just the head of it."

### Why the distinction matters to a panel **[CONCEPT]**

- A queue **decides order by arrival**; a priority queue **decides order by priority**; a sort
  **produces an ordered copy** of a finite collection.
- A priority queue does not keep the full order — only the head is guaranteed, so paginating
  "page 1, page 2, page 3" from a heap is awkward; a sorted list supports it directly.
- Database-backed state (our moderation queue) survives restarts and is shared between instances; a
  Java collection does not.
- Claiming a data structure you do not use is the fastest way to lose credibility in a defense. Say
  what the code does, then justify it.
---

# PART 6 — ALGORITHMS USED IN JSM

## 6.1 The matching algorithm — verified against the code **[SRC]**

File: `backend/src/main/java/com/jobskills/service/MatchingEngine.java` (518 lines, one class, no
external service, no random number, no model).

### 6.1.1 Weights (verified — the documentation and the code agree)

```java
public static final double WEIGHT_SKILLS          = 40.0;
public static final double WEIGHT_LOCATION        = 25.0;
public static final double WEIGHT_EMPLOYMENT_TYPE = 15.0;
public static final double WEIGHT_EXPERIENCE      = 10.0;
public static final double WEIGHT_SALARY          = 10.0;
```

| Criterion | Weight | Input from the seeker | Input from the job |
| --- | --- | --- | --- |
| Skills | 40 % | `job_seeker_profiles.skills` | `job_posts.required_skills` |
| Location | 25 % | `municipality`, `barangay` | `municipality`, `barangay` |
| Employment type | 15 % | `employment_type_preference` | `employment_type` |
| Experience | 10 % | `work_experience` (free text, parsed) | `experience_requirement` (free text, parsed) |
| Salary | 10 % | `expected_salary_min/max` | `salary_min/max` |

### 6.1.2 The final formula (this is the part panels probe)

```
applicable weight = Σ weight of the criteria that CAN be judged
earned points     = Σ (weight × criterionScore / 100) for those criteria

overall % = earned points / applicable weight × 100        (clamped 0–100, rounded to 1 decimal)
```

From the code:

```java
double applicable = 0, earned = 0;
boolean complete = true;
for (MatchCriterionDto criterion : criteria) {
    if (criterion.isApplicable()) { applicable += criterion.getWeight(); earned += criterion.getEarnedPoints(); }
    else { complete = false; }
}
double overall = applicable > 0 ? (earned / applicable) * 100.0 : 0.0;
```

**Missing data is removed from the denominator.** It is never a free 100 and never an unfair 0. The
response also returns `applicableWeight`, `earnedPoints` and `complete`, so the interface can say the
score is based on a subset.

### 6.1.3 Each criterion, exactly as coded

**Skills (40)** — `skillsCriterion()`
- Job lists no skills → **unavailable**.
- Otherwise `score = matched / required × 100` (skills compared on a normalised key: lower-case,
  whitespace collapsed, edge punctuation trimmed). Exact string match after normalisation — **not**
  fuzzy, no synonyms.
- Seeker with no skills → score 0 (the requirement is real and unmet).
- Status: all matched `MATCH`, some `PARTIAL`, none `NONE`.

**Location (25)** — `locationCriterion()`
| Situation | Score | Points |
| --- | --- | --- |
| Same municipality **and** same barangay | 100 | 25.0 |
| Same municipality, different barangay | 80 | 20.0 |
| Neighbouring municipality (`NEARBY` land-border table) | 50 | 12.5 |
| Outside the area | 10 | 2.5 |
| Municipality missing on either side | unavailable | — |

`NEARBY`: Basud↔Daet; Daet↔Basud, Vinzons, Labo; Vinzons↔Daet, Labo; Labo↔Daet, Vinzons, Basud.

**Employment type (15)** — `employmentTypeCriterion()`
Exact match 100; compatible type 60 (`FULL_TIME`→`CONTRACT`, `PART_TIME`→`CONTRACT`/`TEMPORARY`,
`CONTRACT`→all others, `TEMPORARY`→`CONTRACT`/`PART_TIME`); incompatible 0; either side missing →
unavailable.

**Experience (10)** — `experienceCriterion()`
- Job text parsed: "no experience", "entry level", "fresh graduate", "any", "0" ⇒ requirement 0 years
  (score 100). A number (or "2-3 years") ⇒ minimum years; reversed ranges are swapped.
- Seeker years: explicit "N years" in `work_experience` wins; a non-empty work history with no number
  counts as **1 year**; empty ⇒ 0.
- Seeker ≥ required ⇒ 100; 0 < seeker < required ⇒ `seekerYears / required × 100`; seeker 0 ⇒ 0.

**Salary (10)** — `salaryCriterion()`
Only positive values count. Missing on either side ⇒ unavailable.
| Situation | Score |
| --- | --- |
| Job lower bound ≥ seeker minimum | 100 |
| Ranges overlap | `50 + 50 × (overlap / job range)` |
| Job starts below minimum but is open-ended | 60 |
| Job maximum < seeker minimum, or whole range above seeker maximum | 0 |

### 6.1.4 Bands

| % | Classification |
| --- | --- |
| ≥ 90 | Excellent Match |
| 75–89.9 | Strong Match |
| 60–74.9 | Good Match |
| 40–59.9 | Partial Match |
| < 40 | Low Match |

`MatchingEngine.classification()` and `minimumScoreForBand()` are the single source of these bands;
`GET /api/jobs?matchBand=strong` and `minMatchScore=75` both use them.

### 6.1.5 Full worked example (fictional data, same arithmetic as the code)

**Seeker:** skills `Java, SQL, Customer Service`; municipality `DAET`, barangay `Barangay V`;
employment preference `FULL_TIME`; work experience `"3 years as a service crew"`; expected salary
₱12,000–₱18,000.

**Job:** `Restaurant Crew`; required skills `Customer Service, Cash Handling`; municipality `DAET`,
barangay `Barangay VII`; `FULL_TIME`; experience `"no experience required"`; salary ₱11,000–₱14,000.

| Criterion | Calculation | Score | Points |
| --- | --- | --- | --- |
| Skills | 1 of 2 required found → 1/2 × 100 | 50.0 | 40 × 50/100 = **20.0** |
| Location | same municipality, different barangay | 80.0 | 25 × 80/100 = **20.0** |
| Employment type | exact `FULL_TIME` | 100.0 | 15 × 100/100 = **15.0** |
| Experience | requirement 0 years | 100.0 | 10 × 100/100 = **10.0** |
| Salary | job min 11,000 < seeker min 12,000; job max 14,000 ≥ 12,000; overlap = 14,000−12,000 = 2,000; span = 3,000 → ratio 0.667 → 50 + 33.3 | 83.3 | 10 × 83.3/100 = **8.3** |

```
applicable = 40 + 25 + 15 + 10 + 10 = 100
earned     = 20.0 + 20.0 + 15.0 + 10.0 + 8.3 = 73.3
overall    = 73.3 / 100 × 100 = 73.3 %   →  "Good Match"
```

**Second example where data is missing** (same seeker, a job with no salary and no employment type):

```
skills 20.0 + location 20.0 + experience 10.0 = 50.0 earned
applicable = 40 + 25 + 10 = 75
overall = 50.0 / 75 × 100 = 66.7 %  → "Good Match", complete = false
```
This is the case to explain if the panel asks "does a job without a salary get a lower score?" — it
gets a score **out of a smaller denominator**, shown with a note that salary was left out.

### 6.1.6 Pseudocode (the whole engine, one screen)

```
function calculateMatch(seeker, job):
    criteria = [skills(seeker, job), location(seeker, job), employmentType(seeker, job),
                experience(seeker, job), salary(seeker, job)]
    applicable = 0; earned = 0; complete = true
    for c in criteria:
        if c.applicable: applicable += c.weight; earned += c.points
        else:            complete = false
    overall = applicable > 0 ? clamp(earned / applicable * 100) : 0
    return { overall, classification(overall), criteria, complete,
             matchedSkills, missingSkills, applicableWeight, earnedPoints }
```

### 6.1.7 Deterministic? Fair? Ties? Missing data?

| Panel question | Answer |
| --- | --- |
| Is it deterministic? | **Yes.** Pure arithmetic over stored values; no randomness, no time, no external call, no learning. Same profile + same post ⇒ identical percentage every run and in every screen. |
| Are ties ordered? | **Yes.** `rankJobs()` ties break on `createdAt DESC` (newest first); applicant ties keep provider order then the page's own comparator. |
| Is it fair? | It is **transparent** — every criterion returns its weight, points and a sentence. It cannot judge soft skills, portfolio quality or interview performance, and it trusts free-text input. We do not claim fairness in an employment-law sense; we claim explainability. |
| Which factors are **not** in the score? | Education level, certifications, work schedule, availability, business type/industry, employer verification status, distance in km, applicant volume, and any popularity/behaviour signal. Education is displayed and filterable but **not weighted** (an early README claimed it was; the code does not — see §13.4). |
| Can weights be changed? | Yes — they are `public static final` constants in one class and all callers use that class, so changing a weight cannot make two screens disagree. |

### 6.1.8 Where the same number comes from everywhere

`MatchingEngine` is the only place a score is calculated. Callers: `JobService.mapToResponse()` (job
lists, detail, map), `JobService.applyForJob()` (stored in `job_applications.match_percentage`),
`ApplicationService.toResponse/toDetail/mapToApplicantDto` (seeker tracker, employer applicants),
`AdminMatchingService`, `EmployerAnalyticsService`. One formula ⇒ the seeker, the employer and the
admin always see the same percentage.

## 6.2 Filtering and searching **[SRC]**

`JobService.buildSpecification()` builds a JPA `Specification` (a criteria query) with these
predicates:

| Filter | SQL equivalent |
| --- | --- |
| always | `is_active = true AND moderation_status = 'APPROVED'` |
| municipality | `municipality = ?` |
| barangay | `LOWER(barangay) LIKE '%?%'` |
| category | `job_category = ?` |
| skills | `LOWER(required_skills) LIKE '%?%'` |
| minSalary | `salary_max >= ?` |
| maxSalary | `salary_min <= ?` |
| employmentType / workSchedule | `= ?` |
| experience / education | `LOWER(col) LIKE '%?%'` |

- **Complexity:** a database index scan / sequential scan depending on selectivity; `LIKE '%…%'`
  cannot use a normal B-tree index (stated as a limitation, `SECURITY_AND_LIMITATIONS.md` §3).
- **Pagination:** `PageRequest.of(page, size)` with `size` clamped to **1..100** (`MAX_PAGE_SIZE`).

## 6.3 Sorting and ranking **[SRC]**

| Endpoint | Ordering |
| --- | --- |
| `GET /api/jobs` (default) | `createdAt DESC` (server-side `Sort`) |
| `GET /api/jobs?sortBy=salaryMax` | `salary_max`, nulls last, then `createdAt DESC` |
| `GET /api/jobs?sortBy=matchPercentage` or with a band/minimum | score of the **whole filtered set** computed, list sorted, then paged (`rankJobs`, cap 1000) |
| `GET /api/job-seekers/recommended` | score desc, newest first on a tie |
| `GET /api/applications/job/{id}/applicants?sortBy=match` | score desc (`comparatorFor`) |
| Notifications | `created_at DESC` |
| Timeline | `created_at ASC, id ASC` |

Only `createdAt, jobTitle, salaryMin, salaryMax, availablePositions` are accepted as `sortBy` in
`resolveSort()`; anything else falls back to `createdAt`, which prevents SQL injection through the
sort parameter.

## 6.4 Other algorithms in the system

| # | Algorithm | Where | Notes |
| --- | --- | --- | --- |
| 1 | **Match score** | `MatchingEngine` | §6.1 |
| 2 | **Skill parsing/normalisation** | `MatchingEngine.splitSkills()`, `normalizeSkill()` | split on `, ; newline • \|`, collapse spaces, trim edge punctuation, lower-case, de-duplicate with `HashSet`. O(total characters) |
| 3 | **Experience parsing** | `MatchingEngine.parseRequirement()`, `seekerYears()` | regex `(\d+(\.\d+)?)\s*(?:\+\s*)?(?:years?\|yrs?)`, plus a token set for "no experience"/"entry level"/"fresh graduate". O(length of text) |
| 4 | **Job moderation** | `ModerationStatus` + `AdminController` + `SuspiciousListingService` | 4-state machine; deterministic rules (below) |
| 5 | **Suspicious-listing detection** | `SuspiciousListingService` | 6 named rules: `DUPLICATE_TITLE`, `DUPLICATE_DESCRIPTION`, `SAME_TITLE_AND_LOCATION`, `MISSING_REQUIRED_INFORMATION`, `REPEATED_REJECTED_LISTING`, `SUSPICIOUS_PAYMENT_REQUEST` (keyword scan). Flags only — never deletes |
| 6 | **Application lifecycle** | `ApplicationService.TRANSITIONS` (EnumMap of EnumSet) | a state machine: transition allowed only if the target is in the current state's set |
| 7 | **Notifications** | `NotificationService.notify()` | idempotent insert (`ON CONFLICT DO NOTHING` on `(user_id, dedupe_key)`); per-post fan-out capped at 50 seekers with match ≥ 60 % |
| 8 | **Distance** | `GeoService.distanceKm()` | **Haversine** great-circle distance, Earth radius 6371.0088 km |
| 9 | **Near Me** | `JobService.searchJobsNear()`, `searchJobsMap()` | compute distance for every active approved job with a pin, filter by radius (default 25 km, allowed 0–500), sort ascending by distance |
| 10 | **Map markers** | `JobService.searchJobsMap()` | only jobs with both coordinates; count of unpinned jobs reported separately; hard cap 500 markers (`truncated` flag) |
| 11 | **Point-in-polygon validation** | `GeoService.validate()` / `insideOrNear()` | ray-casting over the municipality/barangay polygons with a tolerance in metres for simplified coastlines |
| 12 | **Skills gap / demand / simulation** | `SkillsGapService`, `SkillsDemandService`, `SkillsAnalyticsService` | aggregate skill frequency across posts, per municipality and employment type; "what if I learn X" recomputes match against real posts |
| 13 | **Analytics** | `EmployerAnalyticsService` | funnel counts, response-time averages, score distribution (`TreeMap`), geographic grouping |
| 14 | **Rate limiting** | `RateLimiter` + `JdbcRateLimitStore` | fixed-window counter: `windowStart = now - (now % windowSeconds)`, increment per `(action, clientKey)` |
| 15 | **CSV export** | `EmployerController` `/analytics/export` | builds CSV, neutralises formula-injection prefixes (`= + - @`, tab, CR) |

### Haversine, explained **[SRC]**

```java
double dLat = toRadians(lat2 - lat1), dLng = toRadians(lng2 - lng1);
double a = sin(dLat/2)^2 + cos(lat1)*cos(lat2)*sin(dLng/2)^2;
return 6371.0088 * 2 * atan2(sqrt(a), sqrt(1 - a));   // kilometres
```

It is accurate to ~0.5 % for distances that matter here (a few km), much simpler than Vincenty, and
ignores roads — the answer is "straight-line distance", which the UI labels as such.

---

# PART 7 — MAPPING AND GEOGRAPHIC SYSTEM

## 7.1 The technology, verified **[SRC]**

| Item | Evidence |
| --- | --- |
| Library | Leaflet **1.9.4**, loaded dynamically from `https://unpkg.com/leaflet@1.9.4/...` by `assets/js/jsm-map.js` (`ensureLeaflet()`) |
| Clustering | `leaflet.markercluster` **1.5.3** (optional: if it fails to load, markers still draw) |
| Base map | OpenStreetMap-compatible tiles; URL comes from the backend (`GET /api/geo/map-config`), default `https://tile.openstreetmap.org/{z}/{x}/{y}.png` (`application.yml` → `jsm.map.tile-url`) |
| Attribution | `jsm.map.attribution`, default "© OpenStreetMap contributors" |
| Zoom range | `jsm.map.min-zoom: 8`, `max-zoom: 18` |
| Default view | centre `14.1290, 122.9200` (Camarines Norte), zoom 10 |
| Not Google Maps | **No** Google Maps key, script or API anywhere |

Why Leaflet + OSM instead of Google Maps: no API key, no billing, no per-request quota, and the tile
provider can be changed by environment variable without touching code (`jsm.map.*`).

## 7.2 How each piece of the map works

### Shared module `assets/js/jsm-map.js`

| Function | What it does |
| --- | --- |
| `ensureLeaflet()` | loads Leaflet CSS/JS once per page (Promise-cached) |
| `config()` | `GET /api/geo/map-config` → tile URL, attribution, centre, zoom |
| `jobCounts()` | `GET /api/geo/job-counts` → jobs per municipality/barangay |
| `boundaries(level, municipality)` | `GET /api/geo/boundaries?level=…` → GeoJSON of municipality or barangay polygons |
| `createMap(container, options)` | `L.map` + `L.tileLayer`, scale/legend, `resetView()`; shows a notice if tiles cannot load |
| `addMunicipalities()` / `addBarangays()` | `L.geoJSON` layers with hover/click styling, a `select()` and a `bounds()` helper |
| `haversineKm()` | client-side distance used to label "x km away" |
| marker rendering | `L.marker([lat,lng])` inside a `L.markerClusterGroup()` when the plugin loaded |
| `distanceLabel()`, `salaryLabel()`, `typeLabel()`, `dateLabel()` | popup formatting |

### Swapping between map and list

`job-seeker/jobs.html` has a list view and a map view; the map view calls
`GET /api/jobs/map` (`JobController` → `JobService.searchJobsMap()`), which returns only jobs with a
confirmed pin plus `totalJobs` and `jobsWithoutPin`. The page also has a full-page map
(`job-seeker/map.html`). Both use the same `jsm-map.js`.

### "Near Me" **[SRC]**

- Browser geolocation is requested in `job-seeker/jobs.html` (line ~631) and `job-seeker/map.html`
  (line ~485) with `navigator.geolocation.getCurrentPosition(...)`.
- The coordinates are sent as query parameters: `nearLatitude`, `nearLongitude`, `radiusKm`.
- `JobService.requireCoordinates()` validates them (−90..90, −180..180); `radiusKm()` defaults to 25 km
  and rejects values ≤ 0 or > 500.
- Distance is computed server-side with Haversine and returned as `distanceKm`; results are sorted by
  distance ascending.
- The position is **used for that request only** and never stored — this is stated in
  `SECURITY_AND_LIMITATIONS.md` and true in the code (no column for a seeker's current location).

## 7.3 Employer workplace location picker — verified step by step **[SRC]**

File: `employer/post-job.html` (map section + inline script) using `jsm-map.js`.

| Step | Does it exist? | How it works |
| --- | --- | --- |
| 1. Select a municipality | **Yes** | `<select id="municipality">`; the list comes from `GET /api/geo/coverage` / `/api/geo/municipalities` (PSGC codes) |
| 2. Select a barangay | **Yes** | `<select id="barangay">` starts `disabled`; it is populated from `GET /api/geo/municipalities/{code}/barangays` and only lists official PSGC barangays of that municipality |
| 3. Display the map | **Yes** | `jsmMap.createMap()` on `#workplaceMap`; if reference data cannot load, the page says the pin and barangay list are unavailable and still allows a text-only post |
| 4. Place a marker | **Yes** | click on the map → `placePin(lat, lng, true)`; also placed automatically from the municipality/barangay centroid |
| 5. Draggable marker | **Yes** | `L.marker(..., { draggable: true, title: 'Workplace pin' })` with a `dragend` handler that updates `pin.latitude/longitude` |
| 6. Exact coordinates | **Yes** | rounded to 6 decimals (`Number(Number(lat).toFixed(6))`), shown in `#pinCoords` |
| 7. Save the coordinates | **Yes** | sent in `JobPostRequest` (`latitude`, `longitude`, `municipalityCode`, `barangayCode`); `JobService.applyWorkplaceLocation()` validates through `GeoService.validate()` |
| 8. Returned by the backend | **Yes** | `JobResponse` carries `latitude`, `longitude`, `municipalityCode`, `barangayCode` |
| 9. Seen by seekers | **Yes** | `GET /api/jobs/map` markers and the job detail page; only posts with a confirmed pin |

**Server-side validation of a pin (this is the answer to "how do you validate coordinates?"):**
`GeoService.validate()` rejects a pin unless
1. latitude and longitude are both set or both absent,
2. they are inside global bounds,
3. the point is inside (or within a tolerance of) the selected municipality's polygon,
4. the selected barangay belongs to that municipality,
5. if the point falls inside a *different* barangay, the selected barangay must contain it (100 m
   tolerance) — otherwise the request is rejected with "The pinned location is inside X, not Y".

The database adds a second line of defence: `CHECK (job_posts_pin_complete)`.

**"Remove pin"** exists (`clearLocation: true` → all four location columns nulled). A job with no pin
keeps its text address and stays searchable; it simply never appears on the map.

## 7.4 Geographic data **[SRC]**

| Question | Answer |
| --- | --- |
| How are the 125 barangays represented? | `backend/src/main/resources/geo/barangays.geojson` — 125 features, each with `code` (PSGC), `name`, `municipalityCode`, `municipality` |
| How do we know a job's barangay? | The employer selects it from the official list; the server stores both the name (`job_posts.barangay`) and the code (`job_posts.barangay_code`), after validating the code belongs to the chosen municipality |
| How do polygons work? | `municipalities.geojson` (4 features) and `barangays.geojson` hold polygons. `GeoService` loads them at startup into maps keyed by code, and `insideOrNear()` does point-in-polygon tests with a metre tolerance |
| Coordinates vs boundaries | Coordinates place a point; polygons answer "is this point inside this municipality/barangay?". Both are needed: the pin is the exact workplace, the polygon is what makes the pin trustworthy |
| `GET /api/geo/job-counts` | counts of approved jobs per municipality/barangay for the admin geography page and the map legend |

### Map data flow **[SRC]**

```mermaid
flowchart LR
  E["Employer<br/>post-job.html"] -->|"municipality + barangay + pin (lat,lng)"| API["POST /api/employers/jobs"]
  API --> V["GeoService.validate()<br/>polygon + barangay check"]
  V --> DB[("job_posts.latitude/longitude<br/>municipality_code/barangay_code")]
  DB --> M["GET /api/jobs/map"]
  M --> JS["jsm-map.js<br/>L.marker + cluster"]
  T["GET /api/geo/map-config"] --> JS
  G["GET /api/geo/boundaries"] --> JS
  OSM["OpenStreetMap tiles"] --> JS
  JS --> U["Job seeker's map<br/>popup: title, salary, distance"]
```

### What is **not** implemented on the map [NOT IMPL]

- No routing / travel time ("how long is the commute").
- No reverse geocoding (clicking the map does not fill a street address).
- No custom drawn polygons by users.
- No live "my location" dot on the employer picker (geolocation is only used by seeker Near Me).
- No offline tile caching.
---

# PART 8 — APPLICATION AND MODERATION WORKFLOW

## 8.1 The job lifecycle **[SRC]**

```mermaid
flowchart TD
  A["Employer: POST /api/employers/jobs"] --> B["job_posts row<br/>moderation_status = PENDING_REVIEW<br/>is_active = true"]
  B --> C{"SuspiciousListingService<br/>evaluate() rules"}
  C -->|"flag(s) created"| D["suspicious_listings row<br/>(status PENDING_REVIEW)"]
  C --> E["Admin: GET /api/admin/job-posts/pending-review"]
  D --> E
  E --> F{"Admin decision"}
  F -->|"PUT .../approve"| G["APPROVED<br/>visible in search, recommended, map"]
  F -->|"PUT .../reject?reason="| H["REJECTED<br/>hidden + employer notified"]
  F -->|"PUT .../changes-requested?reason="| I["CHANGES_REQUESTED<br/>employer edits → back to PENDING_REVIEW"]
  G --> J["Seeker searches / sees match"]
  J --> K["Seeker: POST /api/job-seekers/apply"]
  K --> L["job_applications = SUBMITTED<br/>+ history row + 2 notifications"]
  L --> M["Employer: PATCH /api/applications/{id}/status"]
  M --> N["REVIEWING → SHORTLISTED → INTERVIEW → ACCEPTED / REJECTED"]
  M --> O["each change: history row + notification"]
  L --> P["Seeker: POST /api/applications/{id}/withdraw"]
  P --> Q["WITHDRAWN (terminal)"]
```

## 8.2 The two status machines **[SRC]**

**Moderation** (`ModerationStatus`, `model/enums/ModerationStatus.java`):
`PENDING_REVIEW → APPROVED | REJECTED | CHANGES_REQUESTED`, and `REJECTED | CHANGES_REQUESTED →
PENDING_REVIEW` (via the restore endpoint or by the employer editing and resubmitting).

**Application** (`ApplicationStatus`, `model/enums/ApplicationStatus.java` + `ApplicationService.TRANSITIONS`):

| Current | Employer may move to |
| --- | --- |
| `SUBMITTED` | `REVIEWING`, `SHORTLISTED`, `REJECTED` |
| `REVIEWING` | `SUBMITTED`, `SHORTLISTED`, `INTERVIEW`, `REJECTED` |
| `SHORTLISTED` | `REVIEWING`, `INTERVIEW`, `ACCEPTED`, `REJECTED` |
| `INTERVIEW` | `SHORTLISTED`, `ACCEPTED`, `REJECTED` |
| `ACCEPTED` | `SHORTLISTED`, `REJECTED` |
| `REJECTED` | `REVIEWING`, `SHORTLISTED` |
| `WITHDRAWN` | *(terminal — nothing)* |

The seeker can withdraw while the status `isOpen()` (`SUBMITTED`, `REVIEWING`, `SHORTLISTED`,
`INTERVIEW`). `WITHDRAWN` cannot be set by an employer — `updateStatus()` refuses it explicitly.
A backwards move (`SHORTLISTED → REVIEWING`) is allowed on purpose: employers do reconsider.

## 8.3 Who can do what **[SRC]**

| Action | Endpoint | Role (enforced where) |
| --- | --- | --- |
| Create / edit / delete own post | `POST/PUT/DELETE /api/employers/jobs/**` | `EMPLOYER` + `JobService.updateJob()` ownership check |
| See own posts | `GET /api/employers/my-jobs` | `EMPLOYER` |
| Approve / reject / request changes / restore / delete a post | `PUT /api/admin/job-posts/{id}/…` | `ADMIN` (`@PreAuthorize` on the class) + audit log |
| Search jobs | `GET /api/jobs`, `/api/jobs/{id}`, `/api/jobs/map` | public |
| Apply | `POST /api/job-seekers/apply` | `JOB_SEEKER` + active + `APPROVED` checks |
| Withdraw | `POST /api/applications/{id}/withdraw` | seeker who owns the application |
| Change application status | `PATCH /api/applications/{id}/status` | employer who owns the job |
| Schedule / reschedule / cancel interview | `POST/PATCH/DELETE /api/applications/{id}/interview` | employer who owns the job |
| Submit a report | `POST /api/moderation/reports` | any authenticated user; **the reporter is taken from the token** |
| Resolve a report | `PUT /api/admin/moderation-reports/{id}/resolve` | `ADMIN` |
| Suspend / restore a user | `PUT /api/admin/users/{id}/suspend|restore` | `ADMIN`; cannot suspend self or the last admin |
| Verify / reject an employer | `PUT /api/admin/employers/{id}/verify|reject-verification` | `ADMIN` |

## 8.4 How unauthorized actions are prevented (four layers) **[SRC]**

1. **URL rules** — `SecurityConfig.authorizeHttpRequests`: everything not listed as public requires
   authentication.
2. **Role rules** — `@PreAuthorize("hasRole('ADMIN')")` etc.; a seeker with a valid token still gets 403.
3. **Ownership rules** — services compare the authenticated id with the row's owner:
   `JobService.updateJob()` ("This job belongs to another employer"),
   `ApplicationService.requireJobOwner()`, `ownsAsSeeker()`, `ownsAsEmployer()`,
   `getJobApplicants()`.
4. **Business-state rules** — you cannot apply to an inactive or unapproved post
   (`applyForJob()`), cannot apply twice (`unique_application` + `existsBy…`), cannot skip a status
   (`TRANSITIONS`), cannot withdraw a closed application.

---

# PART 9 — API AND SYSTEM COMMUNICATION

## 9.1 Vocabulary **[CONCEPT]**

| Term | Meaning |
| --- | --- |
| **API** | Application Programming Interface — a contract that lets one program call another. JSM exposes a REST API over HTTP at `/api/**`. |
| **REST** | Architectural style: resources identified by URLs, actions by HTTP methods, stateless requests, representations (JSON). |
| **GET** | Read. Must not change state. `GET /api/jobs` |
| **POST** | Create / submit. `POST /api/auth/login`, `POST /api/job-seekers/apply` |
| **PUT** | Replace a resource or set its state. `PUT /api/admin/job-posts/1/approve` |
| **PATCH** | Partial update. `PATCH /api/applications/12/status`, `PATCH /api/notifications/3/read` |
| **DELETE** | Remove. `DELETE /api/job-seekers/saved/{jobId}` |
| **Status code** | 200 OK, 201 created, 400 bad request, 401 unauthenticated, 403 forbidden, 404 not found, 409 conflict, 429 rate-limited, 500 server error |
| **JSON** | Text format for the request/response body |
| **Request body** | Data sent by the client (JSON, or multipart for uploads) |
| **Response body** | Data returned (DTO as JSON) |
| **Auth header** | `Authorization: Bearer <jwt>` on every protected call |

JSM's error mapping is centralised in `exception/GlobalExceptionHandler`:
`IllegalArgumentException → 400`, `AccessDeniedException → 403`,
`ResourceNotFoundException → 404`, anything unexpected → generic 500 ("Internal server error"),
with the stack trace logged but never returned.

## 9.2 The endpoint map (all controllers, real paths) **[SRC]**

| Base | Method + path | Purpose |
| --- | --- | --- |
| `/api/auth` | `POST /login`, `POST /register` (multipart) | Sign in, register seeker/employer |
| `/api` | `GET /health`, `/municipalities`, `/categories`, `/business-types` | Public lookups |
| `/api` | `GET /job-seekers/dashboard` | Seeker dashboard summary |
| `/api/jobs` | `GET /`, `GET /map`, `GET /{id}`, `GET /with-match` | Public job list, map payload, detail, scored list |
| `/api/job-seekers` | `GET/PUT /profile`, `/profile/completion`, `/profile/completeness`, `/jobs`, `/jobs/map`, `/recommended`, `/jobs/{id}`, `/jobs/{id}/match`, `POST /apply`, `/applications`, `/skills-analysis`, `/skills-demand`, `POST /skills-simulation`, `/career-opportunities`, `GET/POST/DELETE /learning-interests`, `POST /saved`, `DELETE /saved/{jobId}`, `GET /saved` | Everything a seeker does |
| `/api/employers` | `GET/PUT /profile`, `POST /verification-request`, `POST /jobs`, `PUT/DELETE /jobs/{id}`, `GET /my-jobs`, `/dashboard`, and `/analytics/{overview,job-performance,funnel,response-metrics,matching,skills/{jobId},geographic,insights,export}` | Employer workspace |
| `/api/applications` | `GET /`, `GET /{id}`, `/{id}/timeline`, `/{id}/interview`, `PATCH /{id}/status`, `POST /{id}/withdraw`, `POST/PATCH/DELETE /{id}/interview`, `GET /job/{jobId}/applicants` | Application lifecycle |
| `/api/notifications` | `GET /`, `/unread-count`, `PATCH /{id}/read`, `PATCH /read-all`, `DELETE /{id}` | Inbox |
| `/api/geo` | `GET /coverage`, `/map-config`, `/municipalities`, `/municipalities/{code}/barangays`, `/job-counts`, `/boundaries` | Public geographic data |
| `/api/admin` | `GET /dashboard`, `/moderation-overview`, `/employers`, `/employers/pending`, `/employers/{id}`, `/job-posts`, `/job-posts/pending-review`, `/job-posts/{id}`, `/moderation-reports`, `/moderation-reports/stats`, `/suspicious-listings`, `/users`, `/audit-logs`, `/skills-analytics`, `/skills-demand`, `/learning-resources`, `/municipalities`, `/categories`, `/applications`, `/reports`; `PUT /employers/{id}/verify|reject-verification|info-request`, `/job-posts/{id}/approve|reject|changes-requested|restore`, `/moderation-reports/{id}/review|resolve|dismiss`, `/suspicious-listings/{id}/dismiss`, `/users/{id}/suspend|restore`; `DELETE /job-posts/{id}`, `/learning-resources/{id}`; `POST /learning-resources`, `/suspicious-listings/detect` | Administrator console |
| `/api/admin/geo` | `GET /stats` | Geography statistics |
| `/api/admin/matching` | `GET /stats` | Matching statistics |
| `/api/moderation/reports` | `POST /`, `GET /mine` | Submit / list own reports |
| `/api/reports` | `GET /summary` | Report summary |
| `/api/search` | `GET /jobs` | Keyword search |
| `/api/skills` | `GET /catalog`, `/resources` | Public skill catalogue |
| `/api/profiles` | `GET /job-seeker/completion`, `PUT /job-seeker`, `PUT /employer` | Profile helpers |
| `/uploads` | `GET /{filename}` | Serve an image stored in `uploaded_files` |

## 9.3 Five complete API examples

### Example 1 — `POST /api/auth/login` (public)

```http
POST /api/auth/login
Content-Type: application/json

{"email":"seeker@test.com","password":"••••••••"}
```
```
200 OK
{"token":"eyJ…","refreshToken":"eyJ…","userType":"JOB_SEEKER","fullName":"Test Job Seeker",
 "verified":true,"userId":2}
```
- **Controller:** `AuthController.login()` → `/api/auth`.
- **Service:** `UserService.login()` — normalises the email, loads the user, `passwordEncoder.matches`,
  checks `isActive`, generates JWT + refresh token.
- **Repository:** `UserRepository.findByEmail` (+ `JobSeekerProfileRepository.findByUserId` for the display name).
- **Tables:** `users` (read), `job_seeker_profiles` (read).
- **Errors:** 400 `Invalid credentials` (same message for unknown email and wrong password), 400 for a
  suspended account, 429 after the login rate limit.

### Example 2 — `GET /api/jobs?municipality=DAET&size=12` (public)

- **Controller:** `JobController.searchJobs()`.
- **Service:** `JobService.searchJobs()` → `buildSpecification()` + `resolveSort()`.
- **Repository:** `JobPostRepository.findAll(spec, pageable)`.
- **Table:** `job_posts` (read); `matchPercentage` is added in memory when the caller is a signed-in seeker.
- **Returns:** `Page<JobResponse>` with `content`, `totalElements`, `size` (clamped to 100).

### Example 3 — `POST /api/employers/jobs` (EMPLOYER)

```json
{"jobTitle":"Restaurant Crew","jobCategory":"FOOD_SERVICE_RESTAURANT",
 "jobDescription":"…","responsibilities":"…","requiredSkills":"Customer Service, Cash Handling",
 "employmentType":"FULL_TIME","municipality":"DAET","barangayCode":"0501603001",
 "municipalityCode":"0501603000","latitude":14.1123,"longitude":122.9554,
 "salaryMin":11000,"salaryMax":14000,"availablePositions":2}
```
- **Controller:** `EmployerController.createJob()` (resolves the employer from the token).
- **Service:** `JobService.createJob()` — validates required fields, `applyWorkplaceLocation()` →
  `GeoService.validate()`, sets `PENDING_REVIEW`, then `SuspiciousListingService.evaluate()`.
- **Repository:** `EmployerProfileRepository.findById`, `JobPostRepository.save`, `SuspiciousListingRepository`.
- **Tables written:** `job_posts`, possibly `suspicious_listings`.

### Example 4 — `PATCH /api/applications/12/status` (EMPLOYER)

```json
{"status":"SHORTLISTED","message":"Good fit for the morning shift."}
```
- **Controller:** `ApplicationController.updateStatus()`.
- **Service:** `ApplicationService.updateStatus()` — `requireJobOwner`, `TRANSITIONS` check, save,
  `record()` history, `NotificationService.notify()`.
- **Repositories:** `JobApplicationRepository`, `ApplicationStatusHistoryRepository`, `NotificationRepository`.
- **Tables:** `job_applications` (update), `application_status_history` (insert), `notifications` (insert).
- **Errors:** 403 for another employer's job, 400 for an illegal transition or the same status.

### Example 5 — `PUT /api/admin/job-posts/54/approve` (ADMIN)

- **Controller:** `AdminController.approveJobPost()`.
- **Side effects:** `job_posts.moderation_status = APPROVED`; `audit_logs` insert
  (`JOB_POST_APPROVED`); employer notification; `JobService.announceApprovedJob()` notifies matching
  seekers (match ≥ 60 %, at most 50).
- **Errors:** 401 without a token, 403 for a non-admin, 404 for an unknown post.

### Example 6 — `GET /api/jobs/map?nearLatitude=14.11&nearLongitude=122.95&radiusKm=10` (public)

- **Controller:** `JobController.map()` → **Service:** `JobService.searchJobsMap()`.
- Returns only pinned, active, approved posts (max 500) with `distanceKm`, plus `totalJobs` and
  `jobsWithoutPin`.

## 9.4 The complete lifecycle of one authenticated request **[SRC]**

```
Browser (assets/js/api.js)
  │  fetch(`${API_BASE_URL}/employers/jobs`, {method:'POST',
  │        headers:{'Content-Type':'application/json', Authorization:'Bearer <jwt>'}})
  ▼
Tomcat (Spring Boot, embedded)
  ▼
RateLimitFilter           – counts the action for this client address (POST /api/auth/login,
                            /register, /moderation/reports, /job-seekers/apply)
  ▼
JwtAuthenticationFilter   – Bearer token → extract subject → load user → validate signature+expiry
                            → check isActive → set SecurityContext
  ▼
SecurityConfig rules      – path requires authentication → 401 if anonymous
  ▼
@PreAuthorize             – role check → 403 if wrong role
  ▼
Controller                – binds JSON to a DTO, reads the user id from SecurityUtils
  ▼
Service                   – validation, ownership, business state, @Transactional
  ▼
Repository (Spring Data)  – derived query / @Query / Specification
  ▼
Hibernate → JDBC → HikariCP → PostgreSQL (schema enuv, TLS)
  ▼
Entity → DTO → Jackson → JSON → browser → DOM (escaped)
```

---

# PART 10 — SECURITY AND AUTHENTICATION

## 10.1 Authentication (who you are) **[SRC]**

| Aspect | Implementation |
| --- | --- |
| Registration | `POST /api/auth/register` (multipart). Password hashed with `BCryptPasswordEncoder` (cost 10). `ADMIN` cannot be self-registered. |
| Login | `POST /api/auth/login` → `UserService.login()` |
| Password verification | `passwordEncoder.matches(raw, user.getPasswordHash())`; the hash is never returned by any endpoint |
| Token | JJWT 0.12.5, **HS256**, claims: `sub` (email), `userId`, `userType`, `iat`, `exp` |
| Secret | `jwt.secret = ${JWT_SECRET}` with **no default** — the app refuses to start without it |
| Lifetime | access token `JWT_EXPIRATION_MS` default **3 600 000 ms (1 hour)**; refresh token default 7 days |
| Refresh endpoint | **[NOT IMPL]** — a refresh token is issued but there is no refresh endpoint; after an hour you sign in again |
| Storage (client) | `localStorage` (`jsm_token`, `jsm_refresh`, `jsm_user_type`, `jsm_full_name`, `jsm_user_id`) — a documented limitation |
| Per-request check | `JwtAuthenticationFilter` re-reads the account and requires `isEnabled`, `isAccountNonLocked`, `isAccountNonExpired` ⇒ a suspension kills an existing token immediately |
| Invalid token | treated as anonymous → clean **401** (never 500) |

**Administrator name shortcut — current behaviour on `main` (deployed) [SRC]:**
`UserService.login()` treats `admin` and `admin++` as an administrator shortcut. On the deployed
commit `3585457` a **blank password signs in as the administrator**; if a password *is* typed and
`JSM_ADMIN_ACCESS_CODE` is configured, it must match the code (compared with
`MessageDigest.isEqual`, trimmed and upper-cased). Verified live on 5 Dec 2026:
`{"email":"admin++","password":""}` → `200 userType=ADMIN`, and
`{"email":"admin++","password":"wrong-code"}` → `400 Invalid admin credentials`.

> **Say this honestly if asked about security:** the name-only shortcut was identified as a
> takeover risk in Phase 7 and gated behind `JSM_ADMIN_ACCESS_CODE`; the demo requires the
> password-free entry, so it was re-enabled on `main` for the defense build. With a public URL this
> means anyone who types `admin++` becomes an administrator. The mitigation path is documented in
> §13.3: rotate the seeded admin password and re-enable the code requirement after the demo.

## 10.2 Authorization (what you may do) **[SRC]**

| Mechanism | Example |
| --- | --- |
| URL rules | `SecurityConfig.authorizeHttpRequests`: static pages + `/api/auth/**`, `/api/health`, enums, `GET /api/geo/**`, `GET /api/jobs/**`, uploads, docs are public; `anyRequest().authenticated()` |
| Role rules | `@PreAuthorize("hasRole('ADMIN')")` on `AdminController`; `hasRole('JOB_SEEKER')` / `hasRole('EMPLOYER')` on the role controllers |
| Ownership rules | `ApplicationService.requireJobOwner()`, `ownsAsSeeker()`, `ownsAsEmployer()`; `JobService.updateJob()` |
| Self-protection | an admin cannot suspend their own account or the last remaining administrator |
| Append-only audit | no write/update/delete endpoint for `audit_logs`; written only by `AdminController.audit()` |
| Identity source | `SecurityUtils.getCurrentUserId()` from the token — **never** a `userId` in the request body |

**Authentication vs authorization, in JSM words:**
> "Authentication is the login: the JWT proves *which account* is calling. Authorization is the
> rules after that: the role on the token must match the endpoint, and the service must confirm the
> row belongs to that account. For example, a seeker can call `GET /api/applications` (authentication
> succeeds) but `GET /api/admin/users` answers 403 (authorization fails), and asking for another
> seeker's application answers 403 from the ownership check even though the role is correct."

## 10.3 Other protections **[SRC]**

| Protection | Detail |
| --- | --- |
| CORS | Allowed origins = fixed list (production domain, custom domain, localhost, Capacitor) **plus the request's own host** (`isSameHost`), so a foreign site cannot read responses |
| CSRF | disabled on purpose: the API is stateless and authenticated by a header, not a cookie |
| Security headers | `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy: geolocation=(self), camera=(), microphone=(), payment=()` |
| SQL injection | Spring Data JPA parameter binding only; the sort column is checked against an allow-list (`SORTABLE_COLUMNS`) |
| XSS | pages escape values (`esc()`, `ROLE.esc`) before inserting into HTML |
| Uploads | multipart only at registration, 5 MB cap (`spring.servlet.multipart.max-file-size`), stored as `BYTEA`, filename randomised with a UUID prefix |
| Rate limiting | fixed-window counters in `rate_limit_counters` (V9); client key = the **last** `X-Forwarded-For` entry (the one the proxy wrote); fails open on a DB error; returns `429` with `Retry-After` and `X-RateLimit-*` headers |
| Error bodies | generic messages; stack traces logged only |
| Secrets | never in the repository: `DB_*`, `JWT_SECRET`, `JSM_ADMIN_ACCESS_CODE` live in Render's environment; `backend/.env` is git-ignored and excluded from the Docker image |
| Transport | HTTPS terminated by Render; database connection uses `sslmode=require` |
| Password enumeration | identical "Invalid credentials" message for unknown email and wrong password |

**Never put these in your slides or answers:** real passwords, `JWT_SECRET`, `JSM_ADMIN_ACCESS_CODE`,
database passwords or full connection strings. Refer to them as "environment variables".
---

# PART 11 — DEPLOYMENT AND SYSTEM ARCHITECTURE

## 11.1 The deployment chain **[SRC/DOC]**

```mermaid
flowchart LR
  D["Developer<br/>edits + commits"] -->|"git push origin main"| GH["GitHub<br/>Hacking336/ENUVEX"]
  GH -->|"git > Render integration<br/>(autoDeploy on main)"| R["Render<br/>Docker build"]
  R -->|"stage 1: maven:3.9-eclipse-temurin-21"| M["mvn package<br/>dependency:go-offline → app.jar"]
  M -->|"stage 2: eclipse-temurin:21-jre"| IMG["Image: JRE + app.jar<br/>non-root user app"]
  IMG --> C["Container starts<br/>java -jar app.jar"]
  C -->|"reads env vars"| ENV["DB_URL / DB_USERNAME / DB_PASSWORD<br/>JWT_SECRET / JSM_ADMIN_ACCESS_CODE / PORT"]
  C -->|"Flyway V1–V9 at startup"| DB[("Supabase PostgreSQL<br/>schema enuv, TLS")]
  C --> H["GET /api/health → 200<br/>{status:UP, database:UP}"]
  U["Browsers / mobile app"] -->|"HTTPS https://enuvex.onrender.com"| C
```

## 11.2 Each stage explained

| Stage | What happens | Evidence |
| --- | --- | --- |
| 1. Commit & push | Code goes to `main` on GitHub | `git remote` = `github.com/Hacking336/ENUVEX` |
| 2. Render detects it | Render's GitHub integration watches the branch; `autoDeploy` is on for `main`, so a new commit creates a deploy | Render service `ENUVEX` (`srv-…`, branch `main`, Docker, free plan, Singapore) |
| 3. Docker build | Render builds the `Dockerfile` from the repository root | `Dockerfile` |
| 4. Maven build | `dependency:go-offline`, then `mvn -B -f backend/pom.xml -DskipTests package`; `<resources>` copies `assets/`, `*.html`, `job-seeker/`, `employer/`, `admin/` into `static/` inside the JAR | `pom.xml` `<resources>` |
| 5. Runtime image | Only `app.jar` is copied onto a JRE base, ownership given to the non-root user `app` | `Dockerfile` stage 2 |
| 6. Container start | `sh -c "exec java $JAVA_OPTS -jar app.jar"`; `$JAVA_OPTS` sets `-XX:MaxRAMPercentage=75`; `server.port = ${PORT:8080}` | `Dockerfile`, `application.yml` |
| 7. Flyway | Reads `classpath:db/migration`, creates schema `enuv` if missing, applies V1–V9, validates checksums, stores them in `flyway_schema_history` | `spring.flyway.*` |
| 8. Database connection | HikariCP opens a pool to the Supabase **pooler** over TLS (`sslmode=require`, `currentSchema=enuv`); `ddl-auto: validate` checks every entity against the real schema and fails fast on a mismatch | `application.yml` |
| 9. Health | `GET /api/health` performs a real readiness query and returns `503` if the database is unreachable | `PublicController.health()` |
| 10. Keep-alive | A GitHub Action pings the health endpoint every 10 minutes so the free instance does not sleep | `.github/workflows/keep-alive.yml` |

## 11.3 Environment variables, and what they do **[SRC]**

| Variable | Read by | Effect if wrong |
| --- | --- | --- |
| `DB_URL` | `spring.datasource.url` | App cannot connect → Flyway fails → container exits → deploy unhealthy |
| `DB_USERNAME`, `DB_PASSWORD` | datasource | Authentication failure (same outcome) |
| `JWT_SECRET` | `jwt.secret` (no default) | App refuses to start; with a weak/leaked secret, tokens can be forged |
| `JWT_EXPIRATION_MS` (optional) | `jwt.expiration` | Token lifetime |
| `JSM_ADMIN_ACCESS_CODE` (optional) | `@Value("${jsm.admin.access-code:}")` in `UserService` | If set, a typed password must match it for the `admin`/`admin++` shortcut |
| `PORT` | `server.port` | Render routes traffic to the injected port; ignoring it = no traffic |
| `JSM_MAP_*` (optional) | `jsm.map.*` | Tile provider, attribution, zoom, centre |
| `JSM_RATE_LIMIT_*` (optional) | `RateLimiter` | Limits per action/window |
| `JAVA_OPTS` | `Dockerfile` | JVM memory flags |

**What happens if `DB_URL` is wrong?** Flyway cannot migrate, the datasource cannot start, Spring
Boot aborts, the container exits, Render marks the deploy failed and keeps the previous version live
(or the service is down if it was the first deploy).

**Why is `backend/.env` not available in the production container?**
1. It is git-ignored, so it never reaches GitHub.
2. `.dockerignore` excludes `backend/.env` and `backend/.env.*` from the build context.
3. `application.yml` imports it only as `optional:file:.env[.properties]`, and the container's working
   directory is `/app` — nothing is there.
Production therefore **must** get values from Render's environment variables. This is intentional:
secrets belong to the platform, not to the image.

**Why the Supabase pooler for production?** The direct host `db.<ref>.supabase.co` resolves to an
**IPv6-only** address; many hosts (including Render's free plan and some networks) cannot reach it.
The pooler host is reachable over IPv4 and handles connection multiplexing, which suits a container
that may restart frequently. Our `application.yml` notes a subtlety: Flyway prefers a real session
(not a transaction-pooled one), so the deployed `DB_URL` uses the pooler's **session-mode** port
(5432), not the transaction port (6543).

## 11.4 How a new version is deployed (the answer to "how do you deploy?")

```
1. Change code locally, run `mvn test` (needs a reachable PostgreSQL).
2. Commit and push to main.
3. Render builds the image (Maven → JAR → JRE image) — about 3–4 minutes on this project.
4. New container starts, Flyway applies only new migrations, health check passes.
5. Render switches traffic to the new container (zero-downtime task replacement).
6. Verify: GET /api/health → 200, then open the site.
7. Rollback = revert the commit on main (Render redeploys the previous code).
```

The migrations are the safety net: additive only, `clean-disabled: true`, and a checksum mismatch
stops the deploy instead of silently corrupting data.

---

# PART 12 — TESTING AND QUALITY ASSURANCE

## 12.1 What exists, and what was actually executed

| Category | Files | Result |
| --- | --- | --- |
| **Unit / integration JUnit tests** | `MatchingEngineTest` (25), `SuspiciousListingServiceTest` (12), `ReportServiceTest` (7), `ModerationAuthorizationTest` (6), `RateLimiterTest` (8), `JobSkillsMatchingSystemApplicationTests` (1) — **59 test methods** | **[DOC]** `Tests run: 59, Failures: 0, Errors: 0, Skipped: 0` (recorded in `TESTING_AND_QA_REPORT.md` §2, run against a real PostgreSQL) |
| **Context/migration test** | `JobSkillsMatchingSystemApplicationTests` (`contextLoads`) | **[DOC]** starts the full context, applies Flyway to V9, `ddl-auto=validate` passes |
| **Scripted API suites** | `tools/phase7_security_check.py` (50 checks), `tools/phase6_moderation_check.py` (92), `tools/phase6_job_moderation_check.py` (36) | **[DOC]** 50/50, 92/92, 36/36 pass locally; suites overlap, so 178 is "assertions executed", not 178 unique tests |
| **Rate-limit manual check** | Phase 8 | **[DOC]** 429 after the limit with `Retry-After` and `X-RateLimit-*`; local reproduction of the burst, not on the live host (its outbound address varies per request) |
| **Browser / responsive checks** | 8 role pages at 1440 px; analytics console at 1440/1024/768/390/360 px | **[DOC]** PASS — no error banners, 0 px horizontal overflow; one accessibility fix (missing `aria-label` on a select) |
| **Static link/title scan** | 36 pages | **[DOC]** every local `href`/`src` resolves; every page has a distinct title |
| **Production smoke checks** | `/api/health`, hardening headers, anonymous admin route, malformed JSON, page-size cap, rate-limit headers | **[DOC]** PASS |
| **Live check made for this reviewer (5 Dec 2026)** | `GET /api/health` → `{"status":"UP","database":"UP"}`; `GET /api/jobs?size=100` → 200, `totalElements: 2`, both `APPROVED`; `POST /api/auth/login` `admin++` blank → 200 `ADMIN`; wrong code → 400 | **[DB]** verified by the agent while writing this document |

## 12.2 Test categories, in the vocabulary of the panel

| Type | In JSM |
| --- | --- |
| Unit testing | `MatchingEngineTest`, `ReportServiceTest`, `SuspiciousListingServiceTest`, `RateLimiterTest` (pure logic, mocked dependencies) |
| Integration testing | `contextLoads` (full Spring context + Flyway + Hibernate validation); `ModerationAuthorizationTest` (security annotations) |
| API testing | The Python suites in `tools/` calling a running instance |
| Database testing | Fresh-database migration run V1→V9, populated-database upgrade with the V8 backfill, `ddl-auto=validate` |
| Matching scenario testing | 25 tests: weights, each criterion, missing data, bands, explanations, skill parsing |
| Authorization testing | `ModerationAuthorizationTest` + `phase7_security_check.py` (IDOR, role separation, suspension kills a session) |
| UI testing | Manual browser checks at several widths; **no automated UI test framework** |
| Acceptance testing | `docs/final-release/PHASE_9_ACCEPTANCE_TEST_REPORT.md` (scripted walkthrough of the release criteria) |

## 12.3 Not tested (say this before the panel finds it) **[DOC]**

- No load/stress testing; no concurrency testing.
- No automated UI/E2E tests (no Selenium/Playwright suite).
- Keyboard-only navigation and colour-contrast measurement: **not tested**.
- Production moderation writes (approve, reject, suspend, verify): **not exercised on production**
  because they change live data.
- No penetration test, no independent security audit.
- No user-acceptance testing with real employers/seekers, therefore no usability or hiring-outcome claim.

## 12.4 Real defects found and fixed during development

| Defect | Cause | Fix |
| --- | --- | --- |
| New posts were saved inactive with 0 positions | Request body bound directly onto the entity; Lombok builder defaults were skipped | `JobPostRequest` DTO + explicit defaults in `JobService.createJob()` |
| Applications had a null status | Same `@Builder.Default` pitfall | `@Builder.Default` on `JobApplication.applicationStatus`, `User.isActive`, `EmployerProfile.verificationStatus` |
| Login/registration 403 "Invalid CORS request" on a new host | CORS list was fixed | `SecurityConfig.corsConfigurationSource()` accepts the request's own host |
| Profile photos disappeared after a redeploy | Written to the ephemeral container disk | `V2__store_uploads_in_database.sql` (`uploaded_files` with `BYTEA`) |
| List pages were slow (N+1 queries) | Every relation was lazy and fetched per row | `default_batch_fetch_size: 50` + tuned Hikari pool |
| Status changes without history | No history table | `V6` + single writer in `ApplicationService.record()` |
| `admin++` with an empty password signed in as admin (Phase 7 finding) | Name-only shortcut | Gated behind `JSM_ADMIN_ACCESS_CODE` (constant-time compare) — **see §13.3 for the current deployed state** |
| Analytics page broken after a refactor | Stale inline script | Rewritten page, verified in a browser |

---

# PART 13 — LIMITATIONS, CONTRADICTIONS AND FUTURE IMPROVEMENTS

## 13.1 Limitations of the current implementation **[SRC/DOC]**

| # | Limitation | Consequence |
| --- | --- | --- |
| 1 | JWT stored in `localStorage` | An XSS bug could read the token; mitigated by escaping and `no-store`, not eliminated |
| 2 | No Content-Security-Policy | Pages use inline scripts; a strict CSP needs nonces |
| 3 | No refresh-token endpoint | Users sign in again after 1 hour |
| 4 | No email/SMS verification or password reset | An administrator must help a user who forgets a password |
| 5 | Notifications are in-app only | No email/SMS delivery |
| 6 | No messaging/chat | Employers and seekers coordinate through interviews + notifications |
| 7 | Match score is rule-based | Cannot judge soft skills, portfolio or interview performance; synonyms are not expanded ("Cashiering" ≠ "Cashier") |
| 8 | Free-text parsing | "three years" in words counts as 1 year; skills must match exactly after normalisation |
| 9 | Location score is administrative, not road distance | Same-municipality barangays 20 km apart still score 80 |
| 10 | Map requires a confirmed pin | Unpinned-but-valid posts are not plotted (the count is shown) |
| 11 | `LIKE '%term%'` search | No full-text index; fine at current size, slow at scale |
| 12 | Browser-side pagination on some admin lists (`/employers`, `/users`, `/suspicious-listings`) | Larger payloads as data grows |
| 13 | Single instance, free hosting tier | Sleeps when idle (first request 30–60 s), no horizontal scaling or failover |
| 14 | Rate limiting is per client address | A shared NAT (school lab) shares one budget; a distributed attacker spreads out |
| 15 | No account lockout on repeated wrong passwords | Only the address-based limiter |
| 16 | No virus scanning on uploads | Images are stored and served as-is; 5 MB cap |
| 17 | Swagger UI public | Route shapes are discoverable |
| 18 | Admin name-only shortcut is password-free on the deployed branch | Anyone typing `admin++` becomes an administrator (§13.3) |

## 13.2 Features planned or partial — do not present them as done [NOT IMPL]

- AI/ML matching, resume parsing, recommendation learning from outcomes — none exist.
- Real-time chat or WebSocket updates — none.
- Email/SMS notifications, password reset, two-factor authentication — none.
- Payment/paid job tiers, payroll, attendance, e-signatures — none.
- Multi-language UI (English only), multi-region coverage (four municipalities only).
- Native mobile app written natively — the `mobile/` Capacitor shell wraps the same pages.
- Automated E2E/browser test suite — none.
- Server-side pagination for every admin list — partial.

## 13.3 Contradictions and caveats found while writing this reviewer **[CHECK]**

These are the places where the repository's documents and the deployed code disagree. Know them, and
answer with the code, not the document.

1. **Administrator sign-in.** `docs/final-release/SECURITY_AND_LIMITATIONS.md` §1.1 and
   `TESTING_AND_QA_REPORT.md` §6 record that `admin++` with an empty password returns
   `400 Invalid admin credentials`. That was true at Phase 7. The **deployed `main` commit `3585457`**
   accepts a blank password for `admin`/`admin++` (verified live on 5 Dec 2026). The older text is
   stale; the code path is `UserService.login()`.
2. **Auto-approval of clean posts.** The deployed `main` `JobService.createJob()` calls
   `autoApproveIfClean(...)`: a post from a **VERIFIED** employer with **no open suspicious flag** is
   published immediately (`jsm.moderation.auto-approve-clean`, default true). The unpushed branch
   `fix/phase9-acceptance-defects` removes that behaviour, so moderation would always be manual. If
   the panel asks "is every post reviewed by a human?", the accurate answer for the live site is:
   *every post is evaluated by the rule engine; posts from verified employers that trigger no rule are
   published automatically, everything else waits for a human.*
3. **Number of automated tests.** `TESTING_AND_QA_REPORT.md` says 59;
   `PROJECT_OVERVIEW.md` §9 says 58. The count of `@Test` methods in the repository is **59**.
4. **Education in the match score.** An early README claimed education is a weighted criterion; it is
   not (`MatchingEngine` has five criteria, education is displayed/filterable only).
   `MATCHING_ENGINE.md` states this correctly.
5. **`ModerationStatus.isVisible()`** returns `true` for `PENDING_REVIEW`, but visibility is decided by
   the query (`moderation_status = 'APPROVED'` in `JobService.buildSpecification`), so the method is
   effectively informational. Live check: `/api/jobs` returned only `APPROVED` posts.
6. **Four municipalities, not five.** Camarines Norte is the province; the enum has four
   municipalities.
7. **The V3 migration comment** still says the admin "signs in with the name admin++ and no password",
   which contradicted Phase 7 but matches the current deployed behaviour. Do not edit an applied
   migration: Flyway validates checksums, and editing it would break startup on the live database.

## 13.4 Reasonable future improvements (and why)

| Improvement | Benefit | Effort |
| --- | --- | --- |
| Rotate the seeded administrator password; re-enable the access-code requirement after the demo | Removes the public takeover path | minutes |
| Move the token to HttpOnly `SameSite` cookies + CSRF token | Removes the `localStorage` XSS exposure | 1–2 weeks |
| Content-Security-Policy with nonces | Defence in depth against script injection | days |
| Refresh-token endpoint | No hourly re-login | days |
| Per-account login throttling / lockout | Stops distributed password spray | days |
| Email verification + password reset | Self-service account recovery | 1–2 weeks |
| PostgreSQL full-text / `pg_trgm` search | Keeps search fast as posts grow | days |
| Server-side pagination everywhere | Bounded responses | days |
| Automated E2E tests (Playwright) | Regression safety for the UI flows | 1–2 weeks |
| Skill synonym dictionary | Fairer skill scoring | days |
| Road-distance / travel-time estimate | More realistic location score | weeks |
| Managed backups with a tested restore, log aggregation, dependency scanning | Operational safety | hours–days |

**Never describe any item in this table as an existing feature.**
---

# PART 14 — DEFENSE QUESTIONS AND ANSWERS (99 questions)

Answer style: **one sentence of definition, one sentence of "in our system", then the file/class.**
Numbers and file names below are verified; say "I don't know" rather than invent.

## A. General system questions (1–6)

**Q1. What is JSM?**
JSM (Job & Skills Matching, deployed as ENUVEX) is a web system for the municipalities of Basud,
Daet, Vinzons and Labo, Camarines Norte, where job seekers, employers and administrators each get a
workspace: structured profiles, moderated job posts, a deterministic match score, applications with a
timeline, and admin moderation. It is one Spring Boot application serving both the REST API and 36
HTML pages (`backend/src/main/java/com/jobskills/Application.java`).

**Q2. What problem does it solve?**
Hiring in these municipalities is informal (tarpaulins, Facebook, word of mouth), so seekers miss
vacancies and employers get unsuitable applicants. JSM creates one moderated board, plus a
transparent match score so a seeker can see *why* a job fits before applying.

**Q3. Who are your users?**
Three roles, from `UserType`: `JOB_SEEKER` (residents, students, fresh graduates), `EMPLOYER` (local
business owners/managers) and `ADMIN` (the ENUVEX operator). Registration can only create the first
two — an admin is seeded or created by an existing admin (`UserService.parseUserType`).

**Q4. Why only four municipalities?**
Because the problem is local: the match score uses municipality/barangay adjacency and the map uses
PSGC boundaries for those four areas. The scope is enforced by the `Municipality` enum and
`GeoService`'s reference data, so a post outside the area cannot be created.

**Q5. What is your biggest achievement in this project?**
A single deterministic scoring class used by every surface (`MatchingEngine`), so the seeker, the
employer and the admin always see the same percentage and the same explanation — plus an immutable
application history and a full moderation/audit pipeline.

**Q6. What is the system *not*?**
It is not AI/ML, not a chat app, not a payroll system, and not a nationwide job board. There is no
model, no message queue, no payment and no email/SMS (see §13.2).

## B. Programming language questions (7–11)

**Q7. Why Java?**
It is statically typed, has a mature collections framework, excellent libraries for web/security/data
(Spring), and runs on any JVM — which is what makes "build in one Docker stage, run in another"
possible. `backend/pom.xml` sets `java.version` 21.

**Q8. Why not PHP or Python?**
Any language could serve this; Java + Spring Boot gave us typed entities, a strong security framework
and a single JAR that also serves the static pages, with one deployment unit. Choosing a different
stack now would mean rewriting 15 services and 18 controllers for no functional gain.

**Q9. What version of Java and why does it matter?**
Java 21 (LTS). It gives records (`GeoService.ResolvedLocation`), `switch` improvements and long-term
support; the compiler is set to `release 21` in `pom.xml`, and the runtime image is
`eclipse-temurin:21-jre`.

**Q10. What is bytecode?**
The intermediate instruction set a Java compiler produces; the JVM executes it. That is why the same
JAR runs on Linux on Render and on a Windows laptop (`start.bat` → `mvn spring-boot:run`).

**Q11. Is your backend compiled or interpreted?**
Compiled to bytecode by `javac` (through Maven), then executed by the JVM, which JIT-compiles hot
paths to native code at runtime.

## C. Java and OOP questions (12–18)

**Q12. Where is encapsulation in your code?**
`JobService` holds its collaborators as `private final` fields; `UserService.accessCodeMatches()` and
`constantTimeEquals()` are private; entities expose state only through Lombok getters/setters, and
`@JsonIgnore` keeps relations out of JSON.

**Q13. Where is inheritance?**
Interface inheritance in the repository layer: `JobPostRepository extends JpaRepository<JobPost, Long>,
JpaSpecificationExecutor<JobPost>`. Spring generates the implementation at runtime.

**Q14. Where is an interface with two implementations?**
`RateLimitStore` is implemented by `JdbcRateLimitStore`; `PasswordEncoder` is an interface whose
implementation is `BCryptPasswordEncoder`. This is polymorphism through DI: the service depends on
the contract, not the class.

**Q15. What is the difference between a class and an object?**
A class is the blueprint (`JobPost`), an object is one instance in memory (`jobPostRepository.save(job)`
returns a managed instance). Objects live in the heap; the class is loaded once by the class loader.

**Q16. Why use enums instead of strings for status?**
Type safety: `ModerationStatus.APPROVED` cannot be misspelled, and the compiler catches invalid
values. In the database they are stored as strings (`@Enumerated(EnumType.STRING)`) so the data stays
readable in SQL.

**Q17. What is a record and where do you use it?**
An immutable data carrier with generated accessors/equals/hashCode (Java 16+). We use
`GeoService.ResolvedLocation`, `MatchingEngine.ExperienceRequirement` and `RateLimiter.Decision`.

**Q18. What is `@Builder.Default` and why did you need it?**
Lombok's builder ignores field initializers unless they are annotated; without it
`isActive = true`, `availablePositions = 1`, `applicationStatus = SUBMITTED` and
`verificationStatus = UNVERIFIED` were inserted as `null`/`0`. The comments in `User.java`,
`JobApplication.java` and `EmployerProfile.java` record the bug and the fix.

## D. Spring Boot questions (19–25)

**Q19. Why Spring Boot?**
It removes boilerplate: embedded Tomcat, auto-configuration, dependency injection, JSON serialisation,
validation and security, all in one executable JAR that we deploy as a single container.

**Q20. What does `@SpringBootApplication` do?**
It combines `@Configuration`, `@EnableAutoConfiguration` and `@ComponentScan`, so every annotated class
in `com.jobskills` is discovered and registered as a bean at startup.

**Q21. Difference between `@Component`, `@Service`, `@Repository`, `@Controller`?**
Functionally they are all beans; semantically `@Service` marks business logic, `@Repository` marks data
access (and adds exception translation), `@RestController` marks an HTTP endpoint.

**Q22. What is dependency injection and why does it matter?**
The framework supplies an object's collaborators instead of the object creating them. In `JobService`
the constructor (generated by `@RequiredArgsConstructor`) receives the repository, the matching
engine and `GeoService`; tests can pass fakes, and `RateLimitStore` can be swapped without touching
the limiter.

**Q23. How does a request reach the database?**
Filter chain → controller → service → repository → Hibernate → HikariCP → PostgreSQL → entity → DTO →
JSON (§9.4 shows one complete example).

**Q24. What is `@Transactional` doing?**
It wraps the method in one database transaction: all writes commit together or roll back together.
`ApplicationService.updateStatus()` writes the status, the history and the notification atomically.

**Q25. How does Spring Security know the user?**
`JwtAuthenticationFilter` validates the token, loads the account with `CustomUserDetailsService` and
puts a `UsernamePasswordAuthenticationToken` in the `SecurityContext`; controllers read the id from
`SecurityUtils.getCurrentUserId()`.

## E. Database and SQL questions (26–32)

**Q26. Why PostgreSQL?**
Relational data with enforced foreign keys, ACID transactions and constraints; hosted and backed up
by Supabase; and our migrations use Postgres features (`BYTEA`, partial unique indexes,
`ON CONFLICT DO NOTHING`).

**Q27. Why not SQLite?**
It is an embedded, single-writer database — wrong for a network-hosted multi-user app, and it has no
user roles or remote hosting comparable to Supabase.

**Q28. What is a primary key? Give an example.**
A column (or columns) that uniquely identifies a row. `job_posts.id BIGSERIAL PRIMARY KEY`;
`uploaded_files.filename` is a natural primary key.

**Q29. What is a foreign key?**
A column referencing another table's primary key, enforced by the database.
`job_posts.employer_id REFERENCES employer_profiles(id)` — a post cannot exist without its employer.

**Q30. Show a one-to-many and a many-to-many in your schema.**
One-to-many: `employer_profiles` → `job_posts` (`JobPost.employer` is `@ManyToOne`). Many-to-many:
seeker ↔ post is *resolved* through `job_applications` (and `saved_jobs`) — an associative table with
its own data (`application_status`, `match_percentage`), which is better than a bare join table.

**Q31. What indexes do you have and why?**
Over 30, e.g. `idx_job_posts_active_municipality (is_active, municipality)` for the search spec,
`idx_job_applications_job`, `idx_notifications_user_read`, `idx_reports_status`. They follow the
columns that search, matching and the dashboards filter on.

**Q32. Are your migrations safe?**
Yes: additive only, `flyway.clean-disabled: true`, `baseline-on-migrate`, and `ddl-auto: validate` so
Hibernate never changes the schema. V8 backfills legacy rows *before* adding `NOT NULL`, and it
publishes no previously hidden post.

## F. Data structure questions (33–38)

**Q33. Which data structures do you actually use?**
`ArrayList` (criteria lists, ranked jobs), `HashMap` (history by application), `LinkedHashMap`
(ordered JSON/analytics, geo caches), `HashSet` (skill de-duplication), `EnumMap`/`EnumSet` (the
`NEARBY` and `TRANSITIONS` tables), `TreeMap`/`TreeSet` (ordered score buckets, sorted municipality
names), plus `Comparator` for sorting.

**Q34. ArrayList vs LinkedList?**
ArrayList is a resizable array: O(1) index access, O(n) middle insert, cache-friendly. LinkedList is a
doubly linked list: O(n) index access, O(1) insert/remove **given the node**, more memory per element.
We use ArrayList everywhere because we index, iterate and sort — and we have no LinkedList at all.

**Q35. HashMap vs TreeMap?**
HashMap: O(1) average lookup, no order. TreeMap: O(log n), keys sorted — used where the output must be
ordered by key (`scoreDistribution` buckets 0–100).

**Q36. HashSet vs List?**
A Set forbids duplicates and answers `contains` in O(1) average; a List keeps order and allows
duplicates. `MatchingEngine.splitSkills()` uses a `HashSet` as a "seen" set so "Java, java" counts as
one required skill.

**Q37. Where is a real array used?**
`JobService.requireCoordinates()` returns `double[]{lat,lng}`; `AdminGeoController` uses `long[]`
counters per barangay; `insideOrNear()` walks polygon coordinate arrays.

**Q38. Why `EnumMap` instead of `HashMap` for `NEARBY`?**
Because the keys are a fixed enum: `EnumMap` is array-backed (faster, less memory) and cannot hold an
invalid key. It also documents the domain.

## G. Queue and Priority Queue (39–43)

**Q39. Does JSM use a Queue?**
No. There is no `Queue`, `Deque`, `ArrayDeque` or `LinkedList` in the backend. The "pending queue" in
the admin console is a **database query**: `findByModerationStatus(PENDING_REVIEW, pageable)` ordered by
`created_at`.

**Q40. Why is that better than an in-memory queue?**
Because it is durable and shared: it survives a restart/redeploy (Render's free instance restarts
often) and every administrator sees the same items, with the database providing transactions. An
in-memory queue would lose pending work and only exist inside one instance.

**Q41. What is FIFO?**
First In, First Out: the earliest enqueued element is dequeued first — like a line at a counter.
Our pending list is *ordered by submission date*, which gives FIFO-like behaviour, but it is sorting,
not enqueue/dequeue.

**Q42. Does JSM use a PriorityQueue?**
No. There is no `java.util.PriorityQueue` and no heap. Ranking is done with `Comparator`-based sorting
in `JobService.rankJobs()` / `rankingComparator()`.

**Q43. Why sort instead of using a heap?**
A heap is ideal for "give me the top 1 / top k of a stream". We need the **complete ordered list** so
that pagination can cut page 1, 2, 3 consistently, over a filtered set capped at 1000 rows
(`MAX_RANKED_JOBS`); a TimSort is O(n log n) on that bound and simpler to reason about and to test.

## H. Algorithm questions (44–48)

**Q44. What is the time complexity of your match calculation?**
O(p + s + t) for one pair, where p is the length of the required-skills text, s the seeker's skills
text and t the experience strings: splitting/normalising is linear, and the criteria are fixed in
number (5). Ranking n jobs is O(n log n) plus n × O(match).

**Q45. What searching algorithm does the job list use?**
Not a custom algorithm — a database query. `JobService.buildSpecification()` builds a JPA criteria
query with equality and `LIKE` predicates; PostgreSQL executes it with indexes where possible.

**Q46. What algorithm detects suspicious listings?**
Deterministic rules in `SuspiciousListingService`: duplicate title, duplicate description,
same title+location, missing required information, repeated rejected listing, and a keyword scan for
payment requests. Each rule inserts at most one open flag per listing (partial unique index).

**Q47. What algorithm computes distance?**
Haversine great-circle distance (`GeoService.distanceKm()`), with Earth radius 6371.0088 km: convert
latitude/longitude differences to radians, apply the haversine formula, return `2R·atan2(√a, √(1−a))`.

**Q48. What algorithm validates a pin inside a barangay?**
Point-in-polygon (ray casting) over the bundled GeoJSON polygons in `GeoService.insideOrNear()`, with a
metre tolerance for simplified coastlines; then the containing barangay must match the selected one.

## I. Matching algorithm questions (49–56)

**Q49. What are your matching weights?**
Skills 40 %, location 25 %, employment type 15 %, experience 10 %, salary 10 %
(`MatchingEngine.WEIGHT_*`). Verified in the source; the documentation agrees.

**Q50. How is the final percentage computed?**
`earnedPoints / applicableWeight × 100`, clamped to 0–100 and rounded to one decimal, where
`earnedPoints = Σ(weight × criterionScore / 100)` and `applicableWeight` is the sum of the weights of
criteria that could be judged.

**Q51. What happens when a criterion is missing?**
It is removed from **both** numerator and denominator (`MatchCriterionDto.unavailable(...)`), and
`complete` becomes false. Missing data is never a free 100 and never an unfair 0.

**Q52. Show a calculation.**
Seeker with 1 of 2 required skills, same municipality (different barangay), exact full-time, zero
experience required, salary overlap 2/3: 20 + 20 + 15 + 10 + 8.3 = 73.3 / 100 → 73.3 % "Good Match".
(Full table in §6.1.5.)

**Q53. Is the score deterministic?**
Yes — pure arithmetic over stored values: no randomness, no clock, no external service, no learning.
The same profile and post always produce the same percentage.

**Q54. How do ties break?**
`rankJobs()` applies `thenComparing(createdAt, DESC)`, so among equal scores the newest post comes
first. Salary comparisons put undisclosed values last (`Comparator.nullsLast`).

**Q55. Why is the same score shown to seeker, employer and admin?**
Because only one class computes it (`MatchingEngine`) and every surface calls it: `JobService`,
`ApplicationService`, `AdminMatchingService`, `EmployerAnalyticsService`. No duplicated formula.

**Q56. Is education part of the score?**
No. Education level is stored, displayed and filterable, but it is not one of the five weighted
criteria. (An early README claimed otherwise; the code is the truth.)

## J. Mapping and geographic questions (57–63)

**Q57. Why a map instead of just an address?**
Because in a rural municipality the distance decides whether an offer is usable, and free-text
addresses are inconsistent. A pin gives exact coordinates, the barangay polygon gives context, and
"Near Me" gives a distance filter.

**Q58. Which map technology, and why not Google Maps?**
Leaflet 1.9.4 with OpenStreetMap-compatible tiles (`assets/js/jsm-map.js`), plus
leaflet.markercluster 1.5.3. No API key, no billing, no per-request quota, and the tile provider is
configuration (`jsm.map.tile-url`), not code.

**Q59. Where do the tiles come from?**
The backend's `GET /api/geo/map-config` returns tile URL, attribution, zoom limits and centre from
`application.yml` (`jsm.map.*`), so a deployment can switch providers with environment variables.

**Q60. How does an employer place a pin?**
Select municipality → barangay (official PSGC list from `/api/geo/municipalities/{code}/barangays`) →
click the map or drag the marker → coordinates are shown to 6 decimals → the job is saved with
`latitude`, `longitude`, `municipalityCode`, `barangayCode` (`employer/post-job.html`, `JobPostRequest`).

**Q61. Are the coordinates validated?**
Twice. `GeoService.validate()` requires both-or-neither, global bounds, the point inside the selected
municipality polygon, the barangay belonging to that municipality, and the point inside the selected
barangay (100 m tolerance). The database also enforces `CHECK (job_posts_pin_complete)`.

**Q62. How does a marker know which job it represents?**
Each `JobResponse` in `GET /api/jobs/map` carries `id`, `jobTitle`, company, salary, barangay and
`distanceKm`; `jsm-map.js` builds one marker per job from those fields and binds a popup. Only posts
with both coordinates are returned.

**Q63. How does "Near Me" work and do you store my location?**
The browser's `navigator.geolocation` provides coordinates for that one search
(`nearLatitude`, `nearLongitude`, `radiusKm`); the server computes Haversine distance, filters by the
radius and sorts by distance. The position is never stored — there is no column for it.
## K. API and backend questions (64–69)

**Q64. What is REST and is your API RESTful?**
REST is a style: resources as URLs, actions as HTTP methods, stateless requests, JSON
representations. Ours is close to REST (e.g. `GET /api/jobs`, `POST /api/employers/jobs`,
`PATCH /api/applications/{id}/status`), with a few action-style endpoints such as
`PUT /api/admin/job-posts/{id}/approve` — pragmatic, still stateless and resource-scoped.

**Q65. Why use PUT for approve and PATCH for status?**
Relative to our API conventions: `PUT .../approve` sets a definite state of the post, while
`PATCH /applications/{id}/status` performs a partial update of one field. What matters is that the
verb is consistent and the server enforces the rules regardless of the verb.

**Q66. Which status codes does your API return?**
200 OK, 400 for validation/business errors (`IllegalArgumentException` via `GlobalExceptionHandler`),
401 unauthenticated, 403 wrong role or not the owner (`AccessDeniedException`), 404 unknown resource,
429 rate-limited, 500 unexpected (generic message only).

**Q67. Show one full request path.**
`POST /api/job-seekers/apply` → `JobSeekerController.apply()` → `JobService.applyForJob()` (checks
active + APPROVED + not already applied, computes `matchPercentage`) → `JobApplicationRepository.save`,
`ApplicationStatusHistoryRepository.save`, `NotificationService.notify` twice → writes
`job_applications`, `application_status_history`, `notifications`.

**Q68. How big can a response get / can a client ask for everything?**
No: `MAX_PAGE_SIZE = 100` clamps `size` in `JobService.clampSize()`; the map endpoint caps markers at
500 and ranking at 1000 candidates; admin lists are clamped 1–100. `GET /api/jobs?size=1000` answers
`size: 100` (verified in production smoke tests).

**Q69. How do you version your API?**
There is no version prefix (`/api/v1` is not used). Compatibility is handled at the data level instead:
`ApplicationStatus.from()` still accepts the pre-V6 names `APPLIED` and `UNDER_REVIEW`, so an old
client cannot break a status update.

## L. Docker questions (70–75)

**Q70. Why Docker?**
Reproducibility: the image contains exactly the JRE, the JAR and the frontend assets we built, so
Render runs what we tested — no dependency on the host's Java version or installed tools.

**Q71. Difference between an image and a container?**
An image is an immutable layer stack plus a start command; a container is a running instance of that
image with its own writable layer and processes. One image can start many containers.

**Q72. What does your Dockerfile's first stage do?**
`maven:3.9-eclipse-temurin-21`: copies `pom.xml` first and runs `dependency:go-offline` (cached layer),
then copies the source, the frontend folders and root HTML pages, and runs
`mvn -B -f backend/pom.xml -DskipTests package` to produce the executable JAR.

**Q73. Why multi-stage?**
So the final image contains no JDK, no Maven and no source — only a JRE and `app.jar`. Smaller image,
faster deploy, smaller attack surface.

**Q74. Why copy the HTML/CSS/JS into the build stage?**
Because `backend/pom.xml` `<resources>` copies `../assets`, `../job-seeker`, `../employer`, `../admin`
and root `*.html` into `static/` inside the JAR — that is how one Spring Boot process serves both the
pages and the API. The Docker build context must therefore be the repository root.

**Q75. How do environment variables reach the container?**
Render injects them; Spring resolves `${DB_URL}`, `${JWT_SECRET}`, `${PORT}` etc. from the process
environment. `backend/.env` is excluded by `.dockerignore` and git, so no secret can be baked into an
image.

## M. Deployment questions (76–81)

**Q76. How is the system deployed?**
GitHub `main` → Render (Docker) builds the image → container starts → Flyway migrates Supabase →
health check → traffic. Auto-deploy is on for `main`, so a push is a deployment.

**Q77. What happens on `git push`?**
Render receives the commit, rebuilds the image (Maven build inside Docker), starts a new container,
waits for it to become healthy, then switches traffic and retires the old container.

**Q78. What if the database is unavailable?**
Flyway/datasource startup fails and the container exits (deploy failed, previous version stays), or —
if it fails at runtime — API calls return 500 and `GET /api/health` returns 503 with
`database: DOWN`. The rate limiter fails **open** so a counter-table problem cannot lock users out.

**Q79. Why does the free instance sleep and how do you handle it?**
Render's free plan stops an idle container; the first request then waits 30–60 s. We run a GitHub
Action that pings `/api/health` every 10 minutes (`.github/workflows/keep-alive.yml`) and the frontend
allows a 120 s timeout (`API_TIMEOUT_MS` in `assets/js/api.js`).

**Q80. How would you roll back?**
Revert the commit on `main` (or redeploy a previous commit from Render). Migrations are additive and
never destructive, so an older application version can still read the newer schema.

**Q81. Why does production connect through the Supabase pooler?**
Because the direct database host is IPv6-only and not reachable from the host, while the pooler is
IPv4 and multiplexes connections. Flyway needs a real session, so we use the pooler's session port
(5432), not the transaction port (6543).

## N. Security questions (82–89)

**Q82. What is the difference between authentication and authorization?**
Authentication proves identity (login → JWT); authorization decides what that identity may do (role
rules + ownership checks). A seeker is authenticated for `/api/applications` but forbidden from
`/api/admin/users` (403).

**Q83. How do you prevent one seeker from reading another's records?**
Ownership checks in the service use the id from the token, never a body parameter:
`ApplicationService.ownsAsSeeker()` / `ownsAsEmployer()` / `requireJobOwner()`. A foreign record
answers 403 without revealing whether it exists.

**Q84. How are passwords stored?**
BCrypt hashes (cost 10) via `BCryptPasswordEncoder`; the hash is never returned by any endpoint, and
login answers the same `Invalid credentials` for an unknown email and a wrong password.

**Q85. What is in your JWT and how is it validated?**
Claims: `sub` (email), `userId`, `userType`, `iat`, `exp`. `JwtAuthenticationFilter` verifies the
HS256 signature with `JWT_SECRET`, checks expiry, reloads the account and requires it to be enabled —
so a suspension invalidates an existing token immediately.

**Q86. What if someone steals a token?**
They are the user until it expires (1 hour) or the account is suspended. This is exactly why
`localStorage` storage and the missing refresh/short-lived-token design are listed as limitations, with
the recommended fix (HttpOnly cookies + CSRF) in `SECURITY_AND_LIMITATIONS.md`.

**Q87. How do you prevent unauthorized job approval?**
`AdminController` is annotated `@PreAuthorize("hasRole('ADMIN')")` at class level, so every moderation
endpoint requires the admin role; the URL rules already require authentication. Each action also writes
an `audit_logs` row with the administrator taken from the security context.

**Q88. How do you prevent spam and password spray?**
`RateLimitFilter` + `RateLimiter` with fixed-window counters in `rate_limit_counters`: 20 logins/min,
10 registrations/hour, 10 reports/hour, 30 applications/hour by default (configurable, `0` disables one
limit). The client key is the last `X-Forwarded-For` entry — the address the proxy wrote — so a forged
header cannot reset the counter. It answers 429 with `Retry-After` and `X-RateLimit-*` headers.

**Q89. What are your remaining security gaps?**
JWT in `localStorage`, no CSP, no refresh endpoint, no per-account lockout, no email verification, no
virus scan, public Swagger UI, and (on the current deployed build) the password-free `admin++`
shortcut. All are documented in §13.1/§13.3 — say them before the panel does.

## O. Testing questions (90–94)

**Q90. How many tests do you have and what do they cover?**
59 JUnit test methods in 6 classes: matching (25), suspicious listings (12), reports (7), moderation
authorization (6), rate limiting (8), context/migration boot (1). Plus three scripted HTTP suites
(50 + 92 + 36 checks) and manual browser checks.

**Q91. What does `MatchingEngineTest` prove?**
The weights, each criterion's scoring (including missing-data handling), band classification,
explanation text, and skill parsing/normalisation — 25 test methods.

**Q92. Do you have integration tests?**
Yes: `JobSkillsMatchingSystemApplicationTests.contextLoads` starts the full context against PostgreSQL,
applies Flyway to V9 and validates every entity mapping; `ModerationAuthorizationTest` checks the
security annotations.

**Q93. What is not tested?**
Load/concurrency, automated UI/E2E, keyboard navigation, colour contrast, production moderation writes,
and real-user acceptance testing. No pen test or security audit was performed.

**Q94. Give an example of a bug your testing caught.**
The `@Builder.Default` bug: new job posts were saved inactive with 0 positions and applications with a
null status. The fix is visible in `User.java`, `JobApplication.java`, `EmployerProfile.java` and the
`JobPostRequest` DTO, and it is covered by the moderation/post flows.

## P. Limitations and future improvements (95–99)

**Q95. What is the biggest limitation of JSM?**
The match score can only judge what users typed: it trusts free text, does not expand synonyms and
ignores education, certifications and soft skills. It is transparent, not omniscient.

**Q96. What would you improve first?**
Security: rotate the seeded admin password, restore the access-code requirement, then move the token to
HttpOnly cookies with a CSP. After that: per-account login throttling and a password-reset flow.

**Q97. How would you scale this to the whole province?**
Replace the municipality enum/reference data with a PSGC-driven table (or a `municipalities` table),
add `pg_trgm`/full-text search, cache the reference GeoJSON, add a second instance behind a load
balancer (the app is stateless — no server session), and move rate-limit counters to a shared store
(they already are, in PostgreSQL).

**Q98. What happens when an employer edits or deletes a job?**
Edit: `JobService.updateJob()` checks ownership, only changes fields that were sent, keeps the current
approval (an approved post stays approved), and sends a `REJECTED`/`CHANGES_REQUESTED` post back to
`PENDING_REVIEW` as a resubmission. Delete: `DELETE /api/employers/jobs/{id}` removes the post and —
by `ON DELETE CASCADE` — its applications and their history; the employer is asked to confirm in the
UI because the action is destructive.

**Q99. Why should the panel believe your numbers?**
Because every number in this reviewer is traceable: weights are constants in `MatchingEngine`, the
table count comes from V1–V9, the endpoint list from the `@*Mapping` annotations, the test count from
`@Test` methods, and the live checks (health, job list, admin login) were executed against
`https://enuvex.onrender.com` on 5 December 2026. Where something could not be verified, it is marked
**[CHECK]** or **[NOT IMPL]** instead of being claimed.

---

# PART 15 — PRACTICE DEFENSE

## 15.1 Suggested 15-minute technical presentation

| Time | Section | Say | Show | Emphasise | Likely follow-up |
| --- | --- | --- | --- | --- | --- |
| 0:00–1:30 | Introduction | What JSM is, the four municipalities, the three roles, the problem | Landing page + login as each role | Scope is deliberately local | "Why only four municipalities?" |
| 1:30–3:30 | Architecture | Browser → Spring Boot (filters, controllers, services, repositories) → PostgreSQL; one JAR serves pages + API | §1.9 architecture diagram | Layered design + one deployable unit | "Why not separate frontend and backend?" |
| 3:30–5:30 | Database | 17 tables, keys, `unique_application`, cascade rules, migrations V1–V9 | ERD (§3.2) + `psql`/Supabase table list if allowed | Referential integrity and append-only history | "Why is history a separate table?" |
| 5:30–8:00 | Matching | Five weights, `earned / applicable`, missing-data rule, live 87 % example | A job card with the "Why this job matches you" panel | Determinism + explainability, **not AI** | "What if the employer lists no skills?" |
| 8:00–9:00 | Data structures | ArrayList/HashMap/HashSet/EnumMap; **no** Queue/PriorityQueue — the queue is a SQL filter, ranking is a sort | `MatchingEngine` / `JobService.rankJobs()` on screen | Honesty + complexity reasoning | "Queue vs PriorityQueue?" |
| 9:00–10:30 | Mapping | Leaflet + OSM, PSGC codes, pin placement, polygon validation, Near Me distance | Employer post-job map, then seeker map with radius | Server-side validation of coordinates | "How do you stop a pin outside Daet?" |
| 10:30–12:00 | Workflows | Post → PENDING_REVIEW → approve → apply → status pipeline → notifications | Admin pending list + applicant status change | State machines + authorization | "What stops a seeker from approving?" |
| 12:00–13:00 | Security | JWT, roles, ownership checks, rate limiting, auditing | 401/403 demo (no token, wrong role) | Four layers of authorization | "Where is the token stored?" |
| 13:00–14:00 | Docker & deployment | Multi-stage build, non-root, env vars, Flyway at startup, auto-deploy | `Dockerfile` + Render deploy log | Reproducibility, secrets never in the image | "What if `DB_URL` is wrong?" |
| 14:00–15:00 | Testing & conclusion | 59 tests + scripted suites + browser checks; limitations stated plainly | `mvn test` output or the testing report | Evidence, including what is *not* tested | "What would you improve first?" |

## 15.2 One-page last-minute reviewer

```
JSM = job + skills matching for Basud, Daet, Vinzons, Labo (4 municipalities, 125 PSGC barangays)
Stack: Java 21 · Spring Boot 3.4.2 · Spring Security + JJWT · JPA/Hibernate · PostgreSQL (Supabase,
       schema enuv) · Flyway V1–V9 · Docker multi-stage · Render · HTML/CSS/vanilla JS · Leaflet 1.9.4
Scale: 18 controllers · 15 services · 15 repositories · 16 entities · 13 enums · 36 pages · 59 tests
Auth: BCrypt(10) + HS256 JWT (1 h) · roles JOB_SEEKER/EMPLOYER/ADMIN · ownership checks in services
Match: 40 skills / 25 location / 15 employment type / 10 experience / 10 salary
       overall = earned / applicable × 100 (missing criteria leave the denominator)
Bands: ≥90 Excellent · ≥75 Strong · ≥60 Good · ≥40 Partial · else Low
DB rules: unique_application(seeker, job) · pin both-or-neither CHECK · one open flag per rule
          append-only application_status_history + audit_logs · notifications dedupe_key unique
Queue: NONE (SQL filter on moderation_status = 'PENDING_REVIEW'); PriorityQueue: NONE (Comparator sort)
Geo: Leaflet+OSM tiles from /api/geo/map-config · pin validated inside municipality + barangay polygon
     Near Me = geolocation → haversine (R = 6371.0088) → radius filter → sort by distance
Deploy: push main → Render Docker build → JRE + app.jar → Flyway → /api/health UP
Honest gaps: admin++ password-free on current build · JWT in localStorage · no CSP · no refresh
             · no E2E/load tests · free instance sleeps
```

## 15.3 Glossary

| Term | Meaning |
| --- | --- |
| **API** | Contract for one program to call another; here HTTP + JSON under `/api` |
| **Bean** | An object created and managed by Spring |
| **BCrypt** | Slow, salted password hashing function (cost 10 here) |
| **CORS** | Browser rule about which origins may read responses |
| **CSRF** | Attack that rides a logged-in cookie; not applicable to our header-based API |
| **DAO / Repository** | Data-access object; here a Spring Data interface |
| **DTO** | Data Transfer Object — the JSON shape, separate from the entity |
| **Entity** | Java class mapped to a table |
| **ERD** | Entity Relationship Diagram |
| **Flyway** | Migration tool that versions the schema (V1…V9) |
| **Foreign key** | Column referencing another table's primary key |
| **Haversine** | Formula for great-circle distance between two coordinates |
| **HikariCP** | JDBC connection pool used by Spring Boot |
| **Hibernate** | JPA implementation that generates SQL |
| **Idempotent** | Repeating an operation has no extra effect (our notification insert) |
| **Index** | Data structure that speeds up lookups on a column |
| **JAR** | Java archive containing compiled classes (here an executable Spring Boot JAR) |
| **JPA** | Java Persistence API specification |
| **JWT** | Signed token carrying claims (`sub`, `userId`, `userType`, `exp`) |
| **Lazy loading** | Loading a relation only when it is used |
| **M:N / 1:N / 1:1** | Cardinality of a relationship between tables |
| **Migration** | A versioned SQL change (V1–V9) |
| **ORM** | Object-relational mapping |
| **Pagination** | Splitting a result set into pages (`page`, `size`) |
| **Pin** | Employer-confirmed workplace coordinates |
| **PSGC** | Philippine Standard Geographic Code (municipality/barangay codes) |
| **Rate limiting** | Refusing requests over a limit per client per window |
| **Referential integrity** | The database refuses orphan rows |
| **REST** | Resource-oriented HTTP style |
| **Stateless** | The server keeps no session; each request carries its token |
| **Transaction** | All-or-nothing unit of database work |
| **Upsert / ON CONFLICT** | Insert-or-do-nothing used for notifications |
| **Weight** | Fixed importance of a matching criterion |

## 15.4 Quick comparison table of easily-confused concepts

| A | B | Difference | JSM use |
| --- | --- | --- | --- |
| Authentication | Authorization | Identity vs permission | Login/JWT vs roles + ownership |
| JPA | Hibernate | Specification vs implementation | `spring-boot-starter-data-jpa` → Hibernate |
| Image | Container | Blueprint vs running instance | `Dockerfile` image → Render container |
| Queue | PriorityQueue | Arrival order vs priority order | Neither is used |
| Sort | PriorityQueue | Full ordered copy vs head-only structure | `Comparator` sorting in `rankJobs()` |
| `HashMap` | `LinkedHashMap` | Unordered vs insertion-ordered | Lookups vs ordered JSON/analytics |
| `List` | `Set` | Duplicates/order vs uniqueness | Criteria list vs skill de-duplication |
| PUT | PATCH | Replace/set state vs partial update | `approve` vs `status` |
| 400 | 401/403 | Bad input vs unauthenticated/forbidden | Validation vs auth vs role/ownership |
| `@ManyToOne` | `@OneToOne` | Many rows point to one vs exactly one each | Post→employer vs profile→user |
| One-to-many | Many-to-many | FK on the "many" side vs associative table | Employer→posts vs seeker↔post via applications |
| Migration | `ddl-auto` | Explicit versioned SQL vs ORM-managed schema | Flyway applies, Hibernate only validates |
| Fetch eager/lazy | Batch fetch | Immediate vs on demand vs grouped loads | Lazy + `default_batch_fetch_size: 50` |
| Municipality | Province | Four covered LGUs vs Camarines Norte | Enum with 4 values |
| Match score | Rating/review | Deterministic arithmetic vs human opinion | `MatchingEngine` (no reviews exist) |

## 15.5 Difficult questions to practise aloud

1. "Does your system use a Queue or a PriorityQueue? Show me."
2. "What is the difference between ArrayList and LinkedList, and why did you choose one?"
3. "Prove your matching weights from the code, not from the documentation."
4. "A job has no salary and the seeker has no preference — what is the score out of?"
5. "How do you stop an employer from reading another employer's applicants?"
6. "How do you validate that a pin is really inside the stated barangay?"
7. "What happens to a token if you suspend the account mid-session?"
8. "Why did you use Docker instead of letting the host run Maven?"
9. "What exactly happens between `git push` and a live site?"
10. "What breaks if `DB_URL` is wrong, and how would you notice?"
11. "Where is the JWT stored, and what is the risk?"
12. "Which parts of your system are not tested?"
13. "Which document in your repository is out of date, and why?"
14. "Why is `ddl-auto` set to `validate` and not `update`?"
15. "How would you scale this to a whole province without rewriting the matching engine?"

## 15.6 Final self-check before the defense

- [ ] I can draw the architecture (browser → filters → controller → service → repository → DB) from memory.
- [ ] I can write the match formula and one worked example on the board.
- [ ] I can name the five weights and where they are defined.
- [ ] I can say "no Queue, no PriorityQueue" and justify it.
- [ ] I can name three foreign keys and one check constraint from memory.
- [ ] I can explain multi-stage Docker in three sentences.
- [ ] I can name 401 vs 403 and give one example of each from JSM.
- [ ] I can state three limitations honestly, including the `admin++` shortcut on the current build.
- [ ] I know that documents and code disagree in three places (§13.3) and I answer with the code.
- [ ] I have the live URL and the demo accounts ready (never the real secrets on a slide).

---

*End of reviewer. Generated from the repository at commit `3585457` (branch `main`) on 5 December
2026. Application code, database records, Render configuration and GitHub branches were not modified
while preparing this document.*
