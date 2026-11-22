package io.gitlab.marcosfariasdev.tyba.core.library

// TODO(#103): the layout prototypes; both prefs and the Prototypes section in Settings go once a variant is picked
// why: device.* keeps the choice out of backups and sync, since it is a trial on this device only
public const val PROTOTYPE_FEED_VIEW_SETTING: String = "device.prototype.feedView"
public const val PROTOTYPE_CHROME_SETTING: String = "device.prototype.chrome"

/** OFF is today's UI; A to D are the competing variants of one layout prototype. */
public enum class PrototypeVariant { OFF, A, B, C, D }

/** Feed app bar: the filter, layout, hide-watched and more actions collapse into one View button with an overlay. */
public val PrototypeFeedViewPref: Pref<PrototypeVariant> = enumPref(PROTOTYPE_FEED_VIEW_SETTING, PrefScope.DEVICE, PrototypeVariant.OFF)

/** Tablet chrome: how the rail and the top bar are coloured and joined. */
public val PrototypeChromePref: Pref<PrototypeVariant> = enumPref(PROTOTYPE_CHROME_SETTING, PrefScope.DEVICE, PrototypeVariant.OFF)
