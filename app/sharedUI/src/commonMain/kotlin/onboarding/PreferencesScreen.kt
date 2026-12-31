package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CONTENT_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_more_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_rating
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_rating_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_reading_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_titles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_titles_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_titles_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_titles_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_prefs_titles_other
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

// why: what most libraries of the official sources are in, offered beside the app's own language
private val OfferedLanguages = listOf("en", "es", "ja")

/**
 * The introduction's preferences (docs/ui.md): the languages read, which stand for titles and descriptions too, the language of the other
 * texts and the age limit. Each shows the setting's value, its default until something is picked, and writes only what is picked.
 */
@Composable
internal fun PreferencesScreen(page: FirstRunPage, modifier: Modifier = Modifier) {
    val prefs = koinInject<PrefStore>()
    StepPage(page, Res.string.onboarding_prefs_title, Res.string.onboarding_prefs_hint, modifier) {
        ReadingCard(prefs)
        TitlesCard(prefs)
        RatingCard(prefs)
    }
}

@Composable
private fun ReadingCard(prefs: PrefStore) {
    val reading = rememberPref(prefs, ReadingLanguagesPref)
    val kept = rememberPref(prefs, KeptLanguagesPref)
    val appTag = LocalAppLocale.current.toLanguageTag()
    val picked = readingLanguagesFor(reading.value, appTag)
    val pick = { languages: List<String> ->
        val stored = languages.joinToString(",")
        reading.set(stored)
        kept.set(stored)
    }
    var more by remember { mutableStateOf(false) }
    PreferenceCard(Res.string.onboarding_prefs_reading, Res.string.onboarding_prefs_reading_hint) {
        (listOf(LocalAppLocale.current.language) + OfferedLanguages + picked).distinct().forEach { tag ->
            val on = tag in picked
            // why: the last language stays, as in Settings
            Choice(languageName(tag), on, "reading-$tag") {
                if (!on) {
                    pick(picked + tag)
                } else if (picked.size > 1) {
                    pick(picked - tag)
                }
            }
        }
        Choice(stringResource(Res.string.onboarding_prefs_more_languages), false, "reading-more", Icons.Default.Add) { more = true }
    }
    if (more) LanguagePicker(stringResource(Res.string.onboarding_prefs_reading), CONTENT_LANGUAGES, picked, { more = false }, onChange = pick)
}

@Composable
private fun TitlesCard(prefs: PrefStore) {
    val other = rememberPref(prefs, OtherLanguagesPref)
    val legacy = rememberPref(prefs, TitlesLanguagePref)
    val rule = otherLanguagesRule(other.value, legacy.value)
    val language = rule.takeIf { it != APP_LANGUAGE && it != ORIGINAL_TEXT }
    var more by remember { mutableStateOf(false) }
    PreferenceCard(Res.string.onboarding_prefs_titles, Res.string.onboarding_prefs_titles_hint) {
        Choice(stringResource(Res.string.onboarding_prefs_titles_in, displayLanguage(LocalAppLocale.current.language)), rule == APP_LANGUAGE, "titles-app") { other.set(APP_LANGUAGE) }
        Choice(stringResource(Res.string.onboarding_prefs_titles_original), rule == ORIGINAL_TEXT, "titles-original") { other.set(ORIGINAL_TEXT) }
        Choice(
            language?.let { languageName(it) } ?: stringResource(Res.string.onboarding_prefs_titles_other),
            language != null,
            "titles-other",
            Icons.Default.Add,
        ) { more = true }
    }
    if (more) {
        LanguagePicker(stringResource(Res.string.onboarding_prefs_titles), CONTENT_LANGUAGES, language.orEmpty(), { more = false }) {
            more = false
            other.set(it)
        }
    }
}

@Composable
private fun RatingCard(prefs: PrefStore) {
    val rating = rememberPref(prefs, MaxContentRatingPref)
    PreferenceCard(Res.string.onboarding_prefs_rating, Res.string.onboarding_prefs_rating_hint) {
        ContentRating.entries.forEach { r -> Choice(stringResource(r.label), rating.value == r, "rating-${r.name}") { rating.set(r) } }
    }
}

/** One question: its [title], its [choices] as chips and the [hint] under them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferenceCard(title: StringResource, hint: StringResource, choices: @Composable () -> Unit) = Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { choices() }
        Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, tag: String, icon: ImageVector? = null, onClick: () -> Unit) = FilterChip(
    selected,
    onClick,
    { Text(label) },
    Modifier.testTag(tag),
    leadingIcon = (if (selected) Icons.Default.Check else icon)?.let { shown -> { Icon(shown, null, Modifier.size(FilterChipDefaults.IconSize)) } },
)
