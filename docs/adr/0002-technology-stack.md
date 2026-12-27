# 0002. Java 21 and Spring Boot for the backend

- **Status:** Accepted
- **Date:** 2026-12-27
- **Deciders:** human, lead-developer, fullstack-devops-engineer
- **Related:** [0003](0003-angular-spa-frontend.md), [0005](0005-conversion-engine-strategy.md)

## Context

DocuForge converts documents. The work is CPU-bound, I/O-heavy, and depends on mature document
libraries. The human stated a preference for Java and Spring Boot. The constraint worth testing
is whether that preference is also a good technical fit.

It is, for one specific reason: **the document-processing library ecosystem for this problem is
strongest on the JVM.** Apache PDFBox, Apache POI and docx4j are all mature, actively maintained
and permissively licensed. The main alternative ecosystem (Python: `python-docx`, `pdfplumber`)
is viable but its DOCX *writing* support is noticeably weaker, and writing is the hard half here.

## Decision

- **Java 21** (LTS). Records for value types, sealed interfaces for closed results, pattern
  matching for the layout analysis, and virtual threads for job concurrency without a thread-pool
  tuning exercise.
- **Spring Boot 3.5.x**, Spring MVC (not WebFlux). The work is blocking and CPU-bound; reactive
  would add concurrency complexity with no benefit, and the document libraries are all blocking.
- **Maven**, wrapper committed.

## Consequences

### What this makes easier
- Direct access to PDFBox and POI — no FFI, no subprocess marshalling for the parsing work.
- Virtual threads make "one thread per job" correct and simple.
- Testcontainers, Flyway, Actuator and Micrometer are first-class.

### What this makes harder
- **Container size.** A JRE plus LibreOffice plus Tesseract is a large image — expect well over
  1 GB. This is the real cost of the decision and it affects pull times and cold starts.
- JVM startup and heap mean a higher idle memory floor than a Go or Rust service.
- OCR and conversion work can still block platform resources if a job is not bounded; timeouts
  and quotas are mandatory, not optional.

### What we now must maintain
Dependency currency on a large transitive tree (hence the OWASP dependency-check gate), and the
LibreOffice version in the image.

### What would make us revisit this
If image size or cold start becomes the binding constraint, the DOCX→PDF path could be split
into its own small service and the main app slimmed down. That is a deployment change, not a
language change, so this ADR would survive it.

## Alternatives considered

### Python + FastAPI
- How it would work: `pdfplumber` for extraction, `python-docx` for writing, Celery for jobs.
- Why rejected: `python-docx` is weaker for constructing complex documents (tables, styles,
  numbering) than POI, and that is precisely the hard half of PDF→DOCX. The human also stated a
  Java preference, and there was no technical reason to override it.

### Node.js + NestJS
- How it would work: `pdf.js` for extraction, `docx` npm package for writing.
- Why rejected: the strongest option for sharing types with the Angular frontend, but the
  document libraries are markedly less mature, and CPU-bound parsing on a single-threaded
  runtime needs worker-thread plumbing to avoid blocking the event loop.

### Go
- How it would work: smallest image, best concurrency story.
- Why rejected: no mature DOCX-writing library. We would be building the hardest part from
  scratch — the opposite of what this project needs.
