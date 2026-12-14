# Project conventions

- Reply in the language the person opened with. Keep tracked project content in English except translations.
- Prefer Serena symbol and reference queries, scoped to known paths. Retrieve only relevant symbol bodies. Use `rg` for simple text searches or when semantic tools are unreliable.
- Use `pref`, `set`, or `rememberPref` directly on the `Pref`. Konsist rejects functions that simply forward to a public `Pref`.
- Follow M3 Adaptive and Expressive patterns. Project skills and role prompts live under `.agents/`. Use the generator in `scripts/check/agents.sh` for derived Claude agent files.
- Keep docs current. After adding an ADR, regenerate `docs/adr/README.md` with `sh scripts/check/fast.sh --fix` (`adr-index.sh` only prints it).