package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import okio.Path
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IndexFilesTest {
    private fun folder(index: String, text: String?): okio.Path {
        val dir = tempDirectory("index")
        if (text != null) testFile(dir, index).writeText(text)
        return dir.toOkioPath()
    }

    private fun folderWithADirectoryAsIndex(index: String): okio.Path = folder(index, null).also { (it / index).mkdirs() }

    @Test fun aChapterIndexThatCannotBeReadOrDecodedIsAbsent() {
        assertNotNull(readChapterIndex(folder(CHAPTER_INDEX, """{"pages":[]}""")))
        assertNull(readChapterIndex(folder(CHAPTER_INDEX, null)), "no file")
        assertNull(readChapterIndex(folderWithADirectoryAsIndex(CHAPTER_INDEX)), "a folder where the file should be")
        assertNull(readChapterIndex(folder(CHAPTER_INDEX, "not json")))
        assertNull(readChapterIndex(folder(CHAPTER_INDEX, """{"pages":"x"}""")), "another shape")
    }

    @Test fun aBookIndexThatCannotBeReadOrDecodedIsAbsent() {
        assertNotNull(readBookIndex(folder(BOOK_INDEX, "{}")))
        assertNull(readBookIndex(folder(BOOK_INDEX, null)), "no file")
        assertNull(readBookIndex(folderWithADirectoryAsIndex(BOOK_INDEX)), "a folder where the file should be")
        assertNull(readBookIndex(folder(BOOK_INDEX, "not json")))
        assertNull(readBookIndex(folder(BOOK_INDEX, """{"images":"x"}""")), "another shape")
    }

    @Test fun anAudiobookIndexThatCannotBeReadOrDecodedIsAbsent() {
        assertNotNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, """{"parts":[]}""")))
        assertNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, null)), "no file")
        assertNull(readAudiobookIndex(folderWithADirectoryAsIndex(AUDIOBOOK_INDEX)), "a folder where the file should be")
        assertNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, "not json")))
        assertNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, """{"parts":7}""")), "another shape")
    }
}
