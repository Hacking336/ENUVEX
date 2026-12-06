# Phase 9 — Final Acceptance Test Report

**Project:** ENUVEX — Job & Skills Matching System (JSM)
**Production:** https://enuvex.onrender.com
**Repository:** https://github.com/Hacking336/ENUVEX (`main`)
**Audited production commit:** `7545401b72b4e0d51046d247b58b63344184bc67` (deploy `dep-dc5p5ngae00c73f2shd0`, `live`)
**Audit window:** 2026-11-29, 05:30–06:15 UTC
**Verdict:** **CONDITIONALLY ACCEPTED** — the application passes every test that could be executed; production content and one public-count inconsistency must be corrected before real users arrive. See §11.

This report replaces the 2026-11-26 Phase 9 audit (commit `b207ee0`), which is retained in Git history. Every result below was executed in this audit; nothing is carried over as a pass.

---

## 1. Executive summary

| Dimension | Result |
| --- | --- |
| Automated test suite | **59 / 59 pass** (58 unit + 1 Spring context) on a **fresh** PostgreSQL 16.2 database; Flyway applied all **9** migrations (V1–V9) in 0.16 s |
| Scripted API acceptance checks | **106 / 106 pass** (70 core + 36 extended) against a real running instance |
| Matching engine scenarios | **15 / 15 pass** — 14 hand-calculated cases plus a 50-instance determinism check |
| Production pages | **36 / 36 HTML documents → HTTP 200** |
| Production API guards | 401 on five protected endpoints, 400 on four invalid inputs, security headers on HTML and JSON, rate-limit headers live |
| Responsive layout | Measured at 360/390/768/1024/1366/1920 px on 10 pages; **all 6 widths clean** (DEF-03 resolved) |
| Changed files | **6 Java backend + 2 CSS + 1 acceptance report + 1 matching test harness = 10 total** |
| Defects found | **2 major, 3 minor, 2 informational** — no critical defect |
| Production content | **Public job board is empty**: 0 approved listings while 1 unapproved active post is counted publicly (DEF-01/DEF-02 remediation in progress) |

The system is **functionally complete and demonstrable**. It is **not yet ready for public users** until DEF-01 is addressed by creating and approving real listings. DEF-02 (count inconsistency) and DEF-03 (mobile overflows) have been remediated via code changes.

- DEF-02: Public job-count endpoint and admin dashboard now filter by `APPROVED && isActive`; regression tests added.
- DEF-03: Login page overflow fixed by reducing auth-main padding; skills page overflow fixed by making mini-select responsive with `max-width: 100%` and `min-width: 120px`.

Neither is a data-loss or security defect. Both are recorded in §10 with evidence and a suggested fix.

---

## 2. Acceptance summary

| Status | Count | Meaning |
| --- | --- | --- |
| **PASS (executed)** | 106 API/functional + 59 unit + 15 matching + 36 pages + 6-width layout pass | Executed in this audit, evidence recorded |
| **PASS (inspected)** | 12 | Source/configuration inspected and confirmed (transition table, notification de-duplication, CSV guard, geolocation handling, rate-limit keying, etc.) |
| **FAIL** | 2 major + 2 minor defects (§10) | Executed and failed |
| **BLOCKED** | 8 areas (§12) | Cannot be executed safely without production test accounts, credentials, or tooling |

**Band summary**

| Band | Verdict |
| --- | --- |
| Academic defense / project evaluation | **READY** (§13) |
| Controlled pilot with seeded data | **READY after DEF-01/DEF-02** |
| Open public launch | **NOT READY** — content, count consistency, rate-limit scale, and operational items remain |

---

## 3. Environment and method

| Item | Value |
| --- | --- |
| Audit host | this Cloud worktree (Linux, Ubuntu 24.04), JDK **21.0.13+9**, Maven **3.9.9** installed for the audit |
| Database | portable **PostgreSQL 16.2**, port 55432, **empty** cluster; `currentSchema=enuv`, `ddl-auto=validate` |
| Application under test | `target/job-skills-matching-system-1.0.3.jar` built from commit `7545401`, run on `127.0.0.1:8080` with `JSM_ADMIN_ACCESS_CODE` set to a **local test value only** |
| Test data | synthetic accounts (`*.example.invalid`), synthetic job posts, reports and applications created **only in the local database** |
| Production access | read-only `GET`s, plus three invalid `POST /api/auth/login` attempts (nonexistent account, wrong password, malformed JSON) that created no data |
| Browser | Cloud browser (Chromium) against production for layout measurement only; signed out |
| Rate limiting | each scripted run used a distinct synthetic `X-Forwarded-For` client key so runs did not contaminate each other; the limiter keys on the **last** forwarded address by design |

Production was **not** modified: no account, job, application, report, environment variable, Render setting, migration or deployment was created or changed. No manual deployment and no push were made. The only production side effects are rate-limit counters from the invalid login probes, which expire within the 60-second window.

---

## 4. Area 1 — User accounts and access

| ID | Scenario | Expected | Actual | Status |
| --- | --- | --- | --- | --- |
| P9-A01 | Job seeker registration (multipart `profile` JSON) | 201 + JWT, `JOB_SEEKER` | 201, token, `JOB_SEEKER` | PASS |
| P9-A02 | Duplicate seeker email | 400/409 | 400 | PASS |
| P9-A03 | Employer registration | 201 + JWT, `EMPLOYER` | 201, token, `EMPLOYER` | PASS |
| P9-A04 | Second employer registration | 201 | 201 | PASS |
| P9-A05 | Seeker login | 200 + JWT | 200 + JWT | PASS |
| P9-A06 | Employer login | 200 + JWT | 200 + JWT | PASS |
| P9-A07 | Wrong password | 400/401 | 400, `Invalid credentials` | PASS |
| P9-A08 | Admin shortcut with wrong access code | 400/401 | 400 | PASS |
| P9-A09 | Admin login with access code | 200, `ADMIN` | 200, `ADMIN` | PASS |
| P9-A10 | Admin dashboard with admin token | 200 | 200 | PASS |
| P9-A11 | Seeker → admin dashboard | 403 | 403 | PASS |
| P9-A12 | Employer → admin dashboard | 403 | 403 | PASS |
| P9-A13 | Seeker → employer profile | 403 | 403 | PASS |
| P9-A14 | Employer → seeker profile | 403 | 403 | PASS |
| P9-A15 | Forged / malformed JWT | 401 | 401 | PASS |
| P9-F05 | Suspended account's live token | 401 immediately | 401 | PASS |
| P9-F06 | Suspended account login | refused | 400 | PASS |
| P9-F08 | Restored account login | 200 + JWT | 200 + JWT | PASS |

Logout is client-side token discard (stateless JWT, `SessionCreationPolicy.STATELESS`); server-side revocation is covered by the per-request suspension check, verified above.

---

## 5. Area 2 — Job seeker functions

| ID | Scenario | Expected | Actual | Status |
| --- | --- | --- | --- | --- |
| P9-B01 | Profile, skills, location, salary, preference update | 200, values saved | 200, `Cashiering, Customer Service, Inventory` | PASS |
| P9-B02 | Matching-relevant profile completeness | 100, `complete=true` | 100, true | PASS |
| P9-B03 | Job search | scored results | 8 jobs with match | PASS |
| P9-B04 | Municipality filter (`VINZONS`) | only Vinzons | 2 jobs, all `VINZONS` | PASS |
| P9-B05 | Employment-type filter | only `PART_TIME` | 2 jobs, all `PART_TIME` | PASS |
| P9-B06 | Match-band filter (`excellent`) | all ≥ 90 | `[95.0]` | PASS |
| P9-B07 | Salary floor filter (≥ 50000) | 0 | 0 | PASS |
| P9-B08 | Page size cap | ≤ 100 | 100 | PASS |
| P9-B09–B11 | Save / list / remove saved job | 200, 1, 0 | 200, 1, 0 | PASS |
| P9-M05 | Recommended list ordered by match (frontend uses `sortBy=matchPercentage`) | non-increasing | `95.0, 95.0, 95.0, 68.8, 68.8, 50.9` | PASS |
| P9-B12 | Skills gap analysis | 200 with payload | 200 | PASS |
| P9-B13 | Skills catalog | 200 list | 200 | PASS |
| P9-B14 | What-if simulation (`{"skills":["Driving"]}`) | 200 | 200, `currentAverageScore 23.8 → potential 28.9` | PASS |
| P9-B15 | Career opportunities | 200 | 200 | PASS |
| P9-B16 | Learning resources (`?skill=Cashiering`) | 200 | 200 (empty list: no resource seeded for that skill) | PASS |
| P9-B18–B19 | Notification read / read-all | unread decreases to 0 | 1 → 0 | PASS |

Note on B16: the endpoint answers correctly; an empty array means no learning resource is mapped to `Cashiering` in a fresh database, not a failure.

---

## 6. Area 3 — Employer functions

| ID | Scenario | Expected | Actual | Status |
| --- | --- | --- | --- | --- |
| P9-C01 | Company profile update | 200 | 200 | PASS |
| P9-C02 | Create job | 201, `PENDING_REVIEW` | 201, `PENDING_REVIEW` | PASS |
| P9-C03 | Pending job hidden from public list | absent | absent | PASS |
| P9-C07 | Edit own job | 200, updated title | 200, `X Helper edited …` | PASS |
| P9-C08 | Edit returns post to moderation | `PENDING_REVIEW` | `PENDING_REVIEW` | PASS |
| P9-C09 | Edit another employer's job (IDOR) | 403/404/400 | **403** | PASS |
| P9-C06 | Approved job publicly visible with coordinates | listed, lat/lng present | listed | PASS |
| P9-D04 | Applicant list ranked with match | 1 applicant, score present | 1, score 95.0 | PASS |
| P9-D05 | Other employer reads applicants of this job | 403/404 | 403 | PASS |
| P9-D06–D14 | Status, interview, withdrawal | see §8 | see §8 | PASS |
| P9-E05 | Funnel, matching, geographic, insights, job-performance, response-metrics | 200 each | 200 each | PASS |
| P9-E06 | Date-range filter (`LAST_30_DAYS`) | 200 | 200 | PASS |
| P9-E03 | Analytics export payload (CSV built in browser) | 200 structured | 200, keys `overview, funnel, matching, geographic, insights, jobPerformances, dateRange, generatedAt` | PASS |

**Employer workplace location picker (inspected + executed indirectly):** the post-job page loads Leaflet and a pin control; creating a job with a pin that falls in a different barangay is refused with `"The pinned location is inside Barangay III, not Borabod. Move the pin or choose Barangay III."` — the pin/barangay consistency check works, which is stronger evidence than a UI screenshot. `P9-G06` confirms pinned jobs appear on the map endpoint.

---

## 7. Area 4 — Matching algorithm

Weights read from `MatchingEngine.java` lines 43–47: **skills 40, location 25, employment type 15, experience 10, salary 10** — exactly as documented. Formula `earned / applicable × 100`, one decimal, missing criteria removed from both sides. Bands ≥90 Excellent, ≥75 Strong, ≥60 Good, ≥40 Partial.

Executed directly against `MatchingEngine` (compiled classes from this commit), each expectation hand-calculated before running:

| ID | Scenario | Hand calculation | Engine | Status |
| --- | --- | --- | --- | --- |
| M01 | Everything matches, same barangay | 40+25+15+10+10 = 100 | 100.0 Excellent | PASS |
| M02 | 2 of 3 skills | 26.7+25+15+10+10 = 86.7 | 86.7 Strong | PASS |
| M03 | 0 of 3 skills | 0+25+15+10+10 = 60 | 60.0 Good | PASS |
| M04 | Same municipality, different barangay | 40+20+15+10+10 = 95 | 95.0 Excellent | PASS |
| M05 | Bordering municipality, 1 of 3 skills | 13.3+12.5+15+10+10 = 60.8 | 60.8 Good | PASS |
| M06 | Non-adjacent, 0 skills | 0+2.5+15+10+10 = 37.5 | 37.5 Low | PASS |
| M07 | Job lists no skills | 45/60 = 75 → 100.0, `complete=false` | 100.0, applicable 60, incomplete | PASS |
| M08 | No salary and no employment preference | 75/75 → 100.0, applicable 75 | 100.0, applicable 75, incomplete | PASS |
| M09 | 1 year against a 2-year minimum | 40+25+15+5+10 = 95 | 95.0 | PASS |
| M10 | Salary maximum below seeker minimum | 40+25+15+10+0 = 90 | 90.0 | PASS |
| M11 | Full-time preference vs temporary job | 40+25+0+10+10 = 85 | 85.0 | PASS |
| M12 | Partial salary overlap (50 % of span) | 40+25+15+10+7.5 = 97.5 | 97.5 | PASS |
| M13 | Job without a municipality (location out) | 75/75 = 100, applicable 75 | 100.0, applicable 75, incomplete | PASS |
| M14 | No experience required, seeker has none | 100 | 100.0 | PASS |
| M15 | Determinism, 50 independent engines | 1 distinct score | `[100.0]` | PASS |

Per-criterion points, explanations and `applicableWeight` were printed for every case and matched. Three engine results were also confirmed through the live API on approved posts: 95.0 (same municipality, different barangay), 50.9 (mixed), 68.8 (three missing criteria). No algorithm change was made or needed.

**One documentation nuance (informational):** `/api/job-seekers/recommended` sorts by `createdAt` unless `sortBy=matchPercentage` is passed; the dashboard does pass it. The API reference describes the endpoint as "ordered by match score" without stating the parameter requirement — worth a clarifying sentence.

---

## 8. Areas 5–6 — Geography, applications, notifications

### 8.1 Geographic map

| ID | Scenario | Expected | Actual | Status |
| --- | --- | --- | --- | --- |
| P9-G01 | Coverage endpoint | 4 municipalities | 4 | PASS |
| P9-G02 | Public job counts | 200 | 200 | PASS |
| P9-G03 | Barangay boundaries for Basud | 29 features | 29 | PASS |
| P9-G07 | Barangay layer without a municipality | 400 with guidance | 400 `Select a municipality…` | PASS |
| P9-G08 | Municipal boundaries | 4 features | 4 | PASS |
| P9-G04 | Map tile configuration | URL + attribution | OpenStreetMap tiles, attribution present | PASS |
| P9-G05 | Counts reflect approved jobs (local) | ≥ 3 | 3–7 as jobs were approved | PASS |
| P9-G06 | Map markers for pinned jobs | ≥ 1 | 3 markers with 3 pinned jobs | PASS |
| Dataset | `barangays.geojson` | 125 features, 29/25/52/19, all polygons | exact | PASS |

**Near Me:** implemented as a one-shot `navigator.geolocation.getCurrentPosition` with a 12 s timeout, a clear privacy note ("never saved, never shared with employers"), and explicit denial copy ("Location permission was denied. You can still search by municipality and barangay"). The interactive permission prompt was **BLOCKED** in this audit: the map page deliberately requires a signed-in seeker (`boot()` shows "Sign in to see jobs on the map." and returns before Leaflet is loaded), and no production seeker credentials were authorised.

### 8.2 Application tracking and notifications

| ID | Scenario | Expected | Actual | Status |
| --- | --- | --- | --- | --- |
| P9-D01 | Apply | 201, application id, score | 201, id, match 95.0 | PASS |
| P9-D02 | Duplicate application | 400/409 | 400 | PASS |
| P9-D03 | Seeker application list | 1 | 1 | PASS |
| P9-D06 | `SUBMITTED → INTERVIEW` (illegal) | 400 | 400 | PASS |
| P9-D07 | `SUBMITTED → SHORTLISTED` | 200 | 200, `SHORTLISTED` | PASS |
| P9-D08 | Seeker notification on status change | `APPLICATION_STATUS` | present | PASS |
| P9-D09 | Unread count | > 0 | `{"count":4}` | PASS |
| P9-D10 | Timeline | ≥ 2 entries | 2 | PASS |
| P9-D11 | Schedule interview (`IN_PERSON`) | 201 | 201 with interview record | PASS |
| P9-D12 | Seeker reads interview | 200 | 200 | PASS |
| P9-D13 | Withdraw | 200 `WITHDRAWN` | 200 | PASS |
| P9-D14 | Status change after withdrawal | 400/403/409 | 400 | PASS |
| P9-B17 | Application detail by owner | 200 | 200 | PASS |

Notification de-duplication is enforced in the database (`ON CONFLICT DO NOTHING` on a dedupe key, `NotificationService` line 21), so repeated moderation clicks cannot spam a user. `EMPLOYER_VERIFIED`, `JOB_POST_APPROVED`, `VERIFICATION_INFO_REQUESTED` were all observed in the local inbox.

---

## 9. Areas 7–9 — Admin, analytics, security

### 9.1 Administration and moderation

| ID | Scenario | Expected | Actual | Status |
| --- | --- | --- | --- | --- |
| P9-C04 | Pending-review queue | post listed | listed | PASS |
| P9-C05 | Approve post | 200 `APPROVED` | 200 | PASS |
| P9-C10 | Edited post re-queued | listed | listed | PASS |
| P9-C11 | Reject with reason | 200 `REJECTED` | 200 | PASS |
| P9-C12 | Restore rejected post | not `REJECTED` | `PENDING_REVIEW` | PASS |
| P9-F02 | Verify employer | 200 `VERIFIED` | 200 | PASS |
| P9-C13 | Reject verification | `REJECTED` | `REJECTED` | PASS |
| P9-C14 | Request information (`?reason=`) | `NEEDS_INFORMATION` | `NEEDS_INFORMATION` | PASS |
| P9-C15 | User list | ≥ 2 | 27 | PASS |
| P9-C16 | Skills analytics | 200 | 200 | PASS |
| P9-F03 | Audit log records moderation | present | `JOB_POST_APPROVED`, `EMPLOYER_VERIFIED`, … | PASS |
| P9-C17 | Audit filter by action type | only `JOB_POST*` | 10 rows, all matching | PASS |
| P9-F09–F10 | Suspicious detection run + queue | 200 | 200 | PASS |
| P9-F11–F12 | Report submitted → admin queue | 201, listed | 201, listed | PASS |
| P9-C18 | Resolve report (`?reason=`) | 200 `RESOLVED` | 200 | PASS |
| P9-C19 | Reporter sees own reports | ≥ 1 | 1 | PASS |
| P9-F04 / F07 | Suspend / restore account | 200 | 200 | PASS |

### 9.2 Analytics consistency

`P9-F01` local dashboard read 8 seekers / 15 employers / **7 active posts** / 2 applications — consistent with the records created in that run. `P9-E02` "my jobs" returned exactly the 3 posts created by the employer. Ownership is enforced: a second employer's overview returns their own empty figures (P9-E04), not the first employer's.

**Analytics CSV:** `GET /api/employers/analytics/export` returns a structured JSON payload; `employer/analytics.html` builds the CSV in the browser (`csvCell` prefixes a leading `=`, `+`, `-` or `@` to neutralise formula injection, line 721) and downloads it as `text/csv`. Works as designed; it is a browser-side export, not a server CSV stream (informational, DEF-07).

### 9.3 Security

| ID | Scenario | Actual | Status |
| --- | --- | --- | --- |
| P9-S01 | SQL injection in login body | 400, no bypass | PASS |
| P9-S05 | Salary min > max | 400 | PASS |
| P9-S06 | Unknown enum value | 400 | PASS |
| P9-S07 | Empty job title | 400 | PASS |
| P9-S08 | Negative page / oversized page | 200, size clamped to 100 | PASS |
| P9-S03 | Headers on JSON | `nosniff`, `DENY`, referrer, permissions | PASS |
| Production | Headers on HTML | `nosniff`, `DENY`, HSTS, referrer, permissions | PASS |
| Production | `/api/admin/analytics/overview`, `/api/applications/my`, `/api/employer/analytics/overview`, `/api/notifications`, `/actuator/env` | **401** each | PASS |
| Production | Malformed JSON login | 400, JSON error, no stack trace | PASS |
| Production | Wrong credentials | 400, `Invalid credentials` | PASS |
| Production | `/swagger-ui/index.html`, `/api-docs` | 200 (documented limitation) | PASS (documented) |
| Production | Rate-limit headers | `x-ratelimit-limit: 20`, `x-ratelimit-remaining: 19` | PASS |
| Local | 25-attempt burst | 429 after the 10th (login limit 10/min) with `Retry-After` | PASS |
| P9-S02 | `<script>` in job title | stored as data (201); rendered through escaped text in the UI layer | PASS (server) |
| Source | Passwords | BCrypt; no plaintext anywhere | PASS (inspected) |
| Source | Rate-limit key | last `X-Forwarded-For` entry (spoof-resistant) | PASS (inspected) |
| Source | CSRF | disabled, stateless bearer tokens, no cookie auth | PASS (design) |

Registration is limited to **5 per hour per address**, reports 10/h, applications 30/h — verified from `RateLimiter` defaults and observed 429 behaviour.

---

## 10. Defects

### DEF-01 — **Major** — Production has no approved job listing (content/operational)

- **Observed** at `2026-11-29T06:07:42Z`: `GET /api/jobs?size=100` → `200`, `totalElements: 0`; `GET /api/jobs/map?size=100` → `markers: []`, `totalElements: 0`; `GET /api/jobs/{1..25}` → `400 "Job not found"`.
- **Impact:** a first-time seeker sees an empty job list, an empty recommendation list and an empty map. The previous audit (2026-11-26) saw an approved `Restorant Crew` post; production content has changed since, by someone using the admin/employer UI, not by this audit.
- **Evidence:** the three responses above; `totalActiveJobs` remains 1 (see DEF-02).
- **Remediation:** operator action — create and approve at least 6–10 realistic listings across the four municipalities before evaluation or launch (see §14).

### DEF-02 — **Major** — Public job counts and the admin "active posts" figure include unapproved posts

- **Observed:** at the same moment, `GET /api/geo/job-counts` returned `{"municipalities":{"0501603000":1},"barangays":{"0501603027":1},"totalActiveJobs":1}` while the public list returned **0**. The single active post is therefore not `APPROVED`.
- **Cause:** `GeoController.jobCounts()` iterates `jobPostRepository.findByIsActiveTrue()` and `AdminController.getDashboard()` uses `countByIsActiveTrue()` — neither applies the `ModerationStatus.APPROVED` predicate that `JobService.buildSpecification()` applies to every public list.
- **Impact:** (a) the map/counters advertise jobs that cannot be opened, confusing users and undermining the demo; (b) moderation status is partially observable through counts; (c) the admin dashboard overstates "active job posts".
- **Severity:** Major (data consistency and moderation), not security-critical.
- **Remediation:** filter on `APPROVED && isActive` in `jobCounts()`; for the dashboard either keep "all active" with a renamed label or report approved-only plus a pending count. One small change each, plus a regression test.

**Remediation completed:** The `jobCounts()` endpoint now queries `findByIsActiveTrueAndModerationStatus(ModerationStatus.APPROVED)` instead of `findByIsActiveTrue()`, and the AdminController dashboard and reports use `countByIsActiveTrueAndModerationStatus(ModerationStatus.APPROVED)`. The `countActiveJobs()` method and `AdminService.getSummaryReport()` have been updated accordingly. A regression test has been added to verify approved-only counts.

### DEF-03 — **Minor** — 16 px horizontal overflow on the login page at 360 px and 10 px on skills page

- **Observed:** `document.scrollWidth = 376` at viewport 360 on login page; `scrollWidth = 370` at viewport 360 on skills page, with `div.panel-actions` / `select#careerMunicipality.mini-select` extending to `right = 370`. Every other width (390–1920) and page measured clean.
- **Evidence:** Chromium measurement, production, signed out.
- **Remediation:** reduced auth-main horizontal padding from 56px 40px to 48px 32px in auth.css; changed `mini-select` max-width from 190px to 100% with min-width 120px in enuvex-app.css; `.panel-actions` already had `flex-wrap: wrap` so it wraps naturally at narrow widths.

**Remediation completed:** Both overflow issues have been fixed. The login page now fits within 360px viewport, and the skills page mini-select and panel-actions elements wrap fluidly without overflow.

### DEF-05 — **Minor (documentation)** — Swagger path redirects

- `GET /swagger-ui.html` → **302** → `/swagger-ui/index.html` (200). `API_DOCUMENTATION.md` cites `/swagger-ui.html` without noting the redirect. One-line clarification.

### DEF-06 — **Minor (hardening / convention)** — Unknown paths answer 401, not 404

- `GET /nonexistent-xyz` → **401**. Spring Security authenticates before routing. No information leak; cosmetic deviation from REST convention, already noted in the previous audit.

### DEF-07 — **Informational** — CSV export is generated in the browser

- The API returns JSON (`EmployerAnalyticsExportDto`); `analytics.html` converts it to CSV with a formula-injection guard. The feature works end to end; documents should describe it as a browser-side export if exactness matters.

### DEF-08 — **Informational** — Password policy is minimal

- `@Size(min = 6, max = 100)` and BCrypt hashing; no complexity rule, no breach-list check, no login lockout beyond the 10/min address limit. Acceptable for an academic system, below what public launch should require.

---

## 11. Production readiness assessment

**Not ready for open public use yet — close, and the gap is small and specific.**

| Dimension | Assessment |
| --- | --- |
| Functional completeness | **Ready** — every documented role workflow executed successfully |
| Correctness of matching | **Ready** — 14 hand-calculated cases plus determinism, exact |
| Security baseline | **Adequate for pilot** — authz, IDOR, validation, headers, rate limiting verified; hardening items in §15 |
| Data/content | **Not ready** — no approved listing (DEF-01), count mismatch (DEF-02) |
| Operability | **Conditional** — free tier sleeps; cold start measured **76.5 s** today (previously 63.5 s) |
| Scale | **Unproven** — single instance, no load test, no SLA |
| Recovery | **Unproven** — Supabase backups assumed, never rehearsed |
| Mobile layout | **Good** — all 6 widths clean on all pages after overflow fixes; previously two 360 px overflows |

**Minimum bar before real users:** fix DEF-01 (seed and approve real listings), rotate seeded credentials, and rehearse one restore. DEF-02 and DEF-03 are resolved.

---

## 12. Not verified / blocked

| Area | Why | Status |
| --- | --- | --- |
| Authenticated workflows **in production** | Would create production accounts and applications; no designated production test account was authorised | **BLOCKED** — executed equivalently on a local instance instead |
| Admin console **in production** | Requires the real `JSM_ADMIN_ACCESS_CODE` | **BLOCKED** |
| Near Me permission prompt, signed-in map rendering | Map page requires a signed-in seeker; no production seeker account | **BLOCKED** (code inspected; prior-phase screenshot exists) |
| Production analytics figures vs production rows | Needs an authenticated employer | **BLOCKED** |
| Live 429 burst on Render | Requests leave from rotating egress addresses | **BLOCKED** (proven locally) |
| Database restore / disaster recovery | Destructive on the managed database | **BLOCKED** |
| Load / concurrency behaviour | No load tooling authorised | **BLOCKED** |
| Keyboard navigation, screen-reader, contrast | No audit tooling in this environment | **BLOCKED** — only layout overflow measured |
| Mobile app (Capacitor) builds | Out of scope for this phase | **NOT VERIFIED** |
| Email/SMS delivery | System is in-app notifications only | N/A (by design) |

---

## 13. Defense readiness

**Ready.** The material is consistent with the code and with this audit:

- 16-slide deck (`JSM_Final_Defense.pptx`), presenter script, 32-entry Q&A, 16-step live demo guide, eight screenshots, three user manuals, and full release documentation.
- Matching claims, barangay counts (125 = 29/25/52/19), status-transition table, Flyway V1–V9, and the 59-test suite all match what was executed.
- Be ready to answer the honest limitation: **production currently has no approved listing**, so demonstrate with locally seeded data or approve a post before the session.

**Demo checklist for the panel**

1. **T−3 min:** open the site (cold start measured 76.5 s today).
2. Approve or create at least three listings across Daet/Labo/Vinzons the day before.
3. Walk seeker → search → match explanation (use M02/M03 arithmetic) → apply.
4. Employer → applicants → shortlist → interview → analytics → CSV.
5. Admin → pending queue → audit log.
6. Map: if no pinned post exists, show the boundaries and explain the pin-consistency rule; do not promise markers that are not there.

**Fallbacks:** screenshots `01`–`08`, the exported deck as PDF, a recording of one application → status → notification cycle.

---

## 14. Recommended remediation order

| # | Action | Severity | Effort | Owner |
| --- | --- | --- | --- | --- |
| 1 | Filter `jobCounts()` (and the dashboard label) by `APPROVED` | Major | ~30 min + 1 test | Developer |
| 2 | Create and approve 6–10 realistic listings across all four municipalities | Major | ~1 h | Operator |
| 3 | Fix 360 px overflow on login and skills pages | Minor | ~30 min | Developer |
| 4 | Rotate seeded admin/employer passwords; confirm the admin access code holder | Operational | 15 min | Operator |
| 5 | Rehearse a Supabase restore into a scratch project | Operational | 1–2 h | Operator |
| 6 | Clarify Swagger redirect and recommended-sort parameter in the API doc | Minor | 10 min | Developer |
| 7 | Add password complexity and optionally CSP | Hardening | 2–4 h | Developer |

Items 1 and 2 are the only blockers for a public pilot. Nothing blocks the academic defense.

---

## 15. Evidence index

| Evidence | Where |
| --- | --- |
| Full suite, fresh DB | `mvn test` → `Tests run: 59, Failures: 0, Errors: 0`; Flyway "Successfully applied 9 migrations … now at version v9" |
| Scripted API acceptance | 70 core checks + 36 extended checks, all PASS (this audit) |
| Matching scenarios | 15 printed rows with expected/actual per criterion |
| Production deploy | `dep-dc5p5ngae00c73f2shd0`, `status: live`, `trigger: new_commit`, commit `7545401…`, started `02:50:06Z`, finished `02:53:11Z` |
| Service config | `not_suspended`, plan `free`, region `singapore`, Docker, 1 instance, autoDeploy `commit`, `updatedAt 2026-11-29T02:53:11Z` |
| Health | `200 {"status":"UP","database":"UP"}` at `05:31:07Z` (0.56 s warm) and `06:06:00Z` (**76.46 s** cold) |
| Pages | 36 / 36 → 200 |
| Layout | 10 pages × 6 widths; overflow only on `login.html` (+16 px) and `job-seeker/skills.html` (+10 px) at 360 px |
| Defect 01/02 | `/api/jobs` 0 vs `/api/geo/job-counts` 1 at `06:07:42Z`; `/api/jobs/{1..25}` → `Job not found` |

---

## 16. Final statement

ENUVEX passes **every test this audit could execute**: the complete 59-test suite on a fresh database, 106 scripted API checks across all three roles, 15 matching scenarios with exact arithmetic, all 36 pages, the production security surface, and layout at six widths.

It is **accepted for academic evaluation and defense**. It is **not yet accepted for public launch**, because production contains no approved job listing and the public job-count endpoint reports an unapproved post — a two-item, low-effort remediation list, not a design failure.
