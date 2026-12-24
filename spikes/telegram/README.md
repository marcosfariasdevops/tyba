# Telegram spike

Throwaway code for #1627. It runs TDLib through [tdl-coroutines](https://github.com/g000sha256/tdl-coroutines) 20.0.0 (TDLib 1.8.72) behind a draft of Tyba's own layer.

**Result: pending.** Signing in and playing needs a person's account and a network that reaches Telegram.

## Run it

Needs a JDK 17 or later and, to watch, `mpv`. The first run fetches the library and a compiler (about 180 MB), each checked by hash.

```sh
sh spikes/telegram/run.sh play              # or: play socks:127.0.0.1:1080
sh spikes/telegram/run.sh signout
```

It asks for the `api_id` and `api_hash`, the phone number, the code and the two-step password in the terminal. The key comes from `telegram.apiId` and `telegram.apiHash` in `local.properties` when they are there. Only the lines that start with `result` are worth sharing: they hold sizes and times, no name. `signout` ends the session at Telegram and deletes it from `work/`.

## Parts

- `src/main/kotlin/layer`: the draft of the layer, which names no library. `LoopbackServer.kt` stands in for #1629.
- `src/main/kotlin/tdl`: the adapter, the only file that imports the library.
- `src/main/kotlin/trial`: the commands.
- `lab/leak.sh <case>`: lists every address the process tries to reach, with `strace` and without a sign-in.

## Checked without an account, Linux x86_64, 2026-12-24

| Case | Addresses the process reached for |
|---|---|
| Direct | the system's DNS (for `dns.google`), a Telegram server |
| SOCKS5 proxy | the proxy only, which was asked for Telegram's servers by address |
| Proxy down | the proxy only |
| Blocked | none |
| Proxy, blocked, proxy | the proxy only |
| Proxy, without the offline start | the system's DNS and a Telegram server, before the proxy |

- TDLib takes a proxy only after its parameters, and connects by itself as soon as it has them. `setNetworkType(none)` sent before the parameters, and not waited for, closes that gap. Waited for, it never returns.
- Going direct, TDLib looks up `dns.google`, so it probably asks Google's DNS-over-HTTPS next. The lookup leads nowhere on the machine this ran on, so check it where Telegram can be reached.
- The library loads in 0.4 s and is ready to sign in in 0.6 s.
- The Linux library needs OpenSSL 3, zlib, libstdc++ and glibc 2.34 from the system.

| Library | Compressed | Unpacked |
|---|---|---|
| Android arm64 | 8.0 MB | 15.7 MB |
| Linux x86_64 | 15.1 MB | 41.5 MB |
| Windows x86_64, OpenSSL and zlib included | 14.4 MB | 37.9 MB |
| iPhone, before linking | 13.0 MB | 38.4 MB |

## Not tested yet

Sign-in, playing and seeking, a tunnel with `wireproxy`, the Flatpak and the AppImage, Android, Windows, R8 and ProGuard, and linking for iPhone. Android comes after Linux works with an account.
