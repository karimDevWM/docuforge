# CLAUDE.md — DocuForge

Operating manual for every human and every agent working in this repository.
Read it fully before your first action in a session. If an instruction here conflicts
with a general habit of yours, **this file wins**. If it conflicts with a hook or a
`permissions.deny` rule, **the hook wins** — hooks are walls, this file is policy.

---

## 1. What this project is

**DocuForge** is a web application that converts documents in two directions:

| Direction | Meaning | Difficulty |
|---|---|---|
| `DOCX → PDF` | faithful visual rendering of a Word document to PDF | solved problem, ~95% fidelity expected |
| `PDF → DOCX` | reconstruction of an **editable, flowing** Word document from a PDF | the hard problem; the core differentiator |

**"Editable" is a contract, not a word.** A PDF→DOCX result is only acceptable if the
output contains flowing paragraphs, detected headings and real Word tables. Output made
of absolutely-positioned text boxes is a **defect**, not a partial success, and must be
rejected in review.

### Non-goals (do not build these without an ADR)
- Real-time collaborative editing of documents.
- Storing user documents beyond the retention window.
- Accounts, billing, or multi-tenancy (deferred; see `docs/adr/`).
- Format conversions other than DOCX/PDF (XLSX, PPTX, ODT are epic E10, stretch).

---

## 2. Technology stack

Decided in [ADR-0002](docs/adr/0002-technology-stack.md), [0003](docs/adr/0003-angular-spa-frontend.md),
[0004](docs/adr/0004-two-container-images.md), [0005](docs/adr/0005-conversion-engine-strategy.md) and
[0006](docs/adr/0006-postgresql-for-job-state.md). Do not deviate without a new ADR.

| Layer | Choice | Notes |
|---|---|---|
| Language | **Java 21** (LTS) | records, sealed types, virtual threads, pattern matching |
| Framework | **Spring Boot 3.5.x** | web MVC, not WebFlux |
| Build | **Maven 3.9+** | wrapper committed (`./mvnw`) |
| Frontend | **Angular 19+** (standalone, signals) | SPA, TypeScript `strict`, served as a separate image |
| API contract | **OpenAPI 3.1** (springdoc) | the TypeScript client is **generated**, never hand-written |
| Database | **PostgreSQL 16** + **Flyway** | job state, audit, retention ledger only |
| DOCX→PDF | **LibreOffice headless** (`soffice`) | out-of-process, sandboxed, timeout-bounded |
| PDF parsing | **Apache PDFBox 3** | glyph/position extraction |
| DOCX writing | **Apache POI (XWPF)** | paragraph/table/style construction |
| OCR fallback | **Tesseract** (`tess4j`) | scanned PDFs only, opt-in per job |
| Tests | JUnit 5, AssertJ, Mockito, **Testcontainers**, **Playwright** | |
| Container | multi-stage Docker → **GHCR** | `:develop` and `:X.Y.Z` / `:latest` |
| Observability | Actuator, Micrometer, structured JSON logs | |

---

## 3. Architecture

A **modular monolith** with a ports-and-adapters core around conversion. The conversion
engines are the only part allowed to be ugly; everything else stays boring.

```
backend/src/main/java/com/docuforge/
├── DocuForgeApplication.java
├── config/            Spring configuration, properties binding
├── web/               REST controllers, DTOs, SSE endpoints, ProblemDetail handling
├── job/               ConversionJob entity, state machine, repository, service
├── conversion/
│   ├── api/           PORTS: ConversionEngine, ConversionRequest, ConversionResult
│   ├── registry/      engine lookup by (sourceFormat, targetFormat)
│   ├── docx2pdf/      LibreOffice adapter
│   └── pdf2docx/      extraction → layout analysis → DOCX assembly
│       ├── extract/   PDFBox glyph & graphics extraction
│       ├── layout/    line/paragraph/column/table reconstruction
│       ├── ocr/       Tesseract fallback for image-only pages
│       └── assemble/  POI XWPF document builder
├── storage/           FileStore port + local adapter, retention purge scheduler
├── security/          upload validation, magic-byte sniffing, zip-bomb & XXE guards
├── observability/     metrics, health indicators, correlation IDs
└── common/            shared value types, errors, utilities

frontend/src/app/
├── core/
│   ├── api/           GENERATED OpenAPI client — never edited by hand
│   ├── interceptors/  correlation id, error mapping, retry
│   └── services/      JobService, UploadService, NotificationService
├── features/
│   ├── convert/       upload → options → submit (lazy route)
│   ├── job/           progress, polling/SSE, download (lazy route)
│   └── history/       recent jobs in this browser session (lazy route)
├── shared/            presentational components, pipes, directives
└── app.routes.ts
```

### Hard architectural rules

1. **Dependencies point inward.** `conversion/api` depends on nothing in this project.
   `web` may depend on `job`; `job` may depend on `conversion/api`; **nothing** may depend
   on a concrete engine package (`docx2pdf`, `pdf2docx`) except `conversion/registry`.
2. **No `soffice` or `tesseract` invocation outside its adapter package.** Shelling out from
   a controller or service is an automatic review rejection.
3. **Conversion is asynchronous.** The HTTP request creates a job and returns; it never
   blocks on a conversion. Clients poll job status.
4. **Every external process call is bounded** by a timeout and a memory cap, and runs in its
   own working directory which is deleted afterwards — success or failure.
5. **The frontend never contains business rules.** Allowed formats, size limits, timeouts and
   validation live in the backend and are exposed via `GET /api/v1/capabilities`. The UI reads
   them; it does not duplicate them. A limit hardcoded in TypeScript is a defect.
6. **The generated API client is the only contract.** No hand-written DTO interface, ever.
   If the client is stale, regenerate it — do not patch it.
7. **User document bytes never enter a log line, a metric label, an exception message, or an
   LLM prompt.** Log the job ID and the byte count. Nothing else.

### Job state machine

`PENDING → RUNNING → (SUCCEEDED | FAILED | REJECTED)`, plus `EXPIRED` after purge.
Transitions happen in exactly one place: `job/ConversionJobService`. Never mutate status elsewhere.

---

## 4. Security rules (this app ingests untrusted files)

These are requirements, not suggestions. Epic **E5** tracks them.

- **Validate by magic bytes**, never by filename extension or client-supplied content type.
- **Reject zip bombs**: enforce a maximum uncompressed-to-compressed ratio and absolute
  uncompressed size when reading OOXML containers.
- **Disable XXE everywhere**: every `DocumentBuilderFactory` / `XMLInputFactory` /
  `SAXParserFactory` must disable DTDs and external entities. There is a shared factory in
  `common/` — use it; do not construct your own parser.
- **Run `soffice` with a throwaway `-env:UserInstallation` profile**, no network, no macros.
- **Enforce** max upload size, per-IP rate limits, and a per-job wall-clock timeout.
- **Retention**: uploaded and produced files are deleted after `docuforge.retention.ttl`
  (default 1 hour). The purge job is a first-class feature with its own tests, not a cron afterthought.
- **No secrets in the repo.** Ever. Config via environment variables only. A hook blocks
  secret-shaped strings at commit time.

---

## 5. Code conventions

### Java
- **Formatting is not a discussion**: Spotless (`palantir-java-format`) + Checkstyle.
  Run `./mvnw spotless:apply` before committing; a hook does this automatically after edits.
- Package names lowercase, no underscores. Classes `PascalCase`, methods/fields `camelCase`,
  constants `UPPER_SNAKE`.
- **Constructor injection only.** No `@Autowired` on fields. Dependencies `private final`.
- **No `null` across a package boundary.** Return `Optional<T>` or throw. Inside a method, fine.
- Prefer **records** for DTOs and value objects; **sealed interfaces** for closed result types.
- **Never catch `Exception` or `Throwable`** except at a deliberate boundary (a controller
  advice, or an engine wrapper that converts to `ConversionResult.Failure`). Always log cause.
- Public API surface gets Javadoc explaining *why*; private methods get a comment only when
  the code cannot speak for itself. **Do not narrate obvious code.**
- One top-level class per file. Methods over ~40 lines or cyclomatic complexity over 10 get split.

### Tests
- Naming: `methodUnderTest_givenCondition_expectsOutcome`.
- Structure: `// given / when / then` comments in that order.
- **Unit tests must not start a Spring context.** Use plain JUnit + Mockito.
- Integration tests end in `*IT.java`, use Testcontainers, run in the `verify` phase.
- **Every bug fix ships a regression test that fails against the unfixed code.** No exceptions.
- Conversion fidelity is measured by the benchmark suite in `src/test/resources/fidelity/`,
  not by eyeballing. A conversion change that moves the score must say so in the PR body.

### Frontend (Angular)
- **Standalone components only** — no `NgModule`. Every feature route lazy-loaded.
- State with **signals**; RxJS only for real streams (HTTP, polling, SSE). No `BehaviorSubject`
  as a store.
- `strict: true`. **`any` is forbidden** — use `unknown` and narrow. ESLint + Prettier enforced.
- Components **never** inject `HttpClient`. Services only.
- Control flow `@if` / `@for` (with `track`), `ChangeDetectionStrategy.OnPush` everywhere.
- Naming: components `*.component.ts` in `kebab-case` folders, services `*.service.ts`,
  signals read as nouns (`jobs()`), computed as derived nouns, effects named for their side effect.
- One container component per route; children are presentational and take `input()` / `output()`.
- Errors surface via one interceptor + `NotificationService`. No `alert()`, no silent `catchError`.
- Accessibility is a requirement: labelled inputs, keyboard-reachable controls, `aria-live` on the
  job-status region, visible focus states, AA contrast. Verified by the tester, not assumed.
- Tests: Jest/Karma unit tests next to the unit; Playwright E2E in `frontend/e2e/`.

### API & transport
- REST over HTTPS, versioned under `/api/v1`. JSON bodies; `multipart/form-data` for upload only.
- Job progress uses **Server-Sent Events** (`GET /api/v1/jobs/{id}/events`) with polling fallback
  for clients that cannot hold the connection. No WebSockets — the traffic is one-directional.
- Errors use **RFC 9457 Problem Details** (`application/problem+json`). Never a bare 500 with a
  stack trace, never a 200 carrying an error payload.
- CORS allow-list comes from configuration per environment. **Never `*` with credentials.**

### Database
- Flyway migrations are **immutable once merged**. Fix forward with a new migration.
- Naming `V<n>__snake_case_description.sql`. Tables and columns `snake_case`, tables plural.
- No business logic in the database. No triggers, no stored procedures.

### CI/CD
- **Pin every third-party action to a full-length commit SHA**, with the tag as a trailing
  comment: `uses: actions/checkout@11d5960...  # v4`. A tag is mutable and can be repointed at
  hostile code; this repository already pins container base images by digest, and actions are
  the same supply chain.
- Workflows declare the least `permissions:` they need. `GITHUB_TOKEN` defaults to read-only.
- Use `pull_request`, never `pull_request_target`, unless a fork PR genuinely needs secrets —
  `pull_request_target` runs with repository secrets in the base-repo context and is the usual
  route to secret exfiltration.
- Pass `${{ github.event.* }}` values into a step through `env:`, never by interpolating them
  directly into a `run:` block, which is script injection.
- Only `fullstack-devops-engineer` edits `.github/workflows/**`; a hook enforces it.

### Commits & branches
- Branches: `feature/<issue>-<kebab-slug>`, `fix/<issue>-<kebab-slug>`, `chore/<slug>`.
- **Conventional Commits**: `feat(pdf2docx): detect table borders (#42)`.
  Types: `feat, fix, docs, test, refactor, perf, build, ci, chore`.
- Subject line imperative mood, ≤ 72 chars, no trailing period.
- Every commit references its issue. Every PR closes its issue with `Closes #N`.

---

## 6. Branch & release model

```
main      ── protected, released code only, tagged vX.Y.Z → ghcr :X.Y.Z + :latest
  ▲
develop   ── protected, integration branch       → ghcr :develop + :develop-<sha>
  ▲
feature/* fix/*  ── short-lived, squash-merged into develop
```

- **Agents may never push to `main`.** Promotion to `main` happens through a release PR
  opened by `release-manager` and approved by the human.
- `develop` requires: green CI, one approving review from `lead-developer`, zero unresolved
  review threads, zero high/critical findings.
- Merge into `develop` is **squash**; merge into `main` is a **merge commit** (history preserved).

---

## 7. Definition of Ready / Definition of Done

A ticket may not enter development unless **all** of:
- [ ] Problem statement and user value stated
- [ ] Gherkin acceptance criteria written (by `ticket-writer`, before any code)
- [ ] Labels applied: `type:*`, `area:*`, `priority:*`, `effort:*`
- [ ] Dependencies identified; no blocking unknowns
- [ ] Security impact considered and noted

A ticket is done only when **all** of:
- [ ] Acceptance criteria demonstrably met
- [ ] Unit + integration tests added; coverage gate not lowered
- [ ] `./mvnw verify` green locally and in CI
- [ ] OWASP dependency-check and Trivy: zero high/critical, or a documented accepted risk
- [ ] Code review approved by `lead-developer`, all threads resolved
- [ ] Docs updated (README / OpenAPI / ADR) if behaviour or decisions changed
- [ ] Functional reasoning written by `fullstack-devops-engineer` on the merged PR
- [ ] Test cases executed by `tester` against the `:develop` image, results posted

---

## 8. The AI workflow

Ten agents, defined in `.claude/agents/`. Full description and diagrams in
`docs/ai-workflow.md`. Entry points are the slash commands in `.claude/commands/`.

| Agent | Model | Owns |
|---|---|---|
| `delivery-orchestrator` | Haiku | routing between stages; owns no content |
| `client-simulator` | Haiku | proposals only — **never** creates issues |
| `ticket-writer` | Haiku | issue text, Gherkin AC, labels |
| `ticket-manager` | Sonnet | priority, effort, scope, go/no-go |
| `lead-developer` | Opus | architecture, ADRs, review, CI/CD gate specification |
| `security-auditor` | Opus | OWASP/threat review; **no write access to pipeline files** |
| `conversion-engineer` | Opus | conversion algorithms and fidelity benchmark |
| `fullstack-devops-engineer` | Sonnet | implementation, pipeline YAML, PRs, functional reasoning |
| `tester` | Sonnet | executes test cases against `:develop`, reports |
| `release-manager` | Haiku | SemVer, changelog, tags, rollback |

### How work actually runs

`/deliver <n>` is the entry point. It runs a ticket from wherever it is to `stage:verified` and
merges it, invoking each agent through the Agent tool and checking the gate between every stage.
The single-stage commands (`/refine`, `/plan`, `/implement`, `/review`, `/test`) remain for when
you want to drive one step by hand.

**Doing the work yourself instead of invoking the agent is the failure this is built to prevent.**
A pipeline nobody runs is documentation, and documentation does not catch the thing a reviewer
would have caught.

### Rules that bind all agents

1. **Stay in your lane.** If work belongs to another agent, hand off; do not do it yourself.
2. **Loop breakers.** Max **3** review rounds per PR, max **2** test-fix cycles per ticket.
   On exceeding either, stop and escalate to the human. Do not keep going politely.
3. **No agent approves its own work, and no author merges their own PR.** The orchestrator may
   squash-merge into `develop` once `lead-developer` has APPROVED and `tester` has returned
   VERIFIED with evidence — `guard-merge.sh` verifies both against GitHub and blocks the merge
   otherwise. `main` is never an agent's to merge; promotion is a release PR the human approves.
4. **Budget.** If a ticket exceeds its token ceiling (`.claude/policies/budget.md`),
   stop and report rather than continue.
5. **Recurrence rule.** A review finding raised twice becomes a written convention in this
   file, proposed by `lead-developer`. This is how the system gets cheaper over time.
6. **Never invent product scope.** Only the human and `ticket-manager` decide what is built.
7. **To move a card on the board, set the `stage:*` label — never call the Projects API.**
   You cannot reach it: cloud sessions are limited to `repos/{owner}/{repo}/...` REST. The
   `project sync` workflow holds the credential and does the write. This is deliberate
   ([ADR-0007](docs/adr/0007-organization-owned-project-board.md)).
8. **Cite, don't guess.** When reporting a test result or a security finding, quote the
   actual output. A plausible summary of a run that did not happen is the worst failure mode here.

---

## 9. Everyday commands

```bash
# backend/
./mvnw spotless:apply              # format (run before committing)
./mvnw test                        # unit tests
./mvnw verify                      # unit + integration (Testcontainers; needs Docker)
./mvnw spring-boot:run             # API on :8080, OpenAPI at /v3/api-docs

# frontend/
npm run lint && npm run test       # lint + unit
npm run api:generate               # regenerate the TS client from the backend OpenAPI spec
npm start                          # dev server on :4200, proxied to :8080
npm run build                      # production bundle

# root
docker compose up -d               # postgres + backend + frontend
./scripts/ai/usage-report.py       # AI token/cost report
```

**On Docker 29 or newer**, Testcontainers fails with *"client version 1.32 is too old. Minimum
supported API version is 1.40"*. docker-java falls back to API 1.32 and its environment mapping
does not read `DOCKER_API_VERSION`. Pin the version in its own config file:

```bash
printf 'api.version=1.44\n' >> ~/.docker-java.properties
```

This is a machine-level setting, not a project one, so it is not committed. GitHub's
`ubuntu-latest` runners ship an older Docker and are unaffected.

---

## 10. Repository layout

```
CLAUDE.md               this file
.claude/                the AI workflow: agents, skills, commands, hooks, policies, metrics
.github/                workflows, issue/PR templates, CODEOWNERS, label definitions
docs/                   architecture, ai-workflow, github-workflow, backlog, ADRs, diagrams
scripts/github/         label/milestone/backlog/board bootstrap
scripts/ai/             usage tracking and reporting
backend/                Spring Boot API (epic E1)
frontend/               Angular SPA (epic E3)
docker-compose.yml      local stack: postgres + backend + frontend
```
