# Failure reporting on linux-amd64, 2026-12-16

Output of measure.py with --failures-only --client-timeout 200 --log-level debug (see README.md for the binaries and the setup).

Host 10.0.2.15, 10 CPUs, failures only; client timeout 200 s, sing-box log level debug.

### sing-box minimal

| Failure | Process | /readyz | Client sees | After (ms) | Last output |
|---|---|---|---|---|---|
| silent endpoint (nothing on the port) | running | n/a | SOCKS reply 1 (general failure) | 127011 | -0300 2026-12-16 20:30:09 DEBUG endpoint/wireguard[wg]: peer(vCRL…ch1U) - handshake did not complete after 5 seconds, retrying (try 13)<br>-0300 2026-12-16 20:30:09 DEBUG endpoint/wireguard[wg]: peer(vCRL…ch1U) - sending handshake initiation<br>16 20:30:11 ERROR [820973825 2m7s] connection: open connection to 10.0.2.15:35485 using outbound/wireguard[wg]: connect tcp 10.0.2.15:35485: operation timed out |
| wrong server public key | running | n/a | SOCKS reply 1 (general failure) | 127008 | -0300 2026-12-16 20:32:16 DEBUG endpoint/wireguard[wg]: peer(kY55…L10M) - handshake did not complete after 5 seconds, retrying (try 13)<br>-0300 2026-12-16 20:32:16 DEBUG endpoint/wireguard[wg]: peer(kY55…L10M) - sending handshake initiation<br>6 20:32:18 ERROR [2533937412 2m7s] connection: open connection to 10.0.2.15:35485 using outbound/wireguard[wg]: connect tcp 10.0.2.15:35485: operation timed out |
| malformed private key | exited 1 | n/a | process exited with 1 | 0 | FATAL[0000] create service: initialize endpoint[0]: decode private key: illegal base64 data at input byte 3 |
| closed port behind the tunnel | running | n/a | SOCKS reply 1 (general failure) | 2 | -0300 2026-12-16 20:32:18 INFO [2342889092 0ms] inbound/mixed[in]: [tyba] inbound connection to 10.0.2.15:45415<br>-0300 2026-12-16 20:32:18 INFO [2342889092 0ms] endpoint/wireguard[wg]: outbound connection to 10.0.2.15:45415<br>20:32:18 ERROR [2342889092 1ms] connection: open connection to 10.0.2.15:45415 using outbound/wireguard[wg]: connect tcp 10.0.2.15:45415: connection was refused |
| unknown name | running | n/a | SOCKS reply 1 (general failure) | 80 | -0300 2026-12-16 20:32:18 INFO [2154264098 79ms] dns: exchanged SOA . 86400 IN SOA a.root-servers.net. nstld.verisign-grs.com. 2026121602 1800 900 604800 86400<br>-0300 2026-12-16 20:32:18 ERROR [2154264098 79ms] dns: lookup failed for nonexistent.invalid: NXDOMAIN<br>-12-16 20:32:18 ERROR [2154264098 79ms] connection: open connection to nonexistent.invalid:80 using outbound/wireguard[wg]: lookup nonexistent.invalid: NXDOMAIN |

### wireproxy

| Failure | Process | /readyz | Client sees | After (ms) | Last output |
|---|---|---|---|---|---|
| silent endpoint (nothing on the port) | running | not ready | SOCKS reply 4 (host unreachable) | 127009 | ERROR: 2026/12/16 20:34:23 Failed to read ping response from 1.1.1.1: i/o timeout<br>DEBUG: 2026/12/16 20:34:23 peer(vCRL…ch1U) - Sending handshake initiation<br>2026/12/16 20:34:25 Health metric request: /readyz |
| wrong server public key | running | not ready | SOCKS reply 4 (host unreachable) | 127011 | ERROR: 2026/12/16 20:36:30 Failed to read ping response from 1.1.1.1: i/o timeout<br>DEBUG: 2026/12/16 20:36:30 peer(kY55…L10M) - Sending handshake initiation<br>2026/12/16 20:36:32 Health metric request: /readyz |
| malformed private key | exited 1 | n/a | process exited with 1 | 0 | 2026/12/16 20:36:32 invalid base64 string: not-a-key |
| closed port behind the tunnel | running | not ready | SOCKS reply 5 (connection refused) | 3 | 2026/12/16 20:36:32 Resolving address for 10.0.2.15<br>DEBUG: 2026/12/16 20:36:32 peer(vCRL…ch1U) - Received handshake response<br>2026/12/16 20:36:32 Health metric request: /readyz |
| unknown name | running | 200 | SOCKS reply 4 (host unreachable) | 5085 | ERROR: 2026/12/16 20:36:37 Failed to read ping response from 1.1.1.1: i/o timeout<br>DEBUG: 2026/12/16 20:36:37 peer(vCRL…ch1U) - Received handshake response<br>2026/12/16 20:36:37 Health metric request: /readyz |
