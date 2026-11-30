# 0126: One adaptive dialog and one language picker

Status: accepted, 2026-11-30. Issues #439, #440. Amends [0115](0115-a-flag-or-badge-for-every-language.md) (the app language list) and [0116](0116-reading-languages-are-ordered.md) (the reading languages picker).

## Context
List dialogs had no common height. The choice dialog of a setting filled the whole window on desktop, and other dialogs capped themselves ad hoc at 320 to 820dp, or chose between a dialog and a bottom sheet at different window classes. The language selectors looked and behaved differently from each other: native names for the app language, a fixed list of 20 languages named in the app's language for audio, captions and titles, switch rows inline on the page for reading languages, and other variants per work and in the player. Sources publish in languages outside the 20 (pt-PT, es-419) that could not be picked.

## Decision
- **One `AdaptiveDialog`.** A basic dialog from the medium window class, a bottom sheet on compact (Material's full-screen breakpoint; Manage shelves keeps ADR 0100's split). The dialog is at most 560dp tall (`DialogMaxHeight`) and its body scrolls inside, with the title and the actions pinned. Two forms: a titled one with a pinned header (a hint, a search field) and the buttons at the trailing edge, and one for custom content (a banner, a grid, steps) at 560dp wide. Its sheet opens whole when the buttons sit under the body. The setting choice dialog and every list dialog use it; none sets its own height.
- **One `LanguagePicker`,** single or multiple choice, built on it. Each entry has the flag, the name in the app's language and the native name ("Japanese · 日本語"). A search field sits on top once the list passes 12 entries; it matches the name or the native name without accents, or the tag. The picked languages come first, then 20 common ones, then the rest by name. Non-language choices (Auto, Off, Original, the app's language, a source's default) sit above the languages.
- **Content pickers offer every ISO 639-1 language** plus the regional variants sources use: pt-BR, pt-PT, es-419, zh-Hans and zh-Hant. That covers audio, captions, titles (global and per source), reading languages and a work's languages (which lists the work's own). Filtering keeps `languageCovers`, and es-la, MangaDex's tag for Latin American Spanish, counts as es-419.
- **Reading languages are one row** that opens the picker in multiple choice, with the priority order of ADR 0116 (grip, Move up and Move down). While searching, the order rests and matches show checked or not.
- **App › Language lists only the shipped translations,** in the same picker, so it keeps the native names ADR 0115 asked for.
- **The player's machine-translation targets** open the picker. The audio and subtitle track menus stay in the options surface (ADR 0056): they pick a track, not a language.

## Alternatives
- **A cap per dialog:** what there was; each one drifted.
- **Bottom sheet below expanded,** as Updates' channel list did. Medium windows are where Material's basic dialog starts, and most dialogs already switched there.
- **Only the languages a source declares:** a global pick comes before any source is installed, and sources declare their languages unevenly.

## Consequences
- The tracking editor and the Mihon import, 600 and 640dp wide before, are 560dp wide and scroll at 560dp tall.
- The language list is long; the search and the order (picked, then common) keep it usable.
