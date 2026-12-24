# Using the pipeline

Prefix `AG-`. How the people and agents who push, review and merge use a pipeline that is already written. The other files change the workflow; these rules change habits, so they fit in a repository's contributor instructions.

All of them carry a `Basis` line (`FORMAT.md`): `Source` documents the mechanism, and `Basis` says whether the advice rests on measured runs or on reasoning from that mechanism. The measurements show what a habit cost, not what the rule saved. "The measured session" is one repository, 14 hours of parallel work, 671 runs, about 4,950 runner minutes.

"Gate" is the set of checks a merge waits for. "Integration pull request" is one whose head is a shared branch that other pull requests merge into.

## Pushing

### AG-01: Send the fixes of one review round in one push.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency
- Basis: measurement. In the measured session 69 cancelled builds took 1,271 runner minutes (26 %) and gave no answer; how many of them came from split pushes was not counted.
- Measure: runner minutes of cancelled runs, as a share of all; pushes per review round.

Every push restarts the gate, and with `cancel-in-progress` it throws away the minutes the running one has spent. Commit each fix apart, push once. Before a push or merge that restarts a long gate, wait for the second approved change when it is due within one gate's length.
**Not when:** the gate is short (waiting for a second change then costs more than a second run), the next change has no known time, or the push fixes something that blocks others.

### AG-02: Stack a branch only on a green base, and bring a base's fix into every branch above it before reading their failures.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request
- Basis: measurement. In the measured session four stacked branches ran red for the same broken test of their common base.
- Measure: failed runs whose failing test also fails on the base commit.

A pull request run checks the merge of head and base, so a red base makes every branch above it red. When the base is fixed, merge it upwards in order and push each branch once; only what still fails belongs to that branch.
**Pitfall:** rerunning the red run instead. A rerun uses the same commit as the original, so it never sees the base's fix (AG-05).
**Not when:** the base is red for a reason that cannot reach the branch (a check that the branch does not run), or the branch exists to fix the base.

## Integrating

### AG-03: Let the running gate of an integration pull request finish, and start the next one on everything merged since.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency
- Basis: measurement. In the measured session one integration pull request restarted its gate at every merge: 20 of its 29 runs were cancelled, 829 runner minutes with the package builds beside them.
- Measure: cancelled runs over all runs of the integration pull request.

Hold the merges that are ready until the gate ends, then merge them together. WF-12 makes the workflow do the same for merges that arrive anyway.
**Pitfall:** taking the finished run as the verdict for commits merged after it started. Required checks count on the latest commit only, so stop merging before the last gate.
**Not when:** the running gate has already failed, or the change that is waiting fixes what the gate will fail on: then a restart is the shorter way.

### AG-04: With several branches open, merge them into a throwaway branch and run the full gate on it early.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-a-merge-queue
- Basis: measurement. In the measured session a cheap gate per pull request left out lint, static analysis, one platform's tests and screenshots; their failures came out together in the last hour before a release.
- Measure: failures first seen on the integration branch, and the hours between the push that caused each and the run that showed it.

Branch from the integration branch, merge the open branches in, and start the full workflow by `workflow_dispatch` on that branch. Fix each failure on the branch that caused it, then delete the throwaway branch. A merge conflict there is a finding too. A merge queue does the same with temporary branches at merge time; a preview does it earlier.
**Pitfall:** taking the preview as the required check. Checks of a `workflow_dispatch` run do not satisfy one.
**Not when:** every pull request already runs the full gate and the branches touch unrelated parts, only one branch is open, or the branches are still changing so much that the result is stale before it arrives.

## Failures and stale runs

### AG-05: Read the failing log before a rerun, and rerun only a failure whose cause is outside the change.

- Applies: github
- Level: must
- Source: https://docs.github.com/en/actions/how-tos/manage-workflow-runs/re-run-workflows-and-jobs
- Basis: reasoning. A rerun uses the commit of the original run, so it can only change the result of a failure from outside the change. No saving was measured.
- Measure: runs with more than one attempt, and how many of them ended with the same failure.

`gh run view <id> --log-failed`, then `gh run rerun <id> --failed` for a runner, network or service fault, which leaves the passed jobs alone. A rerun uses the same commit, so a fault in the change fails again. Note a rerun that passes as flaky, with the test's name and the run, where the repository tracks its issues: a second note is a reason to fix the test.
**Not when:** the log is gone or empty because the runner died: rerun once, and treat a second death as a finding (memory, `timeout-minutes`).

### AG-06: Cancel your own run once its commit is no longer wanted, and never someone else's.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/actions/how-tos/manage-workflow-runs/cancel-a-workflow-run
- Basis: measurement. In the measured session one screenshot workflow ran 72 times (821 runner minutes), many of them on throwaway branches.
- Measure: runner minutes of runs that ended after their branch was deleted or their pull request closed.

`gh run cancel <id>` after abandoning a branch, closing a pull request or finding the fault locally; `cancel-in-progress` only covers a newer push to the same group. Check the run's branch and who started it first.
**Pitfall:** a run on a shared branch may be the one that fills the caches (CACHE-01) or that others wait for, even when you triggered it.
**Not when:** the run is nearly done, its remaining jobs still tell you something, or it is not yours: ask its owner.

## Review and merge

### AG-07: Review while the gate runs, and keep an approval valid for changes that a written rule names as harmless.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches
- Basis: reasoning. Two waits side by side take the longer one, not the sum, and GitHub itself dismisses a stale approval only when the diff changes. No saving was measured.
- Measure: time from the green gate to the merge, and reviews repeated on an unchanged diff.

Start both on the same push, so the wait is the longer of the two and not their sum; the findings of both then go into one push (AG-01). Write down what does not need a new review, for example a merge of the base without conflicts or regenerated files, and let a script compare the diff with the approved one. The gate still runs on the new commit.
**Pitfall:** letting the author judge what is harmless. Anything the rule does not name needs a new review.
**Not when:** the change usually fails its cheap checks (wait for those, WF-05), the repository dismisses stale approvals by policy (that setting wins), or the change touches permissions, secrets or the workflows themselves.

### AG-08: Give the merge queue one owner: authors report "ready", and one coordinator merges.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-a-merge-queue
- Basis: reasoning. AG-01 and AG-03 need someone who sees every waiting merge; the 20 cancelled runs of AG-03 are the cost of merging without that. The saving of a coordinator was not measured.
- Measure: merges into the integration branch per finished gate: near 1 with a long gate means nobody batches.

"Ready" means approved, green and up to date with the base. The coordinator picks the order, batches the merges between gates (AG-01, AG-03) and is the only one who merges. GitHub's merge queue is this owner as a feature, with a minimum group size and a wait time; use it where the repository has it.
**Not when:** a merge queue already runs, one or two people merge a few times a day, or the gate is short. A coordinator who is away blocks everyone: name a second one.
