# wg-providers: grill

Issue #255. Builds on ADR 0092 (WireGuard tunnel, #211). New ADR: 0094.

## Questions and answers

1. **Where does the tunnel apply today?** Every app request through `AppNetwork`: Ktor clients, extensions, Coil, Media3, mpv/ffmpeg via the loopback bridge. Not: device sync, mDNS, peer relay, the `Endpoint` DNS lookup. Fail closed; block switch on 3x 429/403 per host.
2. **Which providers in v1?** Mullvad and Windscribe. Obscura is out (no official API; one registered tunnel per entry+exit pair).
3. **How is the server list fetched?** The first fetch (when the provider is added) goes outside the tunnel, through the proxy/DoH settings like the endpoint lookup. Every later refresh goes through the tunnel.
4. **How does the user pick servers?** Filter by country or city; round robin, block switching and rotation pick inside the filter.
5. **Mullvad login?** By account number: the app generates the X25519 key pair (BouncyCastle, already in `sharedLogic`), gets a token (`POST /auth/v1/token`), registers the device (`POST /accounts/v1/devices`), stores private key and the returned addresses. Removing the provider deletes the device (`DELETE /accounts/v1/devices/{id}`).
6. **Windscribe login?** Import one config from Windscribe's WireGuard config generator; its PrivateKey, Address and PresharedKey are reused for every server (as Gluetun does). Username/password login is out (unofficial API).
7. **Rotation?** Three settings: switch server for each new video; switch every N minutes; random server (within the filter) at each app start. A timed switch never cuts playback: it waits until no video plays.
8. **Help page?** Two levels on the existing `HelpButton` (`sharedUI/src/commonMain/kotlin/Help.kt`): the tooltip/bottom sheet stays the overview, and an optional "Learn more" action (rich tooltip action slot; text button at the end of the sheet) opens a dedicated tunnel info page with a diagram. Other ? buttons are unchanged until they pass the action.

## Verified API facts

### Mullvad (mullvadvpn-app `mullvad-api`, live curl 2026-11-26)
- Base `https://api.mullvad.net`.
- `POST /auth/v1/token` `{"account_number":"..."}` -> `{"access_token","expiry"}`; then `Authorization: Bearer`.
- `POST /accounts/v1/devices` `{"pubkey","hijack_dns":false}` -> 201 `{id,name,pubkey,ipv4_address,ipv6_address,hijack_dns,created}`. Errors are `{"code","detail"}`; match on `code`: `MAX_DEVICES_REACHED`, `PUBKEY_IN_USE`, `INVALID_ACCOUNT`, `INVALID_ACCESS_TOKEN`, `DEVICE_NOT_FOUND`. Limit 5 devices (documented by Mullvad, not in code).
- `DELETE /accounts/v1/devices/{id}` -> 204; `GET /accounts/v1/devices`.
- Relay list `GET /public/relays/wireguard/v2` (no auth, ~157 KB): `locations` keyed `cc-city` -> `{country, city, latitude, longitude}`; `wireguard.relays[]` -> `{hostname, location, active, owned, provider, ipv4_addr_in, ipv6_addr_in, public_key, include_in_country, weight}`; `wireguard.port_ranges`; `wireguard.ipv4_gateway` 10.64.0.1 (in-tunnel DNS). ~559 relays, ~530 active. Endpoint port 51820.

### Windscribe (gluetun master, Windscribe Desktop-App source, live curl 2026-11-26)
- Server list `GET https://assets.windscribe.com/serverlist/mob-v2/1/<unix-timestamp>` (timestamp is a cache breaker), no auth, ~308 KB.
- Shape: `data[]` regions `{id, name, country_code, status, premium_only, short_name, groups[]}`; group (city) `{id, city, nick, pro, wg_pubkey, wg_endpoint, nodes[]}`; node `{hostname, ip, ip2, ip3, weight, health}`. ~75 regions, ~199 cities, ~363 nodes.
- `wg_pubkey` is per group (city), shared by its nodes. The WireGuard endpoint is the node's `ip3`; nodes without `ip3` are skipped.
- WireGuard ports: 53, 80, 123, 443, 1194 (gluetun default), 65142.
- The user's PrivateKey, Address and PresharedKey are the same for every server (gluetun wiki; gluetun only swaps peer key and endpoint). The PSK is required.
- Plan gating: region `premium_only` (62 of 75 regions are 1); per-region "Build a Plan" entitlement is not in the list. Windscribe invalidates the WireGuard key when Pro expires.
- In-tunnel DNS 10.255.255.1 (Desktop-App tests).

## Assumptions
- Windscribe: the endpoint port and DNS come from the imported config (the user picked the port in the generator); fallback 1194 and 10.255.255.1. A "Free plan" switch on the provider hides `premium_only` regions. A key that stops working shows as a failed tunnel with a hint to regenerate the config.
- One provider account at a time; imported `.conf` servers stay as a separate source. The user chooses the source (imported files or the provider).
- Provider servers use the relay's IP literal as endpoint, so they need no DNS lookup.
- Relay list cached device-only; refreshed at most once a day, through the tunnel.
- The account number and private key are device-only secrets (`device.net.tunnel.*`), never in backup or sync.
- "Each new video" means a new playback session (not a seek, quality change or resume of the same item); the switch happens before the stream is resolved and waits for the tunnel to settle.
- Current provider server is stored by hostname, not index, so a relay list refresh does not move it.
