package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import kotlin.concurrent.Volatile

/** An ad for tests, which keeps in [told] what its service heard of it; [fails] makes every call fail. A report asks once why, with one reason. */
public class FakeAd(
    override val title: String = "Paper Press",
    override val text: String = "Small books about the sea, posted weekly.",
    override val button: String = "View channel",
    override val url: String = "https://t.me/paperpress",
    override val ownPage: Boolean = true,
    override val picture: ByteString? = null,
    override val recommended: Boolean = false,
    override val about: List<String> = emptyList(),
    override val canBeReported: Boolean = true,
) : Ad {
    public val told: MutableList<String> = copyOnWriteList()

    @Volatile public var fails: Boolean = false

    /** What a report with a reason is answered. */
    @Volatile public var answer: AdReport = AdReport.Done
    override val shownBy: String get() = "Telegram"

    override suspend fun seen(): Unit = tell("seen")

    override suspend fun opened(): Unit = tell("opened")

    override suspend fun report(option: AdReportOption?): AdReport {
        tell("report ${option?.text.orEmpty()}".trim())
        return if (option == null) AdReport.Ask("Report", listOf(AdReportOption("1".encodeUtf8(), "Scam"))) else answer
    }

    private fun tell(what: String) {
        if (fails) throw IOException("not told")
        told += what
    }
}
