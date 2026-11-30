# Deploying ENUVEX

ENUVEX is a Spring Boot application: the same process serves the API at `/api`
and the static pages (`index.html`, `job-seeker/`, `employer/`, `admin/`). It
therefore needs a host that can run a JVM, and a Postgres database.

GitHub Pages **cannot** host this. Pages serves static files only, so the pages
would render but every call to `/api` would return 404 and no one could log in.

## 1. Database

The app talks to Supabase Postgres and creates its own tables on first start
(Flyway, schema `enuv`). Nothing needs to be run by hand.

### 1.1 Local development

Connection values live in the Supabase dashboard under **Project Settings → Database**:

| Variable | Value |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://db.<project-ref>.supabase.co:5432/postgres?sslmode=require&currentSchema=enuv` |
| `DB_USERNAME` | `postgres` |
| `DB_PASSWORD` | your database password |

That direct hostname resolves to an **IPv6 address only**. It works from a
network with an IPv6 route (many home and office connections) and fails
elsewhere — `The connection attempt failed` / `java.net.SocketException:
Network is unreachable` in the JDBC driver.

### 1.2 Production (Render and any host without IPv6)

The Render deployment environment has **no IPv6 route**, so the direct hostname
above cannot be used in production even though it works locally. Production uses
the Supabase **session pooler in `eu-west-3`, port `5432`, with SSL enabled**:

| Variable | Value |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://aws-1-eu-west-3.pooler.supabase.com:5432/postgres?sslmode=require&currentSchema=enuv` |
| `DB_USERNAME` | `postgres.<project-ref>` — the pooler requires the tenant-qualified user; plain `postgres` is rejected with `tenant/user ... not found` |
| `DB_PASSWORD` | the same database password |

Get the pooler hostname, region and tenant user from the Supabase dashboard
under **Project Settings → Database → Connection pooling → Session mode**. Copy
them for your own project; only the shape is fixed here — never commit the URL
with its password.

## 2. Required environment variables

Set these in your host's dashboard. Never commit them.

**A host reads only what its own dashboard provides.** The local, git-ignored
`backend/.env` is not part of the container image (the `Dockerfile` does not
copy it) and is never read in production; `application.yml` imports it as
`optional:file:.env[.properties]`, which simply finds nothing outside a local
checkout. Every production value must come from the service's environment
variables.

| Variable | Required | Notes |
| --- | --- | --- |
| `DB_URL` | yes | as above |
| `DB_USERNAME` | yes | as above |
| `DB_PASSWORD` | yes | as above |
| `JWT_SECRET` | yes | at least 32 random characters; the app refuses to start without it |
| `PORT` | no | defaults to `8080`; most platforms set it for you |
| `JWT_EXPIRATION_MS` | no | defaults to `3600000` (1 hour) |
| `JSM_ADMIN_ACCESS_CODE` | no | enables the `admin` / `admin++` sign-in shortcut; empty = shortcut disabled. Read it from the host dashboard, never commit it |
| `JSM_RATE_LIMIT_*` | no | per-address limits for sign-in, registration, reports and applications (see `docs/final-release/API_DOCUMENTATION.md` §15) |

Generate a secret with:

```bash
openssl rand -base64 48
```

## 3. Build and run locally

The Docker build context must be the **repository root**, not `backend/`,
because `pom.xml` copies the HTML/CSS/JS sitting next to `backend/` into the jar.

```bash
docker build -t enuvex .

docker run --rm -p 8080:8080 \
  -e DB_URL="jdbc:postgresql://db.<ref>.supabase.co:5432/postgres?sslmode=require&currentSchema=enuv" \
  -e DB_USERNAME=postgres \
  -e DB_PASSWORD="..." \
  -e JWT_SECRET="..." \
  enuvex
```

Then open <http://localhost:8080>. `GET /api/health` returns `{"status":"UP","database":"UP"}`, and `503`
with `"database":"DOWN"` when the database cannot be reached.

Without Docker, from the `backend/` directory: `mvn spring-boot:run` (with the
variables above in the environment or in `backend/.env`).

## 4. Deploy from GitHub

1. Create a service on a host that runs containers from a Git repository
   (any platform that builds a `Dockerfile` works - no code changes needed).
2. Point it at `Hacking336/ENUVEX`, branch `main`, **root directory** (`.`).
3. Add the environment variables from step 2.
4. Health check path: `/api/health`.

The image compiles the jar in a Maven stage and ships only the JRE plus the jar,
so the host does not need Java or Maven installed.

## 5. Custom domain

Add the domain in **your host's** dashboard, not GitHub's - the platform
terminates TLS and returns the certificate and target it expects:

1. Add the domain to the service (e.g. `enuv.example.com`).
2. Create the DNS record it shows you at your registrar:
   - subdomain: `CNAME` → the hostname the platform gives you
   - apex domain: usually `A`/`ALIAS` records to the platform's IPs
3. Wait for propagation, then enable HTTPS on the platform.

Do not point the domain at GitHub Pages: the DNS records are different and the
site would stop working as soon as someone tried to log in.

## 6. Operating the production deployment (Render)

### 6.1 What production needs

| Variable | Required | Notes |
| --- | --- | --- |
| `DB_URL` | yes | session pooler URL from §1.2 |
| `DB_USERNAME` | yes | `postgres.<project-ref>` |
| `DB_PASSWORD` | yes | |
| `JWT_SECRET` | yes | the application exits with status 1 without it |
| `JSM_ADMIN_ACCESS_CODE` | yes for the shortcut | enables `admin` / `admin++`; empty disables it |
| `PORT` | **do not set** | Render injects it; `server.port: ${PORT:8080}` picks it up |

### 6.2 Changing one variable

Change one key at a time — dashboard **Environment → Edit** on that row, or the
API:

```http
PUT /v1/services/<service-id>/env-vars/DB_URL
{"value":"..."}
```

**Never replace the whole collection with a partial list.** A bulk
`POST`/`PUT /env-vars` carrying only the keys being changed deletes every other
key, the next deploy then starts without `DB_PASSWORD` or `JWT_SECRET`, and the
log ends in `APPLICATION FAILED` / `Exited with status 1`. Verify afterwards
that all required keys are still present and non-empty.

An environment change only takes effect on a new deploy: trigger one (a push to
the deployed branch, or `POST /v1/services/<service-id>/deploys` with
`{"clearCache":"do_not_clear"}`) and wait for status **live**. A cold start of
this application takes roughly 2–3 minutes on the free plan.

### 6.3 Verifying a deployment

1. Deploy status is **live** (Render → Deploys, or
   `GET /v1/services/<service-id>/deploys/<deploy-id>`).
2. `GET /api/health` returns `{"status":"UP","database":"UP"}`; `503` with
   `"database":"DOWN"` means the app started but cannot reach Postgres.
3. `admin` / `admin++` sign-in with the code stored outside the repository
   returns `200` and `userType: ADMIN`.
4. `/api/admin/dashboard` and `/api/admin/moderation-overview` return `200` with
   that token, and `admin/dashboard.html` plus `admin/moderation-reports.html`
   load.

### 6.4 Confirmed failure modes

| Symptom in the deploy log | Cause | Fix |
| --- | --- | --- |
| `PSQLException: The connection attempt failed`, `Network is unreachable`, then Flyway `Unable to obtain connection from database` | `DB_URL` points at the IPv6-only `db.<ref>.supabase.co` host, or at a pooler host in the wrong region | Use the §1.2 session pooler URL and `postgres.<project-ref>` |
| `tenant/user <name> not found` | pooler username is plain `postgres`, or the host is a different project's pooler | Set `DB_USERNAME` to `postgres.<project-ref>` and use the host from *this* project's dashboard |
| `Could not resolve placeholder 'JWT_SECRET'`, `APPLICATION FAILED`, `Exited with status 1` | variable missing or blanked by a bulk env update | re-add the key individually (§6.2) |
| App listens on the wrong port / health check times out | `PORT` was set manually | delete it; Render supplies it |
| `admin++` refused after a rotation | the deployed instance still holds the previous code, or the code was typed in the email field | redeploy and wait for **live**; the code goes in the password field with `admin` as the email |

### 6.5 The Admin++ access code

`JSM_ADMIN_ACCESS_CODE` is a shared secret, not a password: whoever holds it
becomes an administrator. Keep it out of the repository and out of
documentation. Store the working copy **outside the repository**, for example in
the operator's home directory as `~/.enuvex-admin/admin_access_code.txt` with
mode `600`; `.enuvex-admin/` is listed in `.gitignore` so a stray copy inside a
checkout cannot be committed.

Rotate it with `openssl rand -base64 48` (≥ 48 random bytes), store the new
value first, then put it in the environment with the single-key operation from
§6.2 and redeploy. A code that has appeared in a chat, issue, log or commit is
compromised and must be rotated; deleting the file is not enough while an old
value remains valid on the service.

## 7. After the first deploy

- **Admin password.** The seeded admin `admin@jobskillsmatching.com` was created
  with a placeholder hash that is public in this repository. **Rotate it** before
  real use: generate a new hash with
  `new BCryptPasswordEncoder().encode("...")` and update
  `enuv.users.password_hash` for that email. The `admin` / `admin++` shortcut is
  separate: it only works when `JSM_ADMIN_ACCESS_CODE` is set on the service, and
  the code is compared in constant time.
- **Rate limiting.** Counters live in `enuv.rate_limit_counters` (migration V9),
  so they survive restarts. Limits are configurable and can be disabled with
  `JSM_RATE_LIMIT_ENABLED=false`.
- **Uploads.** Profile pictures and employer logos are stored in the
  `enuv.uploaded_files` table (migration `V2`), not on disk, and served from
  `/uploads/{filename}`. They therefore survive redeploys, restarts and the
  spin-downs of free host tiers, and no persistent volume is needed. Uploads are
  capped at 5MB by `spring.servlet.multipart.max-file-size`.
- **Old credentials.** A MySQL password and an old JWT key were used during
  early development and still appear in the git history. Rotate anything you
  reused from those.
