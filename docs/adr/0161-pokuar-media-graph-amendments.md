# 0161: Amend 0072 for pokuar: CC0 seed sources, provenance, lookup, sign-in and private tracker

Status: accepted, 2026-12-11. Issue #346. Amends [0072](0072-media-graph-service.md).

## Context
[0072](0072-media-graph-service.md) defined the optional media graph service before the service was specified in its own repository (`pokuar`). Designing and implementing `pokuar` refined seven parts of the original contract: which open datasets may seed the catalogue, how field provenance is presented, how k-anonymity hash lookups protect identity, how the app signs in against changeable instance URLs, how tracker records represent entries and deltas, how user tracker rows and public votes stay private, and how the client library is distributed.

## Decision
- **Seed data (`pokuar#7`):** [0072](0072-media-graph-service.md) stated that no data is imported from MyAnimeList, AniList, TMDB, IMDb, or similar services. `pokuar` imports from licence-compatible sources whose dumps keep its CC0 catalogue clean: Wikidata, MusicBrainz core, Discogs dumps, Open Library facts, BookBrainz core, and CC0 national libraries. MyAnimeList, AniList, TMDB, and IMDb remain excluded; their ids stay references only.
- **Provenance (`pokuar#5`):** Every value in the catalogue carries a source. Texts such as synopses can have several versions, and the user picks a preferred source (`official -> editorial -> third party` by default). The app shows the source next to a synopsis.
- **Lookup (`pokuar#12`):** The hash-prefix length is a server parameter (4–6 hex digits) chosen from catalogue size rather than fixed at 5 digits. Bucket responses embed relation summaries so the app makes no follow-up request that reveals the exact id. Lookups are unauthenticated, and the app adds jitter to background lookups.
- **Sign-in on any instance (`pokuar#11`):** Because the instance URL is changeable, the app uses OAuth dynamic client registration or a client-id metadata document instead of a fixed client id.
- **Tracker (`pokuar#13`, `pokuar#9`):** Progress refers to an abstract entry id; scores are stored 0–100 as [0098](0098-score-scale-per-media-type.md) already specifies; personal tags ([0084](0084-tracked-work-tags.md)) and lists are part of the account; sync uses delta pull with tombstones. Segments match by entry and duration, never by source.
- **Private tracker (`pokuar#32`):** Replaces [0072](0072-media-graph-service.md)'s plain server-side tracker records. Tracker rows are end-to-end encrypted on the device; the app holds the account data key (passkey PRF or passphrase, plus a recovery key), re-keys rows on entity merges from the change feed, and—only if the user opts in—sends anonymous public-score votes with Privacy Pass tokens, per-work pseudonyms, and delayed batches.
- **Client:** The Kotlin client is generated from `pokuar`'s OpenAPI contract and published to the package registry.

## Alternatives
- **Keep [0072](0072-media-graph-service.md) unamended until implementation starts:** leaves the repository documentation out of sync with `pokuar`'s contract and contradicts its plain-tracker and fixed-5-hex-prefix assumptions.
- **Edit [0072](0072-media-graph-service.md) in place:** violates the ADR rule that accepted records are immutable and later changes record an amendment.

## Consequences
- [0072](0072-media-graph-service.md) stays intact for its historical rationale while pointing readers to this amendment.
- Client implementation in Tyba targets end-to-end encrypted tracker rows, dynamic OAuth registration, configurable hash-prefix buckets with embedded relation summaries, and provenance-labelled synopses.
- The privacy model ensures the server cannot read individual tracker histories or link opted-in score votes across works.
