# CI images and setup

Prefix `IMG-`. What a job installs before it can do its work.

### IMG-01: Install the tools into a prebuilt image, not in each job.

- Applies: containers, github, forgejo
- Level: must
- Source: https://docs.docker.com/build/cache/optimize/

A job that runs `apt-get update && apt-get install` or `dnf install` pays for mirror latency on every run, and the time is unbounded: one release job spent a quarter of an hour in `apt-get update` on one runner architecture while the same step took 30 seconds on another. Build an image with the tools (a stage per job kind), and run the job in it (`container:`), or run the tool in a container.

### IMG-02: Tag the CI image by the hash of its definition, and build it only when that tag is missing.

- Applies: containers, github, forgejo
- Level: should
- Source: https://docs.docker.com/build/ci/github-actions/cache/

`tag=$(sha256sum containers/ci.Containerfile | cut -c1-12)`; `docker manifest inspect` it, build and push only on a miss. The same tag locally (a toolbox, a dev container) keeps "passes on my machine" equal to "passes in CI".
**Pitfall:** a `COPY`/`ADD` from the build context is not in the hash: forbid it, or hash those files too.

### IMG-03: Order the image's layers from least to most often changed, and keep it lean.

- Applies: containers
- Level: should
- Source: https://docs.docker.com/build/cache/optimize/

Pull time is on every job's critical path (`Initialize containers` in `timings.py`). Drop tools no job uses any more, clean package caches in the same `RUN`, `--setopt=install_weak_deps=False` / `--no-install-recommends`. Append a new tool as a new layer so the layers above it stay cached.

### IMG-04: When the image is built in CI, give the builder a layer cache.

- Applies: containers, github
- Level: should
- Source: https://docs.docker.com/build/ci/github-actions/cache/

`docker/build-push-action` with `cache-from: type=gha` and `cache-to: type=gha,mode=max` written from the integration branch only (CACHE-01), or a registry cache.

### IMG-05: Use the setup action of the toolchain, with its cache, rather than installing it by hand.

- Applies: github
- Level: should
- Source: https://docs.gradle.org/current/userguide/github-actions.html

`actions/setup-java`, `uses: gradle/actions/setup-gradle`, `astral-sh/setup-uv` (`enable-cache`), `actions/setup-node` (`cache: npm`): each restores its own store and knows its keys.
