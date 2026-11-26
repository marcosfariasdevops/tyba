#!/bin/sh
# Renames :core to :sharedLogic and :ui to :sharedUI (ADR 0093) on the current branch, and switches
# project(":x") to type-safe accessors. Safe to run twice. Run it on a branch cut before the rename,
# commit the result, then merge dev.
set -eu
cd "$(dirname "$0")/.."

[ -d core ] && git mv core sharedLogic
[ -d ui ] && git mv ui sharedUI

# why: earlier ADRs, feature plans and the changelog keep the names they were written with (ADR 0064)
files=$(git ls-files -z | tr '\0' '\n' | grep -vE '^(docs/adr/|docs/features/|CHANGELOG\.md|spikes/|\.claude/worktrees/|scripts/migrate-shared-modules\.sh)' \
  | grep -E '\.(kts|kt|md|sh|json|toml|yml|yaml|properties|gitignore)$|^\.gitignore$' || true)
[ -n "$files" ] && printf '%s\n' "$files" | while IFS= read -r f; do [ -f "$f" ] && printf '%s\0' "$f"; done | xargs -0 perl -pi -e '
  s/project\(":core"\)/projects.sharedLogic/g;
  s/project\(":ui"\)/projects.sharedUI/g;
  s/project\(":testing"\)/projects.testing/g;
  s/project\(":extension-api"\)/projects.extensionApi/g;
  s/(?<![\w.:\/-]):core(?![\w-])/:sharedLogic/g;
  s/(?<![\w.:\/-]):ui(?![\w-])/:sharedUI/g;
  s/(?<![\w.\/-])core\/(src|build|schemas|build\.gradle\.kts)/sharedLogic\/$1/g;
  s/(?<![\w.\/-])ui\/(src|build|build\.gradle\.kts)/sharedUI\/$1/g;
'

grep -q TYPESAFE_PROJECT_ACCESSORS settings.gradle.kts || perl -0pi -e 's/(rootProject\.name = .*\n)/$1enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")\n/' settings.gradle.kts
