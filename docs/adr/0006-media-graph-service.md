# 0006: An optional media graph service that never learns what the user follows

Status: accepted

## Context
A creator has several channels, a series has adaptations, the same manga sits on two sources. The user wants to join these into one view, share that knowledge, get suggestions and keep a tracker account. Existing catalogues cannot be the base: AniList forbids use as a data store, MyAnimeList licenses personal non-commercial use, no open dataset maps episodes to chapters, and Wikidata leaves out most online creators.

## Decision
- Media links stay local and many-to-many: a member can be in several links, followed or not, and linking never merges links. One series or comic on two sources is a work, not a media link ([ADR 0030](0030-a-work-holds-several-sources.md)). Mechanics are in [docs/library.md](../library.md).
- A service (`pokuar`, its own repository) is optional. The app is complete without an account or network; each service feature is off until the user signs in, and nothing contacts the default instance before then.
- It never learns which extensions, sources or history the user has. Lookups send only a hash prefix of a canonical id, and the app matches locally.
- Suggestions from the service arrive with their evidence and are never applied on their own.
- The tracker is end-to-end encrypted: the server cannot read histories.
- The service keeps its own user-populated catalogue, because AniList, MyAnimeList, TMDB and Wikidata cannot be the base.

## Alternatives
- **Keep linked creators plus a separate linked work:** two pages, group paths, backup and sync shapes for one idea.
- **Members must be followed:** forces following and muting what the user only glances at.
- **Seed from AniList, MyAnimeList or TMDB, or use Wikidata as the catalogue:** forbidden or too sparse.
- **Plain ids or automatic title search on follow:** tells the service exactly what is followed.
- **Plain server-side tracker rows:** the server could read histories.

## Consequences
- A user without the service loses nothing. Sources without canonical ids need one confirmed search per work.
- The service is its own product with hosting, moderation and a privacy policy.
- A change to media-link tables is a database version and backup format bump.
