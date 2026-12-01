# ENUVEX JSM — Technical Documentation: Languages, Data Structures, Algorithms, Security and Efficiency

**System:** ENUVEX Job & Skills Matching System (JSM) — a localized job marketplace for Basud, Daet, Vinzons and Labo, Camarines Norte.
**Live system:** https://enuvex.onrender.com
**Repository:** Hacking336/ENUVEX, branch main
**Audited commit:** `ffb6550`
**Coverage:** Basud · Daet · Vinzons · Labo, Camarines Norte
**Document date:** 1 December 2026
**This document was produced by inspecting the code and measuring the running system on 2026-12-01.** Every count below was taken from the repository; every latency was measured against the live service. Nothing here is estimated from memory.

---

## 0. What the system is, in one paragraph

A three-role web application. Job seekers build a profile with skills, education, experience, location and salary expectation, then search jobs with a transparent **match percentage**. Employers post jobs, get them moderated, and receive an applicant list **ranked by the same percentage**. Administrators verify employers, moderate posts, handle reports, suspend accounts and read an append-only audit log. One Java/Spring Boot process serves both the HTML pages and the `/api` endpoints; PostgreSQL stores everything.

| Fact | Value |
| --- | --- |
| Java source | 156 files, 14,153 lines (146 classes under `backend/src/main/java`) |
| Front-end JS | 13 files, 4,895 lines — 8 in-app files in `assets/js` total 3,182 lines |
| HTML pages | 36 application pages, 20,618 HTML lines overall |
| CSS | 10 files, 8,455 lines |
| SQL migrations | 9 files (V1–V9), 482 lines → **17 tables, 38 indexes** |
| Python tooling | 9 files, 3,130 lines (API check suites + docs/PDF helper) |
| REST endpoints | **120** `@…Mapping` handlers |
| Automated tests | **64** JUnit tests in 7 classes — all pass today |

## 1. Languages and what each one does here

Four languages are used deliberately, each for one layer. Nothing is included "because it is popular"; every entry below names the actual job it performs in this system.

| Language | Where it lives | What it does in JSM |
| --- | --- | --- |
| **Java 21** | `backend/src/main/java` | The whole server: Spring Boot 3.4.2 boots one process that serves the static pages **and** the JSON API. Contains 146 classes in 9 packages: `controller`, `service`, `repository`, `model`, `model/enums`, `dto`, `config`, `exception`, `ratelimit`. |
| **SQL** | `backend/src/main/resources/db/migration/V1–V9` | Schema definition only. Flyway applies these 9 versioned migrations on startup; the application never writes DDL at runtime. 17 tables, 38 indexes, 482 lines. |
| **JavaScript (vanilla, no framework)** | `assets/js/*.js` (8 files, 3,182 lines) + inline `<script>` per page | Browser behaviour only: `api.js` is the single fetch/token/timeout wrapper; `role-app.js` boots each role shell (identity, notifications, employer data); `jsm-map.js` drives the Leaflet map; `jsm-match.js` renders the score breakdown; `jsm-inbox.js` the notification UI; `layout.js` the shared navigation/sidebar; `landing.js` and `main.js` the public pages. |
| **HTML5 + CSS3** | 36 pages under `/`, `admin/`, `employer/`, `job-seeker/`; 10 CSS files | Server-rendered-as-static multi-page UI. Each page is its own document that fetches JSON from the API — there is no client-side router and no build step. |
| **YAML** | `application.yml`, workflow and compose files | Configuration: datasource, JPA batch settings, Hikari pool, rate-limit windows, moderation flags, CORS origins. |
| **Python 3** | `tools/`, `scripts/` (9 files) | **Not part of the running product.** Test harnesses that drive the HTTP API (`phase7_security_check.py` 50 checks, `phase6_moderation_check.py` 92, `phase6_job_moderation_check.py` 36, plus matching/tracking/skills API checks) and a Markdown→PDF helper for the documentation. |
| **Bash / Dockerfile** | `Dockerfile`, `scripts/` | Build and deploy: multi-stage image that compiles with Maven and runs the jar on a JRE; Render uses this Dockerfile. |

### 1.1 Libraries actually used (verified in `pom.xml`)

| Library | Role |
| --- | --- |
| Spring Boot 3.4.2 (Web, Data JPA, Security, Validation) | HTTP layer, dependency injection, transactions, bean validation |
| Hibernate 6.6.5 / Spring Data JPA | ORM, derived queries, `Specification` for job search, JPQL aggregate queries |
| Flyway 10 | Ordered schema migrations, `clean-disabled: true` |
| JJWT 0.12.5 | HS256 access and refresh tokens |
| BCrypt (`BCryptPasswordEncoder`, cost 10) | Password hashing |
| PostgreSQL JDBC driver | Talks to Supabase Postgres (TLS required in production) |
| Lombok | Boilerplate reduction (`@Data`, `@RequiredArgsConstructor`) |
| Springdoc OpenAPI | `/swagger-ui` and `/api-docs` (public — a disclosed limitation) |
| Leaflet 1.9.4 + OpenStreetMap-compatible tiles | Job map, barangay boundaries, pins, radius search |
| Font Awesome | Icons |

Deliberately **absent**: no React/Vue/Angular, no Node runtime in production, no Redis, no message queue, no LLM/AI service. The matching score is arithmetic, not a model — a fact the project states openly and defends.

---

## 2. How a request flows

```
Browser page (static HTML + JS)
        │  fetch('/api/...', Authorization: Bearer <JWT>)
        ▼
RateLimitFilter        → only /auth/login, /auth/register, /moderation/reports, /job-seekers/apply
        ▼
JwtAuthenticationFilter → validates HS256 token, RE-READS the user row (so suspension is instant)
        ▼
SecurityConfig URL rules + @PreAuthorize on controllers
        ▼
Controller (thin: parse, authorise, delegate)
        ▼
Service (all business rules: matching, moderation, analytics, ownership checks)
        ▼
Repository (Spring Data JPA — derived queries, @Query aggregates, Specifications)
        ▼
PostgreSQL (schema `enuv`, 17 tables, 38 indexes)
```

The same JVM serves `/`, `/login.html`, `/admin/*.html` … from `src/main/resources/static`, so there is no separate front-end host and no CORS problem in normal use. CORS is still configured with a fixed origin list for the custom domain and Capacitor shells.

## 3. Data structures

"Data structure" here means two things, and both are documented: the persistent structures in PostgreSQL, and the in-memory Java structures that do the work.

### 3.1 Persistent structure — 17 tables in schema `enuv`

| Domain | Tables | Key relationships |
| --- | --- | --- |
| Identity | `users` | Root of everything. `email` UNIQUE, `user_type` (`JOB_SEEKER` / `EMPLOYER` / `ADMIN`), `is_active` (suspension), `is_verified` |
| Profiles | `job_seeker_profiles`, `employer_profiles` | 1:1 with `users` via UNIQUE `user_id`, `ON DELETE CASCADE`. Seeker holds skills/education/experience/preferences; employer holds business name, verification status |
| Listings | `job_posts` | Many:1 to `employer_profiles`. Carries `moderation_status`, `active`, municipality/barangay, optional `latitude`/`longitude` pin, salary range |
| Applications | `job_applications`, `application_status_history`, `application_interviews` | Application is the join of seeker × job post (unique pair enforced); history is an append-only timeline of status changes; interviews attach to an application |
| Engagement | `saved_jobs`, `notifications` | Per-user rows with a `dedupe_key` so the same event cannot notify twice |
| Moderation | `reports`, `suspicious_listings`, `audit_logs` | Reports point at a target (job/employer/user); suspicious listings hold rule-based flags and a dismissal state; audit log is append-only (no write/update/delete route exists) |
| Content | `learning_resources`, `skill_learning_interests`, `uploaded_files` | Learning content by skill; uploads stored **as bytes in Postgres** (no writable volume) |
| Operations | `rate_limit_counters`, `activity_log` | Fixed-window counters keyed by action + client key; activity feed |

Design choices worth defending: schema-qualified (`currentSchema=enuv`) so the database can be shared without collisions; every migration additive; `flyway.clean-disabled: true` so a misconfiguration cannot wipe production; **38 indexes** covering the access paths (seeker's applications, job moderation status, municipality grouping, rate-limit lookup).

### 3.2 In-memory structures — and why each one

| Structure | Where | Why this one |
| --- | --- | --- |
| `EnumMap<Municipality, List<Municipality>> NEARBY` | `MatchingEngine:64` | Constant-time lookup of bordering municipalities. Array-backed, no hashing, allocation-free at request time; built once in a `static` block |
| `EnumMap<EmploymentType, List<EmploymentType>> COMPATIBLE_TYPES` | `MatchingEngine:74` | "Full-time seeker would accept contract" adjacency, same reasoning |
| `EnumMap<ApplicationStatus, Set<ApplicationStatus>> TRANSITIONS` | `ApplicationService:34` | Encodes the application state machine as data, not as an if-chain. Illegal transitions are rejected in one place |
| `LinkedHashMap` | DTOs and services throughout | **Deterministic JSON key order** — dashboards and analytics render stably between calls. A `HashMap` here would shuffle key order |
| `HashMap` for counting/grouping | `AdminController:99-229`, `SkillsGapService`, `EmployerAnalyticsService` | O(1) accumulation of per-status / per-municipality / per-skill counts in a single pass |
| `TreeMap<Integer, Long>` | `EmployerAnalyticsService:576` | Score histogram sorted by band — ordering required by the chart |
| `HashSet<String>` normalized skills | `MatchingEngine.normalizedSkills` | O(1) membership instead of scanning a list per required skill; also de-duplicates input |
| `List` + `Comparator` chains | ranking, applicant sort, skills gap | Multi-key ordering with explicit tie-breaks and `nullsLast` |
| `Page` / `PageImpl` | `JobService.rankJobs` | Uniform pagination envelope for every list endpoint |
| `record` types | `RateLimitDecision`, `ReportRequest`, DTO carriers | Immutable, no boilerplate, safe to log |

One deliberate change in the deployed performance work: the admin count maps moved from `EnumMap` to `HashMap` so a **NULL** enum value coming from a legacy row cannot throw on insert.

---

## 4. Algorithms

### 4.1 The core: deterministic weighted matching

File: `backend/src/main/java/com/jobskills/service/MatchingEngine.java` (518 lines, the only place a score is ever computed).

| Criterion | Weight | Rule |
| --- | --- | --- |
| Skills | 40 | `matched / required × 100`, membership against a normalized set |
| Location | 25 | same barangay 100 · same municipality 80 · bordering municipality 50 · elsewhere 10 |
| Employment type | 15 | exact 100 · compatible type 60 · otherwise 0 |
| Experience | 10 | meets requirement 100 · partial `years / required × 100` · none 0 |
| Salary | 10 | range contains expectation 100 · overlap proportional 50–100 · open-ended 60 · disjoint 0 |

```
final % = earned points / applicable weight × 100
applicable weight = 100 − weight of every criterion that cannot be judged
```

The denominator adjustment is the part worth explaining to a panel: if the employer disclosed no salary, salary is **removed** from the denominator rather than scored 0. Missing data can neither punish nor reward a seeker. Bands: **Excellent ≥ 90, Strong 75–89, Good 60–74, Partial 40–59, Low < 40**.

Worked example — seeker skills {Java, SQL}, Daet; job requires {Java, SQL, Docker}, same barangay, full-time (seeker prefers full-time), 1 year required (seeker has 2), salary 20–30k vs expectation 25k:

```
skills    3 required, 2 matched → 66.7% × 40 = 26.7
location  same barangay                        = 25.0
employment exact match                         = 15.0
experience meets                               = 10.0
salary   20k < 25k ≤ 30k, range covers it      = 10.0
                                      earned = 86.7 / 100 → 87%  "Strong Match"
```

The same engine instance scores the seeker's list, the recommendations, the employer's applicant ranking and the admin statistics — so the three roles can never disagree about the same pair. That consistency is by construction, not by convention.

### 4.2 Supporting algorithms

| Algorithm | Implementation | Complexity |
| --- | --- | --- |
| **Skill tokenization + normalization** | split on commas, semicolons, newlines, bullets or pipes, lowercase, unify smart quotes, trim edge punctuation, de-duplicate via set (`MatchingEngine.splitSkills`) | O(s) in skill-string length |
| **Experience parsing** | regex `(\d+(\.\d+)?)\s*(years or yrs)`; token set maps "none / entry level / fresh graduate" to 0 years | O(1) per string |
| **Geo distance** | Haversine great-circle formula, `GeoService.distanceKm` | O(1) per pair |
| **Barangay boundary test** | point-to-polygon by minimum point-to-segment distance over every ring vertex | O(v) per barangay, v = vertices |
| **Job ranking** | filter by `Specification` → map to DTO (score) → filter by minimum match band → sort → slice page | O(n log n) with n ≤ **1000** ranked candidates; page size ≤ **100** |
| **Applicant ranking** | same engine, `Comparator` chain by match, skills, experience, availability, name | O(m log m), m = applicants per post |
| **Skills-gap priority** | count demand per skill in one pass (`HashMap`), score by opportunity count + area demand, sort with chained comparator | O(n + k log k) |
| **What-if simulation** | cache current scores in `HashMap<Long,Double>`, re-score only the hypothetical skill, diff the set | O(n) re-score against cached baseline |
| **Application state machine** | `EnumMap<Status, Set<Status>>`, single validation point | O(1) |
| **Duplicate-notification guard** | deterministic `dedupe_key` per event, UNIQUE in DB | O(1) |
| **Rate limiting** | fixed window: `windowStart = now − (now mod w)`, counter row per action+client key, `Retry-After` on refusal, **fail-open** on DB error | O(1) + 1 round trip |
| **Admin aggregate counts** | JPQL `GROUP BY` instead of loading rows and counting in Java (deployed 2026-12-01) | O(groups) instead of O(rows) |
| **Batch fetching** | `hibernate.default_batch_fetch_size: 50` → lazy associations load in `IN (…)` batches instead of N+1 | O(1) queries per batch |

## 5. Security

### 5.1 Controls that exist in the code

| Layer | Mechanism | Where |
| --- | --- | --- |
| Passwords | BCrypt cost 10; hash never returned by any endpoint | `UserService`, Spring Security |
| Tokens | JJWT 0.12.5, HS256, `JWT_SECRET` **has no default** — the app refuses to start without it; 1-hour expiry | `JwtService`, `application.yml` |
| Session state | Stateless JWT; the filter **re-reads the user row on every request**, so suspension takes effect immediately | `JwtAuthenticationFilter`, `CustomUserDetailsService` |
| Route authorisation | URL rules in `SecurityConfig` **plus** class-level `@PreAuthorize` role checks | `config/SecurityConfig.java`, controllers |
| Ownership (IDOR) | Services check that the employer owns the post / the seeker owns the application; foreign rows answer `403`, not `404`-vs-`200` leaks | `ApplicationService`, `EmployerAnalyticsService` |
| Rate limiting | Persistent fixed-window counters in `rate_limit_counters` (V9) for login, registration, report, application; client key is the **last** `X-Forwarded-For` entry (the proxy's), so a forged header cannot reset the budget; fails **open** if the table is unreachable | `ratelimit/RateLimiter.java`, `RateLimitFilter` |
| Input handling | Bean validation, enum/typed parameters, page-size cap 100, all SQL through JPA parameters, DTOs that exclude ids/roles/status | `dto/`, `JobService` |
| XSS | Every rendered list escapes values (`esc()` / `ROLE.esc`) before inserting into HTML | page scripts |
| CSV injection | Analytics export neutralises cells starting with `=`, `+`, `-`, `@`, tab, CR | `EmployerAnalyticsService` |
| Uploads | Registration only, 5 MB cap, bytes stored in Postgres, served with the recorded content type | `FilesController`, `uploaded_files` |
| Headers | `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`, `Cache-Control: no-store` on API | `SecurityConfig` |
| Errors | Generic bodies; stack traces logged, never returned; correct 400/401/403/404/409/429 instead of blanket 500 | `GlobalExceptionHandler` |
| Audit | Append-only `audit_logs`; no write/update/delete route exists | `AdminController` |
| Self-protection | An admin cannot suspend themselves or the last remaining admin | `AdminService` |

### 5.2 Known weaknesses — stated plainly

| # | Weakness | Consequence |
| --- | --- | --- |
| 1 | **The `admin++` shortcut signed in with an empty password.** Found live on 2026-12-01: `POST /api/auth/login {"email":"admin++","password":""}` returned **200 with an ADMIN token** | Anyone who knew the name reached the admin console. **Fixed and deployed the same day (see §12):** the shortcut now requires the configured `JSM_ADMIN_ACCESS_CODE`, and an empty or wrong password answers 400 |
| 2 | JWT stored in `localStorage` | Any XSS on the origin can read the token; mitigated by escaping, not eliminated |
| 3 | No Content-Security-Policy | Inline scripts everywhere make a strict CSP a larger change |
| 4 | Seeded admin password is a documented public hash | Must be rotated by the operator |
| 5 | No account lockout, only per-address limits | A patient attacker can retry at the window rate |
| 6 | Public Swagger UI and `/api-docs` | API shape is discoverable |
| 7 | No email/SMS verification or password reset | Recovery requires an administrator |
| 8 | No virus scanning of uploads | Images stored as-is |

### 5.3 What has actually been tested

- `mvn test` today: **64 tests, 0 failures**, including 6 authorisation tests (admin routes require `ROLE_ADMIN`, audit read-only, employers cannot self-verify) and 8 rate-limiter tests (including the spoofed-header case).
- `tools/phase7_security_check.py`: **50/50** HTTP assertions on a local instance — role separation, tampered tokens, suspension killing a live session, IDOR on applications/applicants/skills, page-size cap, 400-not-500 cases, headers.
- Live production: health `UP`, anonymous admin route `401`, hardening headers present, rate-limit headers decrementing, and the closed admin shortcut verified after the fix.
- **Not done:** independent penetration test, load test, screen-reader pass, backup-restore rehearsal.

---

## 6. Efficiency — measured, not claimed

### 6.1 Response times (measured against the live service on 2026-12-01, warm instance)

| Request | Time | Note |
| --- | --- | --- |
| `GET /` | 0.49 s | static landing page |
| `GET /login.html` | 0.32 s | static page |
| `GET /api/health` | 0.73 s | includes a real database round trip |
| `GET /api/jobs?page=0&size=12` | 0.94 s | specification + DTO mapping + employer load |
| Cold start (free tier, measured in the Phase 9 audit) | **63.5 s** | earlier observation: ≈2 min 12 s |

### 6.2 Where the time actually goes

The application host is in **Singapore**; the database is in **Paris** (`aws-1-eu-west-3`). Each database round trip costs ≈ **0.33 s**. That single fact dominates every dashboard: a screen that issues 13 queries costs ~4 s before any rendering. This is why the optimisation work targets **query count**, not Java loops — the Java-side matching of 1,000 jobs is microseconds compared with one extra round trip.

| Screen | Before (round trips) | After (deployed) |
| --- | --- | --- |
| `/admin/moderation-overview` | ≈20 | ≈5 grouped queries |
| `/admin/dashboard` | ≈13 | ≈4 grouped queries |
| `/admin/reports` | ≈19 | ≈6 grouped queries |
| Employer applicant lists | 1 + N per job (lazy seeker/user/skills) | 1 + N/50 batches |

### 6.3 Algorithmic cost

| Operation | Cost | Practical bound |
| --- | --- | --- |
| Score one job for one seeker | O(s + k) set lookups | s ≈ 10 skills, k ≈ 5 required → ~15 ops |
| Rank a job list | O(n log n) | n capped at **1000** → ~10k comparisons |
| Page a list | O(page size) | capped at **100** |
| Match on a single job page | O(1) extra queries | job + employer batch |
| Skills-gap analysis | O(n + k log k) | n = approved jobs scanned |
| Rate-limit check | O(1) + 1 DB write | per protected request |
| Admin aggregates | O(groups) in SQL | 4 statuses, 4 municipalities, 7 application states |

### 6.4 Honest limits of the efficiency claim

- **Cold start is the biggest real-world cost**: on the free plan the instance sleeps after 15 minutes; the first visitor waits ~1 minute. The keep-alive workflow runs only a few times a day (not the every-10-minutes it asks for), so this is common, not rare.
- No load or concurrency test has been run; results are single-instance, small-dataset observations.
- Browser-side pagination on three admin lists (`/employers`, `/users`, `/suspicious-listings`) means payload grows with table size.
- No caching layer; every request hits Postgres. Acceptable at this scale, not at 10⁵ users.

---

## 7. How good is this system for actual job hunting?

This is the question a panel usually means, and it deserves a split answer: what the design genuinely improves, and what it cannot claim.

### 7.1 Where it genuinely helps a seeker

| Capability | Effect on job hunting |
| --- | --- |
| Transparent match score with per-criterion sentences | The seeker sees *why* a job fits ("2 of 3 required skills found", "same barangay") instead of an opaque list. Actionable: the missing skill is named |
| Skills-gap analysis + what-if simulation | Turns rejections into a study plan — which skill unlocks the most jobs in that municipality, with demand evidence |
| Nearby-municipality scoring + radius search | Matches the real commuting pattern of a rural area where the next town may be 20 minutes away |
| Municipality/barangay granularity with 125 official barangays | Local relevance that a national job board does not offer |
| Application tracker with timeline and notifications | Removes the "did they even see it?" uncertainty, which is the main reason local applicants stop applying |
| Employer side uses the identical score | Shortlisting is consistent with what the seeker was shown; no hidden second ranking |

### 7.2 What it cannot claim

- **No adoption data.** No real employers or seekers have used it in a study; there are no satisfaction scores, no time-to-hire numbers and no outcome claims anywhere in the documentation. Any figure presented as "improves hiring by X%" would be fabricated.
- **No learning model.** The score is arithmetic with fixed weights; it does not learn from clicks or hires. That is a deliberate, defensible choice (explainable, auditable, deterministic) — not a limitation hidden behind jargon.
- **No CV parsing or email alerts.** A seeker still applies manually and must sign in to see updates.
- **Demo-scale data.** The production instance holds seeded sample postings; relevance at scale is untested.
- **No mobile app.** Responsive web only.

### 7.3 The defensible claim

> For a seeker in Basud, Daet, Vinzons or Labo, the system turns a scattered Facebook-group job hunt into a ranked, explainable shortlist with a per-criterion reason, a barangay-level location match and a concrete skills plan — and it gives the employer the same transparent ranking. What it does **not** do is learn, predict hiring probability, or replace the employer's judgement.

## 8. Verification snapshot (2026-12-01)

| Check | Command / method | Result |
| --- | --- | --- |
| Full automated suite | `mvn test` against PostgreSQL 16.2 (Flyway V1–V9, `ddl-auto=validate`) | **64 tests, 0 failures, BUILD SUCCESS** |
| Migration on a fresh database | app start | 9 migrations applied, schema at v9 |
| Dashboard endpoints with real rows | seeded 2 jobs + 1 application + 1 report, then HTTP GET per role | all 200; grouped counts matched independent totals |
| Production health | `GET /api/health` | 200, status UP, database UP, 0.73 s |
| Production deploy state | Render API | deploy `live` on commit `ffb6550`, not suspended |

Test classes: `MatchingEngineTest` 25, `SuspiciousListingServiceTest` 12, `RateLimiterTest` 8, `ReportServiceTest` 7, `ModerationAuthorizationTest` 6, `JobAutoApprovalTest` 5, `JobSkillsMatchingSystemApplicationTests` 1. Note: the README and the QA report still say 59 — the 5 auto-approval tests were added afterwards.

## 9. Quick answers for the panel

**"What algorithm do you use?"** A deterministic weighted score over five criteria (40/25/15/10/10), with the denominator reduced when a criterion is not judgeable, so missing data neither punishes nor rewards. Bands and per-criterion explanations come from the same function that ranks the employer's applicants.

**"Is it AI?"** No. It is rule-based arithmetic with fixed weights, which is why every score can be explained line by line and reproduced exactly. A learning model would be a different project with different data requirements and no auditability.

**"Why so many languages for a student system?"** One server language (Java) for the API and pages, one data language (SQL) for the schema, one client language (vanilla JS) for the browser, plus Python used **only** as an external test harness. There is no build step for the front end and no second runtime in production.

**"What data structures matter?"** `EnumMap` adjacency for bordering municipalities and the application state machine, `HashSet` for O(1) skill membership, `LinkedHashMap` for stable JSON key order, `TreeMap` for the score histogram, and PostgreSQL `GROUP BY` aggregates instead of loading rows to count them.

**"How fast is it?"** Warm: 0.3–0.9 s per request on the free tier, measured today. Cold: ~1 minute, because the host sleeps. The dominant cost is the ~0.33 s database round trip between Singapore and Paris, which is why the optimisation work reduces query count rather than Java work.

**"What are the security weaknesses?"** Point at §5.2 and answer honestly: JWT in `localStorage`, no CSP, no per-account lockout, public Swagger. The empty-password admin shortcut was found and closed on 2026-12-01 — naming a fixed issue is stronger than being caught by it.

**"Does it improve employment outcomes?"** No such claim is made. There is no user study. What is claimed is narrower and defensible: local relevance, an explainable ranking, and a skills plan that tells a seeker exactly what to learn next.

## 10. Open items before a defense

| # | Item | Status |
| --- | --- | --- |
| 1 | `admin++` empty-password sign-in returned an ADMIN token in production | **Fixed and deployed 2026-12-01** — empty and wrong passwords now answer 400 |
| 2 | Dashboard query-count optimisation (grouped counts + batch fetch + pool) | **Deployed 2026-12-01** in commit `27fb5b4` |
| 3 | Cold start on the free tier | Mitigate: warm the site 2–3 minutes early, screenshots as backup |
| 4 | Test count in README/QA report says 59, actual 64 | Documentation nit |
| 5 | `docs/final-release/RENDER_AUTODEPLOY_DIAGNOSIS.md` §1 still opens with a withdrawn verdict | Documentation nit |
| 6 | Seeded admin password not rotated | Operator task |

## 11. Is the deployed app up to date?

Checked on 2026-12-01 at 12:31 UTC by comparing three places: GitHub `main`, the Render deploy history, and the working copy.

| Place | State |
| --- | --- |
| GitHub `main` (head) | `ffb6550` — "fix: require the admin access code for the name-only administrator sign-in", pushed 12:24 UTC |
| Render production deploy | `dep-dc7bp6tg1s2s73be29d0` on the **same** commit `ffb6550` — status **live**, finished 12:28:26 UTC |
| Working copy | Clean — nothing modified, nothing staged, `HEAD` = `ffb6550` |

**Answer:** yes. The repository, the deployment and the working copy are on the same commit, and there is no failed or pending deploy in between. An earlier attempt (`1538908`) did fail its build at 04:29 UTC, but it was replaced by `4c339c7` four minutes later, and that in turn by the two commits below.

| Question | Answer |
| --- | --- |
| Is production running the latest committed code? | Yes — `ffb6550` |
| Does the deployed build include the dashboard speed-up? | Yes — commit `27fb5b4` |
| Does it include the admin sign-in fix? | Yes — commit `ffb6550` |
| Does it include the current database schema? | Yes — Flyway v9, unchanged by either commit |
| Is there anything local that is not deployed? | No |

## 12. Fix applied and deployed — 2026-12-01 12:28 UTC

Two commits went to `main`, and Render auto-deployed them.

| Item | Detail |
| --- | --- |
| Commit `27fb5b4` | **perf:** count dashboard figures in SQL instead of loading every row — grouped aggregate queries, Hibernate `default_batch_fetch_size: 50`, Hikari pool 10/idle 2 |
| Commit `ffb6550` | **fix:** the name-only administrator sign-in now requires the configured `JSM_ADMIN_ACCESS_CODE` |
| Deploy | `dep-dc7bp6tg1s2s73be29d0` on `ffb6550` — **live at 12:28:26 UTC** (3 min 27 s build) |

### 12.1 What the sign-in fix changes

`UserService.login` now treats the `admin` / `admin++` shortcut as unlocked only when **both** conditions hold: the deployment defines `JSM_ADMIN_ACCESS_CODE`, and the typed password equals it in constant time. A blank password is refused like any other wrong one, and when no code is configured the shortcut is closed completely, leaving email + password as the only administrator route.

The production service does have `JSM_ADMIN_ACCESS_CODE` configured, so the shortcut still works for whoever holds the code — the demo path is preserved, just no longer passwordless.

### 12.2 Verified behaviour

| Case | Where | Result |
| --- | --- | --- |
| 64 JUnit tests | local, PostgreSQL 16.2 | **64 passed, 0 failures** |
| `admin++` + empty password, code configured | local | **400** |
| `admin++` + wrong code, code configured | local | **400** |
| `admin++` + correct code, code configured | local | **200** with ADMIN token |
| Seeker email + password (both configurations) | local | **200** |
| `admin++` + any password, no code configured | local | **400** |
| `admin++` + empty password | **production** | **400** `Invalid admin credentials` |
| `admin++` + wrong password | **production** | **400** |
| `GET /api/admin/dashboard` anonymous | **production** | **401** |
| `GET /api/health`, `/login.html`, `/api/jobs` | **production** | 200 |

One thing deliberately **not** done: the real access code was never typed into a command or document, so the production "correct code → 200" path is inferred from the identical code path proven locally plus the fact that the variable is configured — not executed against production.

### 12.3 Still open

| Item | Note |
| --- | --- |
| Seeded administrator password | The migration seeds a documented example BCrypt hash; rotating it is still an operator task |
| Cold start on the free tier | Unchanged — warm the site 2–3 minutes before a demo |
| Test count in README / QA report | Still says 59; the suite is 64 |
| `RENDER_AUTODEPLOY_DIAGNOSIS.md` §1 | Still opens with a withdrawn verdict |
| Authenticated production walkthrough | Not run — needs the real code and production accounts |
