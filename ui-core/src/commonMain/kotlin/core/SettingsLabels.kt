package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_extensions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_network
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_personalization
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_playlists
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_secrets
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_titles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.rating_erotica
import io.gitlab.marcosfariasdev.tyba.uicore.resources.rating_pornographic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.rating_safe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.rating_suggestive
import org.jetbrains.compose.resources.StringResource

val ContentRating.label get() = when (this) {
    ContentRating.SAFE -> CoreRes.string.rating_safe
    ContentRating.SUGGESTIVE -> CoreRes.string.rating_suggestive
    ContentRating.EROTICA -> CoreRes.string.rating_erotica
    ContentRating.PORNOGRAPHIC -> CoreRes.string.rating_pornographic
}

val BackupSection.label: StringResource get() = when (this) {
    BackupSection.TITLES -> CoreRes.string.data_section_titles
    BackupSection.HISTORY -> CoreRes.string.data_section_history
    BackupSection.PLAYLISTS -> CoreRes.string.data_section_playlists
    BackupSection.EXTENSIONS -> CoreRes.string.data_section_extensions
    BackupSection.SETTINGS -> CoreRes.string.data_section_settings
    BackupSection.PERSONALIZATION -> CoreRes.string.data_section_personalization
    BackupSection.NETWORK -> CoreRes.string.data_section_network
    BackupSection.SECRETS -> CoreRes.string.data_section_secrets
}
