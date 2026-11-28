# Grill: review fixes, wave 2

Items: issues #357, #363, #365, #367, #373, #374, #377, #378, #381 from the 2026-11-28 review; each body names locations, fix and acceptance. Wave 1 (#385) is merged into dev.

Decisions already made by the user:
- #377: while locked, an open from a notification, the tray or a link shows the lock first and starts the item only after unlock (dropped on cancel); what already plays keeps playing; PiP under the lock is not a bug (ADR 0017). Amend ADR 0017.

Assumptions for the planner:
- Acceptance runs only the tests the plan adds or changes, under flock /tmp/tyba-gradle.lock, never a module suite or check.
- A plan that touches Compose code also runs :<module>:lintAndroidMain; a plan that touches Kotlin also runs :<module>:detekt for that module (CI runs both; wave 1 lost two CI rounds to them).
- #373 (performance) states its before/after measurement as a test or a benchmark note in the plan, not a doc in the tree.
- #381 touches only workflows and docs/testing.md; acceptance is a YAML parse and greps.
- The batch dir is removed before the merge request.
