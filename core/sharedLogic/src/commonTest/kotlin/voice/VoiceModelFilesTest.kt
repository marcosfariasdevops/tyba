package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The voice models as the app ships them: the real manifest, through the app's own graph. */
class VoiceModelFilesTest {
    private val graph = testGraph()
    private val models = graph.get<VoiceModels>()

    private fun languages(tag: String) = assertNotNull(models.model(tag), tag).languages

    @Test fun oneModelServesPortugueseEnglishSpanishAndItalian() {
        val model = assertNotNull(models.model("pt-BR"))
        assertEquals(setOf("en", "es", "it", "pt"), model.languages)
        for (tag in listOf("en-US", "es_419", "it")) assertEquals(model, models.model(tag))
        val files = models.files(model)
        assertEquals(listOf("en-es-it-pt.tzf.gz", "silero_vad.onnx.gz"), files.map { it.name })
        assertEquals(34_138_702L, files.sumOf { it.bytes })
        assertEquals("7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20", files.first().sha256)
    }

    @Test fun aLanguageIsInOneModel() {
        val all = models.models.flatMap { it.languages }
        assertEquals(all.toSet().size, all.size)
        assertEquals(37, models.models.size)
        assertEquals(73, all.size)
        assertTrue(models.models.none { it.languages.isEmpty() })
        assertEquals(setOf("ru", "uk"), languages("ru"))
        assertEquals(setOf("km"), languages("km"))
        assertEquals(setOf("bn"), languages("bn"))
        assertEquals(setOf("fa"), languages("fa-IR"))
    }

    @Test fun aTagFindsItsModelWhateverItsRegionOrScript() {
        assertEquals(setOf("zh"), languages("zh-Hant-TW"))
        assertEquals(setOf("he"), languages("iw"))
        assertTrue("no" in languages("nb-NO"))
        assertTrue("no" in languages("nn"))
        assertEquals(setOf("ku"), languages("ckb-IQ"))
        assertEquals(setOf("ku"), languages("kmr"))
    }

    @Test fun chineseOfHongKongAndMacauIsCantonese() {
        for (tag in listOf("yue", "zh-HK", "zh_Hant_HK", "zh-hant-hk", "zh-MO")) assertEquals(setOf("yue"), languages(tag), tag)
        for (tag in listOf("zh", "zh-CN", "zh-Hant")) assertEquals(setOf("zh"), languages(tag), tag)
    }

    @Test fun whatHasNoModelIsRefused() {
        for (tag in listOf("tlh", "", "silero_vad")) assertNull(models.model(tag), tag)
        assertFailsWith<IllegalArgumentException> { models.files(VoiceModel("tlh", setOf("tlh"))) }
        assertFailsWith<IllegalArgumentException> { models.download(VoiceModel("tlh", setOf("tlh"))) }
    }

    @Test fun aFileIsAskedOfTheAppsReleaseAndThenOfItsAuthorOnHuggingFace() = assertEquals(
        listOf(
            "https://github.com/marcosfariasdevops/tyba/releases/download/speech-models-1/ja.tzf.gz",
            "https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/ja.tzf.gz",
        ),
        voiceAddresses(models.files(assertNotNull(models.model("ja"))).first()),
    )

    @Test fun theGraphHoldsOneStore() = assertSame(models, graph.get<VoiceModels>())
}
