---
name: docker-ghcr-release
description: Build, scan, sign and publish the backend and frontend container images to GHCR. Use when implementing or debugging the CD pipeline, cutting a release, or verifying a published image.
---

# Container images and GHCR publishing

Two images, two channels.

| Channel | Trigger | Tags |
|---|---|---|
| **develop** | push to `develop` | `:develop`, `:develop-<short-sha>` |
| **production** | tag `v*.*.*` on `main` | `:X.Y.Z`, `:X.Y`, `:latest` |

```
ghcr.io/<owner>/docuforge-backend
ghcr.io/<owner>/docuforge-frontend
```

## Dockerfile requirements

**Backend** (`backend/Dockerfile`) — multi-stage:
1. `maven:3.9-eclipse-temurin-21` → dependency layer (`dependency:go-offline`), then `package`.
2. Runtime on `eclipse-temurin:21-jre-jammy` **plus LibreOffice and Tesseract**, which dominate
   image size — install with `--no-install-recommends` and purge apt lists in the same layer.
3. **Non-root user** (`USER 10001`), read-only root filesystem, a writable `tmpfs` for job dirs.
4. `HEALTHCHECK` against `/actuator/health/readiness`.

**Frontend** (`frontend/Dockerfile`) — multi-stage:
1. `node:22-alpine` → `npm ci && npm run build`.
2. Runtime `nginx:alpine` serving the bundle, with SPA fallback to `index.html`, gzip/brotli,
   security headers (CSP, `X-Content-Type-Options`, `Referrer-Policy`), and `/api` proxied to the
   backend service. Non-root.

Both: pin base images **by digest**, not by floating tag.

## Pipeline order — gates before push

```
build → unit+integration tests → build image → Trivy image scan (HIGH,CRITICAL)
     → generate SBOM (syft, SPDX) → push → cosign sign (keyless, OIDC) → attach SBOM
```

**Nothing is pushed before the scan passes.** For a production tag, a high or critical finding
fails the release outright; for `:develop` it fails the job but leaves the previous tag intact.

## Required workflow elements

```yaml
permissions:
  contents: read
  packages: write        # GHCR push
  id-token: write        # cosign keyless signing
  security-events: write # SARIF upload
```

- Log in with `docker/login-action` using `${{ secrets.GITHUB_TOKEN }}` — no PAT.
- `docker/metadata-action` generates tags; do not hand-assemble tag strings.
- Cache with `cache-from/to: type=gha`.
- Build `linux/amd64` and `linux/arm64` for production tags only (QEMU is slow — skip for develop).

## Verification after publish

```bash
docker buildx imagetools inspect ghcr.io/<owner>/docuforge-backend:X.Y.Z
cosign verify ghcr.io/<owner>/docuforge-backend:X.Y.Z \
  --certificate-identity-regexp "^https://github.com/$(gh repo view --json nameWithOwner -q .nameWithOwner)/" \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com
```

## Rules

1. `:latest` only ever moves to a tag built from `main`. Never from `develop`.
2. Never delete a published tag. A bad release is superseded by a new PATCH.
3. Never bake a secret, a `.env`, or a credential into an image layer. `.dockerignore` must
   exclude `.env*`, `.git`, `node_modules`, `target`.
4. Never weaken the Trivy severity filter to make a release pass.
