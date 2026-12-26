# why: the torrent engine's native library calls these classes by name (ADR 0028)
-keep class com.frostwire.jlibtorrent.** { *; }
# why: Telegram's native library looks its class up by name (ADR 0029)
-keep class dev.g000sha256.tdl.internal.** { *; }
