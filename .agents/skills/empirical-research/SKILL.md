---
name: empirical-research
description: Research a new ask or idea against the project's principles and goals and check it by experiment before proposing or building it. Use for a new feature, an idea from the owner, a performance or bug hunt, a library or tool choice, or before an agent picks up work on its own.
---

# Empirical research

The result is a short recommendation whose every claim says how it is known. It changes no product code; building is a later step.

## Steps

1. **Ask and goal.** Restate the ask in one sentence and name the line of [project-goals](../project-goals/SKILL.md) it moves. If none, say so: it may be a missing goal, which is the owner's call.
2. **What exists.** Search the code, the docs, the ADRs, open and closed issues and pull requests, and `git log -S <name>`. What is asked for may exist, half exist, or have been removed or rejected before; a rejected idea is proposed again only with what changed.
3. **Others.** Read how two or three apps that do it solve it (start with those the owner named, such as Mihon and Stremio; licences in `AGENTS.md`). Link each page read and say which could not be opened.
4. **Principles.** Check the idea against [design-principles](../design-principles/SKILL.md). Name each conflict instead of designing around it quietly.
5. **Experiment**, the cheapest one that could prove the idea wrong:
   - speed: measure today first, then the change, at least twice each, since a run can vary by 30%;
   - a bug: reproduce it before fixing; if you cannot, say "read from the code, not reproduced" and how to check it;
   - a screen: a Penpot drawing beside the current one;
   - a library or service: a throwaway in `spikes/`;
   - always the bad cases: a huge library, a slow network, a dropped connection, a full disk, a device on the previous version.
6. **Recommend** one of build, do not build, or ask, with the form below.

## The recommendation

```
Ask: one sentence. Goal it moves: one line of project-goals.
Recommendation: build | do not build | ask, and why in two sentences.
Measured: figures with runs and commit.
Read: what the code, docs or other apps say, with links.
Guessed: what nobody has checked, and how to check it.
Principles: conflicts, or "none".
Cost and risk: size, what cannot be undone.
Owner decides: the one question, with the options.
```

A trial that does not pay is a result: close its pull request with the figures and the reason.

## Working without the owner

The three skills form a loop. Pick work by [project-goals](../project-goals/SKILL.md#choosing-work), research it here, decide by [design-principles](../design-principles/SKILL.md), then either do it or leave the owner one question and go on with other work. Stop at what the principles give the owner: a new look, a merge that needs their yes, a release, anything that cannot be undone. When the loop teaches something that will hold next time, change the principle or the goal in a pull request, tagged [inferred].
