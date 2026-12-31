package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

private const val REASON_BYTES = 256

/** The library over JNI, on the desktop and on Android. [loadNative] brings it into the process, at the first question about it. */
public class JniTinyAsr(loadNative: () -> Unit) : TinyAsrLibrary {
    override val available: Boolean by lazy {
        try {
            loadNative()
            true
        } catch (_: UnsatisfiedLinkError) {
            // why: a run from source without Rust and a processor the app is not built for have no library, and the rest of the app works
            false
        }
    }

    override fun load(speech: String, activity: String, failed: (String) -> Unit): Long = made(failed) { TinyAsrNative.load(speech.encodeToByteArray(), activity.encodeToByteArray(), it) }

    override fun open(model: Long, language: String, failed: (String) -> Unit): Long = made(failed) { TinyAsrNative.open(model, language.encodeToByteArray(), it) }

    override fun hear(session: Long, samples: FloatArray): Boolean = TinyAsrNative.hear(session, samples)

    override fun finish(session: Long): Boolean = TinyAsrNative.finish(session)

    override fun text(session: Long, committed: Boolean): String? = TinyAsrNative.text(session, committed)?.decodeToString()

    override fun close(session: Long): Unit = TinyAsrNative.close(session)

    override fun free(model: Long): Unit = TinyAsrNative.free(model)

    private fun made(failed: (String) -> Unit, make: (reason: ByteArray) -> Long): Long {
        val reason = ByteArray(REASON_BYTES)
        val made = make(reason)
        if (made == 0L) failed(reason.decodeToString(endIndex = reason.indexOf(0)))
        return made
    }
}

/** The functions of `core/sharedLogic/speech/src/jni.rs`, which finds them by the names of this class and of its package. */
private object TinyAsrNative {
    external fun load(speech: ByteArray, activity: ByteArray, reason: ByteArray): Long

    external fun open(model: Long, language: ByteArray, reason: ByteArray): Long

    external fun hear(session: Long, samples: FloatArray): Boolean

    external fun finish(session: Long): Boolean

    external fun text(session: Long, committed: Boolean): ByteArray?

    external fun close(session: Long)

    external fun free(model: Long)
}
