# Documentation

How Tyba works today, one doc per area. What it is for: [PRD](PRD.md). Why it is built this way: [ADRs](adr/README.md). What works and what does not yet: [STATE](../STATE.md).

## Start here

- [PRD](PRD.md): scope, audience and what v1 holds
- [Architecture](../ARCHITECTURE.md): modules and their dependencies
- [Glossary](../GLOSSARY.md): the terms the code and docs use
- [Platforms](platforms.md): what Tyba runs on, how each build is made, and how the interface differs

## Find the docs for a task

| Task | Scope and behavior | Verification |
| --- | --- | --- |
| Add or change a screen | [Product principles](PRD.md#principles), [navigation](ui.md#destinations-and-navigation), [adaptive panes](ui.md#layout-of-panes), [rules for new screens](ui.md#rules-for-new-screens) | [Screen goldens](testing.md#screen-goldens), [app journeys](../.agents/skills/verify-tyba/SKILL.md#launch) |
| Change playback | [Player scope](PRD.md#player), [pipeline](player.md#pipeline), [controls](player.md#controls), [video page](player.md#video-page) | [Live verification](../.agents/skills/verify-tyba/SKILL.md#launch) |
| Change library, sync, downloads or extensions | [v1 scope](PRD.md#v1-scope) and the matching App doc below | [Which test to write](testing.md#which-test-to-write) |
| Diagnose a failure or prepare a PR | The matching App doc below and its linked ADRs | [Before you commit](testing.md#before-you-commit), [bug hunting](testing.md#hunting-a-bug), [CI procedure](../.agents/skills/tyba-flow/SKILL.md#checks) |

## App

- [Design in Penpot](design.md): the design file and the MCP server agents read it through
- [UI](ui.md): destinations, bars, panes, dialogs, the introduction, hints, Settings and the desktop shell
- [Library](library.md): shelves and series, media links, history, tracking, covers and filters
- [Player](player.md): playback, controls, the video page, subtitles, comments and live rewind
- [Reader](reader.md): comics and books
- [Voice typing](voice-typing.md): speaking into text fields, its settings and its models
- [Extensions](extensions.md): the sandbox, the API and signed repos
- [Downloads and archive](downloads.md): downloading streams and chapters, archiving what was watched
- [Torrents](torrents.md): opening, playing and sharing a torrent, and its network rules
- [Telegram](telegram.md): the channels a person picks, their key and session, and Telegram's terms
- [Translation on the device](translation.md): the translation library, its interface and how it is built
- [Speech recognition on the device](speech-recognition.md): the speech recognition library and its interface
- [Device sync](sync.md): peer-to-peer sync between a user's own devices
- [Backup and restore](backup.md): the backup format, restore and the imports of other apps' files
- [Network and cache](network.md): proxy, DNS-over-HTTPS, the WireGuard tunnel and the cache

## Home page

- [Home page](site.md): the site in `site/`, its languages, downloads and publishing

## Quality and speed

- [Testing and bug hunting](testing.md): the checks, the CI jobs and the coverage floors
- [App performance](performance.md): runtime speed and memory, measured
- [Build performance](build-performance.md): Gradle settings and the measurements behind them

## Diagrams

Flows are drawn as fenced `mermaid` blocks ([ADR 0021](adr/0021-diagrams-are-mermaid.md)); GitHub renders them, so there is nothing to build or regenerate.

- Where: in the topic doc, under the section it explains; `ARCHITECTURE.md` for module-level diagrams. No diagrams folder, no image files.
- Type: `sequenceDiagram` for messages between parties (pairing, admission), `stateDiagram-v2` for lifecycles (tunnel, sync connection), `flowchart` for decisions and data paths (routing, install checks).
- Size: one idea per diagram, at most about 15 nodes or 12 messages; split rather than grow.
- Names: the real type, table, setting and port names. No colours, themes, `classDef` or `style` set by hand, so GitHub's dark mode stays readable.
- Text: one sentence before each diagram says what it shows; the prose stays the specification, and a change to a diagrammed flow updates its diagram in the same pull request.
- Syntax, since there is no local renderer: put a label with punctuation, parentheses, slashes, colons, angle brackets, `@`, `#` or dots in double quotes (`A["wireproxy /readyz"]`) and break lines with `<br/>` inside quotes; keep semicolons and `#` out of `sequenceDiagram` messages; in `stateDiagram-v2` use ids without spaces and `state "Long name" as id` for descriptions.

## Contributing

- [Contributing](../CONTRIBUTING.md) and [AGENTS.md](../AGENTS.md) with the [tyba-flow skill](../.agents/skills/tyba-flow/SKILL.md): how work lands
- [ADR index](adr/README.md): every decision and its status. An ADR number cited before the `adr-legacy` tag refers to the old series preserved at that tag.
