# Settings

Settings is a categorised page, grouped under headers: Watching (Playback, Distractions), Reading (Reader), Library (Data & backup, Downloads, Updates & notifications, Extensions), Third-party integrations (Trackers, YouTube extras), Devices, App (Language, Appearance, Accessibility, Data saver, Privacy, Keyboard shortcuts on desktop) and About, which has no header.

## Sub-features

- `set-extensions`: installed extensions, each with a page showing its version, the domains it "Can reach" and its instances, plus "Install manually".
- `set-language`: the app language (System default, English, Português (Brasil), 简体中文). It applies at once.
- `set-devices`: device sync and pairing, plus "Devices can't find each other?".
- `set-shortcuts`: key bindings with recording and conflict replacement (desktop only).
- `set-about`: version, "What's new", "Open source projects".

## How to get to it (user POV)

- The gear at the top right (on desktop, a rail item), then a category from the list.

## Driving it with journey.sh

Preconditions:

- `seed showcase`, which installs Fake Channel, Fake Sources, Fake Tube and Fake Live.

- **Extension page.** Commands: `settings Extensions`, `click Fake Channel`, `expect Can reach`, `shot extension-page`.
- **Switch language.** Commands: `settings Language`, `click System default`, `click 简体中文`, `expect 语言`, `shot language-zh`. The whole UI is now in Chinese, with the top bar reading 动态 · 媒体库 · 浏览.
- **Stored.** `sql.py build/verify/<run> "SELECT value FROM settings WHERE key='device.language'"` returns `zh-CN`.
- **Shortcuts (desktop).** Commands: `settings Keyboard shortcuts`, `expect Reset all shortcuts`, `tag key-add-ToggleMute`, `expect Press keys…`.
- **Proof.** `journeys/settings-language.journey` (PASS 2026-11-22, DB row present) and `journeys/settings-shortcuts.journey` (PASS 2026-11-22).

## Gotchas

- After a language switch, every later `click` needs the translated label (for example `设置` for Settings), and `settings` looks for the gear by its English description. End the journey after switching, or switch back first.
- Recording a key chord needs a key-input command the journey runner doesn't have yet. Add one to `Journey.kt` (see SKILL.md) rather than calling into `Library`.
- Devices and pairing need a second device and the LAN. A journey only proves the screens, never a sync.
