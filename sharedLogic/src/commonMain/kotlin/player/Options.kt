package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

/** How many minutes the sleep timer's Extend adds. */
public const val SLEEP_EXTEND_MINUTES: Int = 5

/** A change the options menu asks of the player; [PlayerController.perform] carries it out. */
public sealed interface PlayerCommand {
    public data class SetQuality(val quality: Quality) : PlayerCommand
    public data class SetSpeed(val speed: Float) : PlayerCommand

    /** [choice]'s id "" plays the default track. */
    public data class SetAudio(val choice: AudioChoice) : PlayerCommand
    public data object SleepOff : PlayerCommand
    public data class SleepIn(val minutes: Int) : PlayerCommand
    public data object SleepAtEnd : PlayerCommand
    public data class SleepExtend(val minutes: Int) : PlayerCommand
    public data class SetAudioOnly(val on: Boolean) : PlayerCommand
    public data class SetSkipSilence(val on: Boolean) : PlayerCommand
    public data class SetNormalizeVolume(val on: Boolean) : PlayerCommand
    public data class SetLoop(val on: Boolean) : PlayerCommand
}

/** Which setting a row is; the UI names it and gives it an icon. */
public enum class OptionId { QUALITY, SPEED, AUDIO_LANGUAGE, SLEEP_TIMER, AUDIO_ONLY, SKIP_SILENCE, NORMALIZE_VOLUME, LOOP }

/** One choice of a menu row: what picking it does, and whether it is the current one. */
public data class OptionChoice(val command: PlayerCommand, val checked: Boolean)

/** One row of the player's options menu. */
public sealed interface OptionRow {
    public val id: OptionId

    /** Opens a list of [choices]. */
    public data class Menu(override val id: OptionId, val choices: List<OptionChoice>) : OptionRow

    /** A switch; [command] flips it. */
    public data class Toggle(override val id: OptionId, val on: Boolean, val command: PlayerCommand) : OptionRow
}

/** The options rows for what plays now, in menu order; only the rows that apply. */
public fun playerOptions(np: NowPlaying, c: ControlState, loop: Boolean, sleep: SleepState, skipSilence: Boolean, normalizeVolume: Boolean, audioFilters: Boolean = true): List<OptionRow> = buildList {
    if (c.qualityMenu) {
        add(
            OptionRow.Menu(
                OptionId.QUALITY,
                listOf(OptionChoice(PlayerCommand.SetQuality(Quality.Auto), np.quality == Quality.Auto)) +
                    c.qualityHeights.sortedDescending().map { h -> OptionChoice(PlayerCommand.SetQuality(Quality.Max(h)), np.quality == Quality.Max(h)) },
            ),
        )
    }
    if (c.speedMenu) add(OptionRow.Menu(OptionId.SPEED, SPEEDS.map { OptionChoice(PlayerCommand.SetSpeed(it), it == c.speed) }))
    // why: before a pick the source's original audio plays, so it is the one shown as chosen
    val audioId = np.audioLanguage ?: c.audio.firstOrNull { it.original }?.id
    if (c.audioMenu) add(OptionRow.Menu(OptionId.AUDIO_LANGUAGE, c.audio.map { OptionChoice(PlayerCommand.SetAudio(it), it.id == audioId) }))
    add(
        OptionRow.Menu(
            OptionId.SLEEP_TIMER,
            buildList {
                add(OptionChoice(PlayerCommand.SleepOff, sleep == SleepState.Off))
                SLEEP_MINUTES.forEach { add(OptionChoice(PlayerCommand.SleepIn(it), false)) }
                add(OptionChoice(PlayerCommand.SleepAtEnd, sleep == SleepState.EndOfItem))
                if (sleep is SleepState.Counting) add(OptionChoice(PlayerCommand.SleepExtend(SLEEP_EXTEND_MINUTES), false))
            },
        ),
    )
    add(OptionRow.Toggle(OptionId.AUDIO_ONLY, np.audioOnly, PlayerCommand.SetAudioOnly(!np.audioOnly)))
    if (audioFilters) {
        add(OptionRow.Toggle(OptionId.SKIP_SILENCE, skipSilence, PlayerCommand.SetSkipSilence(!skipSilence)))
        add(OptionRow.Toggle(OptionId.NORMALIZE_VOLUME, normalizeVolume, PlayerCommand.SetNormalizeVolume(!normalizeVolume)))
    }
    if (c.loopMenu) add(OptionRow.Toggle(OptionId.LOOP, loop, PlayerCommand.SetLoop(!loop)))
}
