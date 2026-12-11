# 0015: Every tool runs its standard rules and the tree holds zero findings

Status: accepted

## Context
A codebase with tests but no other checks hides bugs in warning noise: hundreds of compiler warnings that nobody reads make a new one invisible, and the ones that matter (conditions that are always true, unused expressions, swallowed exceptions) look like the rest. Baseline files and switched-off rules keep old findings forever and teach that findings can wait. Some tools also report things that are not bugs (detekt's naming and complexity thresholds, Android Lint's release-feed rules, lint on the JVM target), and fixing those finds nothing.

## Decision
Every tool runs with its standard rule set, minus rules that are not about bugs, and the tree holds zero findings. There are no baseline files and no rule is turned off to fit today's code. A finding is fixed; a `@Suppress` is allowed only where no fix exists, and carries a `why:` comment.

| Layer | Tool | Catches |
|---|---|---|
| Compiler | Kotlin, `allWarningsAsErrors` | Deprecated APIs, dead conditions |
| Formatting | ktlint through Spotless, every standard rule, whole tree | Style drift |
| Static analysis | detekt with type resolution and the Compose rules | Bugs (below) |
| Static analysis | Android Lint, warnings as errors, `config/lint/lint.xml` | API levels against minSdk 29, manifest and resource errors |
| Architecture | Konsist (`:testing`) | Module layering, `sharedLogic` free of Compose, source directories without the package prefix, fakes only in `testing`, no mocking library, no function that only forwards to a public `Pref` |
| Unit, flows, properties | kotlin.test, Turbine, kotest-property, fakes in `testing` | Logic, emissions, edge cases; no mocks |
| UI | Compose `runComposeUiTest` | Screen behaviour, headless |
| Visual | Roborazzi goldens at 411, 840 and 1440 dp, light and dark, 1% pixel tolerance | Layout regressions across the adaptive breakpoints |
| Coverage | Kover with a floor per module that only goes up (`coverageRatchet`, `config/coverage/floors.properties`; target 85%); generated code is excluded | Code no test runs |
| Test strength | PIT on `sharedLogic`, nightly | Code the tests run but do not check |
| Fuzzing | Jazzer: seeds in `check`, long runs nightly | Crashes on untrusted input |

- **detekt** runs the bug-finding sets (`potential-bugs`, `exceptions`, `empty-blocks`, `coroutines`, `performance`) and the Compose rules about correctness (stale lambdas in effects, boxing state, mutable parameters, `Modifier.composed`, misplaced modifiers, reused slots). `style`, `naming` and `complexity` and the Compose naming and API-convention rules are off, each with a `# why:` in `config/detekt/detekt.yml`: formatting belongs to ktlint and complexity is judged in review. A broad catch is either specific or a boundary (UI action runner, extension call, network or IO edge, crash handler) that never swallows `CancellationException`.
- **Android Lint** runs on the Android target of every KMP library through `tyba.kmp.library`, plus `androidApp`. The jvm target's lint tasks are disabled, and the four rules that compare the version catalog with online releases (`AndroidGradlePluginVersion`, `GradleDependency`, `NewerVersionAvailable`, `OldTargetApi`) are off: dependency and SDK updates are changes of their own.
- **Goldens** live in `sharedUI/src/jvmTest/screenshots/golden`; `verifyScreenshots` is part of `check` and `recordScreenshots` rewrites them. Density, clock, zone, locale and fonts (`screenshots/fonts.conf`, bundled Liberation Sans) are pinned so a golden is the same on every machine.
- Every module is held to the same checks; a module's maturity never lightens its gate. Coverage floors never go down.

## Alternatives
- Baseline files or a ratchet on findings: rejected, they keep the old findings.
- Every detekt rule on: thousands of style findings and no bug found, and a threshold set to fit today's code is a baseline under another name.
- Mocking libraries: fakes in `testing` exercise real behaviour.
- Fewer tools: each layer catches a kind of bug the others cannot see, and most are cached by Gradle.

## Consequences
- A warning or finding in a pull request is new by definition.
- A tool upgrade that brings rules or findings fixes them in the same pull request.
- A change to a main screen's look fails `check` until its goldens are re-recorded; a Skiko upgrade means a re-record too.
- A pull request that adds code without tests in a module at its floor fails.
- Lint does not say when a dependency falls behind; [dependency floors](0018-dependency-floors.md) cover the flagged ones.
