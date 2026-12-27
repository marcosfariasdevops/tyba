package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

/** What [RoutedMpvEngine] needs from libmpv: its properties, its commands and one loaded file. The platform supplies it; tests replace it. */
public interface MpvPort {
    /** The value of a property as text; null while it has none. */
    public fun get(name: String): String?

    public fun set(name: String, value: String)

    /** Runs a command line, quoted as mpv's `input.conf` is. */
    public fun command(line: String)

    /** Opens [path] in place of the loaded file. */
    public fun load(path: String)

    public fun stop()

    public fun close()
}
