# Workflow shape

Prefix `WF-`. How a workflow's jobs are triggered, ordered and skipped: what decides the critical path before any build runs.

## Triggers and concurrency

### WF-01: Cancel a pull request's running run when a newer push arrives.

- Applies: github, forgejo
- Level: must
- Source: https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency

`concurrency: { group: ci-${{ github.event.pull_request.number || github.ref }}, cancel-in-progress: ${{ github.event_name == 'pull_request' }} }`.
**Pitfall:** cancelling on pushes to the integration branch too: a run that fills the cache or gates a release is then lost to the next merge. Cancel pull request runs only.
**Not when:** the pull request's head is a shared integration branch: every merge would cancel the gate (WF-12).

### WF-02: Do not run the same checks twice for one change.

- Applies: github, forgejo
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows

A pull request run and the push run after its merge check nearly the same tree. Keep the push run only where it earns its keep (it writes the caches the pull requests read, or it gates a release), and drop the pull-request-only steps from it (commit lint, secret scan over the pull request's commits). A release pull request from `dev` into `main` that `dev` already passed can skip at job level when that check is not required, or skip its steps when it is. WF-11 says how to prove that the tree is the same.

### WF-03: Skip work a change cannot affect inside the job, so a required check still reports.

- Applies: github, forgejo
- Level: must
- Source: https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/collaborating-on-repositories-with-code-quality-features/troubleshooting-required-status-checks

A workflow-level `paths:` filter leaves a required check pending forever (and on Forgejo a skipped job reports "skipped", not success). Instead, a first step decides (`git diff --name-only origin/$BASE...HEAD`) and later steps carry `if: steps.changes.outputs.run == 'true'`.
**Pitfall:** treat only an explicit "nothing to do" exit code as skip; any other failure of the detector must fail the job, or a broken script passes the gate unbuilt.

### WF-04: Build only the modules a change touches and the modules that depend on them.

- Applies: gradle, rust
- Level: should
- Source: https://docs.gradle.org/current/userguide/performance.html

Map changed paths to modules, close over reverse dependencies, run their tasks; an unknown path means "everything". With Gradle, the build cache still serves the untouched modules' outputs when a whole-project task (merged coverage, an architecture test over all sources) needs them.

### WF-11: Check one tree once on its way to a release, and reuse its verdict by tree hash.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/rest/actions/artifacts
- Basis: measurement. In one repository a release ran the full gate four times on one tree hash, about 28 minutes of waiting after the first green run.
- Measure: finished gate runs per tree hash, above one.

Pull request, push, release pull request and push can all run the full gate on identical files. `git rev-parse 'HEAD^{tree}'` in the checkout names the files whatever the commit. The gate's last job, which `needs:` every other one, uploads an artifact named `gate-<tree>`; a first step of a later run looks it up (`gh api "repos/OWNER/NAME/actions/artifacts?name=gate-<tree>"`) and skips the costly steps only when all of this holds:
- the tree hash is the same, taken from the checkout: a pull request run tests the merge commit, not the head;
- the run that uploaded it is finished with `success` and is a run of the gate's workflow in this repository (`workflow_run.head_repository_id`): a fork's run could upload any name;
- that run left no job or module out: a run narrowed by WF-03 or WF-04 records nothing.

Any other answer, an API error included, runs the gate. Skip steps, not the workflow, so a required check still reports (WF-03).
**Not when:** the result depends on more than the tree (secrets, the date, unpinned tools or images, a signing or publishing step), or the later run writes the caches that pull requests read (CACHE-01).

### WF-12: Queue, do not cancel, on the pull request of an integration branch.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency
- Basis: measurement. In one repository an integration pull request restarted its gate at every merge, and 20 of its 29 runs were cancelled.
- Measure: cancelled runs over all runs of the integration pull request.

Without `cancel-in-progress` a group keeps one run going and, by default, only the newest one pending, so each gate ends and the next one covers every merge since. Keep WF-01's group and exempt the shared heads: `cancel-in-progress: ${{ github.event_name == 'pull_request' && github.head_ref != 'dev' && !startsWith(github.head_ref, 'integration/') }}` (with the repository's own branch names).
**Pitfall:** `queue: max` keeps every pending run instead of the newest one, so the gate runs once per merge. A replaced pending run shows as cancelled although it cost nothing: leave it out when counting waste.
**Not when:** one author pushes to the branch (WF-01), or the gate is so short that a restart costs less than waiting for the old run.

### WF-13: Build packages when packaging changes, and otherwise at night and for a release.

- Applies: github, release
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule
- Basis: measurement. In one repository the package builds were the longest jobs and the only ones that queued for a runner.
- Measure: the package jobs' time and queue time against the rest of the gate, and how many of their runs changed a packaging input.

Installers and images can hold the scarcest runners. On a pull request, build them only when their inputs change: the packaging files, the dependency lockfile, the build tool's version and the workflow itself (WF-03). A `schedule` run catches the rest within a day, and the release always builds them.
**Pitfall:** `schedule` runs only on the default branch, so check out the integration branch explicitly when it is another one. Someone has to read the nightly result: a red night that nobody sees moves the failure to the release.
**Not when:** the gate tests the package itself, the package is the only product (a container image), or it builds in about the time of the other jobs.

## Job graph

### WF-05: Put the cheap checks first, so a broken change fails in seconds.

- Applies: all
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax

Commit lint, secret scan, formatting and file linters before any compile, in the same job or a job the build does not wait on. Order the rest by how often each step fails (the `failing:` lines of `timings.py`).

### WF-06: Run independent jobs side by side, and split a job only when the split does not repeat a costly setup.

- Applies: github, forgejo
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax

Each job pays for a runner, an image pull, a checkout and a cache restore. Splitting the longest job shortens the critical path; splitting a short one only adds that setup. Jobs that only compute a value for others (an image tag) can fold into the first job that needs it.

### WF-07: A job that redoes another's work only to compare results runs beside it, not after it.

- Applies: release
- Level: should
- Source: https://reproducible-builds.org/docs/recording/

A reproducibility rebuild that `needs:` the first build doubles the critical path. Run both builds in parallel and compare them in a small job that downloads both artifacts.

### WF-08: Give every job a `timeout-minutes` a little above its p90.

- Applies: github, forgejo
- Level: must
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax

The default is 360 minutes: a hung test holds a runner for six hours. Set it from the measured p90 (about 2× is enough) and revisit when `timings.py` shows the job grew.

### WF-09: Required checks that depend on another job still report when that job fails.

- Applies: github
- Level: must
- Source: https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/collaborating-on-repositories-with-code-quality-features/troubleshooting-required-status-checks

A job skipped because a job it `needs` failed counts as passing for branch protection. Run it with `if: ${{ !cancelled() }}` and let it fail on the missing input.

## Tests

### WF-10: Run the tests once per job, in parallel where the runner has cores.

- Applies: all
- Level: should
- Source: https://docs.github.com/en/actions/concepts/runners/github-hosted-runners

If coverage is the gate, the coverage run is the test run (no second plain `cargo test`/`test` task). Use the runner's cores (`pytest -n auto`, Gradle `maxParallelForks`, cargo's test threads) once tests are isolated.
**Pitfall:** more forks than the runner's memory allows: the daemon or a fork is OOM-killed and the run is slower than with one.
