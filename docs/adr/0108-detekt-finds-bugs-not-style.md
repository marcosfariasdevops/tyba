# 0108: detekt finds bugs; style, naming and complexity are not its job

Status: accepted, 2026-11-28. Issue #293. Amends [0099](0099-zero-findings-every-standard-rule.md) for detekt.

## Context
[0099](0099-zero-findings-every-standard-rule.md) asked for every standard rule of every tool. A measurement of detekt with its default rules and the Compose rules gave 10,590 findings. 85% were one rule (`MaxLineLength`, 7,394), and most of the rest were style, naming and complexity thresholds: `InvalidPackageDeclaration` (883), `MagicNumber` (852), `FunctionNaming` (561, every Composable), `CyclomaticComplexMethod` (137), `ReturnCount` (136). Fixing those would not find one bug, and a threshold such as "20 functions per file" gets met by splitting files, not by making the code better. The findings that point at bugs were lost in the count: 85 broad catches, 56 swallowed exceptions, an empty catch block.

## Decision
detekt runs the rule sets that find bugs, plus the Compose rules about correctness, and holds zero findings on them. Still no baseline, and no rule is turned off to fit today's code: a rule is off because it is not about bugs.

On (detekt defaults, every rule of the set):
- `potential-bugs`: wrong equals or hashCode, unreachable code, misused lateinit, and the like.
- `exceptions`: swallowed exceptions (the cause is lost), broad catches, `printStackTrace`, throwing in `finally`. A broad `catch (Exception)` around suspend code also swallows `CancellationException`, which breaks structured concurrency; each one is fixed or rethrows it.
- `empty-blocks`: an empty `catch` or function body hides a missing case.
- `coroutines`: `GlobalScope`, `runBlocking` or `delay` where they do not belong, a suspend function that is not main-safe.
- `performance`: `forEach` on a range, spread operators in loops, and similar.

Compose rules (compose-rules-detekt), on because a violation is a bug or a recomposition bug:
| Rule | Why it is on |
|---|---|
| `LambdaParameterInRestartableEffect` | A lambda parameter used in `LaunchedEffect` or `DisposableEffect` without `rememberUpdatedState` runs a stale callback. |
| `MutableStateAutoboxing` | `mutableStateOf<Int>` boxes on every write; `mutableIntStateOf` does not. |
| `MutableParams` | A mutable collection as a parameter is not observed, so the UI does not update when it changes. |
| `ModifierComposed` | `Modifier.composed` skips recomposition optimizations; `Modifier.Node` or a composable factory replaces it. |
| `ModifierNotUsedAtRoot` | A `modifier` applied below the root emitter is applied to the wrong node. |
| `ContentSlotReused` | A slot lambda called in two branches loses its state when the branch flips. Where only one branch is alive at a time and the slot keeps no state, the function suppresses it with a `why:`. |

Off, each with a `# why:` in `config/detekt/detekt.yml`:
- `style`, `naming`, `complexity` rule sets. Formatting and line length belong to ktlint ([0099](0099-zero-findings-every-standard-rule.md)); package layout is the KMP layout ([0064](0064-kmp-recommended-module-layout.md)), not the directory-equals-package rule; complexity is judged in review case by case, because a threshold rewards splitting a function, not simplifying it.
- Compose `ComposableNaming`, `ParameterNaming`, `ModifierNaming`, `CompositionLocalNaming`, `ComposableParamOrder`, `LambdaParameterEventTrailing`: naming and ordering conventions, no bug behind them.
- Compose `MultipleEmitters`: it is a real hazard (a `Box` caller overlaps what a `Column` caller stacks), but here a composable that emits a run of rows is the design of the settings and form screens: the caller's `Column` or `SettingsGroup` lays them out and numbers the tiles of a group. Every caller is such a parent, so there is no bug to find.
- Compose `ModifierMissing` and `ModifierWithoutDefault`: API conventions for reusable components. Most flagged functions are screen-level, take no modifier on purpose, and a missing modifier is not a bug.
- Compose `CompositionLocalAllowlist`: whether a `CompositionLocal` is a good design is a review question; the local itself does not misbehave.

## Consequences
- detekt joins `check` and CI fails on any finding in the sets above.
- A broad catch is either a specific one or a boundary (UI action runner, extension call, network or IO edge, crash handler) with a `@Suppress("TooGenericExceptionCaught")` and a `why:`; it never swallows `CancellationException`.
- A new rule from a detekt upgrade in an enabled set is fixed in the upgrade pull request.

## Alternatives
- Every rule on, as [0099](0099-zero-findings-every-standard-rule.md) said: rejected after the measurement. It meant thousands of edits with no bug found, and review noise in every module.
- Thresholds raised until the count is zero: rejected. A threshold set to fit today's code is a baseline under another name.
