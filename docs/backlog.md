# DocuForge backlog

Generated from `scripts/github/backlog.json` by `scripts/github/render-backlog.py`.
**Edit the JSON, not this file** — it also drives `seed-backlog.sh`, which creates the issues.

## Summary

- **11 epics**, **52 tickets** (4 already delivered in the scaffold)
- Priority: **2** `p0-critical` · **24** `p1-high` · **20** `p2-medium` · **6** `p3-low`
- Effort: **19** `s` · **27** `m` · **6** `l`
- Outstanding effort: **≈88 engineer-days** (xs 0.25 · s 0.5 · m 2 · l 5; indicative, not a commitment)

No ticket is `xl`: an `xl` is never ready and must be split (CLAUDE.md §7).

## Delivery order

```mermaid
flowchart LR
    E0["E0 Foundations<br/>& AI workflow"] --> E1["E1 Backend<br/>& job engine"]
    E1 --> E2["E2 DOCX → PDF"]
    E1 --> E5["E5 Security<br/>& retention"]
    E1 --> E7["E7 CI/CD<br/>& GHCR"]
    E2 --> E4["E4 Angular<br/>frontend"]
    E2 --> E3["E3 PDF → DOCX<br/><i>the hard one</i>"]
    E3 --> E8["E8 Fidelity<br/>benchmark"]
    E7 --> E6["E6 Observability"]
    E4 --> E10["E10 Extended<br/>formats"]
    E8 --> E10
    E0 -.-> E9["E9 AI tracker<br/>& guardrails"]

    classDef done fill:#f0fdf4,stroke:#16a34a,color:#14532d
    classDef hard fill:#fef3c7,stroke:#d97706,color:#78350f
    class E0,E9 done
    class E3 hard
```

**E2 before E3 is deliberate.** DOCX→PDF is a solved rendering problem and proves the job
pipeline end to end on easy ground. PDF→DOCX is reconstruction and carries the project's real
risk — it starts once the plumbing around it is known to work (ADR-0005).

**E5 runs alongside E1–E3, not after.** The app ingests hostile files from the first upload
endpoint; retrofitting the XXE and zip-bomb guards later means shipping them broken first.

---

## E0 — Foundations & AI workflow

> The repository, the conventions and the agent workflow exist and are enforced.

3 ticket(s) · ≈1.0 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Scaffold repository, CLAUDE.md and the agent workflow ✅ | `chore` | `ai-workflow` | `p1-high` | `m` |
| Apply branch protection to main and develop | `chore` | `ci-cd` | `p1-high` | `s` |
| Create the GitHub Project board and seed the backlog | `chore` | `ci-cd` | `p2-medium` | `s` |

### Scaffold repository, CLAUDE.md and the agent workflow  ✅ *delivered in the scaffold commit*

The repository has no conventions, no agent definitions and no guardrails, so every session re-derives how to work.

**Acceptance criteria**

- CLAUDE.md documents purpose, stack, architecture, conventions and the workflow
- `.claude/` holds 10 agents, 6 skills, 9 commands, 7 hooks and 3 policies
- Every guardrail hook is verified to block its case and allow normal work
- `docs/` holds the AI-workflow and GitHub-workflow diagrams and the ADR set

### Apply branch protection to main and develop

Local hooks only bind agents working in this checkout; the server must enforce the same rules for everyone.

**Acceptance criteria**

- main and develop require a PR and block force-push and deletion
- Required status checks are configured on both
- One approving review is required; stale approvals are dismissed on new commits
- Conversation resolution is required before merge
- GITHUB_TOKEN default permissions are read-only

### Create the GitHub Project board and seed the backlog

Tickets exist as issues but there is no board to see flow, WIP or blockage.

**Acceptance criteria**

- A Project exists with Status, Priority, Effort, Epic and Agent-Owner fields
- Status values mirror the stage machine in docs/ai-workflow.md
- Every open issue is on the board
- The bootstrap is a committed script, so it is reproducible rather than remembered

---

## E1 — Backend foundations & job engine

> An async job pipeline that can run any conversion engine safely.

8 ticket(s) · ≈17.5 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Spring Boot skeleton with health, OpenAPI and error handling | `feature` | `api` | `p1-high` | `m` |
| Conversion job model, state machine and persistence | `feature` | `jobs` | `p1-high` | `l` |
| Async execution on virtual threads with per-job bounds | `feature` | `jobs` | `p1-high` | `m` |
| ConversionEngine port and engine registry | `feature` | `conversion-docx2pdf` | `p1-high` | `m` |
| FileStore port with local adapter and confined job directories | `feature` | `storage` | `p1-high` | `m` |
| Upload, status and download endpoints | `feature` | `api` | `p1-high` | `m` |
| Capabilities endpoint so the client holds no business rules | `feature` | `api` | `p2-medium` | `s` |
| Server-Sent Events for live job progress | `feature` | `api` | `p2-medium` | `m` |

### Spring Boot skeleton with health, OpenAPI and error handling

There is no application to hang features on.

**Acceptance criteria**

- `./mvnw verify` builds and passes on a clean checkout
- GET /actuator/health/readiness reports UP
- OpenAPI 3.1 is served at /v3/api-docs and covers every endpoint
- Errors are RFC 9457 problem+json with no stack trace in the body
- Spotless and Checkstyle run in the build and fail on violation

### Conversion job model, state machine and persistence

Conversions are slow enough that they cannot block an HTTP request, so job state must outlive the request and survive a restart.

**Acceptance criteria**

- A job moves only PENDING to RUNNING to SUCCEEDED, FAILED or REJECTED, then EXPIRED
- Transitions happen in exactly one class and an illegal transition throws
- Flyway creates conversion_jobs and retention_events
- A job created before a restart is still readable after it
- No document content, filename or text is stored in any column

### Async execution on virtual threads with per-job bounds

Unbounded conversion work will exhaust CPU, memory and disk and take the whole service down.

**Acceptance criteria**

- Submitting a job returns 202 immediately with a job id
- Each job runs on a virtual thread in its own working directory
- A job exceeding the wall-clock timeout is terminated and marked FAILED with a timeout code
- Concurrent jobs are capped by configuration; excess jobs queue rather than run
- The working directory is deleted on success and on failure

### ConversionEngine port and engine registry

Without a port, engine code leaks into the web and job layers and cannot be swapped or tested in isolation.

**Acceptance criteria**

- ConversionEngine, ConversionRequest and ConversionResult live in conversion/api and depend on nothing else in the project
- A registry resolves an engine from source and target format
- An unsupported pair returns a typed failure, not an exception to the client
- Only conversion/registry references a concrete engine package
- An ArchUnit test enforces the dependency direction

### FileStore port with local adapter and confined job directories

Files written from untrusted archive entry names can escape their directory.

**Acceptance criteria**

- FileStore exposes put, get, delete and a job-scoped directory
- Every resolved path is canonicalised and asserted to start with the job directory
- A path traversal attempt is rejected and logged with the job id only
- Deleting a job removes every file it owns

### Upload, status and download endpoints

There is no way to submit a conversion or collect the result.

**Acceptance criteria**

- POST /api/v1/jobs accepts multipart and returns 202 with the job id and a status URL
- GET /api/v1/jobs/{id} returns status, progress and any error code
- GET /api/v1/jobs/{id}/result streams the output with the correct content type and filename
- A result requested for an unfinished job returns 409
- A result requested after expiry returns 410

### Capabilities endpoint so the client holds no business rules

Limits duplicated in TypeScript drift from the backend and are not enforceable anyway.

**Acceptance criteria**

- GET /api/v1/capabilities returns supported format pairs, max upload size, retention TTL and whether OCR is available
- Values come from configuration, not constants
- The frontend reads limits only from this endpoint
- A test fails if a limit is hardcoded in the frontend

### Server-Sent Events for live job progress

Polling for a job that may take minutes is wasteful and feels unresponsive.

**Acceptance criteria**

- GET /api/v1/jobs/{id}/events streams status changes as SSE
- The stream closes when the job reaches a terminal state
- A client that reconnects receives the current state immediately
- Polling still works for clients that cannot hold the connection

---

## E2 — DOCX to PDF conversion

> Faithful Word-to-PDF rendering, sandboxed and bounded.

3 ticket(s) · ≈6.0 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| LibreOffice adapter for DOCX to PDF | `feature` | `conversion-docx2pdf` | `p1-high` | `l` |
| Non-Latin scripts and embedded fonts render as boxes | `bug` | `conversion-docx2pdf` | `p2-medium` | `s` |
| PDF/A output option for archival | `feature` | `conversion-docx2pdf` | `p3-low` | `s` |

### LibreOffice adapter for DOCX to PDF

No engine exists for the simpler and most-requested direction.

**Acceptance criteria**

- A DOCX converts to a PDF with the same page count for the benchmark corpus
- soffice runs out of process with a throwaway user profile per job
- Macros and network access are disabled
- A hung soffice is killed at the timeout and the job fails cleanly
- The profile directory is removed on success and on failure
- No soffice invocation exists outside this adapter package

### Non-Latin scripts and embedded fonts render as boxes

A document using CJK, Arabic or Cyrillic text converts to a PDF of empty boxes because the container has no matching fonts.

**Acceptance criteria**

- A CJK fixture converts with correct glyphs
- An Arabic fixture converts with correct shaping and direction
- Required font packages are installed in the backend image
- A regression test asserts glyph presence, not just page count

### PDF/A output option for archival

Users archiving documents need a standards-compliant PDF, not just any PDF.

**Acceptance criteria**

- A job option requests PDF/A-2b
- The output validates as PDF/A-2b
- The default remains plain PDF
- The option is advertised in /api/v1/capabilities

---

## E3 — PDF to editable DOCX conversion

> Flowing, re-editable Word output — the product differentiator.

8 ticket(s) · ≈26.5 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Spike: glyph extraction and baseline clustering accuracy | `spike` | `conversion-pdf2docx` | `p1-high` | `m` |
| Paragraph and heading reconstruction | `feature` | `conversion-pdf2docx` | `p1-high` | `l` |
| Table detection from ruling strokes | `feature` | `conversion-pdf2docx` | `p1-high` | `l` |
| Multi-column detection and reading order | `feature` | `conversion-pdf2docx` | `p2-medium` | `l` |
| Borderless table inference from whitespace alignment | `feature` | `conversion-pdf2docx` | `p2-medium` | `l` |
| OCR fallback for scanned PDFs | `feature` | `conversion-pdf2docx` | `p2-medium` | `m` |
| Images, inline graphics and placement | `feature` | `conversion-pdf2docx` | `p2-medium` | `m` |
| Output uses absolutely-positioned text boxes instead of flowing text | `bug` | `conversion-pdf2docx` | `p1-high` | `s` |

### Spike: glyph extraction and baseline clustering accuracy

Every later stage depends on grouping glyphs into lines correctly, and we do not yet know the achievable accuracy.

**Acceptance criteria**

- PDFBox extracts glyph runs with x, y, font, size, weight and colour
- Lines are formed by baseline clustering with a documented tolerance
- Word boundaries come from the median inter-glyph advance, not a fixed constant
- Measured line-grouping accuracy is reported for each corpus class
- Findings are written as an ADR or a plan comment

### Paragraph and heading reconstruction

Text extracted line by line is not editable prose; Word needs real paragraphs and styles.

**Acceptance criteria**

- Lines group into paragraphs using indent, leading and alignment
- Heading levels are assigned relative to the document modal body size, never absolute points
- Bullet and numbered lists are detected and emitted as Word lists
- Output contains real paragraphs, not text boxes
- plain-prose scores at least 0.95 on the benchmark

### Table detection from ruling strokes

Tables flattened into paragraphs destroy the document's meaning and are the most common complaint about PDF converters.

**Acceptance criteria**

- Ruled tables are detected from vector strokes
- Cells, merges and spans map to a Word table
- Nested content inside a cell is preserved
- report-with-tables scores at least 0.85
- Detection confidence is recorded on the job

### Multi-column detection and reading order

A two-column CV converts into interleaved nonsense because blocks are emitted in raw order.

**Acceptance criteria**

- Vertical whitespace gutters spanning most of the page height are detected
- Blocks are ordered column-major
- A single-column document is unaffected
- two-column-cv scores at least 0.80
- Kendall tau reading-order accuracy is reported separately

### Borderless table inference from whitespace alignment

Many real documents use tables with no ruling lines, which stroke detection cannot see.

**Acceptance criteria**

- Aligned whitespace gutters repeating across at least three consecutive lines are treated as a table candidate
- Candidates below the confidence threshold are emitted as paragraphs, not as a wrong table
- A low-confidence inference surfaces as a job warning to the user
- borderless-table scores at least 0.70

### OCR fallback for scanned PDFs

A scanned PDF has no extractable text, so reconstruction currently returns an empty document.

**Acceptance criteria**

- A page with images and no extractable text triggers OCR when the job opts in
- Tesseract language packs are configurable
- The output marks OCR-derived text so the user knows it is lower confidence
- OCR is never run without the opt-in
- scanned-invoice scores at least 0.60

### Images, inline graphics and placement

Images are dropped entirely, so converted documents lose logos, charts and signatures.

**Acceptance criteria**

- Embedded raster images are extracted and placed in the correct paragraph position
- Image resolution and aspect ratio are preserved
- Vector graphics that are not table rulings are rasterised at a configurable DPI
- An image-only page produces a document containing that image

### Output uses absolutely-positioned text boxes instead of flowing text

A converted document opens in Word but every block is a floating text box, so the user cannot edit or reflow it. Per ADR-0005 this is a defect, not a partial success.

**Acceptance criteria**

- No XWPF text box appears in any benchmark output
- Editing a paragraph reflows the following content
- A regression test asserts the absence of text-box elements in the output XML

---

## E4 — Angular frontend

> A usable, accessible SPA for upload, progress and download.

6 ticket(s) · ≈7.5 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Angular workspace with generated API client | `feature` | `web-ui` | `p1-high` | `m` |
| Upload view with drag-and-drop and client pre-validation | `feature` | `web-ui` | `p1-high` | `m` |
| Job progress view with live status | `feature` | `web-ui` | `p1-high` | `m` |
| Session job history | `feature` | `web-ui` | `p2-medium` | `s` |
| Accessibility pass to WCAG 2.2 AA | `feature` | `web-ui` | `p2-medium` | `s` |
| Conversion options panel | `feature` | `web-ui` | `p3-low` | `s` |

### Angular workspace with generated API client

There is no frontend, and hand-written DTOs would drift from the backend contract.

**Acceptance criteria**

- An Angular 19+ standalone workspace builds with TypeScript strict
- `npm run api:generate` produces the client from the backend OpenAPI spec
- CI fails if the generated client is out of date with the spec
- ESLint and Prettier run in CI and fail on violation
- No file under core/api is hand-edited

### Upload view with drag-and-drop and client pre-validation

Users need to submit a document without reading documentation.

**Acceptance criteria**

- A file can be chosen by click or dropped onto the drop zone
- The target format is offered based on the detected source format
- Size and type limits come from /api/v1/capabilities, never hardcoded
- An oversized or wrong-type file is refused before upload with a clear reason
- The drop zone is reachable and operable by keyboard alone

### Job progress view with live status

A conversion can take minutes and the user has no idea whether it is working.

**Acceptance criteria**

- Progress subscribes to the SSE stream and falls back to polling
- Each status change is announced in an aria-live region
- A failed job shows the error reason in plain language, never a stack trace
- Refreshing the browser mid-job restores the correct state
- A completed job offers the download

### Session job history

A user converting several documents loses track of earlier results.

**Acceptance criteria**

- Jobs from the current browser session are listed with status and timestamp
- An expired job is shown as expired rather than offering a broken download
- History clears when the browser session ends
- No document content is stored in browser storage

### Accessibility pass to WCAG 2.2 AA

Accessibility asserted but never tested is accessibility absent.

**Acceptance criteria**

- The full upload to download path is operable by keyboard alone
- All interactive elements have visible focus states
- Contrast meets AA in both light and dark themes
- An automated axe scan reports zero violations on every route
- Screen-reader announcement of job status is verified manually and recorded

### Conversion options panel

OCR and PDF/A exist in the backend but cannot be reached from the UI.

**Acceptance criteria**

- OCR opt-in is offered only when the source is a PDF with no extractable text
- PDF/A is offered only for DOCX to PDF
- Options come from /api/v1/capabilities
- Each option explains its cost in plain language, for example that OCR is slower

---

## E5 — Security, privacy & retention

> Hostile uploads are contained and user documents genuinely disappear.

9 ticket(s) · ≈12.0 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Disable XXE and entity expansion in every XML parser | `security` | `security` | `p0-critical` | `m` |
| Zip-bomb and archive limits for OOXML containers | `security` | `security` | `p0-critical` | `m` |
| Detect file type by magic bytes, never by extension | `security` | `security` | `p1-high` | `s` |
| Harden the LibreOffice subprocess | `security` | `security` | `p1-high` | `m` |
| Retention purge with an auditable trail | `security` | `security` | `p1-high` | `m` |
| Keep document content out of logs, metrics and traces | `security` | `security` | `p1-high` | `s` |
| Rate limiting and upload quotas | `security` | `security` | `p2-medium` | `s` |
| Disable remote resource resolution in all parsers | `security` | `security` | `p2-medium` | `s` |
| Optional antivirus scan on upload | `security` | `security` | `p3-low` | `m` |

### Disable XXE and entity expansion in every XML parser

OOXML and PDF XMP are XML. A malicious document can read server files or exhaust memory through external entities. Threat T1.

**Acceptance criteria**

- A single shared, secured parser factory exists in common/ and is the only way parsers are created
- DTDs and external entities are disabled; secure processing is enabled
- An XXE payload fixture fails to read a local file and the job is REJECTED
- A billion-laughs fixture fails without exhausting memory
- A test fails the build if any parser is constructed outside the shared factory

### Zip-bomb and archive limits for OOXML containers

A DOCX is a zip archive. A small upload can expand to many gigabytes and take the host down. Threat T2.

**Acceptance criteria**

- Compression ratio and absolute uncompressed size are both capped and enforced while streaming, not after
- Entry count is capped
- A crafted high-ratio fixture is REJECTED without exhausting disk or memory
- Limits are configurable and reported in /api/v1/capabilities

### Detect file type by magic bytes, never by extension

Trusting the filename or the client content type lets a hostile file reach the wrong parser. Threat T5.

**Acceptance criteria**

- Format is decided from the leading bytes of the stream
- A DOCX renamed to .pdf is routed by its real type or rejected, never mis-parsed
- Client-supplied content type is ignored for routing
- An unrecognised type is REJECTED with a clear reason

### Harden the LibreOffice subprocess

LibreOffice has a history of document-triggered RCE and is the largest attack surface in the image. Threat T4.

**Acceptance criteria**

- soffice runs as a non-root user with a unique throwaway profile per job
- Macro execution and network access are disabled
- CPU time, memory and wall clock are bounded; a breach kills the process group
- No orphan soffice process survives a job, verified by a test
- The profile directory is removed in a finally block

### Retention purge with an auditable trail

The product promises documents are deleted after a TTL. A promise with no record of its execution is not auditable. Threat T8.

**Acceptance criteria**

- A scheduled purge deletes inputs and outputs past the TTL
- Each deletion appends a row to retention_events
- A test advancing the clock proves the files are gone from disk
- An expired job returns 410 rather than a broken download
- The purge is idempotent and survives being run twice

### Keep document content out of logs, metrics and traces

A filename or an excerpt in a log line turns an operational tool into a data-protection incident. Threat T7.

**Acceptance criteria**

- Logs carry the job id and byte counts only
- No filename, document text or metric label derived from user content is emitted
- Exception messages crossing the boundary are sanitised
- A test asserts that a fixture's distinctive string never appears in captured log output

### Rate limiting and upload quotas

An anonymous endpoint that runs expensive conversions is free denial of service. Threat T6.

**Acceptance criteria**

- Per-IP request and byte quotas are enforced over a sliding window
- Exceeding a quota returns 429 with Retry-After
- Limits are shared across instances, not per process
- Limits are configurable per environment

### Disable remote resource resolution in all parsers

A document referencing a remote resource can make the server fetch internal URLs. Threat T9.

**Acceptance criteria**

- PDF and OOXML parsers never fetch external resources
- A fixture referencing a remote entity converts without any outbound request
- An attempted fetch is logged as a security event with the job id

### Optional antivirus scan on upload

The service can relay malware between users even though it never executes the files.

**Acceptance criteria**

- An optional ClamAV scan runs before conversion when configured
- A positive detection REJECTS the job and deletes the upload immediately
- The scanner being unavailable fails closed, not open
- Scanning is off by default and advertised in capabilities

---

## E6 — Observability

> We can tell what the system is doing without reading user documents.

2 ticket(s) · ≈1.0 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Structured JSON logs with correlation ids | `feature` | `observability` | `p2-medium` | `s` |
| Conversion metrics and health indicators | `feature` | `observability` | `p2-medium` | `s` |

### Structured JSON logs with correlation ids

Plain-text logs cannot be searched across a job's lifetime.

**Acceptance criteria**

- Logs are JSON with a correlation id propagated from the request through the job
- The correlation id is returned in a response header
- Log level is configurable per package without a rebuild
- No user content appears in any field

### Conversion metrics and health indicators

We cannot tell whether conversions are getting slower or failing more often.

**Acceptance criteria**

- Job duration, outcome and queue depth are exposed as Micrometer metrics, tagged by format pair only
- Failure counts are broken down by error code, never by message
- A health indicator reports whether soffice is reachable
- A Prometheus endpoint is exposed and documented
- No metric label derives from user content

---

## E7 — CI/CD & GHCR releases

> Every change is gated; every release is scanned, signed and reproducible.

5 ticket(s) · ≈8.5 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| CI pipeline for backend and frontend | `chore` | `ci-cd` | `p1-high` | `m` |
| Security scanning gates in CI | `security` | `ci-cd` | `p1-high` | `m` |
| CD pipeline publishing develop images to GHCR | `chore` | `ci-cd` | `p1-high` | `m` |
| Production release pipeline with signing | `chore` | `ci-cd` | `p2-medium` | `m` |
| Local docker-compose stack for development and testing | `chore` | `ci-cd` | `p2-medium` | `s` |

### CI pipeline for backend and frontend

Nothing stops a broken or unformatted change from reaching develop.

**Acceptance criteria**

- Backend: compile, unit, Testcontainers integration, coverage floor, Spotless, Checkstyle
- Frontend: npm ci, ESLint, Prettier check, unit tests, production build
- The generated API client is verified against the spec
- All checks are required for merge into develop
- The pipeline runs in under 15 minutes on a cache hit

### Security scanning gates in CI

A vulnerable dependency reaching production is the cheapest avoidable incident. Threat T10.

**Acceptance criteria**

- OWASP dependency-check runs for Maven and npm
- Trivy scans the filesystem
- CodeQL analyses Java and TypeScript
- High or critical findings fail the build unless an accepted risk is recorded with a reason
- Results upload as SARIF to the security tab

### CD pipeline publishing develop images to GHCR

The tester must verify a real image, not a local build.

**Acceptance criteria**

- A push to develop builds both images and tags :develop and :develop-<sha>
- Trivy scans each image before any push; a failed scan pushes nothing and leaves the previous tag intact
- An SBOM is generated and attached
- Images are pinned to base digests, run as non-root and declare a HEALTHCHECK
- Build cache makes a no-change rebuild under 5 minutes

### Production release pipeline with signing

A production image nobody can verify the provenance of is not a release.

**Acceptance criteria**

- A v*.*.* tag on main builds multi-arch images and tags :X.Y.Z, :X.Y and :latest
- A high or critical image finding fails the release outright
- Images are signed with cosign keyless and the SBOM is attached as an attestation
- cosign verify succeeds against the repository identity
- A GitHub Release is created with notes and the fidelity table
- latest never moves to an image built from develop

### Local docker-compose stack for development and testing

Contributors and the tester need the same stack, reproducibly.

**Acceptance criteria**

- docker compose up starts postgres, backend and frontend
- A separate compose file pulls published :develop images for testing
- Readiness is observable so tests do not start against a warming app
- No secret is baked into any compose file

---

## E8 — Quality & fidelity benchmark

> Conversion quality is a number, tracked over time.

3 ticket(s) · ≈4.5 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Fidelity benchmark corpus and scoring harness | `feature` | `conversion-pdf2docx` | `p1-high` | `m` |
| Fail the build on a fidelity regression | `chore` | `conversion-pdf2docx` | `p2-medium` | `s` |
| Playwright end-to-end suite | `feature` | `web-ui` | `p2-medium` | `m` |

### Fidelity benchmark corpus and scoring harness

Without a measured score, conversion quality is an opinion and regressions are invisible.

**Acceptance criteria**

- Six document classes exist with reference expectations
- Score blends text accuracy, structural recall and reading-order accuracy, each reported separately
- The harness runs in CI and writes report.json
- Fixtures are synthetic or public-domain, never a real person's document
- docs/fidelity.md publishes the per-class table

### Fail the build on a fidelity regression

A score nobody enforces is a score nobody reads.

**Acceptance criteria**

- A class scoring below target fails CI
- A negative delta against develop is reported in the PR as a comment
- An accepted regression requires a written note from ticket-manager on the issue
- The report is attached as a build artifact

### Playwright end-to-end suite

Unit tests passing while the app is broken is the normal failure mode of a two-stack system.

**Acceptance criteria**

- The upload to download path is covered end to end against the compose stack
- Negative paths are covered: oversized, wrong type, corrupt, empty, password-protected
- Tests run with --trace off by default
- The suite runs against published :develop images in CI
- A failure captures a screenshot and the trace

---

## E9 — AI workflow tracker & guardrails

> Agent cost is visible and bounded; policy is enforced by code.

3 ticket(s) · ≈0.0 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| AI usage ledger and consumption report ✅ | `feature` | `ai-workflow` | `p2-medium` | `m` |
| Token budget guardrail per ticket ✅ | `feature` | `ai-workflow` | `p2-medium` | `s` |
| Flag model-policy drift in the workflow report ✅ | `feature` | `ai-workflow` | `p3-low` | `s` |

### AI usage ledger and consumption report  ✅ *delivered in the scaffold commit*

Agent cost is invisible, so nobody can tell which part of the workflow is expensive.

**Acceptance criteria**

- Hooks append one ledger row per agent run with model, tokens, tools and ticket
- usage-report.py aggregates by agent, model and ticket and emits Markdown, CSV and JSON
- Cost is labelled an estimate and cites the price table as_of date
- Re-firing a hook on the same transcript adds no duplicate row
- An empty ledger reports that fact rather than inventing figures

### Token budget guardrail per ticket  ✅ *delivered in the scaffold commit*

An agent loop can burn a large budget before a human notices.

**Acceptance criteria**

- A warning is injected at 75% of the per-ticket ceiling
- New subagent spawns are blocked at 100%
- Work already running is never killed
- The ceiling lives in configuration and cannot be raised by an agent

### Flag model-policy drift in the workflow report  ✅ *delivered in the scaffold commit*

An agent silently running on the wrong model distorts both cost and quality.

**Acceptance criteria**

- The report compares each agent's observed model against agent_model_policy
- A mismatch is listed in a dedicated section with the assigned and observed models
- The report states that drift is a configuration problem, not a usage anomaly

---

## E10 — Extended formats (stretch)

> Batch conversion and formats beyond DOCX/PDF.

2 ticket(s) · ≈4.0 days outstanding

| Ticket | Type | Area | Priority | Effort |
|---|---|---|---|---|
| Batch conversion of multiple files | `feature` | `api` | `p3-low` | `m` |
| Additional source formats: ODT, RTF, XLSX, PPTX | `feature` | `conversion-docx2pdf` | `p3-low` | `m` |

### Batch conversion of multiple files

Users converting many documents must repeat the whole flow for each one.

**Acceptance criteria**

- Several files can be submitted as one batch and tracked under one id
- Per-file status is visible and a failure does not abort the batch
- Results download individually or as a zip
- Batch size is capped and advertised in capabilities

### Additional source formats: ODT, RTF, XLSX, PPTX

Users have documents that are neither DOCX nor PDF.

**Acceptance criteria**

- Each new format is a registered engine behind the existing port
- Supported pairs are advertised in capabilities
- Each format has at least one benchmark fixture
- No change is needed in the web or job layers to add one

---

## How a ticket moves

`/intake` → `/refine` → `/plan` → `/implement` → `/review` → `/test` → `/release`

See [`docs/ai-workflow.md`](ai-workflow.md) for the stage machine and who acts at each step,
and [`docs/github-workflow.md`](github-workflow.md) for branches, CI gates and releases.
