---
name: design-principles
description: The durable principles Tyba's product and engineering decisions are made by, and which decisions stay with the owner. Use before choosing between options, shaping a feature or screen, deciding whether to ask the owner, or when working without the owner present.
---

# Design principles

Read these before a decision, not after. Each is tagged by where it comes from, so a wrong reading can be corrected: **[owner]** the owner said or chose it, **[repo]** already written in the repository, **[inferred]** an agent read it from the history and the owner has not confirmed it. When the owner corrects one, edit it here in the same change.

When two principles conflict, say which one you let win and why. A decision no principle covers, with more than one reasonable answer, goes to the owner once, with a recommendation.

## Product

1. **The work comes first, the source second.** A source adds entries to a work; status, progress and lists belong to the work. [owner, [ADR 0030](../../../docs/adr/0030-a-work-holds-several-sources.md)]
2. **Every media type can be found.** A new media type or source gets a visible place in the Library; hiding it behind filters or menus is the weakness to avoid. [owner]
3. **The user's own accounts and keys.** Outside services are used with the user's key or client ID; the project ships none. [owner]
4. **Nothing leaves the device unasked.** No telemetry and no required server. [repo, [PRD](../../../docs/PRD.md#principles)] A new feature that sends something says what and where. [inferred]
5. **The app explains itself.** When it limits, waits on, blocks or rate-limits something, the user can see it in Settings, without secrets in the figures. [owner]
6. **A limit does not punish what is slow but works.** A timeout or a budget learns from the source that succeeds slowly. [owner]
7. **A choice is remembered where it was made,** such as subtitles and quality for a whole series. [owner]
8. **Languages the user reads come first,** and a language is shown with its flag and its name. [owner]
9. **Nothing starts, joins or deletes by itself** when the user could lose data, traffic or privacy by it. [inferred, from the torrent and work-joining rules]

## Interface

Material 3 rules are in [m3-compliance](../m3-compliance/SKILL.md). These are the owner's tastes on top of it.

1. **Grouped, thick surfaces over plain lists and thin bars**, as in Mihon's settings. [owner]
2. **Nothing covers content:** no scrollbar over cards, no help card across the screen, no ornament over the player. [owner]
3. **Text reflows with its pane and sits centred where it belongs,** at every width and font size. Where a check can prove it, add the check. [owner]
4. **An icon never stands alone for a meaning** the user must guess: repeat it with its name nearby, and use one word and one icon for one state everywhere. [owner]
5. **An action never outweighs the title** it sits beside. [owner]
6. **The keyboard and the search open only when asked.** [owner]
7. **A rejected look gets clearly different alternatives**, not variations of the same one. [inferred, from the Browse sources cards]

## Engineering

1. **Outside tools sit behind our own interface.** [owner, [ADR 0027](../../../docs/adr/0027-outside-tools-behind-adapters.md)]
2. **A rule a machine can check becomes a check.** A bug found once is looked for everywhere, fixed in every place, and held by a test or a lint rule. [owner]
3. **No number, no theory.** Speed, size and reliability claims carry a measurement; see [empirical-research](../empirical-research/SKILL.md). [owner]
4. **A gain that costs what the user sees is not a gain,** and a change that does not pay is reverted or closed with its figures. [inferred, from #2161, #2013, #1949]
5. **Data is never lost, and an upgrade is one way only when the owner is told.** A change to the database, sync or backup format is tested from the previous release. [inferred]

## Who decides

The owner decides, every time [owner]:

- a new or changed look: draw it in Penpot beside the current screen ([docs/design.md](../../../docs/design.md)) and wait for the yes. A bug fix or behaviour with nothing to draw does not wait;
- merging into `master`, and releasing: any new version. An agent never approves the release environment;
- merging into `dev` any change that is not low risk (below);
- merging into `dev`, whatever its risk, a change to screens or to data;
- closing issues as not planned, dropping agreed scope, and anything that cannot be undone;
- money, credentials and new outside accounts.

An agent merges into `dev` without asking [owner] when all of these hold, and then says what it merged:

- the reviewer's verdict on the head says `risk low` (a two-way door with a narrow blast radius; unsure is `high`), or the [review tier](../tyba-flow/SKILL.md#review) is `skip`;
- CI is green on that head;
- it changes no screen: nothing the user sees, its texts included [inferred];
- it changes no data: the database, the sync or backup format, stored settings, or what gets deleted or sent off the device [inferred].

When in doubt whether a change is one of these, ask. `scripts/dev/finish.sh` does not check this list, so check it before running it.

An agent decides and says what it chose [inferred]: filing an issue, branching, opening a pull request, measuring, fixing a bug, running a reversible query, and reading an ambiguous ask the most likely way.

Trade-offs the owner has made, to guide a recommendation [inferred]:

- A release that fixes something broken for everyone (the app not opening) does not wait for a fix to a slowness that loses no data; the slowness is told as a known issue.
- A release asked for "with everything" waits a little for the whole scope; a large unfinished part moves to the next one.
- Parallel agents spend usage limits: start them in small waves, only where they save time.
