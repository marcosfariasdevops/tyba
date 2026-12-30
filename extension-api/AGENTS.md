# extension-api

Rules for work on the extension contract; the root `AGENTS.md` still applies.

- This module is the contract between the app and extensions (`Api.kt`), Apache-2.0 so extensions can depend on it. Any change here is a versioned API change (`API_VERSION`): within a major version changes are additive only, and a breaking change bumps the major, which turns away extensions whose `minApi` has the old one ([docs/extensions.md](../docs/extensions.md)) ([ADR 0003](../docs/adr/0003-extensions-are-sandboxed-scripts.md), [ADR 0004](../docs/adr/0004-extension-trust.md)).
- `api/` holds the ABI dumps CI compares the API with: update them with `./gradlew -Pios :extension-api:updateKotlinAbi`. Never edit a fixture in `src/jvmTest/resources/published/` to make `PublishedExtensionsTest` pass: it is what published extensions send.
- No source or scraping code: extensions live in `tyba-official-extensions`. Sandbox, signing and integrations: [docs/extensions.md](../docs/extensions.md).
