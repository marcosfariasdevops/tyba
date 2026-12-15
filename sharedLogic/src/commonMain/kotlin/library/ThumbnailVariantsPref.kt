package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** Whether every variant's image is kept on disk once an item's variants are viewed (docs/library.md); device only. */
public val SaveThumbnailVariantsPref: Pref<Boolean> = boolPref("device.thumbnails.saveVariants", PrefScope.DEVICE, false)
