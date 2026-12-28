# Architecture Decision Records

Why the code looks the way it does. ADRs are **immutable**: a reversal supersedes an ADR, it
never edits it away. The practice itself is [ADR-0001](0001-record-architecture-decisions.md).

| # | Decision | Status |
|---|---|---|
| [0001](0001-record-architecture-decisions.md) | Record architecture decisions | Accepted |
| [0002](0002-technology-stack.md) | Java 21 and Spring Boot for the backend | Accepted |
| [0003](0003-angular-spa-frontend.md) | Angular SPA calling a REST API | Accepted |
| [0004](0004-two-container-images.md) | Two container images, one version | Accepted |
| [0005](0005-conversion-engine-strategy.md) | Hybrid conversion engines, and what "editable" means | Accepted |
| [0006](0006-postgresql-for-job-state.md) | PostgreSQL for job state — and why a database at all | Accepted |
| [0007](0007-organization-owned-project-board.md) | Move the repository and board under an organization | Accepted |

Write a new one with the `adr-authoring` skill. Every ADR must state what the decision makes
**harder** and give at least one genuine alternative with a real reason for rejection.
