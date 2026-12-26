package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** A [FileServer] that only keeps what it serves, so a test reads the file as a player would. */
public class FakeFileServer : FileServer {
    private val _files = MutableStateFlow(emptyMap<String, ArrivingFile>())
    private var count = 0

    /** What is served now, by address. */
    public val files: StateFlow<Map<String, ArrivingFile>> = _files
    override val origin: String = "http://served.test"

    override fun serve(file: ArrivingFile): ServedFile {
        val address = "$origin/${count++}"
        _files.update { it + (address to file) }
        return object : ServedFile {
            override val url = address

            override fun close() = _files.update { it - address }
        }
    }
}
