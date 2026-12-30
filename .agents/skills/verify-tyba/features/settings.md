# Settings

Settings is a list of thirteen categories in four titled groups: Appearance & accessibility, Playback, Reading; Feed & library, Content & languages, Notifications & refresh, Sources & extensions, Integrations & trackers; Downloads & storage, Devices, sync & backup, Network; Privacy & security, About & diagnostics. docs/ui.md lists the sections of each. `settings <text>` clicks a category; a section or a page inside it takes a `click` after it.

## Sub-features

- `set-extensions`: installed extensions, each with a page showing its version, what it used, the "Addresses it may reach" and its settings, plus "Install manually".
- `set-language`: the app language (System default, English, Português (Brasil), 简体中文). It applies at once.
- `set-devices`: device sync and pairing, plus "Devices can't find each other?".
- `set-shortcuts`: key bindings with recording and conflict replacement (desktop only).
- `set-import`: a file of another app from `Backup`: the preview, the report, and what waits in Library's `To link`.
- `set-about`: "See the introduction again", version, "What's new", "Open source projects".

## How to get to it (user POV)

- The gear at the top right (on desktop, a rail item), then a category from the list.

## Driving it with journey.sh

Preconditions:

- `seed showcase`, which installs Fake Channel, Fake Sources, Fake Tube and Fake Live.

- **Extension page.** Commands: `settings Sources & extensions`, `click Installed`, `click Fake Channel`, `expect Addresses it may reach`, `shot extension-page`.
- **Switch language.** Commands: `settings Appearance & accessibility`, `click System default`, `tag language-zh-cn`, `expect 应用语言`, `shot language-zh`. The whole UI is now in Chinese, with the top bar reading 动态 · 媒体库 · 浏览.
- **Stored.** `sql.py build/verify/<run> "SELECT value FROM settings WHERE key='device.language'"` returns `zh-CN`.
- **Shortcuts (desktop).** Commands: `settings Appearance & accessibility`, `click Keyboard shortcuts`, `expect Reset all shortcuts`, `tag key-add-ToggleMute`, `expect Press keys…`.
- **Import another app's file.** Commands: `settings Devices, sync & backup`, `click Backup`, `pick newpipe.json`, `nth 2 Choose file` (the first one restores a backup), `tag foreign-import-go`, `shot report`, `tag foreign-import-done`. Mihon and Kotatsu show the mapping step instead: `tag mihon-import`. `journeys/import-other-apps.journey` does one file of each app on an empty library.
- **Proof.** `journeys/settings-language.journey` and `journeys/settings-shortcuts.journey`.

## Gotchas

- After a language switch, every later `click` needs the translated label (for example `设置` for Settings), and `settings` looks for the gear by its English description. End the journey after switching, or switch back first.
- Recording a key chord needs a key-input command the journey runner doesn't have yet. Add one to `Journey.kt` (see SKILL.md) rather than calling a repository.
- Devices and pairing need a second device and the LAN. A journey only proves the screens, never a sync.
