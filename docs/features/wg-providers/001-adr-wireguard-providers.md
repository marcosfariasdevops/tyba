---
id: 001.1
title: ADR 0094 WireGuard providers, PRD and glossary
wave: 001
depends_on: []
---

## Goal
Issue #255. Record the decisions of `docs/features/wg-providers/grill.md` as ADR 0094 (amends ADR 0092), add a short update to ADR 0092 pointing to it, update the PRD privacy line, and add the glossary terms. Docs only.

## Scope
In: `docs/adr/0094-wireguard-providers.md` (new), a dated update section at the end of `docs/adr/0092-wireguard-tunnel.md`, the WireGuard line in `docs/PRD.md` (section "### Privacy"), and `GLOSSARY.md`.
Not in: any code.

## Files
- `docs/adr/0094-wireguard-providers.md` (new)
- `docs/adr/0092-wireguard-tunnel.md`
- `docs/PRD.md`
- `GLOSSARY.md`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Write in plain, short sentences, in the style of ADR 0092 and 0024.

1. Create `docs/adr/0094-wireguard-providers.md` with this content. Keep the facts; light wording edits are fine.

```
# 0094: WireGuard providers

Status: accepted, 2026-11-26. Issue #255. Amends [0092](0092-wireguard-tunnel.md); keeps [0024](0024-proxy-and-dns-over-https.md).

## Context
Importing one .conf file per server is slow, and a provider has hundreds of servers. Block switching and rotation need many servers, picked near the user.

## Decision
- **Two providers: Mullvad and Windscribe.** Obscura is left out: it has no official API and registers one tunnel per entry and exit pair.
- **One provider account at a time, next to the imported files.** The user picks the source (`device.net.tunnel.source`: imported files or the provider). The switch, block switching and rotation use only the chosen source.
- **Mullvad by account number.** The app makes an X25519 key pair (BouncyCastle), gets a token (`POST https://api.mullvad.net/auth/v1/token`), registers the key as a device (`POST /accounts/v1/devices`, `hijack_dns: false`) and stores the private key, the device id and name, and the returned addresses. Removing the provider deletes the device (`DELETE /accounts/v1/devices/{id}`); a device already gone counts as deleted. Errors are matched on the API's `code` (`MAX_DEVICES_REACHED`, `INVALID_ACCOUNT`, ...). Mullvad allows 5 devices per account.
- **Windscribe by one imported config** from Windscribe's WireGuard config generator. Its PrivateKey, Address and PresharedKey are reused for every server, and only the peer key and endpoint change. The PresharedKey is required. Username and password login is left out (unofficial API).
- **Server lists.** Mullvad: `GET https://api.mullvad.net/public/relays/wireguard/v2`, active relays only, port 51820, in-tunnel DNS 10.64.0.1. A country filter skips relays with `include_in_country: false`. Windscribe: `GET https://assets.windscribe.com/serverlist/mob-v2/1/<unix seconds>`. The key is the city group's `wg_pubkey`, the endpoint is the node's `ip3` (nodes without it are skipped), and the port and DNS come from the imported config (fallback 1194 and 10.255.255.1).
- **Endpoints are IP literals**, so a provider server needs no DNS lookup.
- **The first list fetch leaves the tunnel; later ones go through it.** Adding a provider (the Mullvad account calls too) goes out through the proxy and DoH settings but never the tunnel (`AppNetwork.outsideTunnel`). After that the list is refreshed at most once a day, only through the tunnel once it is up on the provider. The list is a device-only pref (`device.net.tunnel.relays`), not a cache file. A wiped cache would otherwise leave a provider without servers, and refetching would have to leave the tunnel.
- **Filter by country or city** (`device.net.tunnel.filter`). Round robin on 3 refusals (ADR 0092) and rotation pick only inside it. A filter that matches no server fails closed: the tunnel stays on and reports that no server matches. Windscribe has a Free plan switch that hides `premium_only` regions.
- **The current provider server is stored by hostname** (`device.net.tunnel.provider.current`), so a list refresh does not move it.
- **Rotation**, each setting off by default (`device.net.tunnel.rotate.*`):
  - Each new video. A new playback session, not a seek, a quality change, the next part of the same item or a resume, moves to another server before the stream is resolved, and waits up to 20 s for it to come up.
  - Every N minutes. The switch waits until no video is open; a paused video counts as open, because stream URLs can be bound to the exit IP.
  - A random server at each app start.
  - Rotation picks a random other server inside the filter (or among the imported files), and only while the tunnel is up.
- **Secrets stay on the device.** The account number, private keys and PresharedKey live in `device.net.tunnel.*`, in plain text in the device-only table like the proxy password. They are never in a backup (not even an encrypted one) and never synced.
- **Help in two levels.** The ? (`HelpButton`) keeps its short overview and can take an optional "Learn more" action: the rich tooltip's action slot, or a text button at the end of the bottom sheet. For the tunnel it opens a dedicated page (`settings/tunnel`) with a diagram, laid out as two panes on an expanded window.

## Alternatives
- Windscribe login by username and password: rejected, the API is unofficial.
- One imported file per Windscribe server: rejected, one config already covers every server.
- Rotating under a paused video: rejected, it can break the resume.
- The relay list in the cache directory: rejected (see above).

## Consequences
- Each install uses one of the Mullvad account's 5 device slots until the provider is removed. If the delete fails, the user removes the device at mullvad.net.
- The first fetch shows the local network (or the proxy) that the app talks to Mullvad or Windscribe.
- Windscribe invalidates the key when Pro ends; the tunnel then fails and the screen suggests generating a new config.
- With the player left open and paused, a timed switch waits until it is closed.
- Requests in flight during a switch fail, as in ADR 0092.
```

Commit.

2. Append to `docs/adr/0092-wireguard-tunnel.md`:

```
## Update (2026-11-26): providers
- Besides imported files, the tunnel can use every server of one Mullvad or Windscribe account, filtered by country or city, with optional rotation. See [ADR 0094](0094-wireguard-providers.md).
```

Commit.

3. In `docs/PRD.md`, replace the bullet starting "An optional built-in WireGuard tunnel (configs imported from files)" with:
`- An optional built-in WireGuard tunnel carries the app's own traffic, switches server when a source refuses, fails closed and stays on the device. Servers come from imported config files or from one Mullvad or Windscribe account, filtered by country or city, and can change for each video, on a timer or at start. ([ADR 0092](adr/0092-wireguard-tunnel.md), [ADR 0094](adr/0094-wireguard-providers.md))`
Commit.

4. In `GLOSSARY.md`:
   - In the `**WireGuard tunnel**:` entry, change "with the configs the user imported" to "with the configs the user imported or a provider's servers".
   - Add after that entry, in the same format (bold term with colon, definition line, optional `_Avoid_:` line):
     - `**WireGuard provider**:` "A VPN service whose account gives the tunnel every server: Mullvad (by account number, the app registers this device) or Windscribe (one imported generator config). One at a time, next to the imported files; the user picks the source (ADR 0094)." `_Avoid_: VPN account, subscription`
     - `**Relay list**:` "A provider's server list (hostname, country, city, key, IP), fetched outside the tunnel when the provider is added and through it at most once a day after that; kept on the device (ADR 0094)." `_Avoid_: server cache`. Not a sync relay (ADR 0037).
     - `**Server rotation**:` "Moving the tunnel to another server inside the location filter on purpose: for each new video, every N minutes once no video is open, or at app start (ADR 0094). Not block switching, which moves after 3 refusals." `_Avoid_: hop, shuffle`
   - Commit.

## Acceptance
```sh
test -f docs/adr/0094-wireguard-providers.md
grep -q "Status: accepted, 2026-11-26. Issue #255" docs/adr/0094-wireguard-providers.md
grep -q "0094-wireguard-providers.md" docs/adr/0092-wireguard-tunnel.md
grep -q "0094-wireguard-providers.md" docs/PRD.md
grep -q "^\*\*WireGuard provider\*\*:" GLOSSARY.md
grep -q "^\*\*Relay list\*\*:" GLOSSARY.md
grep -q "^\*\*Server rotation\*\*:" GLOSSARY.md
```

## Risks
- `GLOSSARY.md` may have an ordering convention; if the entries are alphabetical, insert the new ones in order instead of after the WireGuard tunnel entry.
