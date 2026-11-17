# AGENTS.md

- Read `docs/PRD.md` for scope and `docs/adr/` for why. A change that contradicts an ADR needs a new ADR, not a silent edit.
- Never add source or scraping code to this repo. Extensions live in `tyba-extensions` ([ADR 0003](docs/adr/0003-extension-trust.md)).
- Pick libraries on their own merits. Don't import other apps' setups or code (FreeTube, Materialious, Grayjay and Mihon are GPL, AGPL or non-commercial).
- Git: `mst start <type>/<slug>`, commit per step, `mst finish <branch>`.
