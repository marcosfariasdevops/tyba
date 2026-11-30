# 0041: Titles and descriptions in a preferred language

Status: accepted, 2026-11-22. Extends [0002](0002-extension-format.md) (API 1.23.0). Issue #99. Amended by [0117](0117-titles-language-per-source.md): a per-source override; and by [0127](0127-reload-titles-on-language-change.md): stored text reloads on a change.

## Context
Some sources translate what they show. YouTube returns titles and descriptions in the language a request asks for: the creator's own translation when there is one, otherwise a machine translation. The YouTube extension asks in English because it reads English text for dates, views and likes. So everybody sees English titles, translated from the original when the creator wrote in another language. Users want to pick the language, the same way they pick audio and captions.

## Decision
- **Settings › Language › Titles and descriptions** (`content.titlesLanguage`, synced): *App language* (the default), *Original* (as the creator wrote it), or a language.
- **Global `contentLanguage`** (API 1.23.0): a string, `"original"` or a BCP 47 tag, with the app's language already filled in. Extensions read it when they build a request and may ignore it. A runtime is opened for each call, so a change applies to the next call. What the library already stores (feed items, history) keeps its old text until a refresh fetches it again.
- **Extensions keep their parsing language.** An extension that reads text in one language may make one more request per page in `contentLanguage` and lay its titles over its own results by id. For *Original* it may make one request per item for the untranslated text. The user accepted that cost, so it does not need a switch of its own.
- **No `minApi` bump.** An extension that checks `typeof contentLanguage !== "undefined"` still runs on older hosts.

## Alternatives
- **A per-extension setting.** It would have to be set once for every source, with no link to the audio and captions settings.
- **Items carry every translation.** The host cannot ask a source for languages it does not know about, and every item would grow for one language the user reads.
- **The host translates.** It would need a translation service: a server and data leaving the device (PRD: no server).

## Consequences
- A non-English choice can double the requests per page on sources that make the overlay request, and *Original* adds one per item, so rate limits are reached sooner.
- Cached text lags behind a change until the next refresh. The setting's hint says so.
