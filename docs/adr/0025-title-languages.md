# 0025: Titles stay in the languages the user reads; the host picks, the source supplies

Status: accepted

## Context
A source such as YouTube translates titles and descriptions into the language it is asked for. One language pick per source (app language, Original or a tag) cannot say what a person who reads two languages wants: keep what is written in either of them, and translate the rest. Which text to show depends on the user's languages, so a source alone cannot decide it well, and every source would repeat the same rule.

## Decision
- The user keeps an ordered list of **languages they read** (`content.keptLanguages`, synced; the app language when empty) and one rule for **other languages** (`content.otherLanguages`, synced): keep the original, the app language, or a language tag. A source may override only the rule for other languages.
- A source sends what it has: the text in the target language, the original text and the original's language (extension API 2.1.0). It receives the target as `contentLanguage` and the list as `keptLanguages`, so it can skip a request it does not need.
- The host picks: the original when its language is one the user reads (a tag without a region covers its regions), else the target text, else what the source sent. When the source does not name the original's language, the target text shows; the host does not detect languages.
- A detail page can cycle a title through the user's languages, the original and the target, and load any other language the source offers on demand (`localizedText`); every fetched variant is cached, and the pick lasts for the session.
- The specification (keys, migration, fields) is in [docs/library.md](../library.md#languages-and-titles) and [docs/extensions.md](../extensions.md).

## Alternatives
- One pick per source, as before: cannot express "keep these, translate the rest".
- The source decides from `keptLanguages` alone: every extension would carry the same rule and the cycle could not reuse texts already fetched.
- On-device language detection when a source does not say: a model for every platform, wrong on short titles; it can come later behind the same rule.

## Consequences
- A source that sends no original or no language keeps today's behaviour: the text it sends in the target language.
- Showing originals may cost a source extra requests (YouTube's oEmbed per item), which it already makes for Original today.
- The old `content.titlesLanguage` migrates once: Original becomes the rule for other languages; the app language or a tag becomes the rule, with the app language as the one language read.
