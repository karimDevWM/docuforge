---
name: owasp-document-review
description: Security review procedure for code that ingests, parses, stores or converts untrusted documents. Use before merging changes to uploads, parsers, process invocation, storage, or when auditing dependency and image scan output.
---

# OWASP review for untrusted document ingestion

DocuForge accepts arbitrary files from anonymous users and feeds them to XML parsers, a PDF
parser and an out-of-process office suite. This is the attack surface. **Assume every upload
is hostile.**

## Procedure

### 1. Locate the entry points
```bash
grep -rn "MultipartFile\|@RequestPart\|InputStream" backend/src/main/java --include=*.java
```
Trace each from the controller to where the bytes are finally parsed. Note every trust boundary.

### 2. Grep the dangerous primitives
```bash
grep -rn "DocumentBuilderFactory\|XMLInputFactory\|SAXParserFactory\|TransformerFactory" backend/src/main/java
grep -rn "ProcessBuilder\|Runtime.getRuntime().exec" backend/src/main/java
grep -rn "ZipInputStream\|ZipFile\|getEntry\|OPCPackage" backend/src/main/java
grep -rn "new File(\|Paths.get(\|resolve(" backend/src/main/java
grep -rn "printStackTrace\|getMessage()" backend/src/main/java | grep -i "log\|return"
```

### 3. Verify each control in code, not in comments

| Control | What to confirm | Verified by |
|---|---|---|
| XXE off | `FEATURE_SECURE_PROCESSING` true; `disallow-doctype-decl` true; both external-entity features false | a test that feeds an XXE payload and asserts it fails |
| Zip bomb | compression ratio cap **and** absolute uncompressed cap, both enforced while streaming | a test with a crafted high-ratio archive |
| Magic bytes | format decided from the leading bytes, not the filename or client content type | a test uploading a DOCX renamed `.pdf` |
| Path traversal | every path canonicalised and asserted to start with the job directory | a test with `../` in an entry name |
| Process sandbox | `soffice` gets a throwaway `-env:UserInstallation`, macros disabled, no network, a timeout, and its temp dir removed in a `finally` | a test asserting the profile dir is unique and deleted |
| Resource caps | per-job timeout, max upload size, concurrency limit, disk quota | a test for a job that exceeds the timeout |
| Data leakage | no document bytes or filenames in logs, metrics labels, traces or exception messages | grep + a log assertion test |
| Retention | purge deletes both input and output past TTL | a test that advances the clock and asserts absence |
| SSRF | external resource resolution disabled in every parser | a test with a document referencing a remote entity |

**A comment claiming a control exists is not evidence.** Find the enforcing line and the test.

### 4. Dependency and image findings

```bash
cd backend && ./mvnw org.owasp:dependency-check-maven:check
trivy fs --severity HIGH,CRITICAL .
trivy image ghcr.io/karimdevwm/docuforge-backend:develop
```
For each high/critical: determine whether the vulnerable code path is **reachable from this
application**. State the path, or state that it is absent and how you confirmed it.

## Finding format

```
[CRITICAL|HIGH|MEDIUM|LOW|INFO] <Txx / CWE-nnn> — <title>
Location:    <file>:<line>
Attack:      <how an attacker reaches and uses this>
Impact:      <what they achieve>
Remediation: <specific change>
Evidence:    <quoted code or scan output>
```

## Rules

1. No finding without quoted evidence. Speculation costs more than it saves.
2. Rate by exploitability **in this application**, not abstract CVSS.
3. High or critical with a reachable path is a **merge blocker** — say so explicitly.
4. Never report a scan you did not run and read.
