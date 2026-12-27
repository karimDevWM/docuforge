# 0006. PostgreSQL for job state — and why a database at all

- **Status:** Accepted
- **Date:** 2026-12-27
- **Deciders:** human, lead-developer
- **Related:** [0002](0002-technology-stack.md), [0005](0005-conversion-engine-strategy.md)

## Context

A document converter is, at first glance, **stateless**: bytes in, bytes out. Adding a database
is a reflex worth resisting — it brings a migration tool, a container, a backup story, a schema
to evolve and a new failure mode.

So the question is not "which database" but "what state genuinely outlives a request".

Three things do:

1. **Async job state.** [0005](0005-conversion-engine-strategy.md) makes conversion slow enough
   (OCR can take minutes) that it cannot block an HTTP request. The client polls, so job status
   must survive the request — and an application restart mid-job must not leave the client
   polling a job that no longer exists anywhere.
2. **Retention audit.** The product promises uploaded documents are deleted after a TTL. A
   promise with no record of its execution is not auditable, and this is the kind of claim that
   is made to a regulator or a customer, not just to a user.
3. **Abuse control.** Per-IP rate limits and quotas need a shared counter across instances.

Note what is *not* on that list: the documents themselves. Those live on the filesystem/object
store and are referenced by the database, never stored in it.

## Decision

**PostgreSQL 16** with **Flyway** migrations, holding job rows and the retention ledger only.

Core shape:
- `conversion_jobs` — id, source/target format, status, timestamps, byte counts, error code,
  file references, expiry.
- `retention_events` — job id, action, timestamp. Append-only; this is the audit trail.

Rules:
- **No document content in the database.** Never a `bytea` of a user file.
- **No filenames or document text** in any column — they are user data subject to the same
  non-logging rule as elsewhere (CLAUDE.md §3).
- **No business logic in the database**: no triggers, no stored procedures.
- Migrations are **immutable once merged**; fix forward.

## Consequences

### What this makes easier
- Jobs survive restarts and are visible across instances; horizontal scaling is possible later.
- The retention promise becomes demonstrable, with tests that prove deletion happened.
- Rate limiting works correctly with more than one replica.

### What this makes harder
- A second container in every environment, including CI (mitigated by Testcontainers).
- A schema to evolve, and migration discipline to maintain.
- A new failure mode: the app must degrade sensibly when the database is unavailable, rather
  than accepting uploads it cannot track.

### What we now must maintain
The schema, the migration history, and the purge job with its tests.

### What would make us revisit this
If conversion becomes fast enough to be synchronous and the retention claim is dropped, the
database earns nothing and should be removed. That is unlikely given OCR.

## Alternatives considered

### No database — in-memory job map
- How it would work: a `ConcurrentHashMap` of job state, files on disk.
- Why rejected: jobs vanish on restart, leaving clients polling forever; no audit trail for the
  retention promise; breaks the moment there is more than one replica. It is the right answer for
  a prototype and the wrong one for something that makes a deletion promise.

### Redis
- How it would work: job state with native TTLs, which fits retention elegantly.
- Why rejected: TTL-based expiry is the opposite of an audit trail — the evidence expires with
  the data. Also weaker durability guarantees for the record of what was deleted and when.

### SQLite
- How it would work: no extra container, a file on disk.
- Why rejected: single-writer, and tied to one instance's filesystem. It would foreclose
  horizontal scaling for a saving of one container in development only.
