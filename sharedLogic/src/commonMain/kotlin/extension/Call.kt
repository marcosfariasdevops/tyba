package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

/** The one text for a failure shown to the user or stored as a lastError. */
public fun Throwable.errorText(): String = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(8)
    .firstNotNullOfOrNull { t -> t.message?.trim()?.takeIf { it.isNotEmpty() && it != "null" } }
    ?: this::class.simpleName ?: "error"

/** The one "not installed" outcome. */
public fun notInstalled(source: String): ExtensionRejected = ExtensionRejected("extension not installed: $source")

/** How one item of a [SourceCalls.forEachOfSource] batch ended. */
public sealed interface CallOutcome {
    public data object Ok : CallOutcome
    public data class Failed(val error: String, val cause: Throwable? = null) : CallOutcome
    public data object NotInstalled : CallOutcome
}
