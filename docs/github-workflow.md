# The DocuForge GitHub workflow

Branches, pull requests, CI gates, container publishing and releases.

---

## 1. Branch model

```mermaid
gitGraph
    commit id: "init"
    branch develop
    checkout develop
    commit id: "scaffold"
    branch feature/12-docx-to-pdf
    checkout feature/12-docx-to-pdf
    commit id: "test: failing AC"
    commit id: "feat: libreoffice adapter"
    checkout develop
    merge feature/12-docx-to-pdf tag: "squash"
    commit id: "ghcr :develop" type: HIGHLIGHT
    branch fix/15-xxe-guard
    checkout fix/15-xxe-guard
    commit id: "test: XXE regression"
    commit id: "fix: secure factory"
    checkout develop
    merge fix/15-xxe-guard tag: "squash"
    checkout main
    merge develop tag: "v0.1.0"
    commit id: "ghcr :0.1.0 + :latest" type: HIGHLIGHT
```

| Branch | Protected | Who writes | Produces |
|---|---|---|---|
| `main` | yes | release PR only, **human merges** | `:X.Y.Z`, `:X.Y`, `:latest` |
| `develop` | yes | squash-merged PRs | `:develop`, `:develop-<sha>` |
| `feature/<issue>-<slug>` | no | `fullstack-devops-engineer` | — |
| `fix/<issue>-<slug>` | no | `fullstack-devops-engineer` | — |
| `chore/<slug>` | no | anyone | — |

**Agents may never push to `main`.** Enforced twice: `guard-git.sh` locally, branch protection
server-side. One of the two will be the one that saves you.

---

## 2. Pull request lifecycle

```mermaid
flowchart TD
    A["branch off develop"] --> B{"bug fix?"}
    B -->|yes| C["write failing<br/>regression test first"]
    B -->|no| D["implement to Gherkin AC"]
    C --> D
    D --> E["local gates<br/>mvnw verify · npm lint test build"]
    E -->|red| D
    E -->|green| F["push + open PR → develop"]
    F --> G["author comments inline<br/>on own non-obvious hunks"]
    G --> H["CI runs"]
    H -->|fail| D
    H -->|pass| I["lead-developer review"]
    I --> J{"touches upload · parse ·<br/>process · storage · deps?"}
    J -->|yes| K["security-auditor<br/>independent audit"]
    J -->|no| L
    K -->|"HIGH/CRITICAL<br/>reachable"| D
    K --> L{"verdict"}
    L -->|REQUEST CHANGES| M{"round &lt; 3?"}
    M -->|yes| D
    M -->|no| N(["⚠ escalate to human"])
    L -->|APPROVE| O["👤 human squash-merges"]
    O --> P["CD publishes :develop"]
    P --> Q["tester runs test cases<br/>against :develop image"]
    Q -->|REJECTED| R{"cycle &lt; 2?"}
    R -->|yes| D
    R -->|no| N
    Q -->|VERIFIED| S["stage:verified"]
    S --> T["author writes<br/>functional reasoning"]

    classDef stop fill:#fef2f2,stroke:#dc2626,color:#7f1d1d
    classDef human fill:#1f2937,stroke:#111827,color:#f9fafb
    classDef ok fill:#f0fdf4,stroke:#16a34a,color:#14532d
    class N stop
    class O human
    class S,T ok
```

---

## 3. CI — every pull request

```mermaid
flowchart LR
    subgraph BE["backend · Java 21"]
        B1["compile"] --> B2["unit tests"] --> B3["integration<br/>Testcontainers"] --> B4["coverage floor"]
        B4 --> B5["Spotless<br/>Checkstyle"]
    end
    subgraph FE["frontend · Angular"]
        F1["npm ci"] --> F2["ESLint<br/>Prettier"] --> F3["unit tests"] --> F4["prod build"]
    end
    subgraph SEC["security"]
        S1["OWASP<br/>dependency-check"]
        S2["Trivy<br/>filesystem"]
        S3["CodeQL<br/>java + ts"]
    end
    BE --> G{{"all required<br/>checks green"}}
    FE --> G
    SEC --> G
    G -->|yes| OK(["mergeable"])
    G -->|no| NO(["blocked"])

    classDef ok fill:#f0fdf4,stroke:#16a34a,color:#14532d
    classDef no fill:#fef2f2,stroke:#dc2626,color:#7f1d1d
    class OK ok
    class NO no
```

Required to merge into `develop`: every check above green · one approving review from
`lead-developer` · all conversations resolved · no high/critical finding with a reachable path.

---

## 4. CD — two image channels

```mermaid
flowchart TB
    subgraph DEV["push to develop"]
        D1["build backend + frontend"] --> D2["Trivy image scan<br/>HIGH · CRITICAL"]
        D2 -->|fail| DX(["❌ no push<br/>previous :develop intact"])
        D2 -->|pass| D3["push :develop<br/>:develop-&lt;sha&gt;"]
        D3 --> D4["SBOM · syft SPDX"]
    end

    subgraph PROD["tag v*.*.* on main"]
        P1["build multi-arch<br/>amd64 + arm64"] --> P2["Trivy image scan"]
        P2 -->|"any HIGH/CRITICAL"| PX(["❌ release fails"])
        P2 -->|pass| P3["push :X.Y.Z · :X.Y"]
        P3 --> P4["cosign keyless sign<br/>OIDC"]
        P4 --> P5["attach SBOM<br/>attestation"]
        P5 --> P6["move :latest"]
        P6 --> P7["GitHub Release<br/>+ fidelity scores"]
    end

    DEV -.->|"tester verifies"| PROD

    classDef fail fill:#fef2f2,stroke:#dc2626,color:#7f1d1d
    classDef pub fill:#eff6ff,stroke:#2563eb,color:#1e3a5f
    class DX,PX fail
    class D3,P3,P6 pub
```

```
ghcr.io/<owner>/docuforge-backend    :develop  :develop-<sha>  :X.Y.Z  :X.Y  :latest
ghcr.io/<owner>/docuforge-frontend   :develop  :develop-<sha>  :X.Y.Z  :X.Y  :latest
```

**Nothing is pushed before its scan passes.** `:latest` only ever moves to an image built from
`main`. A published tag is never deleted — a bad release is superseded by a new PATCH.

---

## 5. Release flow

```mermaid
sequenceDiagram
    autonumber
    participant TM as ticket-manager
    participant LD as lead-developer
    participant RM as release-manager
    actor H as 👤 Human
    participant GH as GitHub
    participant GHCR as GHCR

    TM->>LD: ready to cut v1.2.0?
    LD-->>TM: develop green · scan clean · 6 tickets verified
    TM->>RM: go
    RM->>GH: verify preconditions (read check runs, not the PR body)
    alt any precondition unmet
        RM-->>TM: ❌ stop — <which box>
    else all met
        RM->>GH: CHANGELOG Unreleased → [1.2.0]
        RM->>GH: release PR develop → main
        H->>GH: approve + merge
        RM->>GH: git tag -a v1.2.0 && push
        GH->>GHCR: build · scan · push · sign
        RM->>GH: release notes + fidelity table
        RM->>GHCR: verify digest + cosign signature
    end
```

### Rollback

```bash
docker buildx imagetools create \
  -t ghcr.io/<owner>/docuforge-backend:latest \
  ghcr.io/<owner>/docuforge-backend:<previous-good>
```

Then open a `p0` incident issue: what broke, which version is live, what lands in the patch.

---

## 6. Labels

| Axis | Values |
|---|---|
| `type:` | feature · bug · chore · docs · security · spike |
| `area:` | conversion-docx2pdf · conversion-pdf2docx · web-ui · api · jobs · storage · security · ci-cd · observability · ai-workflow |
| `priority:` | p0-critical · p1-high · p2-medium · p3-low |
| `effort:` | xs · s · m · l · xl |
| `stage:` | proposed · triaged · ready · in-dev · in-review · merged · in-test · verified · released |
| `epic:` | E0 … E10 |

`p0` is reserved for data loss, an internet-reachable security hole, or the app being unusable.
`xl` is never ready — it must be split.

---

## 7. Repository settings to apply once

```bash
./scripts/github/bootstrap-labels.sh      # labels + milestones  (works from any session)
./scripts/github/seed-backlog.sh          # the written backlog as issues
./scripts/github/bootstrap-protection.sh  # branch protection     (needs admin scope, run locally)
./scripts/github/bootstrap-board.sh       # the Kanban project    (needs GraphQL, run locally)
```

> The last two use GitHub APIs that a Claude Code cloud session cannot reach: cloud sessions are
> confined to repository-scoped REST, and GraphQL and `/orgs/...` are refused outright. They are
> committed as scripts so the step is reproducible rather than remembered.

## 8. Board sync

The `stage:*` label is the source of truth; the board follows it.

```mermaid
flowchart LR
    A["agent sets<br/>stage:in-review"] -->|"repos/{owner}/{repo}<br/>REST — already allowed"| B["issue labelled"]
    B -->|"issues.labeled"| C["project sync<br/>workflow"]
    C --> D["GitHub App<br/>installation token<br/><i>short-lived, Projects: write</i>"]
    D -->|"PATCH /orgs/{org}/projectsV2/{n}/items/{id}"| E["card moves<br/>to In review"]

    X(["agent → Projects API<br/>❌ GraphQL and /orgs/ refused"]) -.->|never| E

    classDef no fill:#fef2f2,stroke:#dc2626,color:#7f1d1d
    classDef ok fill:#f0fdf4,stroke:#16a34a,color:#14532d
    class X no
    class E ok
```

The agent cannot reach the Projects API, so the privileged credential lives in Actions and the
agent triggers the write by doing what it already does — labelling. Compromising an agent yields
no board access. Setup: [`org-migration.md`](org-migration.md) ·
reasoning: [ADR-0007](adr/0007-organization-owned-project-board.md).
