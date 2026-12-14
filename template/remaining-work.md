# Remaining work
Everything still open after the first delivery (hello service with Basic auth, client ID and Secret Manager in `micronaut`, and the Helm chart in `micronaut-config`), grouped by milestone. Each item lists who acts, what is in scope, and the evidence that closes it.

Status as of the initial commits: `micronaut` `e4800d0` and `micronaut-config` `dcd4fb6`, both committed locally and **not yet pushed** (GitHub authentication was missing). Offline verification is done: 54 tests, `gradlew check` including the API compatibility gate, 88 chart checks, and all five rendered profiles served by the same jar.

Legend: **Dev** = developer, **Ops** = authorized GCP or cluster operator. Live GCP, IAM and deployment steps need separate approval.

## M0 - Publish and confirm CI

| # | Item | Owner | Done when |
|---|---|---|---|
| 0.1 | Push both repos to `main` (`git push origin main` after signing in to GitHub) | Dev | `git status -sb` shows no "ahead" in either repo |
| 0.2 | Confirm GitHub Actions `ci` (service) and `chart` (config) pass | Dev | Both workflows green on `main`. The first run uses the baseline in the same commit, because `main` had none |
| 0.3 | Turn on branch protection for `main` in both repos: require PR review and passing checks | Ops | A direct push to `main` is rejected, and a PR cannot merge while `ci`/`chart` fail |

## M1 - Container and real local run

| # | Item | Owner | Done when |
|---|---|---|---|
| 1.1 | Build the image: start Docker Desktop, then `docker build -t hello:local .` | Dev | Build succeeds; `docker run` without config exits with `secret.load_failed` JSON and no plain-text lines; the container runs as UID 10001 |
| 1.2 | Pin base images by digest (`eclipse-temurin:25-jdk`, `25-jre`) and record how to refresh them | Dev | `Dockerfile` uses `@sha256:` for both stages |
| 1.3 | Ops creates the three **dev** secrets (client ID, Basic username, Basic password) and grants the developer accessor **on those secrets only** | Ops | `gcloud secrets versions access 1 --secret=hello-dev-basic-password` works for the developer and fails for others |
| 1.4 | Run end to end on Windows with real ADC: double-click `run-local.cmd` and follow the README calls | Dev | 200 with Basic + client ID, 401 without Basic, 400 without client ID; Ctrl+C frees port 8080 |
| 1.5 | Check that the local failure messages lead to a fix: missing ADC, wrong secret version, no IAM grant, port in use | Dev | Each gives a `secret.load_failed` category/action or a clear port message, without exposing any secret value |

## M2 - GCP and cluster setup (once per environment)

| # | Item | Owner | Done when |
|---|---|---|---|
| 2.1 | Confirm the existing cluster, location and kube context; Workload Identity Federation for GKE is enabled | Ops | Recorded in the config README or the PR description |
| 2.2 | Artifact Registry Docker repo; publisher has `artifactregistry.writer`, node service account has `artifactregistry.reader` | Ops | Push succeeds, and a test pull on a node succeeds |
| 2.3 | Create namespaces `hello-<profile>` and the three secrets per environment. Bind accessor for the `hello` KSA in each namespace to that environment's secrets only | Ops | Policy review shows no project-wide accessor grant and no cross-environment access |
| 2.4 | Replace the placeholders in `environments/values-*.yaml`: project, repository, pushed digest, secret references | Dev | `scripts/validate-chart.sh` passes with **no** placeholder-digest warnings |

## M3 - Dev release, rollback proof and recovery checks

| # | Item | Owner | Done when |
|---|---|---|---|
| 3.1 | Build and push once; record the digest; `helm upgrade --install` into `hello-dev` | Dev+Ops | Rollout is Ready. Record the config Git SHA, Helm revision and digest |
| 3.2 | Smoke test over port-forward (README commands), then find the 401 request in Logs Explorer by `jsonPayload.requestId` | Dev | 200 / 401 / 400 / 403 as documented; the log line found has no credentials or client ID |
| 3.3 | Greeting-only upgrade, then `helm rollback` | Dev | New greeting, then the original greeting; the image digest never changed |
| 3.4 | In a **disposable** namespace, check that a failing readiness probe removes the pod from the Service without restarting it | Dev+Ops | EndpointSlice changes, restart count unchanged; no fault endpoint is shipped |
| 3.5 | Check that a failing liveness probe restarts the container | Dev+Ops | Restart count increases and the pod becomes Ready again |
| 3.6 | Compare a busy pod with a stuck pod. Load-test until busy; separately wedge the serving path with a test-only build | Dev | Bursts cause no restarts; a sustained hang restarts after the liveness window. Tune probe budgets if not |
| 3.7 | Secret Manager unavailable after startup | Dev+Ops | Running pods keep serving; a fresh pod without access never becomes Ready |
| 3.8 | Measure worst-case startup (JVM plus three secret reads with retries) | Dev | The startup budget (5 s x 36) has documented headroom |

## M4 - Promotion

| # | Item | Owner | Done when |
|---|---|---|---|
| 4.1 | Promote the tested digest to `test`, then `perf`, by editing only the environment file | Dev | Same digest in each; smoke results recorded per environment |
| 4.2 | Performance baseline in `perf` with 2 replicas | Dev | p50/p95 latency and error rate recorded; no restarts under the target load |
| 4.3 | `stage`, then `production`, as explicit operator releases | Ops | Change record with digest, config SHA, smoke result and rollback target |
| 4.4 | Add a PodDisruptionBudget for 2+ replica environments | Dev | During node drains, at least one ready pod remains |

## Security backlog

| # | Item | Why | Done when |
|---|---|---|---|
| S1 | Accept the current and the next Basic password during rotation | Pods accept one password, so callers see brief 401s mid-rollout | Rotation runbook works with zero 401s |
| S2 | Rate limiting or lockout for failed Basic attempts | None exists today | Repeated failures are throttled and logged as a reason code only |
| S3 | NetworkPolicy allowing only known calling namespaces and the kubelet to reach `hello` | Defense in depth for an internal Service | Calls from an unlisted namespace time out; probes still pass |
| S4 | TLS for any exposure beyond the cluster (Gateway/Ingress with a managed certificate) | Basic sends a reusable secret on every request | No plaintext path from outside the cluster |
| S5 | Auth0/JWT as a second Micronaut Security authentication method; add the OAuth client secret only then | Short-lived tokens instead of a shared password | Contract change agreed and baseline updated deliberately; Basic kept or retired by decision |
| S6 | Pin GitHub Actions by commit SHA; enable Dependabot or Renovate (respect a minimum release age) | Supply-chain hygiene | Workflows use SHAs; update PRs arrive automatically |
| S7 | Dependency and image vulnerability scanning; SBOM per image | Release evidence | Scan runs in CI; SBOM stored with each digest |

## Logging and compliance backlog

| # | Item | Done when |
|---|---|---|
| L1 | Cloud Logging bucket, retention, access and exports reviewed against PCI and privacy requirements (app redaction does not cover platform or infrastructure logs) | Documented owner and settings per environment |
| L2 | Bound stack frames in framework logs too (application events are already capped at 15) | Framework exception lines are size-bounded |
| L3 | Log-based alerts: rate of 5xx, 401 spikes, `secret.load_failed` | Alert fires in dev with a synthetic trigger |

## Engineering backlog

| # | Item | Done when |
|---|---|---|
| E1 | Clear the Gradle 10 deprecation warnings coming from plugins (IDE model types; Project used as a dependency notation) | `--warning-mode all` is clean after plugin upgrades |
| E2 | Revisit the unused `@Header X-Client-Id` argument on `HelloController` (it exists only so the OpenAPI spec documents the header) | Header documented without an unused argument, or the choice is recorded |
| E3 | API versioning policy for future breaking changes (path or header version, deprecation window) | Policy in the README; the gate message links to it |
| E4 | Downstream circuit breaker (Micronaut `@CircuitBreaker`) **when** a downstream dependency is introduced | Deferred; no dependency exists yet |
| E5 | Update `template/plan.md` to match the shipped design (it still describes client-ID-only secrets and predates Basic auth) | Plan and READMEs agree |

## Decisions already made (do not reopen without a reason)

- Micronaut Management plus Kubernetes probes, not Spring Boot Actuator.
- Helm, not Kustomize; one chart, one release per environment namespace.
- Basic auth for service-to-service calls, checked before `X-Client-Id`; both are required.
- The Basic requirement was accepted into the OpenAPI baseline as a pre-release breaking change.
- Secrets are read once at startup from pinned versions, with no fallback; probes never call Secret Manager.
