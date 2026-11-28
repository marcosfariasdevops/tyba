package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_br
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_cn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_de
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_es
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_fr
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_hk
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_id
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_it
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_jp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_kr
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_mx
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_nl
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_pl
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_pt
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_ru
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_sa
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_se
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_th
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_tr
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_tw
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_ua
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_us
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.flag_vn
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import java.util.Locale

private val FLAGS: Map<String, DrawableResource> = mapOf(
    "US" to Res.drawable.flag_us,
    "BR" to Res.drawable.flag_br,
    "PT" to Res.drawable.flag_pt,
    "ES" to Res.drawable.flag_es,
    "MX" to Res.drawable.flag_mx,
    "CN" to Res.drawable.flag_cn,
    "HK" to Res.drawable.flag_hk,
    "TW" to Res.drawable.flag_tw,
    "JP" to Res.drawable.flag_jp,
    "KR" to Res.drawable.flag_kr,
    "FR" to Res.drawable.flag_fr,
    "DE" to Res.drawable.flag_de,
    "IT" to Res.drawable.flag_it,
    "RU" to Res.drawable.flag_ru,
    "SA" to Res.drawable.flag_sa,
    "IN" to Res.drawable.flag_in,
    "ID" to Res.drawable.flag_id,
    "NL" to Res.drawable.flag_nl,
    "PL" to Res.drawable.flag_pl,
    "SE" to Res.drawable.flag_se,
    "TH" to Res.drawable.flag_th,
    "TR" to Res.drawable.flag_tr,
    "UA" to Res.drawable.flag_ua,
    "VN" to Res.drawable.flag_vn,
)

// why: tags whose region is not a country the reader means, or that carry no region at all
private val TAG_COUNTRY = mapOf("pt-pt" to "PT", "es-419" to "MX", "es-la" to "MX", "zh-hans" to "CN", "zh-cn" to "CN", "zh-hant" to "TW", "zh-tw" to "TW", "zh-hk" to "HK")

private val LANGUAGE_COUNTRY = mapOf(
    "en" to "US", "pt" to "BR", "es" to "ES", "zh" to "CN", "ja" to "JP", "ko" to "KR", "fr" to "FR", "de" to "DE", "it" to "IT", "ru" to "RU",
    "ar" to "SA", "hi" to "IN", "id" to "ID", "nl" to "NL", "pl" to "PL", "sv" to "SE", "th" to "TH", "tr" to "TR", "uk" to "UA", "vi" to "VN",
)

/** The country whose flag stands for [tag] (ADR 0089): a table for tags whose region is not a country, then the tag's own 2-letter region, then the language's usual country; null when unknown. */
internal fun flagCountry(tag: String): String? {
    val t = tag.replace('_', '-').lowercase()
    TAG_COUNTRY[t]?.let { return it }
    val locale = Locale.forLanguageTag(t)
    val region = locale.country
    if (region.length == 2 && region.all { it.isLetter() } && region in FLAGS) return region
    return LANGUAGE_COUNTRY[locale.language]
}

/** [tag]'s name in the app's language, with its region or script ("Portuguese (Brazil)"); the tag itself when Java does not know it. */
internal fun languageName(tag: String): String {
    val t = tag.replace('_', '-').let { if (it.equals("es-la", true)) "es-419" else it }
    return Locale.forLanguageTag(t).getDisplayName(Locale.getDefault()).ifEmpty { tag }.replaceFirstChar { it.uppercase() }
}

/** [tag]'s flag, 3:2 with rounded corners, [height] tall; a generic language icon for an unknown tag. Decorative: the name is shown beside it. */
@Composable
internal fun LanguageFlag(tag: String?, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val country = tag?.let(::flagCountry)
    val flag = country?.let { FLAGS[it] }
    if (country == null || flag == null) {
        Icon(Icons.Default.Translate, null, modifier.testTag("language-flag-none").size(height))
    } else {
        Image(painterResource(flag), null, modifier.testTag("language-flag-$country").height(height).aspectRatio(3f / 2f).clip(RoundedCornerShape(2.dp)))
    }
}
