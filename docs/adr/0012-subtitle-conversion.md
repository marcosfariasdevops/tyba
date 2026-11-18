# 0012: The host converts subtitles the engine cannot read

Status: accepted, 2026-11-18. Extends [0002](0002-extension-format.md).

## Context
Media3 picks a subtitle's MIME type from the URL suffix, so a Bilibili `.json` (BCC) breaks; mpv reads other formats than Media3.

## Decision
- The format of a track is `Subtitle.format` (API 1.14.0), else the URL suffix, else content sniffing.
- mpv reads vtt, srt and ass (ASS is passed untouched); Media3 reads vtt, srt and ttml. Everything else (bcc, ttml on desktop, ass on Android) is downloaded and converted to WebVTT.
- Downloads store vtt, srt and ass as they are and convert the rest.
- A track that fails to convert is passed through as before.
- Old extensions keep working: without `format` the host sniffs.
