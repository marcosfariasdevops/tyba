#!/bin/sh
# Sets up a machine to work on tyba, idempotently: checks that gh (GitHub's CLI) is installed and logged in, enables the hooks, installs
# tyba-gradle in ~/.local/bin, and removes what the Forgejo setup left behind (ADR 0017).
#   sh scripts/dev/setup.sh
set -eu
cd "$(dirname "$0")/../.."
bin=$HOME/.local/bin

# gh: issues, pull requests, reviews, CI logs and releases (AGENTS.md)
command -v gh >/dev/null || { echo "install gh, GitHub's CLI (dnf install gh, or https://cli.github.com), then rerun" >&2; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "gh is not logged in: run gh auth login, then rerun" >&2; exit 1; }
echo "gh: logged in"

# hooks
git config core.hooksPath scripts/hooks
echo "hooks: scripts/hooks"

# local Gradle runs one at a time (docs/build-performance.md)
mkdir -p "$bin"
if cmp -s scripts/dev/tyba-gradle "$bin/tyba-gradle"; then
  echo "tyba-gradle already installed"
else
  install -m 755 scripts/dev/tyba-gradle "$bin/tyba-gradle"
  echo "tyba-gradle installed in $bin"
fi
command -v tyba-gradle >/dev/null || echo "add $bin to PATH" >&2

# why: the Forgejo setup installed a push wrapper that polled its runner, an init script that pointed local builds at that runner's
# build cache volume, and a timer that synced with the GitLab mirror; each would now fail or point at nothing
rm -f "$bin/tyba-push" "$HOME/.gradle/init.d/tyba-shared-build-cache.init.gradle.kts"
units=$HOME/.config/systemd/user
if [ -f "$units/tyba-sync.timer" ]; then
  systemctl --user disable --now tyba-sync.timer >/dev/null 2>&1 || true
  rm -f "$units/tyba-sync.timer" "$units/tyba-sync.service"
  systemctl --user daemon-reload
  echo "tyba-sync.timer removed"
fi
