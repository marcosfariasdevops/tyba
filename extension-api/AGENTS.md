# extension-api

Rules for work on the extension contract; the root `AGENTS.md` still applies.

- This module is the contract between the app and extensions (`Api.kt`), Apache-2.0 so extensions can depend on it. Any change here is a versioned API change (`API_VERSION`): within a major version changes are additive only, and a breaking change bumps the major, which turns away extensions whose `minApi` has the old one ([docs/extensions.md](../docs/extensions.md)) ([ADR 0003](../docs/adr/0003-extensions-are-sandboxed-scripts.md), [ADR 0004](../docs/adr/0004-extension-trust.md)).
- No source or scraping code: extensions live in `tyba-official-extensions`. Sandbox, signing and integrations: [docs/extensions.md](../docs/extensions.md).
