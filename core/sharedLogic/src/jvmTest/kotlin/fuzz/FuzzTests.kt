package io.gitlab.marcosfariasdev.tyba.sharedlogic.fuzz

import com.code_intelligence.jazzer.api.FuzzedDataProvider
import com.code_intelligence.jazzer.junit.FuzzTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.openBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.parseNewPipeJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.parseNewPipeZip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.parseOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.readEpubPackage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.readFb2
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.htmlSelect
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readExtensionArchive
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.parseFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleConversionFailed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.toWebVtt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.transcriptJsonToWebVtt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.readTxtRecord
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException

private val selectors = listOf("*", "a[href]", "div > p:nth-child(2)", "img[src], source[srcset]", "ul li:not(.x)")

class HtmlSelectFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun htmlSelect(data: FuzzedDataProvider) {
        val css = selectors[data.consumeInt(0, selectors.lastIndex)]
        htmlSelect(data.consumeRemainingAsString(), css)
    }
}

class ParseFeedFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun parseFeed(data: FuzzedDataProvider) {
        rejecting(IllegalArgumentException::class) { parseFeed("https://example.com/feed", data.consumeRemainingAsString(), 1_700_000_000_000) }
    }
}

class ParseOpmlFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun parseOpml(data: FuzzedDataProvider) {
        rejecting(IllegalArgumentException::class) { parseOpml(data.consumeRemainingAsString()) }
    }
}

class DecodeBackupFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun decode(data: FuzzedDataProvider) {
        rejecting(BackupRejected::class) { runBlocking { openBackup(data.consumeRemainingAsBytes(), password = "pw", maxBytes = 1 shl 20) } }
    }
}

class ReadExtensionArchiveFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun readExtensionArchive(data: FuzzedDataProvider) {
        rejecting(ExtensionRejected::class) { readExtensionArchive(data.consumeRemainingAsBytes()) }
    }
}

class ParseNewPipeZipFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun parseNewPipeZip(data: FuzzedDataProvider) {
        rejecting(IllegalArgumentException::class, BackupRejected::class) { parseNewPipeZip(data.consumeRemainingAsBytes()) }
    }
}

class ParseIndexFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun parseIndex(data: FuzzedDataProvider) {
        rejecting(SerializationException::class, IllegalArgumentException::class) { parseIndex(data.consumeRemainingAsString()) }
    }
}

class ParseUnsignedExtensionFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun parseUnsignedExtension(data: FuzzedDataProvider) {
        val manifest = data.consumeBytes(data.consumeInt(0, 4096))
        rejecting(ExtensionRejected::class) { parseUnsignedExtension(manifest, data.consumeRemainingAsBytes()) }
    }
}

class ParseNewPipeJsonFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun parseNewPipeJson(data: FuzzedDataProvider) {
        rejecting(IllegalArgumentException::class) { parseNewPipeJson(data.consumeRemainingAsString()) }
    }
}

class ToWebVttFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun toWebVtt(data: FuzzedDataProvider) {
        val format = SubtitleFormat.entries[data.consumeInt(0, SubtitleFormat.entries.lastIndex)]
        rejecting(SubtitleConversionFailed::class) { toWebVtt(data.consumeRemainingAsString(), format) }
    }
}

class TranscriptFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun transcriptJsonToWebVtt(data: FuzzedDataProvider) {
        rejecting(SubtitleConversionFailed::class) { transcriptJsonToWebVtt(data.consumeRemainingAsString()) }
    }
}

class ParseEpubPackageFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun readEpubPackage(data: FuzzedDataProvider) {
        rejecting(BookRejected::class) { readEpubPackage(data.consumeRemainingAsBytes()).use { p -> p.spine.forEach { p.text(it) } } }
    }
}

class ParseFb2FuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun readFb2(data: FuzzedDataProvider) {
        rejecting(BookRejected::class) { readFb2(data.consumeRemainingAsBytes()) }
    }
}

class ReadTxtRecordFuzzTest {
    @FuzzTest(maxDuration = FUZZ_TIME)
    fun readTxtRecord(data: FuzzedDataProvider) {
        readTxtRecord(data.consumeRemainingAsBytes())
    }
}
