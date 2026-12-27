# 0003. Angular SPA calling a REST API

- **Status:** Accepted
- **Date:** 2026-12-27
- **Deciders:** human, lead-developer, fullstack-devops-engineer
- **Related:** [0002](0002-technology-stack.md), [0004](0004-two-container-images.md)

## Context

The initial proposal was a server-rendered Thymeleaf + HTMX frontend inside the Spring Boot jar:
one artifact, one image, no CORS, no second build chain.

The human chose an Angular SPA communicating with the backend over API calls. This ADR records
that decision and its real consequences, rather than pretending the trade-off does not exist.

The product has genuine client-side state — a file picker with drag-and-drop, client-side
pre-validation, a live progress view per job, and a session-scoped job history. That is the kind
of UI where a SPA earns its complexity.

## Decision

- **Angular 19+**, standalone components, signals for state, TypeScript `strict`.
- The backend exposes **REST under `/api/v1`**, documented by an **OpenAPI 3.1** spec generated
  by springdoc.
- The frontend's API client is **generated from that spec** into `frontend/src/app/core/api/`
  and is never hand-written. The spec is the contract; drift between the two is a build failure,
  not a runtime surprise.
- Job progress uses **Server-Sent Events** with a polling fallback. Not WebSockets: the traffic
  is one-directional server→client, and SSE survives proxies and needs no extra protocol.
- Errors use **RFC 9457 Problem Details**.

## Consequences

### What this makes easier
- A genuinely good upload and progress experience: drag-and-drop, per-file state, optimistic UI,
  no full-page reloads.
- The API becomes a real, documented product surface — usable by a CLI or another client later.
- Frontend and backend can be worked on, tested and deployed independently.

### What this makes harder
This is the honest cost, and it is not small:
- **Two build chains** in CI (Maven and npm) — a slower pipeline and twice the dependency-audit
  surface.
- **Two images** to build, scan, sign and version together (see [0004](0004-two-container-images.md)).
- **CORS** configuration per environment, which is a recurring source of environment-only bugs.
- **Contract drift risk** between spec and client — mitigated by generation, but the generation
  step must actually run in CI.
- Client-side security concerns we would not otherwise have: CSP, bundle integrity, and the
  temptation to duplicate validation rules in TypeScript.

### What we now must maintain
The OpenAPI spec as a first-class artifact, the generator step, the CORS allow-list, and a
second dependency tree.

### What would make us revisit this
If the UI stays as simple as "pick a file, watch a bar, download", the SPA is not paying for
itself and a server-rendered frontend would be reconsidered.

## Rules this decision creates

1. **No business rules in the frontend.** Allowed formats, size limits and timeouts come from
   `GET /api/v1/capabilities`. A limit hardcoded in TypeScript is a defect.
2. **No hand-written DTO interfaces.** Regenerate; never patch the generated client.
3. **Never `Access-Control-Allow-Origin: *` with credentials.**

## Alternatives considered

### Thymeleaf + HTMX (the original recommendation)
- How it would work: server-rendered pages, HTMX fragments for progress polling, one jar.
- Why rejected: the human chose a SPA. It remains the simpler option and is recorded here so the
  trade-off is visible if the complexity cost later proves not worth it.

### React or Vue SPA
- How it would work: equivalent architecture, different framework.
- Why rejected: no technical advantage for this app; Angular's opinionated structure, built-in
  DI, typed forms and first-class OpenAPI generators suit a codebase written largely by agents,
  where convention beats freedom.
