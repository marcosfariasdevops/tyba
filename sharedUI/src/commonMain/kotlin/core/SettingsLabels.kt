package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_network
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_personalization
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_playlists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_secrets
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_titles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_erotica
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_pornographic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_safe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_suggestive
import org.jetbrains.compose.resources.StringResource

internal val ContentRating.label get() = when (this) {
    ContentRating.SAFE -> Res.string.rating_safe
    ContentRating.SUGGESTIVE -> Res.string.rating_suggestive
    ContentRating.EROTICA -> Res.string.rating_erotica
    ContentRating.PORNOGRAPHIC -> Res.string.rating_pornographic
}

internal val BackupSection.label: StringResource get() = when (this) {
    BackupSection.TITLES -> Res.string.data_section_titles
    BackupSection.HISTORY -> Res.string.data_section_history
    BackupSection.PLAYLISTS -> Res.string.data_section_playlists
    BackupSection.EXTENSIONS -> Res.string.data_section_extensions
    BackupSection.SETTINGS -> Res.string.data_section_settings
    BackupSection.PERSONALIZATION -> Res.string.data_section_personalization
    BackupSection.NETWORK -> Res.string.data_section_network
    BackupSection.SECRETS -> Res.string.data_section_secrets
}
