# micronaut

Micronaut 5 "hello world" service for GKE. One image is promoted unchanged across `dev`, `test`, `perf`, `stage` and `production`; per-environment settings live in the sibling [`micronaut-config`](../micronaut-config) Helm chart.

## Quick start (Windows, one click)

One-time setup:

1. Install JDK 25+ (`java -version`). Gradle is not needed; the wrapper downloads it on first run.
2. Ask an authorized operator to create the three dev secrets (client ID, Basic username, Basic password) and grant you `roles/secretmanager.secretAccessor` **on those secrets only**.
3. Run `gcloud auth application-default login` (add `gcloud auth application-default set-quota-project YOUR_PROJECT_ID` if prompted about a quota project).
4. Copy `config\local.example.yml` to `config\local.yml` (git-ignored) and set the three pinned version references, for example `projects/my-project/secrets/hello-dev-client-id/versions/1`.

Then double-click **`run-local.cmd`**. It checks the JDK and config, starts `gradlew.bat run` on `127.0.0.1:8080`, and keeps any error visible. From a second PowerShell window:

```powershell
$p = "YOUR_PROJECT_ID"
$id = gcloud secrets versions access 1 --secret=hello-dev-client-id --project=$p
$u  = gcloud secrets versions access 1 --secret=hello-dev-basic-username --project=$p
$pw = gcloud secrets versions access 1 --secret=hello-dev-basic-password --project=$p
$auth = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("${u}:${pw}"))
curl.exe -i -H "Authorization: Basic $auth" -H "X-Client-Id: $id" http://localhost:8080/hello  # 200 Hello, world!
curl.exe -i -H "X-Client-Id: $id" http://localhost:8080/hello                                   # 401 AUTHENTICATION_REQUIRED
curl.exe -i -H "Authorization: Basic $auth" http://localhost:8080/hello                         # 400 CLIENT_ID_REQUIRED
```

Values stay in shell variables rather than on screen; note that command-line arguments are visible to other local processes, so use this only on your own workstation.

Press `Ctrl+C` to stop. Set `APP_LOG_LEVEL=DEBUG` or `MICRONAUT_SERVER_PORT=8081` before launching to change the log level or port. There is no offline mode: the service always reads its secrets from Secret Manager at startup. Tests use a synthetic fake and need no cloud access.

## Build and test

```powershell
.\gradlew.bat check        # unit + HTTP tests and the OpenAPI compatibility gate
.\gradlew.bat shadowJar    # build/libs/hello-0.1-all.jar
```

## API contract

`GET /hello` requires two things and returns `200 text/plain` with the configured greeting:

1. **HTTP Basic service credentials** (`Authorization: Basic ...`) for service-to-service authentication, checked first by Micronaut Security.
2. Exactly one **`X-Client-Id`** header (`^[A-Za-z0-9_-]{1,64}$`) identifying the calling client, checked after authentication.

Every business response carries a server-generated `X-Request-Id`.

| Status | `code` | When |
|---|---|---|
| 401 | `AUTHENTICATION_REQUIRED` | No `Authorization` header (response includes `WWW-Authenticate: Basic`) |
| 401 | `INVALID_CREDENTIALS` | Wrong, malformed or non-Basic credentials |
| 400 | `CLIENT_ID_REQUIRED` | Header missing or blank |
| 400 | `CLIENT_ID_INVALID` | Repeated, comma-joined, oversized or malformed |
| 403 | `CLIENT_ID_NOT_ALLOWED` | Well formed but not the registered ID |
| 404 / 405 | `NOT_FOUND` / `METHOD_NOT_ALLOWED` | Framework semantics kept (`Allow` header on 405) |
| 500 | `INTERNAL_ERROR` | Unexpected failure; details stay server-side |

```json
{"error":[{"code":"CLIENT_ID_REQUIRED","message":"Client ID is required.","description":"Send the X-Client-Id request header."}]}
```

Basic credentials authenticate the calling service; the client ID identifies which client it acts for. Basic auth sends a reusable secret on every request, so use it only over trusted transport (inside the cluster, or TLS at any edge), keep the Service internal (ClusterIP), and rotate credentials on a schedule. There is no lockout or rate limiting yet. Auth0/JWT can later be added as another Micronaut Security authentication fetcher.

Security is secure-by-default: any new route without an explicit `@Secured` rule returns 401. Health probes stay anonymous because they are non-sensitive management endpoints.

Credentials are loaded once at startup, validated (username `^[A-Za-z0-9._-]{1,64}$`, password 16-256 characters without control characters) and kept only as SHA-256 digests in memory. Both fields are always compared in constant time. The authenticated principal is the fixed name `service`, so the username never propagates further.

### Breaking-change gate

The OpenAPI document is generated at compile time from controller annotations. `api/baseline/openapi.yml` is the reviewed, accepted contract. `gradlew check` runs `openApiCompatibility` (openapi-diff 2.1.2) and fails on incompatible changes such as removing a route, changing the success media type or adding a required input. openapi-diff reports *newly required authentication* as compatible, so `ApiSecurityCompatibilityTest` also fails whenever an accepted operation's security requirements change.

The Basic auth requirement was accepted into the baseline as a deliberate breaking change while the service was still unreleased (no deployed callers). In CI the comparison uses the baseline from the PR's base branch, so a PR cannot weaken the gate by editing the baseline. Intentional breaking changes need an explicit versioning or migration decision before the baseline is updated. HTTP tests cover behavior the schema cannot express.

## Configuration

| Property | Source | Notes |
|---|---|---|
| `hello.message` | profile YAML | Greeting; `Hello, world!` by default |
| `hello.client-id.secret-version` | profile YAML | Pinned `projects/<p>/secrets/<s>/versions/<n>`; `latest` rejected |
| `hello.basic-auth.username-secret-version` | profile YAML | Pinned version holding the Basic username |
| `hello.basic-auth.password-secret-version` | profile YAML | Pinned version holding the Basic password |
| `app.logging.redaction.additional-keys` | profile YAML | Extra field names to mask, merged with built-in keys |
| `APP_LOG_LEVEL` | env | Application loggers only; default `INFO` |
| `MICRONAUT_ENVIRONMENTS`, `MICRONAUT_CONFIG_FILES` | env | Set by the launcher or Helm from `SPRING_PROFILES_ACTIVE` |

The client ID, Basic username and Basic password are loaded; a missing, inaccessible or invalid one aborts startup with a `secret.load_failed` event naming the field. The OAuth client secret is deferred until Auth0 is added.

## Logging

One JSON object per line on stdout with Cloud Logging `severity`, `event` and a short `message`; query by `jsonPayload.requestId`.

- One `http.request.completed` event per business request: request ID, method, route template, status, duration and a bounded `reason` code. Successful probes are not logged.
- Unexpected exceptions are logged once at ERROR with exception class, cause classes and up to 15 frames, never messages.
- Application events use a per-event field allowlist; unknown fields are dropped. Client IDs, usernames, passwords, the `Authorization` header, other headers, bodies, raw paths and query strings are never logged. Authentication failures appear only as `status: 401` with `reason`. Strings are bounded and control characters neutralized.
- Built-in protected keys (credentials, tokens, payment card data, common personal identifiers) are masked as `[REDACTED]` at any depth, matched case-insensitively ignoring `-`/`_`. Profiles can only **add** keys; DEBUG uses the same policy. Invalid keys fail startup.
- Framework and library logs use a template without exception messages, MDC or thread context.
- `APP_LOG_LEVEL=DEBUG` adds `client_id.accepted` / `client_id.rejected` diagnostics; framework loggers stay at INFO. Revert after investigating.

Application redaction cannot sanitize logs produced elsewhere (load balancers, platform logs, exports). Log access, retention and exports need their own review against PCI, privacy and organizational requirements; this feature alone does not establish compliance.

## Health and recovery

Micronaut Management serves `/health`, `/health/liveness` and `/health/readiness` with status only (`details-visible: NEVER`); all other management endpoints are disabled. Probes need no credentials or client header and never call Secret Manager. The secret-backed beans are eager, so the server does not listen until all secrets are loaded and validated; already-running pods keep their loaded value through a Secret Manager outage. For emergency revocation, roll the pods. The container exits on `OutOfMemoryError` so Kubernetes restarts it. Probe settings are in the Helm chart.

## Container

```powershell
docker build -t hello:local .
```

Multi-stage build on `eclipse-temurin:25`, runs as non-root UID 10001 on port 8080. Publish once per code revision to Artifact Registry and deploy by digest (see `micronaut-config`).

## Local CockroachDB

The optional `compose.cockroach.yml` template starts a single CockroachDB node for local development. The application connects to it only when the datasource is configured. Start Docker Desktop, then run from the project root:

```powershell
docker compose -f compose.cockroach.yml up -d
docker compose -f compose.cockroach.yml exec cockroach ./cockroach sql --insecure --host=localhost:26257 --execute="SELECT version();"
```

The SQL endpoint is `127.0.0.1:26257` and the DB Console is at `http://127.0.0.1:8090`. To open an interactive SQL shell, run `docker compose -f compose.cockroach.yml exec cockroach ./cockroach sql --insecure --host=localhost:26257`. The first startup downloads the pinned image.

The Orders schema is Flyway migrations in `src\main\resources\db\migration`: `V1` creates the tables and `V2` adds the indexes. Flyway runs them at startup when the datasource is configured (see `config\local.example.yml`). `GET /orders/draft` reads the draft from the database on every request. The Cockroach tests load sample draft data from `src\test\resources\db\testdata\draft_order.sql` and run in the `cockroach` test environment (`src\test\resources\application-cockroach.yml`), which baselines an existing schema at version 2.

Stop the node with `docker compose -f compose.cockroach.yml down`; its named Docker volume remains available on the next startup. This node runs **without authentication or TLS** and is for local development only, not production. Ports are bound to loopback, but other local processes and containers with access to the Docker network can connect. Credentials are deferred.

## AI-assisted delivery

Each change starts with agreed scope, acceptance examples and exclusions. AI drafts the smallest reviewable change with tests; a human reviews the diff and the actual test output before merging. Use only synthetic credentials and sanitized diagnostics in AI inputs. Record test commands, results and unverified assumptions in each PR. `template/plan.md` holds the plan template for new changes.
