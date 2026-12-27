# 0005. Hybrid conversion engines, and what "editable" means

- **Status:** Accepted
- **Date:** 2026-12-27
- **Deciders:** human, lead-developer, conversion-engineer
- **Related:** [0002](0002-technology-stack.md)

## Context

The two directions of this product are **not** symmetric, and the entire risk of the project sits
on that asymmetry.

`DOCX → PDF` is **rendering**: a layout engine applies a known document model to a page. It is a
solved problem.

`PDF → DOCX` is **reconstruction**: a PDF contains positioned glyphs and vector strokes. It has
no paragraphs, no headings, no tables, no reading order. Every semantic structure must be
inferred. A naive `PDFTextStripper` dump produces something that technically opens in Word and is
useless to the user.

This is also where the product can quietly fail: a converter that emits absolutely-positioned
text boxes passes every "it converted" test and satisfies no user.

## Decision

### Engines

| Direction | Engine | Why |
|---|---|---|
| DOCX → PDF | **LibreOffice headless**, out of process | the only free engine with genuinely high fidelity; a pure-Java renderer would be years of work for a worse result |
| PDF → DOCX | **PDFBox 3** extraction → custom layout analysis → **POI XWPF** assembly | no off-the-shelf library does this acceptably; the analysis is the product |
| Scanned PDF | **Tesseract** via tess4j, opt-in per job | no extractable text means no reconstruction without OCR |

### "Editable" is a contract

A PDF→DOCX result is acceptable only if it contains **flowing paragraphs, detected headings and
real Word tables**. Absolutely-positioned text boxes are a **defect**, not a partial success, and
must be rejected in review.

### Fidelity is measured, never eyeballed

A benchmark corpus with per-class targets (see the `conversion-fidelity-benchmark` skill) is part
of the definition of done for any engine change. Scores are published in `docs/fidelity.md`.
Low-confidence structure surfaces to the user as a job warning rather than being silently emitted.

## Consequences

### What this makes easier
- Best achievable DOCX→PDF fidelity for zero licence cost.
- Full control over the reconstruction heuristics, which is where the product differentiates.
- Regressions are caught by a number, not by someone's impression.

### What this makes harder
- **LibreOffice in the image**: hundreds of megabytes, a non-trivial attack surface (threat T4),
  and an out-of-process lifecycle to manage — profile isolation, timeouts, zombie cleanup.
- **The layout analysis is genuinely hard**, and the borderless-table and multi-column cases will
  never reach 100%. The targets are deliberately below 100% for that reason.
- **OCR is slow and lossy.** Opt-in, clearly labelled, with the confidence surfaced.
- Maintaining a fidelity corpus is ongoing work, and fixtures must be synthetic or public-domain —
  never a real person's document.

### What we now must maintain
The benchmark corpus, the published score table, and the LibreOffice version in the image.

### What would make us revisit this
If a commercial engine's licence cost becomes justifiable, or if an open reconstruction library
matures to beat our scores, the `ConversionEngine` port means swapping one adapter rather than
rewriting the application.

## Alternatives considered

### Pure Java, no LibreOffice (docx4j's PDF export)
- How it would work: smaller image, no subprocess, no T4 threat.
- Why rejected: visibly worse DOCX→PDF fidelity on real-world documents — complex tables,
  floating images and non-Latin fonts degrade badly. Fidelity is the product.

### A commercial SDK (e.g. Aspose)
- How it would work: markedly better PDF→DOCX out of the box, immediately.
- Why rejected: per-deployment licence cost, and it would make the hard part a black box we could
  neither tune nor explain when a customer asks why a document converted badly.

### Text-box output for PDF→DOCX
- How it would work: trivially faithful visually, trivially easy to implement.
- Why rejected: it is not editable in any sense a user cares about. Explicitly declared a defect
  above so that nobody can ship it as "done" under schedule pressure.
