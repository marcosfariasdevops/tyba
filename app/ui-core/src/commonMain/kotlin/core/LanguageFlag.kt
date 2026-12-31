package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.allDrawableResources
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

// why: every flag in drawable/ is flag_<cc>.xml (scripts/dev/flags.sh), so the bundled set is read from the generated resource table and never drifts
private val FLAGS: Map<String, DrawableResource> = CoreRes.allDrawableResources
    .filterKeys { it.startsWith("flag_") }
    .mapKeys { it.key.removePrefix("flag_").uppercase() }

/** The ISO country codes (uppercase) whose flag is bundled. */
val bundledFlagCodes: Set<String> get() = FLAGS.keys

// why: tags whose region is not a country the reader means, or that carry no region at all
private val TAG_COUNTRY = mapOf("pt-pt" to "PT", "es-419" to "MX", "es-la" to "MX", "zh-hans" to "CN", "zh-cn" to "CN", "zh-hant" to "TW", "zh-tw" to "TW", "zh-hk" to "HK")

// why: a language left out has no country of its own, or its country's flag already stands for another language (la, eo, ca, eu, gl, cv, jv, ta, te, ti): it gets a letters badge
private val LANGUAGE_COUNTRY = mapOf(
    "en" to "US", "pt" to "BR", "es" to "ES", "zh" to "CN", "ja" to "JP", "ko" to "KR", "fr" to "FR", "de" to "DE", "it" to "IT", "ru" to "RU",
    "ar" to "SA", "hi" to "IN", "id" to "ID", "nl" to "NL", "pl" to "PL", "sv" to "SE", "th" to "TH", "tr" to "TR", "uk" to "UA", "vi" to "VN",
    "az" to "AZ", "be" to "BY", "bg" to "BG", "bn" to "BD", "cs" to "CZ", "da" to "DK", "el" to "GR", "et" to "EE", "fa" to "IR", "fi" to "FI",
    "ga" to "IE", "he" to "IL", "hr" to "HR", "hu" to "HU", "hy" to "AM", "ka" to "GE", "kk" to "KZ", "lt" to "LT", "lv" to "LV", "mn" to "MN",
    "ms" to "MY", "my" to "MM", "ne" to "NP", "no" to "NO", "nb" to "NO", "ro" to "RO", "sk" to "SK", "sl" to "SI", "sq" to "AL", "sr" to "RS",
    "tl" to "PH", "fil" to "PH", "ur" to "PK", "uz" to "UZ",
)

private const val ROMANIZED_SUFFIX = "-ro"
private const val MAX_LETTERS = 3

/** What stands for a language tag: a country's flag (a romanized tag adds an "R"), or the language's letters when no country fits. */
sealed interface FlagMark {
    data class Country(val code: String, val romanized: Boolean) : FlagMark

    data class Letters(val text: String) : FlagMark
}

/** The mark of [tag] (docs/library.md): `-ro` marks a romanized tag and resolves as its base; then a table for tags whose region is not a country, the tag's own region when its flag is bundled, the language's usual country; else the letters. */
fun flagMark(tag: String): FlagMark {
    val t = tag.replace('_', '-').lowercase()
    val romanized = t.endsWith(ROMANIZED_SUFFIX)
    val base = if (romanized) t.removeSuffix(ROMANIZED_SUFFIX) else t
    val parts = base.split('-')
    val region = parts.getOrNull(1)?.uppercase()?.takeIf { it.length == 2 && it.all(Char::isLetter) && it in FLAGS }
    val country = TAG_COUNTRY[base] ?: region ?: LANGUAGE_COUNTRY[parts[0]]
    return if (country != null && country in FLAGS) FlagMark.Country(country, romanized) else FlagMark.Letters(parts[0].take(MAX_LETTERS).uppercase())
}

/** The country whose flag stands for [tag] (docs/library.md); null when the tag gets letters instead. */
fun flagCountry(tag: String): String? = (flagMark(tag) as? FlagMark.Country)?.code

/** [tag]'s name in the app's language, with its region or script ("Portuguese (Brazil)"); the tag itself when Java does not know it. */
fun languageName(tag: String): String = languageNameInText(tag).replaceFirstChar { it.uppercase() }

/** [languageName] as it is written inside a sentence, which many languages do in lower case. */
fun languageNameInText(tag: String): String {
    val t = tag.replace('_', '-').let { if (it.equals("es-la", true)) "es-419" else it }
    return deviceLanguageNameOf(t).ifEmpty { tag }
}

/** [tag]'s mark, 3:2 with rounded corners, [height] tall: a flag (with an "R" when romanized) or the language's letters; a generic language icon for a blank tag. Decorative: the name is shown beside it. */
@Composable
fun LanguageFlag(tag: String?, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    if (tag.isNullOrBlank()) {
        Icon(Icons.Default.Translate, null, modifier.testTag("language-flag-none").size(height))
        return
    }
    when (val mark = flagMark(tag)) {
        is FlagMark.Letters -> LettersBadge(mark.text, modifier, height)

        is FlagMark.Country -> if (mark.romanized) {
            Box(modifier) {
                FlagImage(mark.code, Modifier, height)
                Text(
                    "R",
                    Modifier.align(Alignment.BottomEnd).testTag("language-flag-romanized").clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 1.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = (height.value * BADGE_TEXT).sp,
                    lineHeight = (height.value * BADGE_TEXT).sp,
                )
            }
        } else {
            FlagImage(mark.code, modifier, height)
        }
    }
}

/** The flag of an ISO 3166-1 country [code] (any case), [height] tall; the code's letters when no flag is bundled for it. Decorative. */
@Composable
fun CountryFlag(code: String, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val upper = code.uppercase()
    if (upper in FLAGS) FlagImage(upper, modifier, height) else LettersBadge(upper.take(MAX_LETTERS), modifier, height)
}

private const val BADGE_TEXT = 0.5f

@Composable
private fun FlagImage(code: String, modifier: Modifier, height: Dp) {
    val flag = FLAGS.getValue(code)
    Image(painterResource(flag), null, modifier.testTag("language-flag-$code").height(height).aspectRatio(3f / 2f).clip(MaterialTheme.shapes.extraSmall))
}

@Composable
private fun LettersBadge(text: String, modifier: Modifier, height: Dp) {
    Box(
        modifier.testTag("language-flag-letters-$text").height(height).aspectRatio(3f / 2f).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = (height.value * BADGE_TEXT).sp,
            lineHeight = (height.value * BADGE_TEXT).sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}
