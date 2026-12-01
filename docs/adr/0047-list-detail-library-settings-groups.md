# 0047: Library, Settings and Groups as list-detail

Status: accepted, 2026-11-22; the Settings category list is superseded by [0135](0135-settings-grouped-by-intent.md). Continues [0046](0046-material3-adaptive-feed-first.md). Issues #106 (Settings), #107 (Library), #108 (Groups).

## Context
After the Feed (ADR 0046), three screens still chose their own layout from widths of their own: Settings split into two panes at 600dp, Library showed a side list only on large windows and segmented tabs below that, and Groups split the editor into a form and a channel list at 1100dp, with the editor a route of its own under the groups list. All three are a list of things and the page of the one picked, which is Material's list-detail canonical layout.

## Decision
- Each is a `ListDetailPaneScaffold` driven by `rememberListDetailPaneScaffoldNavigator` and `calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())`. Adaptive 1.3.0 has no `NavigableListDetailPaneScaffold`, so each screen pairs the navigator with a `BackHandler(enabled = navigator.canNavigateBack())`.
- **Two panes** (expanded and up, as the directive says): list and detail side by side with Material's spacer, resized by a `VerticalDragHandle` on pane-expansion anchors. The detail pane has no Back arrow, since the list is in view.
- **One pane:** list, then detail; Back and the detail's arrow return to the list.
- **What each pane holds:**
  - Settings: the categories, then the picked category's page. With nothing picked on two panes, the first category shows, as in Android's own settings. `Navigator.settingsSection` still owns the open section, so `openSettings(category)` callers are unchanged.
  - Library: the sections, then the section. It opens on its start section (`device.library.start`) with the list one Back away. The segmented tabs are gone.
  - Groups: the groups and automatic categories, then the group editor (content key: the group id, -1 for a new one). The editor's form and channel picker are one draft saved by one button, so they stay one column in the detail pane rather than splitting into an extra pane. The editor route and `Navigator.editGroup` are gone; an unsaved draft still asks before it is dropped.
- Margins come from the window class: 16dp compact, 24dp from medium.

## Alternatives
- **Keep Library's tabs as its one-pane form.** Six segments were already squeezed on a phone, and Material's one-pane list-detail is list then detail.
- **The Groups editor as an extra pane.** It would add a step on one pane for what is one form.
- **An empty placeholder in Settings' detail pane.** Settings always has a first category worth showing.

## Consequences
- Medium windows (600 to 839dp) get one pane in Settings where they had two, and the Library list where they had tabs.
- Switching Library sections on a phone is Back then a tap, where it was one tap on a tab.
- Inside a pane, width still sizes grids and the Queue's now-playing split; those are a pane's own content, not the layout.
- `Shell.wide` and `Sizes.settingsTwoPane` have no readers left and can go.
