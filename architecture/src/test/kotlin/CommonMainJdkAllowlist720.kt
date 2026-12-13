package io.gitlab.marcosfariasdev.tyba.architecture

// why: this list holds the files whose commonMain imports of java.util and java.util.concurrent still need migrating, plus java.math.BigInteger, which has no common Kotlin equivalent; #720 owns it, and the rule fails on a stale entry, so the list only shrinks
internal val commonMainJdkAllowlist720: Set<String> = setOf(
    "sharedLogic/kotlin/extension/WebViewCookies.kt",
    "sharedLogic/kotlin/library/Rss.kt",
    "sharedLogic/kotlin/player/Screenshots.kt",
    "sharedLogic/kotlin/sync/Identity.kt",
    "sharedUI/kotlin/BackupDialogs.kt",
    "sharedUI/kotlin/CrashReportsUi.kt",
    "sharedUI/kotlin/DataSettings.kt",
    "sharedUI/kotlin/WatchStatsView.kt",
)
