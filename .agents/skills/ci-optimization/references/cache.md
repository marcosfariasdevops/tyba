# Caches

Prefix `CACHE-`. What to cache, who writes it, and how its key is built.

### CACHE-01: Only the integration branch writes caches; pull requests restore them.

- Applies: github
- Level: must
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching

GitHub keeps a per-repository cache quota and evicts the least recently used past it, and a pull request's cache is readable only by that pull request. When every pull request saves its own copy of a build, they evict the integration branch's, and later pull requests build from nothing. Use `actions/cache/restore` everywhere and `actions/cache/save` only on a push to the integration branch when the key missed; with Gradle, `cache-read-only: ${{ github.ref != 'refs/heads/dev' }}` on `setup-gradle`.
**Pitfall:** a pull request can read its own, its base branch's and the default branch's caches. When the integration branch (`dev`) is not the default branch, pull requests into `main` (releases) see no `dev` cache.

### CACHE-06: Add up what the caches need before adding one, and keep the sum under the quota.

- Applies: github
- Level: must
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching#usage-limits-and-eviction-policy

CACHE-01 says who writes; this rule says how much fits. Sum, over the jobs that save, entry size × branches that save it × key versions still alive (an entry stays until 7 days without access). The default quota is 10 GB per repository, and past it GitHub evicts the entries with the oldest access first, whatever they cost to rebuild. Five jobs with a 1 GB dependency store each, saved by two branches, fill it: in one measured repository the shared store was evicted and a job's misses went from 0 or 1 to 3. Read the present state with `gh api repos/OWNER/NAME/actions/cache/usage` and `gh cache list --sort size_in_bytes`. To get under it, let one job save a store that the others only restore, save from one branch, or drop a cache (CACHE-03).
**Pitfall:** a sum that just fits. A lockfile change writes every entry a second time while the old ones are still alive, so leave room for that.
**Not when:** the quota was raised and its cost is accepted (usage past 10 GB is billed), or the caches live outside GitHub's cache service, which has limits of its own.

### CACHE-02: Key a cache on what invalidates it, with a restore key for the nearest older one.

- Applies: all
- Level: must
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching

`<job>-<toolchain or image tag>-<hashFiles(lockfile)>` with `restore-keys: <job>-<toolchain or image tag>-`. A toolchain change must miss (old build outputs are useless to a new compiler); a lockfile change can start from the previous entry.

### CACHE-03: Drop a cache that costs more to save and restore than it saves.

- Applies: all
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching

Compare the restore and save steps' durations (`timings.py`) with the time the cached step saves on a hit. A multi-GB build-tool cache that is never restored (a different key every run, or a branch no one reads) only burns minutes and evicts useful entries.

### CACHE-04: Cache the outputs of C and C++ compiled by build scripts with ccache, in the job's cache, at a stable path.

- Applies: rust, containers
- Level: should
- Source: https://ccache.dev/manual/latest.html

`CC="ccache gcc" CXX="ccache g++" CCACHE_DIR=<path inside the cached paths> CCACHE_MAXSIZE=1G`. A Rust build script (cxx, cxx-qt, bindgen's C) reruns on a fresh checkout's new mtimes and once per cargo command (clippy, test, doc); ccache serves the objects whose inputs did not change.
**Pitfall:** ccache hashes the working directory when debug info is on; a workspace path that changes per run makes every entry miss (set `base_dir` or keep the path stable).

### CACHE-05: Cache what is expensive to fetch and cheap to restore: toolchains, SDKs, dependency stores.

- Applies: all
- Level: should
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching

An Android SDK keyed on the script that pins it; cargo's `~/.cargo/registry` and `~/.cargo/git`; `uv`/`npm` caches through their setup actions' `cache` option. A tool built from source in CI (a harness, a CLI) is cached under the commit it was built from.
**Pitfall:** a cached tool that is never refreshed: key it on its version, or rebuild it when it is older than the minimum the repo needs.
