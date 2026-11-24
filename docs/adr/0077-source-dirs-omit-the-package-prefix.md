# 0077: Source directories omit the package prefix

Status: accepted, 2026-11-24.

## Context
Kotlin does not tie a file's directory to its package, and the KMP wizard writes the full path. Tyba keeps only the package's tail: `core/src/commonMain/kotlin/library/Database.kt` declares `io.gitlab.marcosfariasdev.tyba.core.library`, and `ui/src/commonMain/kotlin/player/PlayerScreen.kt` declares `io.gitlab.marcosfariasdev.tyba.ui.player`. Every module follows this, entry points included.

## Decision
- A source file's directory is its package relative to the module's base package (`io.gitlab.marcosfariasdev.tyba.<module>` for the shared modules, `io.gitlab.marcosfariasdev.tyba` for `:androidApp`, `...tyba.desktop` for `:desktopApp`).
- New files create the subpackage directory only (`player/`, `library/`), never the full `io/gitlab/...` chain.

## Alternatives
- **Mirror the full package path.** A mechanical `git mv` of ~600 files, and a diff that touches every path named in docs and plans, for no compile-time or runtime difference.

## Consequences
- The IDE's new-package and jump-to-directory helpers do not line up with the package; navigation goes through the declaration or the file name.
- Tools that infer a package from the path see a shorter path. Nothing in the build relies on that inference; KSP and Room read declarations, and Compose resources live under `composeResources/`, untouched by this rule.
