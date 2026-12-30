package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

/** What the app can do about a microphone the system does not let it use. */
public interface MicrophoneAccess {
    /**
     * Has the system ask the person, where it lets an app do so, and waits for the answer. False when the person refused, now or for good, or when the
     * system asks nobody.
     */
    public suspend fun request(): Boolean

    /** Opens the system's settings where the person allows it. */
    public fun openSettings()
}
