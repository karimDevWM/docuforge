# DocuForge development container.
#
# The base layer carries the native tools the conversion engines shell out to, so that the
# adapters and their integration tests run here exactly as they will in the backend image
# (ADR-0004): LibreOffice for DOCX->PDF, Tesseract for the OCR fallback. Java, Node, Docker,
# gh and Claude Code come from devcontainer features (see devcontainer.json).
#
# Pinned by digest, like every other base image in this repository. To move it:
#   docker buildx imagetools inspect mcr.microsoft.com/devcontainers/base:bookworm
FROM mcr.microsoft.com/devcontainers/base:bookworm@sha256:06701e75787b0b948709e803f95b42cabf37607b1c308c57471d6f0252149d87

ARG DEBIAN_FRONTEND=noninteractive

# - jq, python3, shellcheck: the .claude/hooks and scripts/ need them; CI runs shellcheck.
# - libreoffice-writer-nogui: `soffice --headless --convert-to pdf` without an X stack.
# - fonts: Carlito and Caladea are metric-compatible with Calibri and Cambria, Liberation with
#   Arial/Times/Courier. Without them LibreOffice substitutes fonts, line breaks move, and the
#   fidelity benchmark measures the font fallback instead of the engine.
# - tesseract-ocr (+ eng, osd): the binary and libtesseract that tess4j binds to.
# - tmux: run Claude in one pane and scripts/ai/watch-agents.sh in another.
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      jq python3 python3-yaml shellcheck ripgrep tmux less procps \
      libreoffice-writer-nogui \
      fonts-liberation2 fonts-dejavu-core fonts-crosextra-carlito fonts-crosextra-caladea \
      tesseract-ocr tesseract-ocr-eng tesseract-ocr-osd \
 && apt-get clean \
 && rm -rf /var/lib/apt/lists/*

# Mount points of the named volumes in devcontainer.json. They must exist, owned by the dev
# user, BEFORE the first mount: Docker seeds a new volume with the ownership of the directory it
# is mounted over, and a root-owned ~/.claude means Claude Code cannot save its login.
RUN mkdir -p /home/vscode/.claude /home/vscode/.config/gh /home/vscode/.m2 \
 && chown -R vscode:vscode /home/vscode/.claude /home/vscode/.config /home/vscode/.m2
