# 0030: A work holds several sources

Status: accepted

## Context
Everything saved about a series or comic (status, score, progress, history, grouping, cover) is keyed by one source, so the same series on a personal server and on a second source is two library entries. A media link puts them on a page of their own with a tab per member, and the entries stay apart.

## Decision
- A series or comic in the library is a work, and a source only adds entries to it. A work is one medium: a series, its comic and its book are separate works, linked as related.
- The work's page lists the entries of every source once, matched by section and number. The preferred source plays an entry, any other source that has it can be picked, and a match the app gets wrong can be fixed by hand.
- Status, score, dates, notes, tags, progress, cover, grouping (own volumes and block size), following and notifications belong to the work.
- The app never joins two works by itself. It asks, or the person adds a source to a work, and a source can be removed again without losing its history.
- Nothing saved is lost on the change: each saved or followed series or comic becomes a work with one source.
- Media links stay for what is not one work, such as a creator's channels ([ADR 0006](0006-media-graph-service.md)). In an existing media link, series or comics of one medium become a suggestion to join, those of different media are suggested as related works, and its channels stay in the media link.

The screens are the `sources-*` images in `design/frames`.

## Alternatives
- **Keep media links and improve their page:** the library would still hold one entry per source, with its own status and progress.
- **One work for every format of a story:** episodes, chapters and pages do not share numbering or progress.
- **Join by title or external id without asking:** a wrong join mixes two histories, and it is hard to notice.

## Consequences
- The database, backup and sync formats change together, so paired devices update together.
- Sources number entries differently, so matching needs a way to be corrected.
- A source removed or uninstalled leaves the work and its progress in place.
