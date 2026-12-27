# 0004. Two container images, one version

- **Status:** Accepted
- **Date:** 2026-12-27
- **Deciders:** lead-developer, fullstack-devops-engineer
- **Related:** [0003](0003-angular-spa-frontend.md)

## Context

[0003](0003-angular-spa-frontend.md) gives us an Angular bundle and a Spring Boot API. They can
ship as one image (Spring serving the static bundle from `classpath:/static`) or as two (nginx
for the bundle, the JRE for the API).

The backend image is already large — JRE plus LibreOffice plus Tesseract. The frontend bundle is
a few megabytes of static files.

## Decision

**Two images**, versioned and released together under the same tag:

```
ghcr.io/karimdevwm/docuforge-backend     JRE + LibreOffice + Tesseract
ghcr.io/karimdevwm/docuforge-frontend    nginx + static bundle
```

A frontend-only change never rebuilds or re-pulls the ~1 GB backend image. nginx serves static
files, sets security headers and proxies `/api` — all things it does better than Spring.

Both images always carry the same version tag. There is no independent frontend version: a
release is a release of the product.

## Consequences

### What this makes easier
- Independent rebuilds; a CSS fix is a megabyte, not a gigabyte.
- Security headers (CSP, HSTS, `X-Content-Type-Options`) configured where they belong.
- The frontend can be scaled or CDN-fronted separately from the conversion workers.

### What this makes harder
- **Two scan, sign and SBOM pipelines.** Every release gate runs twice.
- **CORS in every non-trivial topology**, unless nginx proxies `/api` — which is why it does.
- A version-skew window exists if the two images are ever deployed out of step. Same-tag
  discipline and a startup compatibility check mitigate it; nothing eliminates it.
- Local development needs compose rather than a single `java -jar`.

### What we now must maintain
Two Dockerfiles, an nginx config, and the rule that both images move together.

### What would make us revisit this
If the frontend stays tiny and deployment topology stays trivial, folding the bundle into the
backend jar would remove a whole pipeline. Equally, if conversion needs to scale independently,
we would go the other way and split conversion workers out of the API image.

## Alternatives considered

### Single image, Spring serves the bundle
- How it would work: `npm run build` output copied into `src/main/resources/static`.
- Why rejected: couples every frontend change to a gigabyte-scale rebuild, and puts static-file
  serving and security headers in the wrong layer. Reconsider if the second pipeline proves to
  cost more than it saves.

### Frontend on a static host (Pages/CDN), backend only in a container
- How it would work: no frontend image at all.
- Why rejected: forces real CORS, splits the deployment story across two systems, and makes
  local development and air-gapped deployment harder. Still the right answer if the app is ever
  offered as a public SaaS with global users.
