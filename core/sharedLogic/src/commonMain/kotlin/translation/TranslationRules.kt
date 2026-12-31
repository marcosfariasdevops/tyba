package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TranslationPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.titlesLanguagePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceHoldings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** When a kind of text of one source is translated; [SAVED] shows what is saved, and neither asks nor offers to. */
internal enum class TranslationTiming { OFF, SAVED, MANUAL, AUTO }

/**
 * The rules for one kind of text of one source. [longest] is the most characters of a text that is translated on its own, and [here] what this device has while it is the
 * [provider].
 */
internal data class TranslationRules(val policy: TranslationPolicy, val timing: TranslationTiming, val sourceOff: Boolean, val longest: Int, val provider: StoredProvider?, val here: DeviceHoldings?)

/** The rules these rows hold for [field] of the extension [extension], on a [metered] connection or not, while this device holds [here]. */
internal fun Map<String, String>.translationRules(extension: String, field: TranslatedField, metered: Boolean, here: DeviceHoldings?): TranslationRules {
    val tag = deviceLanguageTag()
    val source = read(sourceAiPref(extension))
    val target = contentLanguageFor(titlesLanguagePick(read(sourceTitlesLanguagePref(extension)), otherLanguagesRule(read(OtherLanguagesPref), read(TitlesLanguagePref))), tag)
    val provider = translatorOf(field) { here != null }
    // why: this device sends nothing, whatever the connection
    val onMetered = when (if (metered && provider?.onDevice != true) read(AiMeteredPref) else "auto") {
        "auto" -> TranslationTiming.AUTO
        "off" -> TranslationTiming.SAVED
        else -> TranslationTiming.MANUAL
    }
    val timing = when (read(field.mode)) {
        AI_MODE_AUTO -> if (source == AI_FOR_SOURCE_MANUAL) TranslationTiming.MANUAL else onMetered
        AI_MODE_MANUAL -> TranslationTiming.MANUAL
        else -> TranslationTiming.OFF
    }
    // why: a romanized pick (ja-ro) asks a source for another script of its own title, not for a translation
    val policy = TranslationPolicy(read(AiEnabledPref) && provider?.ready == true && !target.endsWith("-ro"), target, keptLanguagesFor(read(KeptLanguagesPref), tag))
    return TranslationRules(policy, timing, source == AI_FOR_SOURCE_NEVER, longest(), provider, here.takeIf { provider?.onDevice == true })
}

/** What this device has, while it is chosen for any kind of text. */
// why: the first question brings its library into the process and looks at the disk
@OptIn(ExperimentalCoroutinesApi::class)
internal fun PrefStore.holdingsInUse(device: DeviceTranslation): Flow<DeviceHoldings?> = prefRows.filterNotNull().map { rows -> TranslatedField.entries.any { rows.translatorId(it) == DEVICE_PROVIDER } }.distinctUntilChanged().flatMapLatest { if (it) device.holdings else flowOf(null) }

/** The longest text that is translated on its own, in characters ([AiLengthPref]). */
internal fun Map<String, String>.longest(): Int = read(AiLengthPref).toIntOrNull() ?: 0

/** Whether [field] of [source] may be translated now: AI is on, for this source too, and the person did not leave that kind of text to nobody. */
internal suspend fun PrefStore.translates(source: String, field: TranslatedField): Boolean = prefValue(AiEnabledPref) && translatable(source) && prefValue(sourceAiPref(parseSourceKey(source).first)) != AI_FOR_SOURCE_NEVER && prefValue(field.mode) != AI_MODE_OFF

/** Whether text of [source] may go to a model: never Telegram's, whose terms rule it out (docs/telegram.md). */
internal fun translatable(source: String): Boolean = parseSourceKey(source).first != TELEGRAM_SOURCE
