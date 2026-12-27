---
name: conversion-fidelity-benchmark
description: Measure and report document conversion fidelity against the reference corpus. Use for any change to a conversion engine, layout reconstruction, OCR, or when a fidelity score must be published or a regression investigated.
---

# Conversion fidelity benchmark

Fidelity is **measured**, never eyeballed. "Looks right" is not a result.

## Corpus

`backend/src/test/resources/fidelity/<class>/` — each class holds `input.pdf` (or `.docx`) and
`expected.json` describing the reference structure (paragraph count, heading levels, table
dimensions, reading order, and the reference plain text).

| Class | Stresses | Target |
|---|---|---|
| `plain-prose` | paragraphs, headings | ≥ 95% |
| `business-letter` | mixed alignment, signature blocks | ≥ 90% |
| `report-with-tables` | ruled tables | ≥ 85% |
| `two-column-cv` | column detection and ordering | ≥ 80% |
| `borderless-table` | whitespace-inferred tables | ≥ 70% |
| `scanned-invoice` | OCR path | ≥ 60% |

Fixtures must be **synthetic or public-domain**. Never commit a real person's document.

## Score

```
score = 0.40 × textAccuracy          # 1 − normalised Levenshtein on whitespace-collapsed text
      + 0.35 × structuralRecall      # F1 over (paragraphs, headings-by-level, tables, cells)
      + 0.25 × readingOrderAccuracy  # Kendall tau of block order vs reference
```

Each sub-metric is reported separately — a single blended number hides which stage regressed.

## Running

```bash
cd backend && ./mvnw -Dtest=FidelityBenchmarkIT verify
cat target/fidelity/report.json
```

## Reporting

Publish the full table in `docs/fidelity.md` and paste it into the PR body:

```markdown
| Class | Text | Structure | Order | Score | Target | Δ vs develop |
|---|---|---|---|---|---|---|
| plain-prose | 0.98 | 0.96 | 1.00 | 0.976 | 0.95 | +0.004 |
```

## Rules

1. **Report regressions.** Silently lowering a class score is the most damaging thing that can
   happen in this codebase. A negative Δ must be stated in the PR title, not buried.
2. A score below target on a class the change touches is a **merge blocker** unless
   `ticket-manager` accepts it in writing on the issue.
3. Never quote a number you did not compute from a run you executed. Attach `report.json`.
4. A new heuristic must be accompanied by the class it was meant to improve and the measured
   before/after for **every** class — local gains often cost elsewhere.
5. Low-confidence structure (e.g. a borderless table below threshold) must surface to the user
   as a job warning, not be silently emitted as plain paragraphs.
