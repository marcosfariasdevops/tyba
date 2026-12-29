package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

private const val REASON_BYTES = 256

/** The library over JNI, on the desktop and on Android. [loadNative] brings it into the process, at the first question about it. */
public class JniTinyTranslate(loadNative: () -> Unit) : TinyTranslateLibrary {
    override val available: Boolean by lazy {
        try {
            loadNative()
            true
        } catch (_: UnsatisfiedLinkError) {
            // why: a run from source without Rust and a processor the app is not built for have no library, and the rest of the app works
            false
        }
    }

    override fun load(files: List<String>, language: String, failed: (String) -> Unit): Long {
        val reason = ByteArray(REASON_BYTES)
        val model = TinyTranslateNative.load(files.map(String::encodeToByteArray).toTypedArray(), language.encodeToByteArray(), reason)
        if (model == 0L) failed(reason.decodeToString(endIndex = reason.indexOf(0)))
        return model
    }

    override fun translate(model: Long, text: String): String? = TinyTranslateNative.translate(model, text.encodeToByteArray())?.decodeToString()

    override fun free(model: Long): Unit = TinyTranslateNative.free(model)
}

/** The functions of `sharedLogic/translation/src/jni.rs`, which finds them by the names of this class and of its package. */
private object TinyTranslateNative {
    external fun load(files: Array<ByteArray>, language: ByteArray, reason: ByteArray): Long

    external fun translate(model: Long, text: ByteArray): ByteArray?

    external fun free(model: Long)
}
