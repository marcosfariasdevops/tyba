# 0008: Return YouTube Dislike is a built-in, opt-in integration

Status: accepted, 2026-11-18. Amends [0007](0007-third-party-integrations.md).

## Context
YouTube hides dislike counts. [Return YouTube Dislike](https://returnyoutubedislike.com) (RYD) publishes an estimate per video id. Like SponsorBlock and DeArrow it is a public crowd service, not a content source. Unlike them it has no hash-prefix read endpoint.

## Decision
- RYD is a third built-in integration on the Third-party integrations page: off by default, with its own server URL (default `https://returnyoutubedislikeapi.com`).
- Read-only: `GET <server>/votes?videoId=<id>`. No voting: that needs RYD's user registration and a puzzle, out of scope.
- Called only for the item open in the player, never for list rows, and only for YouTube URLs (`youtubeVideoId`).
- It is the one integration that sends the full video id, because RYD has no hash-prefix endpoint. The settings page says so in plain words.
- The count is an estimate, shown next to the Dislike button. Any failure means "no count".

## Consequences
- Turning it on tells the RYD server which YouTube videos the user opens in the player.
- RYD's API is unofficial: the parser tolerates missing fields, and a shape change is an app release.
