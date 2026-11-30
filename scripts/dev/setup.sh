#!/bin/sh
# Sets up a machine to work on tyba, idempotently: installs tea (the Gitea and Forgejo CLI), adds its logins for the
# author account and the review bot from git's credential helper, enables the hooks, installs tyba-gradle and tyba-push
# in ~/.local/bin, points local builds at the CI runner's build cache when its volume is on this machine, and with
# --sync-timer installs the user timer that runs scripts/release/sync-public.sh every 10 minutes.
#   sh scripts/dev/setup.sh [--sync-timer]
# Env: TYBA_REVIEW_USER (default review-bot), the Forgejo account the reviewer agent posts as.
set -eu
cd "$(dirname "$0")/../.."
repo=$(pwd)
sync_timer=0
[ "${1:-}" = --sync-timer ] && sync_timer=1

TEA_VERSION=0.16.0
TEA_SHA256=9c142c8a0b31485eea2387031c1c404f12b7141075eb4ffbd7ced49441590636
bin=$HOME/.local/bin

# tea
if [ "$(tea --version 2>/dev/null | sed "s/\x1b\[[0-9;]*m//g" | sed -n 's/^Version: \([0-9.]*\).*/\1/p; s/^tea version \([0-9.]*\).*/\1/p' | head -n 1)" != "$TEA_VERSION" ]; then
  tmp=$(mktemp)
  curl -sSfL -o "$tmp" "https://dl.gitea.com/tea/$TEA_VERSION/tea-$TEA_VERSION-linux-amd64"
  echo "$TEA_SHA256  $tmp" | sha256sum -c --quiet -
  mkdir -p "$bin"
  install -m 755 "$tmp" "$bin/tea"
  rm -f "$tmp"
  echo "tea $TEA_VERSION installed in $bin"
else
  echo "tea $TEA_VERSION already installed"
fi
command -v tea >/dev/null || { echo "add $bin to PATH" >&2; export PATH="$bin:$PATH"; }

# logins: the forge from origin (http://host/owner/repo.git), tokens from git's credential helper
url=$(git remote get-url origin)
scheme=${url%%://*} rest=${url#*://}
host=${rest%%/*} owner=${rest#*/}
owner=${owner%%/*}
token_for() {
  printf 'protocol=%s\nhost=%s\nusername=%s\n\n' "$scheme" "$host" "$1" |
    GIT_TERMINAL_PROMPT=0 GIT_ASKPASS=true git credential fill 2>/dev/null | sed -n 's/^password=//p'
}
add_login() { # name user
  if tea logins list -o simple 2>/dev/null | awk '{ print $1 }' | grep -qx "$1"; then
    echo "tea login $1 already there"
    return
  fi
  token=$(token_for "$2")
  if [ -z "$token" ]; then
    echo "no token for $2@$host in git's credential helper: store one (git credential approve), then rerun" >&2
    return
  fi
  tea login add --name "$1" --url "$scheme://$host" --token "$token" >/dev/null
  echo "tea login $1 added ($2)"
}
add_login forgejo "$owner"
add_login review-bot "${TYBA_REVIEW_USER:-review-bot}"
tea login default forgejo >/dev/null 2>&1 || true

# hooks
git config core.hooksPath scripts/hooks
echo "hooks: scripts/hooks"

# local Gradle and pushes that stay out of the CI job's way (docs/build-performance.md)
mkdir -p "$bin"
for s in tyba-gradle tyba-push; do
  if cmp -s "scripts/dev/$s" "$bin/$s"; then
    echo "$s already installed"
  else
    install -m 755 "scripts/dev/$s" "$bin/$s"
    echo "$s installed in $bin"
  fi
done

# the CI runner's build cache, shared with local builds, on the machine that hosts the runner
init=$HOME/.gradle/init.d/tyba-shared-build-cache.init.gradle.kts
if volume=$(podman volume inspect forgejo-ci-cache --format '{{.Mountpoint}}' 2>/dev/null) && [ -n "$volume" ]; then
  mkdir -p "$(dirname "$init")"
  tmp=$(mktemp)
  sed "s|@BUILD_CACHE@|$volume/gradle/caches/build-cache-1|" scripts/dev/tyba-shared-build-cache.init.gradle.kts > "$tmp"
  if cmp -s "$tmp" "$init"; then
    rm -f "$tmp"
    echo "shared build cache already set"
  else
    mv "$tmp" "$init"
    echo "shared build cache: $volume/gradle/caches/build-cache-1"
  fi
else
  echo "no forgejo-ci-cache volume: local builds keep their own build cache"
fi

# GitLab mirror sync
if [ "$sync_timer" = 1 ]; then
  units=$HOME/.config/systemd/user
  mkdir -p "$units"
  cat > "$units/tyba-sync.service" <<UNIT
[Unit]
Description=Sync tyba's master, dev and tags between the local Forgejo and GitLab

[Service]
Type=oneshot
ExecStart=/bin/sh $repo/scripts/release/sync-public.sh
UNIT
  cat > "$units/tyba-sync.timer" <<UNIT
[Unit]
Description=Sync tyba with GitLab every 10 minutes

[Timer]
OnBootSec=2min
OnUnitActiveSec=10min

[Install]
WantedBy=timers.target
UNIT
  systemctl --user daemon-reload
  systemctl --user enable --now tyba-sync.timer >/dev/null
  echo "tyba-sync.timer enabled"
fi
