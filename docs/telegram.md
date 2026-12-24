# Telegram

How Tyba reads the Telegram channels a person picks. Why it is built this way: [ADR 0029](adr/0029-telegram-channels-built-in.md).

## The layer and the library

The app uses its own interfaces, and the adapter is the only code that imports the Telegram library. An architecture rule checks this. The contract tests run on the adapter and on the fake.

```mermaid
flowchart LR
    B["Browse, Feed, channel page"] --> L["Telegram layer"]
    P["Players"] --> S["Loopback server on 127.0.0.1"]
    D["DownloadManager"] --> L
    S --> L
    L --> A["Adapter"]
    A --> T["TDLib"]
```

- A channel is a source of its own, and an item's id is its chat and message id, the same on every device.
- The library runs only while something needs it.

## Key and session

| | API key | Session |
|---|---|---|
| What it is | The person's `api_id` and `api_hash` | The sign-in of this device |
| At rest | Sealed by `SecretVault` | Encrypted by TDLib, its key sealed by `SecretVault` |
| Device sync | Never | Never |
| Backup | Encrypted backups only | Never |
| Sign out | Stays | Ended at Telegram and deleted |

- Removing the key signs out. Changing it asks for a new sign-in.
- Neither enters a log, a crash report or diagnostics, and nor do phone numbers, codes, channel names or messages.
- TDLib does not encrypt the media it caches. The cache has a size limit, and signing out clears it.

## Network

The proxy or the tunnel is set before the first connection and on each change. When it is down, the client stays offline.

## Telegram's terms

Read on 2026-12-24, in stored copies from October 2026 of the [API terms](https://core.telegram.org/api/terms) and the page on [sponsored messages](https://core.telegram.org/api/sponsored-messages).

| Term | In Tyba | Issue |
|---|---|---|
| 1.1 Guard privacy | The two sections above | #1630 |
| 1.4 Nothing on the person's behalf, no tampering with read states | Read-only | #1630 |
| 1.5 No use for AI | No channel content reaches an AI feature | #1632 |
| 2.1 Own `api_id` | Each person's | #1631 |
| 2.2 Say that the app uses the Telegram API | The first screen and the README | #1631 |
| 2.3, 2.4 No "Telegram" in the app's name, no logo | A generic icon | #1631 |
| 3.3 Sponsored messages in channels | Below | #1634 |
| 4.2 Ten days to fix a breach, then the API may be cut off | A fix release | - |

An app that lists only a channel's media still gives access to its content, so 3.3 applies.

## Sponsored messages

- Asked for each time a channel opens, kept for 5 minutes, and shown after the last message.
- In a fullscreen video, asked for that video, and shown in order with the delays Telegram gives.
- Labelled as Telegram asks. A view is reported once the whole text was on screen, a click only when opened.
- A link outside Telegram asks first.
