package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * One key press with its modifiers. [key] is lower case and named as in [shortcutFor] ("k", ",", "space", "left", "f5", "?").
 * Build one from a key event with [of], which folds the shifted forms of a key ("Shift+/" is "?") into one.
 */
public data class KeyCombo(val key: String, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false) {
    /** The stored form, "ctrl+alt+shift+key". */
    public val encoded: String get() = listOfNotNull("ctrl".takeIf { ctrl }, "alt".takeIf { alt }, "shift".takeIf { shift }, key).joinToString("+")

    public val isFunctionKey: Boolean get() = key.length in 2..3 && key[0] == 'f' && key.drop(1).toIntOrNull() in 1..12

    /**
     * Whether [shortcut] may sit on this key: a player action takes any key, an app action needs Ctrl or Alt, a function key, or "?".
     * why: the player owns the plain keys while it is expanded and a text field owns them elsewhere, so a bare letter on an app action would never fire reliably.
     */
    public fun allowedFor(shortcut: Shortcut): Boolean = shortcut.player != null || ctrl || alt || isFunctionKey || key == "?"

    public companion object {
        public fun of(key: String, shift: Boolean, ctrl: Boolean, alt: Boolean = false): KeyCombo {
            val k = key.lowercase()
            return when {
                // why: "?" is Shift+/ on most layouts and its own key on others; "<" and ">" likewise
                k == "/" && shift && !ctrl && !alt -> KeyCombo("?")

                k == "?" || k == "<" || k == ">" -> KeyCombo(k, ctrl, false, alt)

                else -> KeyCombo(k, ctrl, shift, alt)
            }
        }

        /** The combo of [text] as [encoded] writes it (modifiers in any order); null when it is not one. */
        public fun parse(text: String): KeyCombo? {
            val parts = text.lowercase().split('+')
            val key = parts.last().ifEmpty { return null }
            val mods = parts.dropLast(1)
            if (mods.any { it != "ctrl" && it != "shift" && it != "alt" }) return null
            return KeyCombo(key, "ctrl" in mods, "shift" in mods, "alt" in mods)
        }
    }
}

/** The headings of the shortcut list. */
public enum class ShortcutGroup { App, Navigation, Windows, Playback, Seeking, View }

/**
 * Every action whose keys the user can change, with its default keys. [app] or [player] is what the key does; the name is what a backup stores.
 * Ctrl+K, Ctrl+L, Esc and 0-9 are [FixedShortcut]s.
 */
public enum class Shortcut(public val group: ShortcutGroup, keys: List<String>, public val app: AppShortcut? = null, public val player: PlayerAction? = null) {
    Quit(ShortcutGroup.App, listOf("ctrl+q"), AppShortcut.Quit),
    CloseWindow(ShortcutGroup.App, listOf("ctrl+w"), AppShortcut.CloseWindow),
    OpenSettings(ShortcutGroup.App, listOf("ctrl+,"), AppShortcut.OpenSettings),
    ShowShortcuts(ShortcutGroup.App, listOf("?", "ctrl+/"), AppShortcut.ShowShortcuts),
    ToggleSfw(ShortcutGroup.App, listOf("ctrl+shift+h"), AppShortcut.ToggleSfw),
    GoFeed(ShortcutGroup.Navigation, listOf("ctrl+1"), AppShortcut.GoFeed),
    GoLibrary(ShortcutGroup.Navigation, listOf("ctrl+2"), AppShortcut.GoLibrary),
    GoBrowse(ShortcutGroup.Navigation, listOf("ctrl+3"), AppShortcut.GoBrowse),
    RefreshFeed(ShortcutGroup.Navigation, listOf("ctrl+r", "f5"), AppShortcut.RefreshFeed),
    TogglePictureInPicture(ShortcutGroup.Windows, listOf("ctrl+shift+p"), AppShortcut.TogglePictureInPicture),
    ToggleMiniPlayer(ShortcutGroup.Windows, listOf("ctrl+shift+m"), AppShortcut.ToggleMiniPlayer),
    TogglePlay(ShortcutGroup.Playback, listOf("space", "k"), player = PlayerAction.TogglePlay),
    ToggleMute(ShortcutGroup.Playback, listOf("m"), player = PlayerAction.ToggleMute),
    VolumeUp(ShortcutGroup.Playback, listOf("up"), player = PlayerAction.Volume(0.05f)),
    VolumeDown(ShortcutGroup.Playback, listOf("down"), player = PlayerAction.Volume(-0.05f)),
    SpeedDown(ShortcutGroup.Playback, listOf("<", "shift+,"), player = PlayerAction.Speed(false)),
    SpeedUp(ShortcutGroup.Playback, listOf(">", "shift+."), player = PlayerAction.Speed(true)),
    Next(ShortcutGroup.Playback, listOf("shift+n"), player = PlayerAction.Next),
    Previous(ShortcutGroup.Playback, listOf("shift+p"), player = PlayerAction.Previous),
    SeekBack10(ShortcutGroup.Seeking, listOf("j"), player = PlayerAction.SeekBy(-10_000)),
    SeekForward10(ShortcutGroup.Seeking, listOf("l"), player = PlayerAction.SeekBy(10_000)),
    SeekBack5(ShortcutGroup.Seeking, listOf("left"), player = PlayerAction.SeekBy(-5_000)),
    SeekForward5(ShortcutGroup.Seeking, listOf("right"), player = PlayerAction.SeekBy(5_000)),
    FramePrevious(ShortcutGroup.Seeking, listOf(","), player = PlayerAction.FrameStep(false)),
    FrameNext(ShortcutGroup.Seeking, listOf("."), player = PlayerAction.FrameStep(true)),
    ToggleFullscreen(ShortcutGroup.View, listOf("f"), player = PlayerAction.ToggleFullscreen),
    ToggleTheater(ShortcutGroup.View, listOf("t"), player = PlayerAction.ToggleTheater),
    ToggleSubtitles(ShortcutGroup.View, listOf("c"), player = PlayerAction.ToggleSubtitles),
    ToggleStats(ShortcutGroup.View, listOf("i"), player = PlayerAction.ToggleStats),
    AddBookmark(ShortcutGroup.View, listOf("b"), player = PlayerAction.AddBookmark),
    Screenshot(ShortcutGroup.View, listOf("ctrl+s"), player = PlayerAction.Screenshot),
    ;

    public val defaults: List<KeyCombo> = keys.map { requireNotNull(KeyCombo.parse(it)) { "$name: bad default $it" } }
}

/** Keys the app handles itself and the user cannot give away: another action asking for one is told so, with no Replace. */
public enum class FixedShortcut(keys: List<String>) {
    Search(listOf("ctrl+k")),
    Lock(listOf("ctrl+l")),
    Leave(listOf("esc")),
    JumpTo(('0'..'9').map { it.toString() }),
    ;

    public val keys: List<KeyCombo> = keys.map { requireNotNull(KeyCombo.parse(it)) }
}

/** What holds a key: an action the user can change, or a [FixedShortcut]. */
public sealed interface KeyOwner {
    public data class Action(val shortcut: Shortcut) : KeyOwner
    public data class Fixed(val fixed: FixedShortcut) : KeyOwner
}

/** What [Keymap.bind] says about giving a key to an action. */
public sealed interface Bind {
    public data class Bound(val keymap: Keymap) : Bind

    /** An app action needs Ctrl or Alt (or a function key). */
    public data object NeedsModifier : Bind

    /** [owner] already holds it; [Keymap.replace] moves it when the owner is an [KeyOwner.Action]. */
    public data class Taken(val owner: KeyOwner) : Bind
}

/**
 * The keys of every [Shortcut]: the defaults, with the actions in [overrides] taking their own list instead.
 * why: only the changed actions are stored, so a shortcut added in a later version still reaches everyone who did not touch it,
 * unless one of their own keys is already on it. An empty list in [overrides] is an action with no key.
 */
public class Keymap private constructor(public val overrides: Map<Shortcut, List<KeyCombo>>) {
    private val effective: Map<Shortcut, List<KeyCombo>>
    private val holders: Map<KeyCombo, Shortcut>

    init {
        val claimed = overrides.values.flatten().toSet()
        effective = Shortcut.entries.associateWith { s -> overrides[s] ?: s.defaults.filter { it !in claimed } }
        val byKey = LinkedHashMap<KeyCombo, Shortcut>()
        for ((s, keys) in effective) {
            for (k in keys) {
                val _ = byKey.getOrPut(k) { s }
            }
        }
        holders = byKey
    }

    public fun keys(shortcut: Shortcut): List<KeyCombo> = effective.getValue(shortcut)

    /** The action [combo] triggers, if any. */
    public fun actionFor(combo: KeyCombo): Shortcut? = holders[combo]

    public fun owner(combo: KeyCombo): KeyOwner? = FixedShortcut.entries.firstOrNull { combo in it.keys }?.let { KeyOwner.Fixed(it) } ?: holders[combo]?.let { KeyOwner.Action(it) }

    /** Whether [shortcut] has the keys it ships with. */
    public fun isDefault(shortcut: Shortcut): Boolean = shortcut !in overrides

    public val isUnchanged: Boolean get() = overrides.isEmpty()

    /** [shortcut]'s keys after [combo] replaces the one at [index], or is added when [index] is null; nothing is checked. */
    private fun assign(shortcut: Shortcut, index: Int?, combo: KeyCombo): Keymap {
        val now = keys(shortcut)
        return set(shortcut, (if (index == null || index !in now.indices) now + combo else now.toMutableList().also { it[index] = combo }).distinct())
    }

    private fun set(shortcut: Shortcut, keys: List<KeyCombo>): Keymap = Keymap(if (keys == shortcut.defaults) overrides - shortcut else overrides + (shortcut to keys))

    /** Gives [combo] to [shortcut], in place of its key at [index] or added when [index] is null; says why not when it cannot. */
    public fun bind(shortcut: Shortcut, index: Int?, combo: KeyCombo): Bind {
        if (!combo.allowedFor(shortcut)) return Bind.NeedsModifier
        val owner = owner(combo)
        if (owner != null && owner != KeyOwner.Action(shortcut)) return Bind.Taken(owner)
        return Bind.Bound(assign(shortcut, index, combo))
    }

    /** As [bind], taking [combo] from the action that holds it; a [FixedShortcut] stays put. */
    public fun replace(shortcut: Shortcut, index: Int?, combo: KeyCombo): Keymap {
        val from = (owner(combo) as? KeyOwner.Action)?.shortcut?.takeIf { it != shortcut } ?: return assign(shortcut, index, combo)
        return set(from, keys(from) - combo).assign(shortcut, index, combo)
    }

    /** [shortcut] without its key at [index]. */
    public fun remove(shortcut: Shortcut, index: Int): Keymap = set(shortcut, keys(shortcut).filterIndexed { i, _ -> i != index })

    /** [shortcut] back on its default keys, which other actions give up if they took them. */
    public fun reset(shortcut: Shortcut): Keymap = Keymap(
        (overrides - shortcut).mapValues { (_, keys) -> keys.filter { it !in shortcut.defaults } }.filter { (s, keys) -> keys != s.defaults },
    )

    public fun encode(): String = Json.encodeToString(codec, overrides.entries.associate { (s, keys) -> s.name to keys.map { it.encoded } })

    override fun equals(other: Any?): Boolean = other is Keymap && other.overrides == overrides
    override fun hashCode(): Int = overrides.hashCode()

    public companion object {
        public val Default: Keymap = Keymap(emptyMap())

        /** What [encode] wrote; names and keys this version does not know are dropped. Null when [text] is not it. */
        public fun decode(text: String): Keymap? {
            val raw = runCatching { Json.decodeFromString(codec, text) }.getOrNull() ?: return null
            val known = raw.mapNotNull { (name, keys) ->
                val s = Shortcut.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                s to keys.mapNotNull(KeyCombo::parse).distinct()
            }.filter { (s, keys) -> keys != s.defaults }
            return Keymap(known.toMap())
        }

        private val codec = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
    }
}

/** The user's changed shortcuts; read it through a [Keymap], never as raw text. Backed up and synced with the settings. */
public val ShortcutsPref: Pref<Keymap> = Pref("shortcuts.bindings", PrefScope.SYNCED, Keymap.Default, Keymap::encode, Keymap::decode)
