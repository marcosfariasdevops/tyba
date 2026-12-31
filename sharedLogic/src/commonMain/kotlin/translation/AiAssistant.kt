package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** What a model said to a request of [AiAssistant]. */
public sealed interface AiAnswer {
    /** [text] as the model wrote it, which nothing has checked. */
    public data class Text(public val text: String) : AiAnswer

    public data class Failed(public val reason: TranslationFailure) : AiAnswer
}

/**
 * What the person asks of AI beside a translation (docs/library.md#translation-providers): one request to a server that translates, within the same requests of the day. Nothing of
 * it is kept in the history of translations.
 */
public interface AiAssistant {
    /**
     * The name of the provider that would answer: the one of the first kind of text that is translated by a server, before one of a kind that is off. Null while AI is off on this
     * device, that provider is not [ready][SavedProvider.ready], or none is chosen but this device, which only translates.
     */
    public val provider: Flow<String?>

    /** Asks for [task], which holds this app's own words alone, over the [text] the person wrote. While [provider] is null nothing is sent and it fails. */
    public suspend fun ask(task: String, text: String): AiAnswer
}

internal class StoredAiAssistant(private val prefs: PrefStore, private val sender: TranslationSender) : AiAssistant {
    override val provider: Flow<String?> = prefs.prefRows.filterNotNull()
        .map { rows -> rows.assistingProvider()?.takeIf { rows.read(AiEnabledPref) && it.ready }?.name }
        .distinctUntilChanged()

    override suspend fun ask(task: String, text: String): AiAnswer {
        if (!prefs.prefValue(AiEnabledPref)) return AiAnswer.Failed(TranslationFailure.NO_ANSWER)
        return when (val answer = sender.ask(ModelPrompt(task, text))) {
            is TranslationAnswer.Translated -> AiAnswer.Text(answer.result.text)
            is TranslationAnswer.Failed -> AiAnswer.Failed(answer.reason)
        }
    }
}
