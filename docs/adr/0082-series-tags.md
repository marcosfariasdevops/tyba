# 0082: A series' genres are chips, and a source's tags open the works it lists under them

Status: accepted, 2026-11-25. Adds API 1.30.0 to [0002](0002-extension-format.md). Issue #162.

## Context

`Series.genres` showed as one comma-joined line beside the poster. Sources such as MangaDex tag works with genres, themes and formats, and list the works under each tag; following a tag is how readers find the next work. A tag needs the id the source knows it by (MangaDex tags are UUIDs), which a genre name is not.

## Decision

- **API 1.30.0, additive.** `Series.tags`: `Tag(id, name)`. The bundle may implement `tagged(tagId, cursor)` -> `Page<Item>`; the host checks that it exists, as it does for `series`.
- **Chips in the header.** The series page shows the source's `tags`, else its `genres`, as chips under the header's buttons, so on a wide page they sit in the header's side pane. A tag with an id from a source that implements `tagged` is an assist chip that opens a page of that tag's works; any other is a plain label.
- **The tag page** is a pushed page named after the tag: the works as a grid with the Browse layout and View button, comics as portrait cards, the next page pulled as its end comes into view.

## Alternatives

- **Search by the genre's name.** Every source with search would get it, but a name matches titles and descriptions too, and the results would not be the tag's works.

## Consequences

- Extensions keep working; a source shows its tags as openable chips once it fills `tags` and implements `tagged` (MangaDex first, in tyba-extensions).
- The genre is no longer repeated in the line beside the poster, which keeps the year.
