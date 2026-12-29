---
name: project-goals
description: How success is measured for Tyba as a whole and for each subsystem, with the command or place that gives each figure. Use to choose what to work on next, to judge whether a change helped, or to report progress.
---

# Project goals

**The goal** [inferred from the [PRD](../../../docs/PRD.md); the owner to confirm]: one app where a person finds, follows and plays or reads all their media on every platform, without a server or an account, and trusts it not to lose what they saved.

A goal counts only with a measure. **[owner]** marks a target the owner set, **[repo]** one the repository enforces, **[proposed]** one an agent suggests that nobody has agreed to. Report a figure with its date, commit and how many runs it comes from. When a figure cannot be had, write "not measured", never an estimate.

## Across the project

| Goal | Measure | Target | Where |
|---|---|---|---|
| What is released works | Faults the owner finds after trying a release by its changelog | None that stops a main action [proposed] | The owner's reports [repo, `AGENTS.md`] |
| Nothing saved is lost | Upgrade from the previous release, then sync two paired devices | Nothing lost [proposed] | Run before a release that changes database, sync or backup |
| A release is complete | Files and notes on the release page, site updated | Every platform's file [repo] | GitHub release |
| Backlog trends to zero | Open issues and pull requests | Each implemented or closed [owner] | `gh api repos/marcosfariasdevops/tyba/issues` |

## Subsystems

| Subsystem | Measure | Target | Where |
|---|---|---|---|
| CI | Median and p90 wall time of the full gate on a pull request | 2x faster than at 2026-12-25, aiming at 4x [owner] | [ci-optimization](../ci-optimization/SKILL.md) ledger |
| Code health | Findings; line and branch coverage per module | Zero findings, floors only go up, 85% [repo] | [docs/testing.md](../../../docs/testing.md), `config/coverage/floors.properties` |
| Startup and screens | UI-thread CPU time and p95 frame in the perf journeys; macrobenchmarks on Android | No main screen clearly slower than the last release [proposed]; 10x wins are worth a hunt [owner] | [docs/performance.md](../../../docs/performance.md) |
| Sync | Time to pair a new device with 50, 150 and 500 follows; items lost on a dropped connection | Nothing lost; no release slower than the one before [proposed] | Two-device test |
| Player | Time to the first frame; a load that never ends | No endless spinner: it fails with Retry after a learned 20 s to 60 s (torrents and Telegram are not timed) [owner, [docs/player.md](../../../docs/player.md)] | Player tests |
| Downloads | Time per chapter; behaviour after a lost connection or a full disk | Goes on by itself once the cause is gone [proposed] | Tests |
| Extensions | Requests, refusals and response time per extension (no figures per domain yet) | The user can see why a source is slow or blocked [owner] | Settings, extension health |
| Interface | Text reflow and centring at each width and font size; M3 compliance | No clipped or stretched text [owner] | Goldens, [m3-compliance](../m3-compliance/SKILL.md) |
| Website | Screens on the site and README against the current release | Updated by each release [owner, [docs/site.md](../../../docs/site.md)] | `release` workflow |

## Not measured today

Say so when a decision rests on one of these.

- Crashes in users' hands: there is no telemetry, only reports a user shares.
- Behaviour on real hardware beyond what the owner tries, macOS and iOS in particular.
- Playback in CI: the perf journeys use a fake engine.
- Whether people find each media type: no usage data.

## Not goals

Closed as not planned, with the owner's yes: Windows on ARM (#625 to #628), and importing or exporting other apps' formats listed in #829 and #831 to #833. Reopen only on the owner's ask. [owner]

## Choosing work

With no instruction from the owner, take in this order [inferred, from the order used since the backlog review of 2026-12-25]: failures and security, then screens, then tests and upkeep, then new features by milestone. Data loss and "the app does not start" go before all of it.
