---
name: m3-compliance
description: Material 3 compliance for Compose Multiplatform UI (Android and desktop). Covers adaptive layout and navigation, components, colour/type/shape/motion, M3 Expressive, accessibility, desktop conventions, and Compose naming, API shape and source-set layout. Use when writing or reviewing a Compose screen, component or theme, or when asked whether UI follows Material 3, M3 adaptive or Compose conventions.
---

# m3-compliance

A catalogue of numbered rules (`MENU-06`, `A11Y-08`), each with its scope (platform, window size class), level (`must` / `should`), check (`script` or `review`) and a quoted source. Scripts check the `script` rules; you judge the `review` rules.

All paths below are relative to this skill's directory.

## Steps

1. **Pick the scope.** Writing new UI or reviewing a change: the changed files (`--changed`). An audit of a project: the whole tree. Done when you know the project root and which of the two it is.

2. **Run the scripts.**

   ```sh
   python3 scripts/check.py <project-root> [--changed [BASE]] [--only PREFIX,...] [--must]
   ```

   Findings come grouped by rule, `must` first, each with its file and line relative to `<project-root>`; a rule about the whole project (no context menu anywhere) prints `(project)` instead of a file. `--changed` leaves the `(project)` findings out. Done when the command has run and you have its output (exit 1 means findings, 0 means clean).

3. **Read the rules the change touches.** Open each reference file whose branch the UI touches:

   | The UI touches | Read |
   |---|---|
   | screen layout, panes, breakpoints, navigation bar/rail/drawer | `references/adaptive.md` |
   | menus, dialogs, sheets, FAB, app bars, buttons, chips, tooltips, lists, snackbars, search, tabs | `references/components.md` |
   | colour, theme, typography, shape, elevation, motion, Expressive | `references/foundations.md` |
   | anything interactive or with text or icons | `references/accessibility.md` |
   | `desktopMain`/`jvmMain`, windows, tray, mouse, keyboard, context menus, scrollbars | `references/desktop.md` |
   | any composable: names, parameters, state, previews, packages, resources | `references/conventions.md` |
   | a component sized or rebuilt by hand (`Modifier.size`/`height` on a FAB, button, bar, row) | `references/sizes.md` |

   Done when every row that applies has been read.

4. **Judge every `review` rule** in the files you read against the UI in scope, honouring each rule's scope (a `desktop` rule does not apply to `androidMain`; a `compact` rule applies only at that width). Done when every applicable rule has a verdict: compliant, partial or non-compliant.

5. **Fix or report.** When writing code, fix every `must` finding and every `should` finding you cannot justify, then re-run step 2 until it is clean or each remaining finding has a stated reason. When reviewing, report.

   A design frame sets the layout, not the components: where a frame breaks a `must` rule or needs a component M3 lacks, stop and ask the owner, because an improvised one matches neither the frame nor the other screens.

## Report

One line per finding, `must` before `should`:

```
non-compliant MENU-06 [must] ui/SortMenu.kt:42: menu is 400dp wide; keep 112..280dp (references/components.md)
partial       NAV-01  [must] ui/App.kt:30: rail at medium, but the bar stays at expanded
```

End with the count per verdict, and the rules you could not judge from the source (runtime behaviour, visuals) as things to check in the running app.

## What the scripts check

The scripts decide only what source text decides; every other rule is `review` and is yours to judge in step 4. Scripted rules per reference file (`python3 scripts/check.py --coverage` prints this table; a test keeps it in step with the catalogue):

| File | Scripted | Rules |
|---|---|---|
| `references/accessibility.md` | 12 of 48 | A11Y-01, A11Y-03, A11Y-04, A11Y-05, A11Y-06, A11Y-08, A11Y-10, A11Y-11, A11Y-13, A11Y-24, A11Y-29, A11Y-31 |
| `references/adaptive.md` | 6 of 52 | LAYOUT-01, LAYOUT-02, LAYOUT-06, NAV-02, NAV-05, NAV-06 |
| `references/components.md` | 11 of 201 | MENU-04, MENU-06, MENU-08, DIALOG-06, SHEET-05, FAB-02, FAB-06, TIP-01, TIP-02, SNACK-04, TAB-01 |
| `references/conventions.md` | 14 of 45 | NAME-01, NAME-03, NAME-04, API-02, API-03, API-04, API-05, API-07, STATE-05, STATE-07, STATE-08, STRUCT-02, STRUCT-06, PREVIEW-02 |
| `references/desktop.md` | 9 of 32 | DESK-01, DESK-06, DESK-11, DESK-13, DESK-14, DESK-20, DESK-22, DESK-23, DESK-26 |
| `references/foundations.md` | 7 of 83 | COLOR-01, COLOR-02, COLOR-03, TYPE-01, TYPE-05, SHAPE-01, MOTION-01 |
| `references/sizes.md` | 2 of 12 | SIZE-01, SIZE-02 |

A clean run therefore says nothing about the other rules: components, adaptive, accessibility and foundations are mostly judgement. Desktop checks run when the project has a desktop target: a `desktopMain`/`jvmMain` source set, a `*.desktop.kt` or `*.jvm.kt` file, or desktop-only API (`Window`, `ContextMenuArea`, a scrollbar, `pointerHoverIcon`), which Compose Multiplatform usually keeps in `commonMain`.

## Script findings that are wrong

The scripts read source text, so they can be wrong. A finding the rule does not actually cover is a false positive. Say why in the report, and fix the script (`scripts/`, with a test in `tests/`) when the same pattern recurs. Tests: `python3 -m unittest discover -s tests -t tests`.

## Keeping the catalogue current

Rules follow `references/FORMAT.md`. m3.material.io renders with JavaScript, so read it with `python3 scripts/m3page.py <URL>`. A new rule takes the next free number in its group. Scripts and reports refer to rules by ID, so an existing rule keeps its number for good.
