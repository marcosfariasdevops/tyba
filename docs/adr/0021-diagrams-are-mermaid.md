# 0021: Diagrams are Mermaid blocks in the topic docs

Status: accepted

## Context
A contributor should follow a flow (routing, the tunnel, sync, watch together, extensions) without reading the whole repository. Prose alone is slow for that, but a diagram that drifts from the behaviour misleads more than no diagram. The format must be reviewable in a diff and change in the same pull request as the behaviour.

## Decision
- Diagrams are fenced `mermaid` blocks in Markdown. GitHub renders them in files, issues and pull requests; there is no build step and no committed image.
- A diagram sits in the topic doc, under the section it explains (module-level ones in `ARCHITECTURE.md`). There is no diagrams folder.
- The prose stays the specification; a diagram illustrates it. The conventions (diagram type, size, names, no hand-set colours) are in the Diagrams section of `docs/README.md`.
- A change to a diagrammed flow updates its diagram in the same pull request.

## Alternatives
- **D2 and PlantUML:** lay out nicer, but need a renderer (a CLI or Java) and committed SVGs that drift from their source.
- **Excalidraw and draw.io:** their files are not reviewable as diffs.
- **Image files drawn by hand:** cannot be reviewed as text, and nobody regenerates them.

## Consequences
- Layout is automatic and less polished than D2; a diagram that grows past one idea is split.
- Contributors and agents edit diagrams as text, with no tool, but cannot preview them locally: GitHub renders them after the push, so a block follows the syntax rules strictly.
- `scripts/check/docs.sh` skips fenced blocks, so it neither checks a diagram nor trips on one.
