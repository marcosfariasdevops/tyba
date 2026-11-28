---
id: 001.4
title: "Relay: refuse the relaying device's own networks and the IPv6 ranges that embed or tunnel to private addresses"
wave: 001
depends_on: []
---

## Goal
Fix the relay half of Forgejo issue #367 (end the last commit message with `Closes #367`; the extension-fetch half is in plan 001.3 with `Refs #367`). `sharedLogic/src/commonMain/kotlin/sync/Tunnel.kt`:
- `isPublicAddress` (about lines 33-58) treats any IPv6 global unicast address as public, so a peer can tunnel to a router or NAS on the relaying device's own LAN by its IPv6 GUA (against ADR 0037: only public addresses are relayed).
- It also misses IPv4-compatible `::a.b.c.d`, the local-use NAT64 prefix `64:ff9b:1::/48` (RFC 8215) and Teredo `2001::/32`.
- `relayTarget` (about lines 64-71) does not check the addresses against the device's own interface prefixes (`localNets()` in `sync/Addresses.kt`).

## Scope
In scope: the three address rules and the `localNets()` check in `relayTarget`. Not in scope: the extension fetcher (plan 001.3), the relay decision rules (`relayDecision`), ports.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/Tunnel.kt`
- `sharedLogic/src/commonMain/kotlin/sync/Addresses.kt`
- `sharedLogic/src/commonTest/kotlin/sync/TunnelTest.kt`

## Steps
1. Tests first in `TunnelTest` (red): `isPublicAddress` is false for every IPv4-compatible `::/96` address (`::a00:1`, and also `::808:808`: the form is deprecated, so it is refused rather than read as its embedded IPv4), and false for `64:ff9b:1::1` and `2001:0:4136:e378::1`; `relayTarget("nas.example", 443, lookup("2a01:db8:1:2::10"), local = listOf(LocalNet(InetAddress.getByName("2a01:db8:1:2::5"), 64, vpn = false)))` throws `TunnelException(BYE_REFUSED)`, and the same with a `/24` IPv4 LocalNet and an address inside it; an address outside every LocalNet still passes. Keep every existing assertion.
2. `isPublicAddress`, IPv6 branch: refuse when the first 12 bytes are zero (IPv4-compatible and the unspecified/loopback forms; Java already turns `::ffff:a.b.c.d` into an `Inet4Address`), when the first 6 bytes are `00 64 ff 9b 00 01` (64:ff9b:1::/48), and when the first 4 bytes are `20 01 00 00` (Teredo). Extend the KDoc list. Keep the NAT64 /96 and 6to4 embedded checks.
3. `Addresses.kt`: make `LocalNet.contains` internal (it is private now) so `Tunnel.kt` can use it; no other change.
4. `relayTarget(host, port, lookup, local: List<LocalNet> = localNets())`: after the public check, throw `TunnelException(BYE_REFUSED)` when any resolved address is inside any `local` net (a `why:` comment: a global IPv6 prefix of this device's own LAN is still this device's network). `dialPublic` keeps its signature and passes the default.
5. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.TunnelTest' --tests '*sync.AddressesTest' --tests '*sync.SourceRelayTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- `localNets()` reads the interfaces on every tunnel request; that is a few system calls, fine at relay rates. If a test machine's own interfaces make an existing `relayTarget` assertion fail, pass `local = emptyList()` in that assertion.
- A VPN interface's prefix (`LocalNet.vpn`) is also refused; a relay should never dial into its own VPN either.
- Plan 001.3 calls `isPublicAddress` from the extension DNS filter; this plan only narrows what it accepts, so the two merge in any order.
