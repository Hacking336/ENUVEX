# Render GitHub App Access Audit — ENUVEX

**Report type:** read-only investigation
**Date:** 2026-11-28
**Repository:** `Hacking336/ENUVEX` (public, id `1378017885`, owner type **User**)
**Production service:** `ENUVEX` — `srv-dbk9hf3bc2fs73eqkuf0`, workspace `tea-d87frb4m0tmc739s6nkg`
**Branch:** `main` · **GitHub HEAD at audit time:** `65e61fd` · **HEAD at revision 2:** `0e7ff61`
**Revision 2 (2026-11-29):** the test described in §13.4 was run and **succeeded**. §14 records the corrected findings; §3.1, §3.7 and §13.5 carry inline corrections. §1–§12 are otherwise left as written on 2026-11-28, so that the record of what was believed then — and why — survives.
**Companion report:** [`RENDER_AUTODEPLOY_DIAGNOSIS.md`](./RENDER_AUTODEPLOY_DIAGNOSIS.md)

**Nothing was changed.** No app was installed, uninstalled, re-authorised or re-scoped; no permission, hook, webhook, Render setting, deploy or service was created or modified; no secret value is reproduced here. Every call in this audit was a read (GitHub `GET`, Render `GET`).

**Standing labels:** **VERIFIED** = directly observed in an authoritative response. **SUSPECTED** = best fit for the evidence, not proven. **EXCLUDED** = positively ruled out. **NOT VERIFIED** = no interface available to this investigation could answer it.

---

## 1. Verdict

The single most important result is a **limitation, not an answer**: whether the Render GitHub App is installed on `Hacking336` (and whether ENUVEX is inside it) **cannot be read from any API available here.** The GitHub credential behind this workspace is an **OAuth user token**, and GitHub refuses installation enumeration to OAuth tokens by design — `403 You must authenticate with an access token authorized to a GitHub App in order to list installations`. The alternative route (`GET /repos/{owner}/{repo}/installation`, which needs a signed **App JWT**) returns `401 Requires authentication`. Both are authentication-shape refusals, not evidence about Render.

What *can* be established is the **shape of the official app itself**, from GitHub's public app manifest for slug `render` (app id `14658`, owner `renderinc`): it requests **`repository_hooks: write`**, **`contents: read`**, **`metadata: read`**, and it subscribes to the **`push`** event. That matters because it removes the last excuse: an installed-and-granted Render App *is* able to maintain a repository hook and *does* receive push events. On this repository, the hook list is empty and no push has ever produced a Render deploy or Render event. So the app-level capability is confirmed present; the installation-level grant is confirmed absent **in effect**.

Everything about the *live* installation — repository selection, granted scopes, pending permission reviews — is dashboard-only for this account and must be read by you.

| # | Question | Status |
|---|---|---|
| 1 | Render GitHub App installed on the owning account? | **NOT VERIFIED** — no API can enumerate it with the available token |
| 2 | Which repositories is the installation authorised for? | **NOT VERIFIED** — same blocker |
| 3 | Is `ENUVEX` explicitly included? | **NOT VERIFIED** directly; **EXCLUDED in effect** as an active delivery path (no hooks, no deploys, no events) |
| 4 | App permissions | **VERIFIED** — public manifest, §3.3 |
| 5 | Webhook permissions available/granted | App definition: **VERIFIED** (`repository_hooks: write`, `push` subscribed). Installation grant: **NOT VERIFIED**. Repo-level hooks: **VERIFIED absent** |
| 6 | Pending permission approvals | **NOT VERIFIED** — dashboard-only; the API that would list them needs an App JWT |
| 7 | Installation identifiable as connected to the Render service? | **NOT VERIFIED** — Render's service object has no credential field; no shared build source exists |
| 8 | Connection type: App, OAuth, or other? | **SUSPECTED OAuth git credential** (strong); App **EXCLUDED as functioning**; public-URL and image/build-source **EXCLUDED** |
| 9 | GitHub installation status / integration diagnostics | Attempted and blocked — citations in §4; no delivery history is exposed to this workspace |
| 10 | Can the existing service be reconnected in place? | **CONFIRMED yes** — documented supported path, no replacement service needed (§3.8) |

> **Superseded on 2026-11-29 (revision 2).** Rows 1, 3 and 8, and the sentence above reading "the installation-level grant is confirmed absent **in effect**", were overtaken by events. The Render GitHub App installation does cover this repository, and push-triggered deploys do happen — three of them, all with `trigger: new_commit`. §14 states the corrected findings, the evidence, and why this audit reached the opposite conclusion from a sample that could not have contained the answer. The 403 and 401 responses quoted here still reproduce (re-tested 2026-11-29T02:30Z), so the *observability* limitation was real; only the inference drawn from it was wrong.

---

## 2. What each interface can and cannot answer

Three independent surfaces were probed. Only one of them can say anything about *installation state*, and it refused.

| Surface | Endpoint / tool | Can it answer installation questions? |
|---|---|---|
| GitHub REST via this workspace's integration | `GITHUB_LIST_APP_INSTALLATIONS`, `GITHUB_LIST_ACCESSIBLE_REPOSITORIES`, `GITHUB_LIST_INSTALLATION_REQUESTS_FOR_THE_AUTHENTICATED_APP` | **No.** These require an *App user token* (`ghu_`/installation token `ghs_`). The workspace holds an OAuth user token, so every installation-scoped call is rejected at authentication. |
| Anonymous GitHub REST | `GET /repos/:owner/:repo/installation`, `GET /repos/:owner/:repo/hooks` | **No.** The first needs an App JWT; the second requires any authentication. Both return `401`. |
| Public GitHub App manifest | `GET /apps/:slug` | **Yes, for the app definition only** — permissions and events, not which accounts installed it. |
| Render API | `RENDER_RETRIEVE_SERVICE`, `RENDER_LIST_BUILD_SOURCES`, `RENDER_LIST_SERVICE_EVENTS` | **Partially.** Reveals repo URL, branch, auto-deploy mode and deploy/event history. **No** field names the git credential or connection type. |

This is why §1 separates "capability of the app" (readable) from "grant on this account" (not readable).

---

## 3. Findings

### 3.1 Is the official Render GitHub App installed on the owning account? — VERIFIED as installed (dashboard, 2026-11-29), still NOT VERIFIED through any API

`Hacking336` is a **User** account (`"type": "User"`, no organisation wrapper), so any installation would be a *personal* installation, visible at `Settings → Applications`, not under an organisation's `Settings → GitHub Apps`.

Attempting to enumerate:

```
GITHUB_LIST_APP_INSTALLATIONS  → 403
"You must authenticate with an access token authorized to a GitHub App
 in order to list installations"
```

That is GitHub declining the token **type**, not a statement that no installation exists. A personal account can hold a Render installation that this token simply cannot see.

**Correction (2026-11-29).** The installation exists. Read from the GitHub dashboard by the service owner (`github.com/settings/installations` → *Render* → *Repository access*), the installation is present on `Hacking336` and `ENUVEX` **is** among the repositories it is authorised for. That reading is a **dashboard observation, not an API result** — `GITHUB_LIST_APP_INSTALLATIONS` was re-run on 2026-11-29T02:30Z and still returns the same `403`, because this workspace still holds an OAuth user token.

The paragraph that previously stood here claimed the installation "is not currently delivering anything to Render for this repository". That inference was wrong, and §14 explains why the evidence available on 2026-11-28 could not support it.

### 3.2 Which repositories is the installation authorised for? — NOT VERIFIED

`GITHUB_LIST_ACCESSIBLE_REPOSITORIES` requires an `installation_id`, which cannot be obtained without §3.1 succeeding. `GITHUB_LIST_REPOSITORIES_ACCESSIBLE_TO_THE_APP_INSTALLATION` has the same hard prerequisite (it explicitly rejects OAuth tokens with `403`). No installation id was guessed or brute-forced — that would be a write-adjacent probe against another party's installation and is out of scope for a read-only audit.

### 3.3 App permissions — VERIFIED (public manifest)

`GET https://api.github.com/apps/render` (public, no authentication):

| Field | Value |
|---|---|
| slug | `render` |
| app id | `14658` |
| owner | `renderinc` (Organization) |
| html_url | `https://github.com/apps/render` |

**Repository permissions requested by the app definition:**

| Permission | Level |
|---|---|
| `contents` | **read** |
| `metadata` | read |
| **`repository_hooks`** | **write** |
| `actions` | write |
| `checks` | write |
| `deployments` | write |
| `environments` | write |
| `issues` | write |
| `pull_requests` | write |
| `statuses` | write |
| `workflows` | write |
| `emails` | read |
| `vulnerability_alerts` | read |

**Subscribed events (28), including:** `push`, `pull_request`, `deployment`, `deployment_status`, `deploy_key`, `create`, `delete`, `repository`, `release`, `check_run`, `check_suite`, `workflow_run`, `workflow_dispatch`.

Two consequences worth stating plainly:

- `contents: read` + `metadata: read` is exactly enough to clone and build. This is consistent with Render **reading** the repository successfully on every manual deploy.
- **`repository_hooks: write`** means an installed, granted App can create and maintain the repository hook itself. If the App were active on ENUVEX, the empty hook list in §3.4 would be unexpected — but not impossible, because App events are delivered through the app-level webhook by default, so a correctly working App install can legitimately show **no** repository hook.

> **Public manifest ≠ granted install.** These are the permissions the app *asks for across all installations*. A specific installation can be granted a subset only if it was approved before a scope increase, and GitHub then shows a "Review request" banner. §3.6 explains why the installation-level grant is not readable here.

### 3.4 Webhook permissions and hook state

Three distinct things are often conflated. Separating them:

| Layer | Finding | Status |
|---|---|---|
| App **definition** asks for hook write | `repository_hooks: write` | **VERIFIED** (§3.3) |
| App **definition** subscribes to push | `push` in `events` | **VERIFIED** (§3.3) |
| GitHub's documented default for Apps | "GitHub Apps include a webhook by default"; OAuth apps need `write:repo_hook` to receive events | **VERIFIED** (GitHub Docs, *Differences between GitHub Apps and OAuth apps*) |
| **Installation's** granted scopes on this account | not readable | **NOT VERIFIED** |
| **Repository-level** hooks on `Hacking336/ENUVEX` | `{ "webhooks": [] }` | **VERIFIED** — `GITHUB_LIST_REPOSITORY_WEBHOOKS` returned an empty list in this audit and again in the companion investigation; an anonymous REST call is refused (`401`), so only the authenticated read counts |

So: the *permission to have webhooks* exists at the app level for any installation, and the *repository* has no hooks at all. The missing layer is the installation grant, which only the dashboard shows.

### 3.5 Pending permission approvals — NOT VERIFIED

`GITHUB_LIST_INSTALLATION_REQUESTS_FOR_THE_AUTHENTICATED_APP` returned:

```
401 "A JSON web token could not be decoded"
```

That endpoint answers for *the authenticated app* and needs a JWT signed with that app's private key; it is not a query about Render's installation anyway. Pending approvals ("This installation has requested updated permissions") appear only on the signed-in installation settings page. Nothing in this workspace can read that banner.

### 3.6 Is the installation identifiable as connected to the Render service? — NOT VERIFIED

Neither side exposes the linkage:

- **Render side:** `RENDER_RETRIEVE_SERVICE` returns `repo: "https://github.com/Hacking336/ENUVEX"`, `branch: "main"`, `autoDeploy: "yes"`, `autoDeployTrigger: "commit"`, `rootDir: "."`, docker runtime, `./Dockerfile`. It returns **no** `gitCredentialId`, **no** connection-type field, **no** installation id, and **no** `buildSourceId`.
- **Render side, other mechanisms excluded:** `RENDER_LIST_BUILD_SOURCES` for the workspace returned `{"buildSources": []}` — the service is not fed by a shared Build Source that could hold the credential. There is no `imagePath`, so it is not image-backed.
- **GitHub side:** with no installation id, there is nothing to correlate.

The link therefore exists only as a *deploy-time behaviour*: Render can clone `main` and build `./Dockerfile` (proven repeatedly — `bcef79e` went live 2026-11-27T14:48:30Z from an API-triggered deploy). Clone access works; the identity behind it is invisible.

### 3.7 Connection type — not established; the earlier "App EXCLUDED" verdict is withdrawn

| Candidate | Verdict | Basis |
|---|---|---|
| Render **GitHub App** (installed, granted ENUVEX) | **VERIFIED as installed and granted** (dashboard, 2026-11-29 — §3.1). Whether the *service* is bound to it is **NOT VERIFIED**. | The 2026-11-28 verdict here ("EXCLUDED as an active delivery path") rested on "zero push-triggered deploys in the 20-deploy history" — a window that ended before the first `new_commit` deploy in the service's life existed (§14.4). Withdrawn. |
| Render **GitHub App** (installed but not granted ENUVEX, or granted but service bound elsewhere) | **CONSISTENT — cannot be excluded** | Indistinguishable from "not installed" through every surface available here; both produce exactly this silence. |
| **Git provider OAuth credential** ("Git Deployment Credentials") | **SUSPECTED — best fit** | Render's dashboard row on this service reads `Git Credentials — <account email redacted> / Use My Credentials`, which is the OAuth credential editor; Render docs document that exact control for updating a service's deploy credentials. OAuth *should* auto-deploy, but only while the repo hook it is responsible for actually exists — and it does not. |
| **Public Git repository URL** | **EXCLUDED** (mostly) | Render docs: "Because this method does not use your Git provider credentials, Render does not support auto-deploys." A public-URL service would not present a *Git Credentials* row. |
| Prebuilt **Docker image** | **EXCLUDED** | No `imagePath` on the service; it builds `./Dockerfile`. |
| Shared **Build Source** | **EXCLUDED** | `buildSources: []`. |
| **Direct GitHub webhook → deploy hook** | **EXCLUDED** | Hook list is empty; nothing to inspect or repair. |

**Corrected net position (2026-11-29).** The earlier reading — "present enough to clone, insufficient to notify" — described a service that did not notify. This service notifies: three `new_commit` deploys exist (§14.2). What the table above cannot settle is **which of two coexisting credentials the service actually builds with**: an account-level Git credential is displayed on the service's Settings page (owner's own account), and the Render GitHub App is installed with `ENUVEX` access. Render's API names neither. Recorded as an open question in §14.6, not as a conclusion.

### 3.8 Can the existing service be reconnected in place? — CONFIRMED yes

**No replacement service is required**, on two independent grounds:

1. **Documented:** Render's GitHub integration page states that if a service's creator loses access to the connected repository, "You can update the Git credentials used to deploy a service from the service's Settings page in the Render Dashboard", adding "make sure that the new credentials have access to the service's Git repository." That is an in-place credential swap on the existing service.
2. **Exposed by the API:** `RENDER_UPDATE_SERVICE` accepts `repo` (repository URL) and `branch` for an existing `serviceId` — i.e. the link is a mutable property of the service, not an immutable creation-time binding.

What re-linking **does not** require: a new service, a new deploy, new environment variables, a Dockerfile/rootDir/build-command change, or a plan/region change. Production (`dep-dc4pf3m7bikc739avs00`, `bcef79e`) stays live throughout.

---

## 4. Evidence log

Every row is a read. No write tool was invoked.

| # | Call | Result |
|---|---|---|
| 1 | `GITHUB_LIST_APP_INSTALLATIONS` (per_page 100) | `403` — "You must authenticate with an access token authorized to a GitHub App in order to list installations" |
| 2 | `GITHUB_LIST_INSTALLATION_REQUESTS_FOR_THE_AUTHENTICATED_APP` | `401` — "A JSON web token could not be decoded" |
| 3 | `GITHUB_LIST_REPOSITORY_WEBHOOKS` (`Hacking336/ENUVEX`) | `{"webhooks": []}` |
| 4 | `GITHUB_GET_A_REPOSITORY` (`Hacking336/ENUVEX`) | public; default branch `main`; owner type `User`; `permissions.admin: true`; `pushed_at 2026-11-28T16:48:25Z` |
| 5 | `GET https://api.github.com/repos/Hacking336/ENUVEX/installation` (anonymous) | `401` — "Requires authentication" |
| 6 | `GET https://api.github.com/repos/Hacking336/ENUVEX/hooks` (anonymous) | `401` — "Requires authentication" |
| 7 | `GET https://api.github.com/apps/render` (anonymous) | app id `14658`, slug `render`, owner `renderinc`, permissions and 28 events as in §3.3 |
| 8 | `RENDER_RETRIEVE_SERVICE` (`srv-dbk9hf3bc2fs73eqkuf0`) | `repo https://github.com/Hacking336/ENUVEX`, `branch main`, `autoDeploy yes`, `autoDeployTrigger commit`, `rootDir .`, docker `./Dockerfile`, free/singapore, `not_suspended`; **no** credential/connection field, no `imagePath`, no `buildSourceId` |
| 9 | `RENDER_LIST_BUILD_SOURCES` (workspace `tea-d87frb4m0tmc739s6nkg`) | `{"buildSources": []}` |
| 10 | `RENDER_LIST_SERVICE_EVENTS` (from companion report, full service lifetime) | `commit_ignored` = 0; `auto_deploy_enabled` = 0; `auto_deploy_disabled` = 0; newest event `server_restarted` 2026-11-28T00:04:13Z vs push 15:04:48Z |
| 11 | `RENDER_LIST_DEPLOYS` (20 newest, from companion report) | 13 `api`, 7 `manual`, **0 `commit`** |

Supporting documentation reads: `render.com/docs/deploys` (auto-deploys require a connected Git provider), `render.com/docs/git-provider` (Git Deployment Credentials setup), `docs.render.com/github` ("Fixing GitHub app permissions" → `github.com/apps/render/installations/new`, and the in-place credential update paragraph), `docs.github.com` (Apps include a webhook by default; OAuth apps need `write:repo_hook`).

---

## 5. Confirmed access

- **Render → repository clone access works.** Manual/API deploys of `bcef79e` and many earlier commits clone, build `./Dockerfile`, and reach `live`; `/api/health` returns `200 {"status":"UP","database":"UP"}`.
- **The service is bound to this repository and branch in configuration:** `repo` = `https://github.com/Hacking336/ENUVEX`, `branch` = `main`, `rootDir` = `.`, auto-deploy `On Commit`.
- **The official Render App exists and is capable of everything the repair needs:** `contents: read` for cloning, `repository_hooks: write` for hook maintenance, `push` subscription for delivery (public manifest, app id `14658`).
- **The repository is writable by the authenticated account:** `permissions.admin: true`, and the recent push `c8fbf08..65e61fd` succeeded.
- **Nothing on the Render service is misconfigured in a way that would block autodeploy:** auto-deploy enabled and set to `commit`, no build filter, not suspended, not image-backed, no build source, correct branch.

## 6. Missing permissions / missing access

| Gap | Layer | Consequence |
|---|---|---|
| No **App user token** / App JWT in this workspace | tooling | installation, repository selection and pending-approval state cannot be read (§3.1, §3.2, §3.5) |
| No **`repo`-hook** on `Hacking336/ENUVEX` | GitHub | nothing delivers push events to Render over the OAuth path (§3.4) |
| No **evidence of an active App grant** reaching this repo | GitHub/Render | zero `commit`-triggered deploys ever; zero Render events at push time (§3.7) |
| No **credential/connection-type field** on the Render service | Render API | App-vs-OAuth cannot be asserted from the API, only inferred (§3.6) |
| No **webhook delivery history** visible | GitHub | whether GitHub emitted a delivery that was dropped in transit is unknowable here |

None of these gaps requires a *product* fix; they are observability gaps plus the one real defect: the missing delivery path.

## 7. Connection type, if confirmed

**Not confirmed.** The most defensible statement:

- **SUSPECTED:** the service deploys with a Render **Git provider OAuth credential** (the account-email *Use My Credentials* row), whose repository hook is absent — clone valid, notification dead.
- **EXCLUDED:** a functioning GitHub App link, a public-URL link, a prebuilt image, a shared Build Source, and a manual webhook.
- **OPEN:** App installed-but-not-granted-ENUVEX. This is indistinguishable from "not installed" through every interface here and is the second-most-likely state.

## 8. Unknowns

1. Whether the Render App is installed on `Hacking336` at all.
2. If installed: which repositories are included, and whether ENUVEX is one.
3. If installed: whether the granted scopes still match the app's current manifest, or a "Review request" banner is pending.
4. Whether the service is bound to the App credential, an OAuth credential, or was re-authorised after creation.
5. Whether GitHub emitted a `push` delivery that was dropped before Render's handler logged anything (Render logs are silent either way).
6. Whether a repo hook ever existed and was deleted — GitHub exposes no history for deleted hooks.
7. Whether the App installation is shared with other Render workspaces/services.

Items 1–4 and 7 are answerable **only from the GitHub and Render dashboards while signed in**, which is exactly why §10 gives the click path.

## 9. Recommended repair

**Single recommendation: complete the GitHub App installation and grant it `Hacking336/ENUVEX` explicitly, then confirm the service's Git Credentials point at that same grant.** This is Render's own documented remedy for this class of failure ("Fixing GitHub app permissions" → check that the repository is included in the installation), and it is the only option that restores genuine `trigger: commit` deploys.

Why the App rather than re-authorising OAuth again:

| | App install + grant ENUVEX | Re-authorise OAuth credential |
|---|---|---|
| Maintains its own hook | Yes — `repository_hooks: write` | Requires `write:repo_hook` on an account-wide token; already failed once here |
| Scope | per-repository, revocable per installation | account-wide |
| Survives account access changes | Yes — installation outlives the installing user | No |
| Diagnosable later | Installation state readable in Settings → Applications | Opaque token, no per-repo state |

**Do not** use "Deploy a specific commit" at any point: that path silently switches auto-deploy off and would undo the repair (the companion report excludes this as a *past* cause — no `auto_deploy_disabled` event exists — but it remains a *future* hazard).

**No replacement service, no new service, no deploy, no environment-variable change is needed.** If the App path cannot complete (e.g. the installation flow errors), the fallback remains the companion report's option B (GitHub Actions + `RENDER_DEPLOY_HOOK` secret), recorded as a Render-side limitation — not attempted here.

## 10. Exact dashboard steps

Read-only framing: these are the steps **you** perform; none were performed by this audit.

### A. Establish the current installation state (read first)

1. Open **https://github.com/settings/installations** (personal account settings → *Applications* → *Installed GitHub Apps*).
2. Look for **Render**. Record one of:
   - **Not listed** → the App is not installed on `Hacking336`.
   - **Listed** → open **Configure** and read the *Repository access* section: does it say **All repositories** or **Only select repositories**, and is `ENUVEX` in the list?
3. On the same page check for a **"Review request"** / pending-permissions banner (this is §3.5's answer).
4. Also open **https://github.com/Hacking336/ENUVEX/settings/hooks** to confirm the empty hook list yourself. **Expected to be empty even after a successful App install** — App events use the app-level webhook, so an empty list is *not* a failure signal on the App path.

### B. Install or extend the installation (only if A.2 shows missing or partial)

5. Open **https://github.com/apps/render/installations/new**.
6. Choose the account **Hacking336**.
7. Under **Repository access**, select **Only select repositories** → **`Hacking336/ENUVEX`**. Do not grant *All repositories*: the app requests broad scopes (`actions: write`, `workflows: write`, `contents: write`-adjacent surfaces) that a public single-repo deployment does not need.
8. Review the permission list, then **Install** / **Save**. If a banner offers to approve updated permissions, approve it — a stale grant is one of the plausible reasons an existing installation delivers nothing.

### C. Re-point the existing service's credentials (no new service)

9. Render Dashboard → **ENUVEX** (`https://dashboard.render.com/web/srv-dbk9hf3bc2fs73eqkuf0`) → **Settings** → **Build & Deploy** → the **Repository / Git Credentials** block → **Edit** (currently *Use My Credentials* with the account email).
10. Select **GitHub** and complete the flow. Prefer the **Render GitHub App** option if the flow offers it; grant only `Hacking336/ENUVEX`.
11. Confirm the repository reads `Hacking336/ENUVEX` and the branch reads `main`, then **Save**.
12. **Change nothing else**: no Dockerfile path, root directory, build/start command, plan, region, health-check path or environment variable.

### D. Verify the link took

13. Back at **https://github.com/settings/installations** → **Render → Configure**: `ENUVEX` must now appear under *Repository access*.
14. Render → ENUVEX → **Settings**: the Git Credentials row should now reflect the App connection (no longer a bare personal credential).
15. **Test with a real one-line change**, not an empty commit — an empty commit has an identical tree and a correct pipeline may legitimately decline to build it.
16. Render → **Deploys**: expect a new entry with **trigger = commit** moving `build_in_progress → update_in_progress → live`. Record the deploy id, commit sha, duration, and then `GET https://enuvex.onrender.com/api/health` → expect `200 {"status":"UP","database":"UP"}`.

### E. If D.16 stays empty

- Do **not** repeat the authorisation loop. Re-check A.3 (pending approval) and C.11 (saved value), then treat it as a Render-side linkage defect and move to the companion report's option B, recording the outcome as a platform limitation.

### Rollback

Nothing in A–D creates a build. Production remains `dep-dc4pf3m7bikc739avs00` / `bcef79e`. If a test push deploys something unwanted, Render → ENUVEX → **Deploys** → select that deploy → **Redeploy**. To undo the credential change, re-open the same Settings row and restore the previous value. To undo the grant, `https://github.com/settings/installations` → Render → **Configure** → remove `ENUVEX` (or **Uninstall**). No code, data or DNS change is involved.

## 11. Security notes

- **The Render App is not minimally scoped.** Its manifest requests `actions: write`, `workflows: write`, `checks: write`, `deployments: write`, `environments: write`, `issues: write`, `pull_requests: write`, `statuses: write`, `emails: read`, `vulnerability_alerts: read`. Installing it on a **public** repository is a real grant, not a formality — restrict it to `Only select repositories → ENUVEX` and review it periodically. `repository_hooks: write` is the permission the repair actually depends on.
- **No secret was touched.** No deploy hook URL, Render API key, OAuth token or App private key was read, printed or transmitted; the workspace holds no GitHub App JWT, which is precisely why §3.1 is blocked. `<account email redacted>` remains redacted from this public document.
- **The repository is public and `main` is unprotected.** Once push-to-deploy is live, anyone able to push to `main` can reach production. Enable branch protection **before** finishing the repair, not after.
- **A deploy hook is a bearer capability**, not an authenticated channel — Render does not validate a GitHub signature. Keep it out of logs, screenshots and chat if option B is ever used.
- **Prefer per-repository App grants over account-wide OAuth.** The OAuth credential currently suspected carries an account-level token with `write:repo_hook` implications and no per-repository revocation.

## 12. What would close the remaining unknowns

| Unknown | Closing action (yours, dashboard) | Result to report back |
|---|---|---|
| App installed? (§3.1) | `github.com/settings/installations` | listed / not listed |
| ENUVEX included? (§3.2–3.3) | Render → Configure → *Repository access* | `Only select repositories` incl. ENUVEX, or `All repositories`, or absent |
| Pending approvals? (§3.5) | same page | banner text, or none |
| Connection type (§3.7) | Render → ENUVEX → Settings → Git Credentials row **after** step C | App-linked vs personal credential |
| In-place repair works (§3.8) | one real commit, then Deploys page | `trigger = commit` reached `live`, with deploy id and duration |

Until those five readings exist, the audit's honest position stands: **the app's capability is confirmed, the repository-side hook is confirmed absent, the installation-level grant is unreadable from here, and the service can be re-linked in place without replacing it.**

---

## 13. Follow-up: first observed deploy after the audit (2026-11-29)

This section is an **addendum**, recorded after publication of §1–§12. It documents the first Render deployment observed after the audit commit was published, and states plainly what that deployment does and does not prove.

### 13.1 Observed facts

| Field | Value |
|---|---|
| Render deployment id | `dep-dc5o3rvf3r2c73fjn600` |
| Source commit | `c71c578` (`c71c5789b2757c7d597d63bf41dc8b61b13f5ce1` — this report's own commit on `main`) |
| Status | **Deploy succeeded / Live** |
| Trigger reported by Render | **`Dockerfile path updated`** |
| Deployment duration | **2m 53s** |
| Deployment date | 2026-11-29 |

Reported by the service owner from the Render dashboard. Not independently re-read through the Render API in the context of this addendum.

### 13.2 This does NOT prove commit-triggered auto-deployment

**Stated without qualification: the deployment above is not evidence that a push to `main` triggers a build.**

Three reasons, in order of importance:

1. **The trigger is a settings change, not a push.** Render labelled the cause `Dockerfile path updated` — a service **configuration** edit (the Dockerfile path/`dockerfilePath` field was touched in the service settings). Render deploys when that field is edited, regardless of, and independently from, any Git event. A settings-triggered deploy on a service pointed at `main` will naturally report the current head of `main` as its source commit, because that is the commit it clones — the commit identity is the *input* to the build, never the *cause* of it.
2. **It is temporally ambiguous rather than causally linked.** The build's source commit `c71c578` is also the commit that had just been pushed, so the deployment is *consistent* with commit-triggered auto-deploy as well as with a settings edit. Consistency is not proof. Only the `trigger` field discriminates, and it says `Dockerfile path updated`, i.e. not `commit`.
3. **It contradicts nothing in §3.4 or §3.7, and confirms nothing either.** The repository still has no hook (the App path needs none, the OAuth path needs one), and this event is not the `push`-driven delivery those sections were testing for. The absence of a `commit`-triggered deploy in the entire deployment history (13 `api`, 7 `manual`, 0 `commit` at audit time) therefore stands.

### 13.3 What the deployment does establish

- **The service can still build and go live from this repository and branch.** `c71c578` was cloned, built, and served — so repository read access, branch selection `main`, and the Dockerfile build path are all functional. This is consistent with §5 and adds a data point: the build works when Render decides to build.
- **Config edits do fire deployments.** The service is not wedged, disabled, suspended, or missing a build path. Whatever blocks push-to-deploy is upstream of the build.
- **The Dockerfile path was touched.** Worth recording: if the field was changed to the value it already held, or changed away from `./Dockerfile` and back, that is itself a configuration drift event. It does not change the audit's diagnosis, but it means the service's build configuration has been edited since §3.6 was written and should be re-read from the dashboard if §3.6's values are to be relied on again.

### 13.4 The one test that would settle it

A settings-triggered deploy cannot answer the question either way; only a **push with no settings change** can. The procedure, and the single discriminating field:

1. Create one genuine new commit on `main` — a real content change, not an empty commit, and **without touching any Render setting**. (Committing this addendum is exactly such an event: it is a content-only change to this file.)
2. Push it to `main` normally.
3. Change nothing in the Render dashboard — no redeploy click, no settings edit, no manual deploy.
4. Watch **Render → ENUVEX → Deploys** and read the **trigger** value on the new entry:
   - **`trigger = commit`** (or the commit sha with trigger `commit`) → push-to-deploy works; the audit's §9 repair has already happened somewhere and §3.7's `SUSPECTED` should be upgraded.
   - **No new deploy entry at all** → push events still are not reaching Render; §3.7 stands and §9 remains the repair.
   - **An entry with any trigger other than `commit`** → record the trigger verbatim; it is not a push-driven deploy.
5. Do not use **Deploy a specific commit** to force one: that path switches auto-deploy off and would invalidate the test (§9).

### 13.5 Status of this addendum — superseded by §14

- **VERIFIED:** a deployment with id `dep-dc5o3rvf3r2c73fjn600` exists, was built from `c71c578`, and took 2m 52–53s. Read back through `RENDER_RETRIEVE_DEPLOY` on 2026-11-29: `trigger: service_updated`, created `2026-11-29T01:37:51.910214Z`, finished `01:40:44.385660Z`, status **`deactivated`** (that status is set when a newer deploy supersedes it — it did go live when the owner looked). The dashboard's human label **"Dockerfile path updated"** corresponds to the API value **`service_updated`**; the API never emits a trigger named `commit` or `Dockerfile path updated`.
- **EXCLUDED:** this deployment as proof of commit-triggered auto-deployment — correct, and still correct. A settings edit is not a push.
- **FORMERLY NOT VERIFIED, NOW VERIFIED:** whether a `push` to `main` triggers a build. §14 records the result of the §13.4 test.

**Corrected closing line:** Render auto-deployment is proven. §14.2 carries the deployments that prove it.

---

## 14. Corrected findings — the §13.4 test was run and passed (2026-11-29)

This is the final, corrected section of the audit. It supersedes §1's verdict table, §3.1, §3.7 and §13.5 wherever they disagree with it, and it incorporates a full rather than partial read of the deployment history.

### 14.1 The test that was run

§13.4 required one genuine content change pushed to `main`, with no Render setting touched and no manual deploy. That is exactly what happened: commit `0e7ff617a2f60628ab279275bed296c30f212eb0` (`0e7ff61`) is a documentation-only change to this repository (+56/−0, one file), pushed normally, and nothing in the Render dashboard was edited, clicked or re-deployed in that window.

Render's response, read back through `RENDER_RETRIEVE_DEPLOY` rather than inferred:

| Field | Value |
|---|---|
| Deployment | `dep-dc5o8tgjo6nc73d2fr6g` |
| Trigger | **`new_commit`** |
| Source commit | `0e7ff617a2f60628ab279275bed296c30f212eb0` |
| Created | `2026-11-29T01:48:38.345639Z` (seconds after the push landed) |
| Finished | `2026-11-29T01:51:24.815254Z` |
| Duration | 2m 46s |
| Status | **`live`** |
| Health at deploy time | `GET /api/health` → `200 {"status":"UP","database":"UP"}` |

A deployment that Render itself labels `new_commit`, created by a push, for a commit whose only change is prose, with no configuration edit anywhere in the window, is the definition of commit-triggered auto-deployment. The label matters: Render's API does not use the word `commit` for this trigger — it uses **`new_commit`**, which is why searching the history for "commit" found nothing.

### 14.2 Confirmed findings

| # | Finding | Status | Evidence |
|---|---|---|---|
| 1 | **A push to `main` triggers a Render deployment** | **VERIFIED** | Three `new_commit` deploys: `dep-dc5gbml9el5s73ck7osg` (`65e61fd`), `dep-dc5mr5rbc2fs73b4m380` (`c71c578`), `dep-dc5o8tgjo6nc73d2fr6g` (`0e7ff61`) |
| 2 | The latest such deployment served production successfully | **VERIFIED** | `dep-dc5o8tgjo6nc73d2fr6g` → `live`, 2m 46s, `/api/health` 200 UP |
| 3 | Auto-deploy remains enabled, mode `commit`, branch `main`, no build filter | **VERIFIED** | `RENDER_RETRIEVE_SERVICE`, 2026-11-29 |
| 4 | The Render GitHub App is installed for `Hacking336` and authorised for `ENUVEX` | **VERIFIED — dashboard reading by the service owner** (`github.com/settings/installations`). **Not** API-verifiable here: `403` reproduced 2026-11-29T02:30Z | §3.1 correction |
| 5 | The service's **Git Credentials** section displays the account credential belonging to the service owner | **VERIFIED — dashboard reading by the service owner** | §3.7 |
| 6 | The repository has no repository-level hooks | **VERIFIED** | `{"webhooks": []}`; also consistent with App-level delivery, which never appears there |
| 7 | Render can read, build and serve this repository and branch | **VERIFIED** | every `live` deploy in §14.5 |
| 8 | The GitHub App requests `contents: read`, `repository_hooks: write` and subscribes to `push` | **VERIFIED** | public manifest, app id `14658` |

### 14.3 Corrected findings

| # | What was said on 2026-11-28 | Corrected on 2026-11-29 |
|---|---|---|
| 1 | "No deploy in the inspected history was ever triggered by a commit" | **Wrong.** True only of the 20 newest deploys at that moment, a window that ended *before* the first push-triggered deploy existed. The full history holds **3 `new_commit`** deploys (§14.5). |
| 2 | "Render GitHub App **EXCLUDED as functioning**" | **Withdrawn.** The installation is present and covers ENUVEX, and push delivery demonstrably works. |
| 3 | "Connection type: **SUSPECTED** OAuth git credential" | **Downgraded to unresolved.** An account-level credential *is* displayed on the service and the App *is* installed; which credential the build authenticates with is named by nothing readable here. |
| 4 | "No push notification reaches Render; the event path is dead" | **Was accurate for its window**, not for the service as it now behaves. Delivery works. |
| 5 | "Render recorded zero `commit_ignored` events" | **Still true, and now explained:** a working pipeline never emits one. It was evidence of *nothing arriving*, read as evidence nothing *could* arrive. |
| 6 | "17 `api`/`manual` deploys and 0 commit-triggered, therefore auto-deploy has never worked" | **Half right.** Before 2026-11-28T16:48Z no push-triggered deploy exists in 79 records; from that point on, every deploy caused by a push was push-triggered. |

### 14.4 Why the original sample produced the wrong conclusion

1. **The window ended before the phenomenon began.** `RENDER_LIST_DEPLOYS` returns newest first with a default page size of 20, and the audit read exactly one page. Those 20 deploys covered 2026-11-23 → 2026-11-27. The earliest `new_commit` deploy in the service's entire life is `2026-11-28T16:48:26Z` — the next day. The sample was not unrepresentative by chance; it was structurally incapable of containing a push-triggered deploy. Zero of a window that precedes an event is not evidence the event never occurs.
2. **The wrong token was searched for.** Render labels a push-triggered deploy **`new_commit`**, not `commit`. The audit — and §13 — looked for `commit` and reported "0". Both statements are true and one of them is meaningless.
3. **A working pipeline's silence was read as a fault.** No `commit_ignored` event and no dashboard-visible hook are *expected* when delivery succeeds through the GitHub App, whose events arrive on an app-level webhook that never appears in a repository's hook list. Absence was treated as diagnosis.
4. **The conclusion then hardened the reading of new evidence.** §13 correctly refused to count a `service_updated` deploy as proof — but §13.5's "until this returns `trigger = commit`" preserved the wrong token, so a test that had already been passed twice (`65e61fd`, `c71c578`) went unrecognised.
5. **Timeline the full history now shows.** The last non-push deploy before the change is `2026-11-27T14:48:30Z`; the first `new_commit` is `2026-11-28T16:48:26Z`. Something made the delivery path live inside that 26-hour gap. It was **not** the auto-deploy toggle: no `auto_deploy_enabled` or `auto_deploy_disabled` event exists anywhere in the service's lifetime (§11.1), and the events feed was queried across it. What actually changed is not recorded on any surface reachable here (§14.6).

### 14.5 Full deployment history — read in full, not sampled

Pagination: four pages of `RENDER_LIST_DEPLOYS` (20 each) plus a fifth empty page confirming the end. **79 deployments**, `2026-11-02T14:05:50Z` → `2026-11-29T01:48:38Z`. Coverage is complete from the service's first deploy (created one second after the service itself, `14:05:49Z`).

| Trigger | Count | Window |
|---|---|---|
| `new_commit` | **3** | 2026-11-28 → 2026-11-29 |
| `service_updated` | **2** | 2026-11-29 only |
| `api` | **31** | 2026-11-03 → 2026-11-27 |
| `manual` | **43** | 2026-11-02 → 2026-11-27 |
| **Total** | **79** | |

The earliest record is `dep-dbk9hfjbc2fs73eqkvlg` (`manual`, status `update_failed`, 2026-11-02T14:05:50Z). No trigger value other than these four appears in the history.

The five records this investigation was asked to verify, read individually through `RENDER_RETRIEVE_DEPLOY`:

| Commit | Deployment | Trigger | Created (UTC) | Finished (UTC) | Duration | Status |
|---|---|---|---|---|---|---|
| `65e61fd` | `dep-dc5gbml9el5s73ck7osg` | `new_commit` | 2026-11-28T16:48:26.695602Z | 16:51:39.618082Z | 3m 13s | `deactivated` — completed successfully, later superseded |
| `c71c578` | `dep-dc5mr5rbc2fs73b4m380` | `new_commit` | 2026-11-29T00:11:03.911715Z | 00:14:07.877855Z | 3m 04s | `deactivated` — completed successfully, later superseded |
| `c71c578` | `dep-dc5o24ou01pc739fd7o0` | `service_updated` | 2026-11-29T01:34:11.988542Z | 01:37:24.728227Z | 3m 13s | `deactivated` — completed successfully, later superseded |
| `c71c578` | `dep-dc5o3rvf3r2c73fjn600` | `service_updated` | 2026-11-29T01:37:51.910214Z | 01:40:44.385660Z | 2m 52s | `deactivated` — completed successfully, later superseded |
| `0e7ff61` | `dep-dc5o8tgjo6nc73d2fr6g` | `new_commit` | 2026-11-29T01:48:38.345639Z | 01:51:24.815254Z | 2m 46s | **`live`** |

Notes on reading this table:

- **`deactivated` is not a failure.** Render sets it on a completed deploy once a newer deploy supersedes it. Every row above built and ran; the ones superseded show `deactivated` now. This is why a status read *after* the fact must be paired with `finishedAt` before it is called a failure.
- **`service_updated` is a configuration edit, not a push.** Two of these (`dep-dc5o24ou01pc739fd7o0` at 01:34:11Z and `dep-dc5o3rvf3r2c73fjn600` at 01:37:51Z) followed Dockerfile-path edits by the owner, which is why they carry `c71c578` as their source commit: that was the head of `main` they cloned. The commit is the build *input*, never the *cause* — §13.2 was right about that.
- **The last row is the proof.** Its trigger is `new_commit`, its source commit is the push that had just landed, and no settings edit preceded it.

### 14.6 Remaining unknowns

1. **Which credential the service actually authenticates with at build time** — the App installation, the owner's account credential, or the App installation acting for the owner. Two credible links are visible; neither Render's service object nor any deployment record names the one in use. **NOT VERIFIED**, and this document does not claim it.
2. **What changed between 2026-11-27T14:48Z and 2026-11-28T16:48Z** to make delivery work. No auto-deploy toggle event exists; no audit trail for credential or installation changes is exposed to this investigation. **NOT VERIFIED.**
3. **Whether both links remain able to deploy** — if each of the App and the account credential maintains its own delivery path, one push could in principle produce two builds. The full 79-record history shows no duplicate `new_commit` deploy for a single commit, so this is **not observed**; it remains a possibility to watch rather than a finding.
4. **GitHub's side of each delivery** — the App's app-level webhook delivery log is dashboard-only and was not read. **NOT VERIFIED.**
5. **The app installation state through an API** — still `403` for this workspace's OAuth user token (re-tested 2026-11-29T02:30Z). The installation finding rests on the owner's dashboard reading, and is labelled as such everywhere it appears.
6. **Whether a deployment terminates cleanly for a commit that touches only an ignored path** — no build filter exists, so this does not arise today.

### 14.7 Final conclusion

**Git commit-triggered auto-deployment works for ENUVEX.** It is not inferred, not circumstantial, and not dependent on a dashboard screenshot: Render's own deployment records report `trigger: new_commit` for three separate commits, the newest of which went `live` in 2m 46s and served `200 {"status":"UP","database":"UP"}`.

What is *not* claimed: the credential mechanism behind it. The evidence establishes **that** pushes deploy, and establishes the two links that coexist on the account and the service (App installation with ENUVEX access; owner's account credential displayed on the service). It does not establish which one the build uses, and any statement to the contrary would be inference dressed as fact.

### 14.8 Recommended operational safeguards

1. **Protect `main`.** It is public and unprotected (`protected: false`). Push-to-deploy now means anyone who can push can reach production. Enable branch protection with required review before this becomes someone else's incident.
2. **Never use "Deploy a specific commit"** from the Render Manual Deploy menu. It silently switches auto-deploy off; recovering it is a dashboard trip, and the resulting silence looks exactly like the fault this audit spent a day chasing.
3. **Read the `trigger` field, not the deploy's existence.** `new_commit` = push-driven. `service_updated` = someone edited settings. `api`/`manual` = a person or a script. Three of those four have been mistaken for each other at least once in this investigation.
4. **Page through `RENDER_LIST_DEPLOYS` before concluding anything about history.** The default page is 20 records, which today is about six days. The single most expensive error in this audit was treating one page as the record.
5. **Keep the App grant narrow.** `Only select repositories → ENUVEX`; the manifest requests `actions: write`, `workflows: write`, `contents`-adjacent and more. `repository_hooks: write` is the permission the delivery path may depend on; the rest is surface area.
6. **Expect free-plan cold starts to defeat short health probes.** `/api/health` answered 200 immediately after deployment but did not answer within 75s on a later probe — the instance sleeps. Judge deploy health from the deploy record and `finishedAt`, then allow a wake-up window before calling a sleeping service unhealthy.
7. **If a push ever fails to deploy, capture the trigger and timestamp first, and only then change anything.** The one variable that solved this case was that nothing was touched between the push and the deploy.
