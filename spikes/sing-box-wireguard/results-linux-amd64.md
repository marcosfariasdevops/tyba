# Results on linux-amd64, 2026-12-16

Output of measure.py with --runs 10 (see README.md for the binaries and the setup).

Host 10.0.2.15, 10 CPUs, 10 runs per engine, medians.

| Engine | Binary | Listening (ms) | First answer through the tunnel (ms) | Tyba readiness (ms) | RSS idle (MiB) | RSS after 16 MiB (MiB) | Peak RSS (MiB) |
|---|---|---|---|---|---|---|---|
| sing-box minimal | 41.6 MB | 26.6 | 31.9 | 265.8 | 39.1 | 49.0 | 49.0 |
| sing-box release | 82.0 MB | 31.5 | 33.1 | 271.5 | 55.2 | 65.7 | 65.7 |
| wireproxy | 10.4 MB | 5.6 | 7.6 | 81.8 | 13.1 | 46.7 | 46.7 |

### sing-box minimal

| Failure | Process | /readyz | Client sees | After (ms) | Last output |
|---|---|---|---|---|---|
| silent endpoint (nothing on the port) | running | n/a | timed out | 30027 | -0300 2026-12-16 20:13:24 INFO [1725122970 0ms] inbound/mixed[in]: inbound connection from 127.0.0.1:55500<br>-0300 2026-12-16 20:13:24 INFO [1725122970 0ms] inbound/mixed[in]: [tyba] inbound connection to 10.0.2.15:34347<br>-0300 2026-12-16 20:13:24 INFO [1725122970 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:34347 |
| wrong server public key | running | n/a | timed out | 30030 | -0300 2026-12-16 20:13:54 INFO [2908689457 0ms] inbound/mixed[in]: inbound connection from 127.0.0.1:49074<br>-0300 2026-12-16 20:13:54 INFO [2908689457 0ms] inbound/mixed[in]: [tyba] inbound connection to 10.0.2.15:34347<br>-0300 2026-12-16 20:13:54 INFO [2908689457 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:34347 |
| malformed private key | exited 1 | n/a | process exited with 1 | 0 | FATAL[0000] create service: initialize endpoint[0]: decode private key: illegal base64 data at input byte 3 |
| closed port behind the tunnel | running | n/a | SOCKS reply 1 (general failure) | 4 | -0300 2026-12-16 20:14:24 INFO [1085603626 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:60081<br>-0300 2026-12-16 20:14:24 INFO sing-box started (0.00s)<br>20:14:24 ERROR [1085603626 2ms] connection: open connection to 10.0.2.15:60081 using outbound/wireguard[wg]: connect tcp 10.0.2.15:60081: connection was refused |
| unknown name | running | n/a | SOCKS reply 1 (general failure) | 93 | -0300 2026-12-16 20:14:25 INFO [2852696692 93ms] dns: exchanged SOA . 86400 IN SOA a.root-servers.net. nstld.verisign-grs.com. 2026121602 1800 900 604800 86400<br>-0300 2026-12-16 20:14:25 ERROR [2852696692 93ms] dns: lookup failed for nonexistent.invalid: NXDOMAIN<br>-12-16 20:14:25 ERROR [2852696692 93ms] connection: open connection to nonexistent.invalid:80 using outbound/wireguard[wg]: lookup nonexistent.invalid: NXDOMAIN |

### sing-box release

| Failure | Process | /readyz | Client sees | After (ms) | Last output |
|---|---|---|---|---|---|
| silent endpoint (nothing on the port) | running | n/a | timed out | 30003 | -0300 2026-12-16 20:14:25 INFO [321265210 0ms] inbound/mixed[in]: [tyba] inbound connection to 10.0.2.15:34347<br>-0300 2026-12-16 20:14:25 INFO [321265210 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:34347<br>-0300 2026-12-16 20:14:25 INFO sing-box started (0.00s) |
| wrong server public key | running | n/a | timed out | 30022 | -0300 2026-12-16 20:14:55 INFO [10735203 0ms] inbound/mixed[in]: [tyba] inbound connection to 10.0.2.15:34347<br>-0300 2026-12-16 20:14:55 INFO [10735203 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:34347<br>-0300 2026-12-16 20:14:55 INFO sing-box started (0.00s) |
| malformed private key | exited 1 | n/a | process exited with 1 | 0 | FATAL[0000] create service: initialize endpoint[0]: decode private key: illegal base64 data at input byte 3 |
| closed port behind the tunnel | running | n/a | SOCKS reply 1 (general failure) | 1 | -0300 2026-12-16 20:15:25 INFO [3715765714 0ms] inbound/mixed[in]: [tyba] inbound connection to 10.0.2.15:60081<br>-0300 2026-12-16 20:15:25 INFO [3715765714 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:60081<br>20:15:25 ERROR [3715765714 1ms] connection: open connection to 10.0.2.15:60081 using outbound/wireguard[wg]: connect tcp 10.0.2.15:60081: connection was refused |
| unknown name | running | n/a | SOCKS reply 1 (general failure) | 93 | -0300 2026-12-16 20:15:25 INFO [3720693322 93ms] dns: exchanged SOA . 86400 IN SOA a.root-servers.net. nstld.verisign-grs.com. 2026121602 1800 900 604800 86400<br>-0300 2026-12-16 20:15:25 ERROR [3720693322 93ms] dns: lookup failed for nonexistent.invalid: NXDOMAIN<br>-12-16 20:15:25 ERROR [3720693322 93ms] connection: open connection to nonexistent.invalid:80 using outbound/wireguard[wg]: lookup nonexistent.invalid: NXDOMAIN |

### wireproxy

| Failure | Process | /readyz | Client sees | After (ms) | Last output |
|---|---|---|---|---|---|
| silent endpoint (nothing on the port) | running | not ready | timed out | 30005 | ERROR: 2026/12/16 20:15:50 Failed to read ping response from 1.1.1.1: i/o timeout<br>DEBUG: 2026/12/16 20:15:50 peer(O6g9…5vRE) - Sending handshake initiation<br>2026/12/16 20:15:55 Health metric request: /readyz |
| wrong server public key | running | not ready | timed out | 30015 | ERROR: 2026/12/16 20:16:25 Failed to read ping response from 1.1.1.1: i/o timeout<br>DEBUG: 2026/12/16 20:16:25 peer(UWRH…+kR4) - Sending handshake initiation<br>2026/12/16 20:16:25 Health metric request: /readyz |
| malformed private key | exited 1 | n/a | process exited with 1 | 0 | 2026/12/16 20:16:25 invalid base64 string: not-a-key |
| closed port behind the tunnel | running | not ready | SOCKS reply 5 (connection refused) | 1 | DEBUG: 2026/12/16 20:16:25 peer(O6g9…5vRE) - Received handshake response<br>2026/12/16 20:16:25 Resolving address for 10.0.2.15<br>2026/12/16 20:16:25 Health metric request: /readyz |
| unknown name | running | 200 | SOCKS reply 4 (host unreachable) | 5080 | DEBUG: 2026/12/16 20:16:30 peer(O6g9…5vRE) - Sending handshake initiation<br>DEBUG: 2026/12/16 20:16:30 peer(O6g9…5vRE) - Received handshake response<br>2026/12/16 20:16:30 Health metric request: /readyz |

