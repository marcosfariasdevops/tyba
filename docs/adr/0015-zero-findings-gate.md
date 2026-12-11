# 0015: Every tool runs its standard rules and the tree holds zero findings

Status: accepted

## Context
Hundreds of warnings that nobody reads make a new one invisible, and baseline files or switched-off rules keep old findings forever and teach that findings can wait. Some tools also report things that are not bugs, and fixing those finds nothing.

## Decision
- Every tool runs with its standard rule set, minus rules that are not about bugs, and the tree holds zero findings.
- No baseline files, and no rule is turned off to fit today's code. A finding is fixed; a `@Suppress` is allowed only where no fix exists, and carries a `why:` comment.
- Each layer catches what the others cannot see: compiler, formatting, static analysis, architecture rules, tests (no mocking libraries, fakes instead), screenshot goldens, a coverage floor per module that only goes up, mutation testing and fuzzing.
- Every module is held to the same checks; a module's maturity never lightens its gate.
- The layers, their rule sets and what is switched off, with the reason, are in [docs/testing.md](../testing.md).

## Alternatives
- Baseline files or a ratchet on findings: they keep the old findings.
- Every detekt rule on: thousands of style findings and no bug found, and a threshold set to fit today's code is a baseline under another name.
- Mocking libraries: fakes exercise real behaviour.
- Fewer tools: each layer catches a kind of bug the others cannot, and Gradle caches most of them.

## Consequences
- A warning or finding in a pull request is new by definition.
- A tool upgrade that brings rules or findings fixes them in the same pull request.
- A change to a main screen's look fails `check` until its goldens are re-recorded.
- A pull request that adds code without tests in a module at its floor fails.
- Lint does not say when a dependency falls behind; [dependency floors](0018-dependency-floors.md) cover the flagged ones.
