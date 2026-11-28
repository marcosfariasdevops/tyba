---
id: 001.4
title: "Library: negated regex smart-playlist rules negate; user regexes get a time budget"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #370 (end the commit message with `Closes #370`). There are two problems:
1. In `sharedLogic/src/commonMain/kotlin/library/SmartPlaylists.kt` (`SmartMatcher`, about lines 52-72), the `TitleOp.REGEX` branch does `return@map` before the `if (c.negate)` line, so "title does NOT match regex" collects the opposite set.
2. A valid but catastrophic pattern (`(a+)+$`) runs over every title in `Groups.kt` (`GroupRule`, `regexOrNull`, about lines 66-92), `HiddenWords.kt` (`HiddenMatcher`, about line 59) and `SmartPlaylists.kt`. A stored rule can arrive by backup or sync without `validate()`, so the user's input alone cannot be trusted.

## Scope
In scope:
- The REGEX branch honours `negate` for a valid regex. An invalid regex still matches nothing, negated or not, as the KDoc and the test `aStoredInvalidRegexMatchesNothingAndNeverBreaksAStore` require.
- One shared helper that compiles a user regex and matches it within a time budget. A match that runs out counts as no match.
- `validate()` (SmartRules, HiddenWord) and `GroupRule.error` refuse nested quantifiers.
- Amend ADRs 0023, 0026 and 0033 with a dated update.

Out of scope: the plain (non-regex) matchers.

## Files
- `sharedLogic/src/commonMain/kotlin/library/SafeRegex.kt`
- `sharedLogic/src/commonMain/kotlin/library/SmartPlaylists.kt`
- `sharedLogic/src/commonMain/kotlin/library/Groups.kt`
- `sharedLogic/src/commonMain/kotlin/library/HiddenWords.kt`
- `sharedLogic/src/commonTest/kotlin/library/SafeRegexTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/SmartPlaylistsTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/GroupsTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/HiddenWordsTest.kt`
- `docs/adr/0023-playlist-folders-and-smart-playlists.md`
- `docs/adr/0026-hide-by-keyword-and-channel.md`
- `docs/adr/0033-group-rules.md`

## Steps
1. Create `SafeRegex.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.library`, internal API). sharedLogic's commonMain targets only the JVM and Android, and already uses `java.*` and `System.currentTimeMillis()`, so `System.nanoTime()` is fine there.
   - `internal class UserRegex(val pattern: Regex, private val budgetNanos: Long = REGEX_BUDGET_NANOS, private val nanoTime: () -> Long = System::nanoTime)` with `fun foundIn(text: String): Boolean`. It wraps `text` (cut to `MAX_MATCH_CHARS`, e.g. 2_000) in a private `CharSequence` whose `get(index)` checks the deadline every 256 reads and throws a private `RegexTimeout : RuntimeException`. `subSequence` returns a wrapper that shares the same deadline. `foundIn` runs `pattern.containsMatchIn(wrapper)`, catches `RegexTimeout` and returns false. java.util.regex reads the input only through `charAt`, so the deadline interrupts backtracking.
   - `internal fun userRegexOrNull(text: String): UserRegex?`: compiles with `RegexOption.IGNORE_CASE`, null on `IllegalArgumentException`.
   - `internal fun regexProblem(text: String): String?`: the compile error's first line, or `"Nested quantifiers can take too long; simplify the expression"` when `NESTED_QUANTIFIER` finds a group that holds a quantifier and is itself quantified. A heuristic such as `Regex("""\((?:[^()\\]|\\.)*[+*}](?:[^()\\]|\\.)*\)[+*{]""")` is enough; it must flag `(a+)+$`, `(a*)*`, `(\w+\s?)+` and `(x{1,3})+`, and must not flag `ep\.? ?\d+$` or `(ab)+`.
   - `REGEX_BUDGET_NANOS` about 50 ms and `MAX_MATCH_CHARS`, each with a `why:` comment.
2. `SmartPlaylists.kt`: in `validate()`, use `regexProblem(c.text)?.let { throw IllegalArgumentException("Invalid regex: ${c.text}: $it") }` (keep the message prefix existing tests rely on). In `SmartMatcher`, the REGEX branch becomes `val r = userRegexOrNull(c.text) ?: return@map { _: String -> false }`, and the test is `{ t -> r.foundIn(t) }`. It then falls through to the shared `if (c.negate)` line. Update the class KDoc to say a regex that runs out of time matches nothing.
3. `Groups.kt`: `GroupRule.pattern` becomes a `UserRegex?` from `userRegexOrNull`, and `matchesText` uses `foundIn`. `regexError(text)` returns `regexProblem(text)` (the editor shows it under the field).
4. `HiddenWords.kt`: `HiddenWord.validate()` refuses `regexProblem` like a compile error, and `HiddenMatcher` compiles with `userRegexOrNull` and matches with `foundIn`.
5. Tests:
   - `SmartPlaylistsTest.aNegatedRegexKeepsWhatDoesNotMatch`: `SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "^ep", negate = true))).matcher()` matches "Trailer" and not "EP 3". The existing invalid-regex test keeps asserting that `(` negated matches nothing.
   - `SafeRegexTest`: `userRegexOrNull("(a+)+$")!!.foundIn("a".repeat(40) + "!")` returns false, and the call finishes under 2 s (`kotlin.time.measureTime`). A normal pattern still finds its match. `regexProblem` flags the nested cases above and passes the plain ones.
   - `GroupsTest`: a `GroupRule(setOf(RuleField.NAME), "(a+)+$", regex = true)` has a non-null `error`, and `matches(...)` on a long `a` name returns false quickly. Build the `ChannelFacts` as the existing tests in that file do.
   - `HiddenWordsTest`: `HiddenWord("(a+)+$", regex = true).validate()` throws, and `HiddenMatcher(listOf(that)).matches("a".repeat(40) + "!", null)` is false and quick.
6. ADRs: append a dated line to each of 0023 (Rules), 0026 and 0033, e.g. `## Update (2026-11-28): regex time budget` with the sentence "A regex with a quantified group that holds a quantifier is refused when saved; a stored regex is matched within about 50 ms per title and counts as no match when it runs out (#370)." 0023 also says a negated regex condition keeps the titles it does not match.
7. `./gradlew spotlessApply`, commit with `Closes #370`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.SafeRegexTest' --tests '*library.SmartPlaylistsTest' --tests '*library.GroupsTest' --tests '*library.HiddenWordsTest'
```

## Risks
- `Regex.containsMatchIn(CharSequence)` on the JVM passes the sequence to `Matcher` unchanged. Check that the timeout really fires (the 2 s test is the proof).
- The nested-quantifier heuristic may refuse a few safe patterns. That is acceptable for a user-typed filter, and the message tells the user why.
- detekt `TooGenericExceptionCaught` does not apply: catch only `RegexTimeout`.
