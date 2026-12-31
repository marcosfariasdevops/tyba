package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

/**
 * An image the user keeps on the device, without its bytes: a list knows of every one, and [read] loads the few it draws. [key] names this
 * state of the image: it changes when another takes its place, so a decoded copy kept under it is not drawn for the new one.
 * Equal by [key].
 */
public class KeptImage(public val key: String, private val load: suspend () -> ByteArray?) {
    /** The image's bytes, read from the device now; null once it is gone. */
    public suspend fun read(): ByteArray? = load()

    override fun equals(other: Any?): Boolean = other is KeptImage && key == other.key

    override fun hashCode(): Int = key.hashCode()

    override fun toString(): String = "KeptImage"
}
