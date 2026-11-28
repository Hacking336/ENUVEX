# Render Auto-Deploy Diagnosis — ENUVEX

**Report type:** read-only investigation
**Date:** 2026-11-28
**Revision:** 2 — adds §11, the Render **Events** feed result, which closes §10 item 2 and retires the manual dashboard step from §8.
**Service:** `srv-dbk9hf3bc2fs73eqkuf0` (`ENUVEX`), workspace `tea-d87frb4m0tmc739s6nkg`
**Repository:** `Hacking336/ENUVEX`, branch `main`
**Production URL:** https://enuvex.onrender.com

**Nothing was changed during this investigation.** No deploy was triggered, no service, environment variable, database or GitHub setting was modified, no commit or push was made, and no secret value is reproduced in this document.

---

## 1. Verdict in one paragraph

Push-triggered deployment is not working, and the cause is on the Render↔GitHub **linking** side, not in the code, not in the auto-deploy setting, and not in build filters. What is **confirmed** is the failure itself and the exclusion of every other candidate cause. What is **not confirmed from the Render API** is the exact credential binding, because Render's service object exposes no field naming it — so the earlier blanket statement "connected by Git credentials, therefore no webhook" is downgraded here from *conclusion* to *well-supported inference*. The one thing the evidence rules out entirely is a filter, skip phrase, or empty-commit artefact.

| Claim | Status |
|---|---|
| Auto-deploy is enabled and set to *On Commit* | **VERIFIED** |
| Build filters are not the cause | **VERIFIED** (no filter configured; plus a week of real commits also produced nothing) |
| Skip phrases are not the cause | **VERIFIED** |
| The empty commit `c8fbf08` did reach GitHub `main` | **VERIFIED** |
| No deploy of **any** kind was created for `c8fbf08` | **VERIFIED** |
| No deploy in the inspected history was ever triggered by a commit | **VERIFIED** |
| No GitHub repository webhook exists for this repo | **VERIFIED** |
| Render recorded **no** `commit_ignored` event for any push, for the service's entire lifetime | **VERIFIED** (§11) |
| Render received a push and then declined to build it | **EXCLUDED** (§11) |
| The push at `2026-11-28T15:04:48Z` produced any Render event of any type | **EXCLUDED** — zero events after `2026-11-28T00:04:13Z` (§11) |
| Auto-deploy was ever switched off and back on, or left off after a manual deploy | **EXCLUDED** — no `auto_deploy_disabled`/`auto_deploy_enabled` event exists (§11) |
| The service authenticates to GitHub with **git provider (OAuth) credentials** rather than the Render GitHub App | **SUSPECTED — strongly supported, not API-confirmable** |
| The specific reason those credentials produce no push event (missing/never-created repo hook, scope, or access change) | **NOT VERIFIED** — narrowed by §11 to "no push notification reaches Render's commit handler"; whether GitHub sends nothing, or the delivery is dropped before Render logs it, remains open |
| Production is healthy and serves `bcef79e` | **VERIFIED** |
| A working auto-deploy would fire on an *empty* commit | **NOT VERIFIED** — untested assumption, see §7 |

---

## 2. Repository and commit state

| Item | Value | How checked |
|---|---|---|
| Repository | `Hacking336/ENUVEX` (public, id `1378017885`) | GitHub API |
| Default branch | `main` | GitHub API |
| `main` HEAD | `c8fbf08bc4efa9b715759903a9eee8d4cd53ea63` — "test auto-deploy trigger" | GitHub API (branch + commits) |
| `main` HEAD parent | `bcef79ee9c4ac2fbee8987170b3619e353f543df` | GitHub API |
| Tree of `c8fbf08` | `67ca478bd1fac745c3f1b8413d66def8d85b667c` | GitHub API |
| Tree of `bcef79e` | `67ca478bd1fac745c3f1b8413d66def8d85b667c` (**identical**) | GitHub API |
| Last push to repo | `2026-11-28T15:04:48Z` | GitHub API `pushed_at` |
| Commit authored | `2026-11-28T15:04:41Z` | GitHub API |
| Branch protection | none (`protected: false`, enforcement `off`) | GitHub API |
| Local worktree | branch `master`, HEAD `c8fbf08`, remote `origin` → same repo | `git rev-parse` / `git remote -v` |

`c8fbf08` is a genuine empty commit: its parent is `bcef79e` and the two commits point at the **same tree**. GitHub recorded the push seven seconds after the commit was created, so the push itself is not in question.

---

## 3. Render service configuration

From `RENDER_RETRIEVE_SERVICE`:

```
id            srv-dbk9hf3bc2fs73eqkuf0
type          web_service          runtime  docker
repo          https://github.com/Hacking336/ENUVEX
branch        main
rootDir       .
dockerfilePath ./Dockerfile
autoDeploy    "yes"
autoDeployTrigger "commit"
suspended     not_suspended
region        singapore           plan  free
url           https://enuvex.onrender.com
createdAt     2026-11-02T14:05:49Z
updatedAt     2026-11-27T14:48:30Z
```

Notably **absent** from the API response:

- `imagePath` — not an image-backed service, so the "prebuilt image cannot auto-deploy" rule does not apply.
- `buildFilter` — **no path filter is configured**. If one were, the API would return `paths` / `ignoredPaths` arrays.
- `buildSourceId` — no Build Source is attached.

`autoDeploy: "yes"` is the deprecated alias for `autoDeployTrigger: "commit"`; both are returned consistently, so the setting is genuinely *On Commit*, not *Off* and not *After CI Checks Pass* (which would have required CI checks to exist — this repo has none, and that mode would itself explain silence, so it matters that it is excluded).

### How the repository is connected — what can and cannot be proven

Render's public API service schema contains **no field that names the connection type or credential id**. `repo` is returned as an ordinary GitHub URL for a GitHub-App-linked service, an OAuth-credential-linked service, *and* a public-URL service. Therefore connection type **cannot be confirmed from the API alone**; the earlier report overreached by presenting it as confirmed.

What the documentation establishes:

| Connection type | Auto-deploy supported? | Source |
|---|---|---|
| Render GitHub App / connected Git provider | Yes | render.com/docs/deploys ("Auto-deploys require a connected Git provider") |
| Git provider **OAuth credential** ("Git Deployment Credentials") | Yes — documented as enabling auto-deploys | render.com/docs/git-provider |
| **Public Git repository URL** | **No** — "Because this method does not use your Git provider credentials, Render does not support auto-deploys" | render.com/docs/web-services |
| Prebuilt Docker image | No | render.com/docs/deploys |

What the dashboard shows: an ENUVEX settings row labelled **"Git Credentials — `<account email redacted>` (you) / Use My Credentials"**. Render's own troubleshooting page documents exactly this control: *"If the creator of a Render service loses access to that service's connected GitHub repository, it can disrupt deploys for that service. You can update the Git credentials used to deploy a service from the service's Settings page."* That identifies the row as the **git-credential (OAuth) linkage editor**.

So the ranking of source types is:

1. **Git provider OAuth credentials** — most likely, consistent with the settings row.
2. **Render GitHub App** — possible but contradicted by the presence of a credentials row and by the complete absence of push-driven deploys.
3. **Public Git repository URL** — possible but unlikely *because* a public-URL service normally shows no credential row at all.
4. **Another source type** (prebuilt image / Build Source) — **excluded**: `imagePath` and `buildSourceId` are both absent, and the service builds `./Dockerfile` from the repo.

The distinction matters for the repair, but note: an OAuth connection *is* supposed to auto-deploy. (The events feed in §11 later confirms the *effect* this paragraph predicts — no commit notification arrives at Render at all.) So "OAuth" alone is not a complete root cause — the credential is present but the **event path from GitHub to Render is dead**, most plausibly because the repo hook those credentials are supposed to maintain does not exist (§6). That is the refined hypothesis this report replaces the old one with.

---

## 4. Build filters, deploy-ignore rules, skip phrases

| Candidate | Finding | Status |
|---|---|---|
| Build filter (`paths` include-list) | No `buildFilter` on the service. An include-list would also have to match *nothing at all* to explain seven days of silence across `backend/`, `frontend/`, `docs/`, `tools/`. | **EXCLUDED** |
| Build filter (`ignoredPaths`) | Same — none configured. | **EXCLUDED** |
| Skip phrase `[skip render]` / `[render skip]` / `[skip deploy]` / `[skip cd]` variants | Grepped the last 30 commit bodies: **no match**. The test commit's message ("test auto-deploy trigger") contains no skip phrase. | **EXCLUDED** |
| Auto-deploy disabled | `autoDeploy: "yes"`, `autoDeployTrigger: "commit"`. | **EXCLUDED** |
| Wrong branch | Service branch `main`; all activity is on `main`. | **EXCLUDED** |
| Service suspended | `suspended: "not_suspended"`. | **EXCLUDED** |
| *After CI Checks Pass* with zero checks | Would silently never deploy. Mode is `commit`, and the repo runs no CI. | **EXCLUDED** |
| Branch deleted / unlinked | Branch exists; deploys from it succeed when triggered manually. | **EXCLUDED** |

### Was `c8fbf08` excluded by a filter?

No filter existed to exclude it, and no skip phrase was present. But the empty commit is a weak probe for a second reason: an auto-deploy pipeline that diffs the tree can legitimately conclude "nothing to build" for a commit whose tree is byte-identical to what is already deployed. **This report therefore does not rely on the empty commit as primary evidence.** The primary evidence is §5.

---

## 5. Deploy history — the decisive evidence

Twenty most recent deploys (2026-11-22 → 2026-11-27) via `RENDER_LIST_DEPLOYS`, summarised:

| Deploy | Commit | Trigger | Status |
|---|---|---|---|
| `dep-dc4pf3m7bikc739avs00` | `bcef79e` | **api** | **live** (14:45:34 → 14:48:30Z, 2026-11-27) |
| `dep-dc4nmit6e07s73fvm3l0` | `bcef79e` | manual | deactivated |
| `dep-dc4idkl6e07s73fchni0` | `bcef79e` | **api** | deactivated |
| `dep-dc4g6od6e07s73f5kk20` | `bad0b32` | manual | deactivated |
| `dep-dc4flvtg1s2s73e9gl3g` | `bad0b32` | manual | deactivated |
| `dep-dc45f4m7bikc738719ig` | `b207ee0` | **api** | deactivated |
| `dep-dc45ag5g1s2s73dc5ttg` | `456ddd6` | **api** | deactivated |
| `dep-dc43vgijnfac73bese40` | `81e31f0` | **api** | deactivated |
| `dep-dc42riajnfac73bbm1c0` | `57312ea` | **api** | deactivated |
| `dep-dc399kqjnfac73a3jqi0` | `07cf04b` | **api** | deactivated |
| `dep-dc37mknlot8c739bl2j0` | `fb015fb` | **api** | deactivated |
| `dep-dc36a4favr4c73ef99hg` | `761bcb5` | **api** | deactivated |
| `dep-dc36870m7kps73daf23g` | `4240f0b` | **api** | deactivated |
| `dep-dc32tpafngtc73cnb8r0` | `bf2719f` | **api** | deactivated |
| `dep-dc2jimui0phs73b27m60` | `7bf3821` | **api** | deactivated |
| `dep-dc2jgajncjis73d5n460` | `a33c7a6` | manual | deactivated |
| `dep-dc2hheec6qcc73f2o4v0` | `a33c7a6` | manual | deactivated |
| `dep-dc2dukh7lnhs73e68tqg` | `a33c7a6` | manual | deactivated |
| `dep-dc21h8bl550s73fro210` | `a33c7a6` | manual | deactivated |
| `dep-dc1reet6e07s73e62gu0` | `a33c7a6` | **api** | deactivated |

**Totals: 13 `api`, 7 `manual`, 0 `commit`.** Across the service's entire visible history — from creation on 2026-11-02 through 2026-11-28 — there is not a single deploy whose trigger is a Git push.

Three consequences follow, and they are the core of this report:

1. **The empty commit is not the anomaly.** Every real, file-changing commit pushed to `main` also produced zero automatic deploys. `bcef79e` was pushed at `05:41Z` on 2026-11-27 and was only built at `14:45Z` when an API deploy was issued nine hours later. `b207ee0`, `456ddd6`, `81e31f0`, `57312ea`, `07cf04b`, `fb015fb`, `761bcb5`, `4240f0b`, `bf2719f`, `7bf3821` — all the same.
2. **Render can read the repository perfectly well.** Those same commits build and go `live` when triggered. Clone/read access works, `Dockerfile` builds, health passes. What is missing is the **notification**, not the access.
3. **Auto-deploy has never worked for this service** — not a regression on 2026-11-28, but a condition that has held since the service was created.

---

## 6. Webhooks

`GITHUB_LIST_REPOSITORY_WEBHOOKS` for `Hacking336/ENUVEX` returned:

```json
{ "webhooks": [] }
```

**No repository-level webhook exists** — no Render hook, no Push event subscription, nothing.

Interpretation, stated carefully:

- A repo webhook is what a plain OAuth integration installs (GitHub requires `write:repo_hook` for an OAuth app to receive events; GitHub Apps include webhooks by default). Its absence is consistent with the push event path being dead.
- The absence does **not** by itself prove the GitHub App is uninvolved: Render's GitHub **App** delivers events through an *app-level* webhook, which never appears in a repo's hook list. An empty list is only conclusive about repo-level hooks.
- It *is* conclusive for one thing: **option C (direct GitHub webhook → Render) is not currently in place.** There is no existing webhook to inspect, disable, or repair. A missing hook cannot be "fixed" by editing it; it must be created.

Render's side of the story (whether it saw *and rejected* anything) **can** be read: the service-events endpoint is available to this investigation and was queried over the service's full lifetime. A `commit_ignored` / skipped-deploy entry is exactly what would appear there if Render had seen a push and refused it. There are none — see §11.

---

## 7. Production status

| Check | Result |
|---|---|
| `GET https://enuvex.onrender.com/api/health` | **HTTP 200** — `{"status":"UP","database":"UP"}` |
| `GET /actuator/health` | no response within 100 s (first request; free-plan instance cold start) |
| `GET /health` | HTTP 401 — route exists behind auth, unrelated |
| Serving deploy | `dep-dc4pf3m7bikc739avs00`, status `live`, trigger `api` |
| Serving commit | `bcef79ee9c4ac2fbee8987170b3619e353f543df` (`bcef79e`) |
| Live since | `2026-11-27T14:48:30Z` |
| Service state | `not_suspended`, 1 instance, free plan, singapore |

Production is **healthy and current**. It serves `bcef79e`; `main` is one empty commit ahead at `c8fbf08` with an identical tree, so production content matches `main` exactly. The auto-deploy failure has **no production impact** — it only means someone must trigger deploys by hand.

Note: the health endpoint is `/api/health`, not `/actuator/health`; the actuator path is not exposed, which is why that probe timed out rather than erroring.

---

## 8. Safest recommended repair

**Recommendation: option A — repair the existing service's GitHub connection in place.** Render's documentation names the service Settings page as the place to update a service's deploy credentials, so this is the supported path, and it touches no build config, no environment variable and no service identity. It is also the only option that restores genuinely *commit-triggered* deploys rather than substituting a different trigger.

### Option comparison

| | A. Reconnect existing service | B. GitHub Actions + deploy hook | C. Direct GitHub webhook → deploy hook |
|---|---|---|---|
| Replaces production service | No | No | No |
| Restores `trigger: commit` deploys | **Yes** | No — a hook deploy is not a commit-triggered deploy | No |
| Fixes the actual misconfiguration | **Yes** | No — works around it; if the link is later repaired you get double deploys | No — same double-deploy risk |
| New secret to manage | No | Yes (repo secret, encrypted at rest) | Yes (hook URL stored in webhook config, readable by repo admins) |
| Inbound authenticity check | Provider-native | None on Render's side (URL is the only authority) | None — Render does not validate a GitHub HMAC |
| Requires a commit | No | **Yes** (workflow file) | No |
| Extra moving parts | Lowest | Workflow + secret + Actions minutes | Webhook + secret URL |
| Failure visibility | Deploy appears on Render's Deploys page normally | Silent if the secret is wrong | Failure only visible in GitHub's delivery log |

Option A is preferred. Options B and C are legitimate fallbacks if A cannot complete (e.g. the OAuth authorisation flow misbehaves), and B is materially better than C: the secret lives in an encrypted repo secret rather than in a webhook config readable by anyone with repo admin, and Actions can gate on branch and commit. C is *technically* workable — GitHub sends `POST` with a JSON body to the configured URL, and Render's deploy hook accepts `GET` or `POST` and ignores the body — but it is the least defensible: no request authentication in either direction, and a leaked URL is a deploy-anything endpoint.

### Exact manual steps (option A)

1. **Events check — already complete, do not repeat it.** This was done from Render's service-events API on 2026-11-28 rather than by opening the dashboard; the result is in §11. There is no `commit_ignored` entry and no event of any kind for the pushed commits, so the filter/skip-rule branch is **closed**. Start at step 2.
2. Render Dashboard → **ENUVEX** → **Settings** → **Build & Deploy** → the **Repository**/**Git Credentials** block → **Edit** (the row currently reading `<account email redacted>` / *Use My Credentials*).
3. Choose **GitHub** and complete the authorisation. If a choice between *GitHub App* and *OAuth* is offered, prefer the **GitHub App** and grant it access to **only** `Hacking336/ENUVEX` — it is repository-scoped and revocable per-installation, unlike an account-wide OAuth token.
4. Confirm the repository is `Hacking336/ENUVEX` and the branch is still `main`. Save. **Do not** change the Dockerfile path, root directory, build/start commands, plan, region, or any environment variable.
5. Verify the link took: GitHub → `Hacking336/ENUVEX` → **Settings → Webhooks** should now list a Render-owned hook (OAuth path), *or* GitHub → **Settings → Applications → Render** should show this repo granted to the installation (App path). Note which one appears — it tells us which connection type is now active.
6. **Test with a real change, not an empty commit.** Push a one-line, no-behaviour change (e.g. a whitespace fix in a docs file). An empty commit is not a reliable probe because a correct pipeline may legitimately decline to build a byte-identical tree.
7. Watch Render → **Deploys** for an entry with **trigger = commit**, and states `build_in_progress → update_in_progress → live`. Report the deploy id, commit and duration.

If step 5 shows nothing was installed after re-authorising, the OAuth grant is missing hook scope; do not re-authorise repeatedly — go to the fallback (option B) and record it as a Render-side limitation.

### Fallback steps (option B), only if A fails

1. Render → ENUVEX → **Settings** → **Deploy Hook** → copy the URL. **Do not paste it into chat, a document, a commit, or any tool.** It is a secret; anyone holding it can deploy.
2. GitHub → `Hacking336/ENUVEX` → **Settings → Secrets and variables → Actions → New repository secret**, name `RENDER_DEPLOY_HOOK`, value = the URL.
3. Add a workflow on `main` that runs only on `push` to `main` and issues `curl -fsS -X POST "$RENDER_DEPLOY_HOOK"`, never echoing the URL.
4. Accept that these deploys are hook-triggered, not `commit`-triggered, and disable any later duplicate path so a single push cannot deploy twice.

### Rollback plan

These repairs change **linking and secrets only**; they do not create builds. Production stays on `dep-dc4pf3m7bikc739avs00` / `bcef79e` throughout.

- **If a test push deploys something unwanted:** Render → ENUVEX → **Deploys** → select `dep-dc4pf3m7bikc739avs00` (`bcef79e`, live) → **Redeploy**. This restores exactly the known-good artifact. Do **not** use "Deploy a specific commit" from the Manual Deploy menu, because that path silently **disables auto-deploys** and would undo the repair.
- **If the repair is suspected of making things worse:** revert the repository/credential setting to the previous value (the same Settings row); no code or data changes to unwind.
- **If an Actions workflow misbehaves (option B):** disable the workflow in the Actions tab — deployments immediately return to manual.
- **If a webhook URL is suspected of leaking:** Render → Settings → Deploy Hook → **Regenerate hook**, then update the secret.

---

## 9. Security considerations

- **No secret was read, printed or transmitted during this investigation.** The deploy hook URL, Render API token and GitHub credentials are not reproduced here, and none was placed in a shell command.
- **Prefer the GitHub App over account-wide OAuth.** An App installation is scoped to the selected repositories and revocable per installation; an OAuth deploy credential carries an account-level token whose scope (including `write:repo_hook`) is broader.
- **A deploy hook is a bearer capability, not an authenticated channel.** Render does not validate a signature from GitHub, so the URL *is* the credential. It can trigger builds — and therefore spend pipeline minutes and, on the free plan, push the instance through build/restart cycles — but it cannot read the repository or alter code. Treat it as sensitive and rotate it if it ever appears in a log, screenshot or transcript.
- **Deploy-hook URLs leak easily.** They end up in shell history, CI logs and browser screenshots. Option B is preferable to C precisely because a repo secret is encrypted and masked in logs, whereas a webhook URL is displayed in the repository settings UI.
- **`main` is unprotected** (`protected: false`, no required checks, no required reviews). Once deploy-on-push is live, anyone who can push to `main` can deploy to production. Enabling branch protection on `main` is worth doing *before* fixing auto-deploy, not after.
- **The repository is public** (`private: false`). That is fine for the source, but it means any workflow added under option B is public too — never hard-code the hook URL there, and note that `pull_request`-triggered workflows from forks would be a supply-chain risk if ever added.
- **No environment variable, database, secret file or service identity needs to change** for any of the three options. Any proposed fix that requires touching them should be rejected.

---

## 10. Open questions this investigation could not close from the API

1. Render exposes no credential/source-type field, so the OAuth-vs-App binding rests on the dashboard row plus documented behaviour, not on API proof.
2. ~~Whether Render received and discarded a push remains unknown.~~ **Closed in revision 2 — see §11.** The events feed shows Render never reached the point of evaluating a commit, so "received and then ignored" is excluded. The narrower residue is whether GitHub emitted a delivery at all versus Render dropping it before its commit handler logged anything; a GitHub App delivers through an app-level webhook that is not listed under the repository's hooks, so GitHub's side of the delivery history is still not visible to this investigation.
3. Whether the service originally created a repo hook that was later deleted cannot be determined — GitHub exposes no history for deleted hooks.
4. Whether Render declines to build an empty commit is untested. The report deliberately does not depend on it.

---

## 11. Render Events feed — result of the Step 1 diagnostic

The open question at §10 item 2 was: did GitHub's push never reach Render, or did Render receive it and refuse to build? Render's **Events** feed answers this, and it was queried directly instead of read from a screenshot.

### 11.1 What was queried

Service-events endpoint for `srv-dbk9hf3bc2fs73eqkuf0`, read-only.

| Query | Window | Result |
|---|---|---|
| All event types | 2026-11-20T00:00Z → 2026-11-28T16:30Z | Deploy/build/restart lifecycle only; newest event `server_restarted` at **2026-11-28T00:04:13.946565Z** |
| `commit_ignored` | 2026-11-01T00:00Z → 2026-11-28T16:30Z | **0 events** |
| `auto_deploy_disabled` | 2026-11-01T00:00Z → 2026-11-28T16:30Z | **0 events** |
| `auto_deploy_enabled` | 2026-11-01T00:00Z → 2026-11-28T16:30Z | **0 events** |
| `deploy_ended` (control) | same wide window | Events returned normally |

The control row matters: it proves the wide-window, type-filtered query shape works on this endpoint, so the three zeros above are real zeros and not an empty response from a malformed filter. The window starts before the service was created (`2026-11-02T14:05:49Z`), so it covers the service's entire lifetime.

### 11.2 What the feed shows

- **Event types present:** `deploy_started`, `deploy_ended`, `build_started`, `build_ended`, `server_restarted`. Nothing else.
- **No `commit_ignored` in 28 days.** Render writes that event when it receives a commit and decides not to build it — branch mismatch, skip phrase, or build filter. Its total absence means Render never got as far as evaluating a pushed commit. This is the definitive answer to Step 1: the *"Render received it but ignored it"* branch is **excluded**, and with it the whole filter / skip-rule / ignored-path theory.
- **No `auto_deploy_disabled` or `auto_deploy_enabled`.** The setting has not been toggled at any point since the service was created. One plausible non-obvious cause — someone used "Deploy a specific commit", which silently disables auto-deploy, and never turned it back on — is therefore ruled out on the evidence rather than merely considered unlikely.
- **The `c8fbf08` push left no trace at all.** The newest event on 2026-11-28 is a `server_restarted` at **00:04:13Z**; GitHub records the push at **15:04:48Z**. Fifteen hours of event-free time follow the restart, across the exact moment a commit landed on `main`. Not a queued build, not a failed fetch, not a rejection — nothing.
- **Every deploy in the feed is accounted for by a human action.** The `deploy_started` events carry either `trigger.manual: true`, or the API shape (`manual: false`, `deployedByRender: false`, `envUpdated: false`, `rollback: false`). No `deploy_started` event anywhere carries a commit trigger.

### 11.3 Verdict against the four Step 1 hypotheses

| Hypothesis | Result | Basis |
|---|---|---|
| GitHub push never reached Render | **Consistent — the only hypothesis left standing** | Zero events of any type at push time (§11.2) |
| Render received it but ignored it | **EXCLUDED** | Zero `commit_ignored` across the full lifetime |
| Integration disconnected or lost permissions | **Consistent** — and the best fit for the asymmetry below | No credential/hook re-authorisation event; clone still works |
| Event rejected for another reason | **EXCLUDED** | No rejection, no failed build, no failed fetch attributed to any push |

### 11.4 The asymmetry this creates

Render can still **read** the repository — every manual/API deploy clones the exact commit and builds successfully, most recently `bcef79e` at 2026-11-27T14:45Z. What is dead is only the **notification** direction, GitHub → Render. Read access working while push notification is silent is the signature of a binding that authenticates the clone but maintains no delivery path — which is what §6 already inferred from the empty repo-hook list. The two findings now corroborate each other instead of one carrying the argument.

### 11.5 What this does and does not change

**Changes:** the repair in §8 is now unambiguous. There is nothing to look for in filters, `.renderignore`, skip phrases or the auto-deploy toggle — all four are excluded on evidence. The remaining work is the §8 step 2–4 re-link, then step 6's real-change test.

**Does not change:** the credential binding is still **SUSPECTED**, not proven. The events feed shows the *effect* (no commit notification arrives) without naming the *binding* (OAuth vs App), because Render still exposes no source-type field on the service. And the feed cannot show GitHub's side: whether GitHub emitted a delivery that was dropped in transit, or never emitted one, is not visible here — an App-level webhook does not appear in the repository's hook list, so §6's empty list remains conclusive only about repo-level hooks.

**One thing this makes slightly more likely, not less:** a binding that was re-authorised or replaced at some point after the service was created, leaving the clone credential valid and the hook stale or absent. That is precisely what re-linking in §8 repairs, and it is also why §8 step 5 asks which hook or installation appears afterwards — it distinguishes the two mechanisms without guessing.
