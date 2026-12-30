package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

public const val AUTO_CATEGORY_SETTING: String = "groups.autoCategory"

public const val VIDEO_CATEGORY_SETTING: String = "feed.videoCategories"

public val AutoCategoryPref: Pref<Boolean> = boolPref(AUTO_CATEGORY_SETTING, PrefScope.SYNCED, false)

public val VideoCategoriesPref: Pref<Boolean> = boolPref(VIDEO_CATEGORY_SETTING, PrefScope.SYNCED, false)

public enum class CategoryMode { OFF, CHANNEL, VIDEO }

/** Pause before each detail call to a source under heavy load. */
public const val HEAVY_CATEGORY_PAUSE_MILLIS: Long = 1_000
