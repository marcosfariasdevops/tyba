# [Description] Clickable links and in-app navigation

Issue: #14 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/14)
Branch: `feat/14-description-links`

## Goal
Links and timestamps in descriptions are tappable; links an installed extension claims open in the app (ADR 0016), others after a per-domain confirmation.

## Approach
- `:core` `LinkResolver`: asks installed extensions' `resolveUrl` in tie-break order (current item's idSpace first, then installation order), 3 s limit, per-session cache. Trusted domains are a synced pref.
- `:ui` `LinkedText`: pure `findLinks` (URLs, `www.`, `m:ss`/`h:mm:ss`), rendered as `LinkAnnotation`. A claimed video opens the item menu at the tap point with Play on top (fork B); a channel or playlist opens its page; an unclaimed link asks first.

## Steps
- [ ] core: resolver, trusted domains, tests with fake bundles
- [ ] ui: findLinks + tests
- [ ] ui: LinkedText, chooser, confirmation, wiring (player, music player, channel, posts)
- [ ] ui: Settings > Playback > Links; strings en/pt/zh
- [ ] docs: feature note, STATE.md
