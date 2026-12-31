package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The models as the app ships them: the real manifest, through the app's own graph. */
class ModelFilesTest {
    private val graph = testGraph()
    private val models = graph.get<DeviceModels>()

    @Test fun aPairNeedsTheCoreBothLanguagesTheInputAndTheOutput() {
        val files = models.files(ModelPair("en", "pt"))
        assertEquals(listOf("core.ttpack.gz", "en.ttpack.gz", "en_in.ttpack.gz", "pt.ttpack.gz", "pt_out.ttpack.gz"), files.map { it.name })
        assertEquals(46_682_206L, files.sumOf { it.bytes })
        assertEquals("3c018c6c600e34404f85a8b31a82ffb93d2373e8672c84a063d5e667d8221d07", files.first().sha256)
    }

    @Test fun everyLanguageHasItsThreeFiles() {
        assertEquals(82, models.languages.size)
        assertTrue("core" !in models.languages)
        val names = models.languages.flatMap { language ->
            val other = if (language == "en") "pt" else "en"
            models.files(ModelPair(language, other)) + models.files(ModelPair(other, language))
        }.map { it.name }.toSet()
        assertEquals(247, names.size)
    }

    @Test fun aTagFindsItsLanguageWhateverItsRegionOrScript() {
        assertEquals(ModelPair("en", "pt"), models.pair("en-US", "pt-BR"))
        assertEquals(ModelPair("zh", "sr"), models.pair("zh-Hant-TW", "SR_Latn"))
        assertEquals(ModelPair("yue", "id"), models.pair("yue", "in"))
        assertEquals(ModelPair("he", "no"), models.pair("iw", "nb-NO"))
        assertEquals(ModelPair("no", "tl"), models.pair("nn", "fil-PH"))
        assertEquals(ModelPair("ku", "or"), models.pair("kmr", "ory"))
    }

    @Test fun aTagWithoutAModelHasNoPair() {
        assertNull(models.pair("tlh", "pt"))
        assertNull(models.pair("en", "core"))
        assertNull(models.pair("", "pt"))
        assertNull(models.pair("pt-PT", "pt-BR"))
        assertFailsWith<IllegalArgumentException> { models.files(ModelPair("en", "tlh")) }
        assertFailsWith<IllegalArgumentException> { models.files(ModelPair("en", "en")) }
    }

    @Test fun aFileIsAskedOfTheAppsReleaseAndThenOfItsAuthors() = assertEquals(
        listOf(
            "https://github.com/marcosfariasdevops/tyba/releases/download/translation-models-1/en_in.ttpack.gz",
            "https://raw.githubusercontent.com/dkaraush/tinytranslate/7a5531ca12c0712394664dd7dc9f94d888c9a6c5/models/en_in.ttpack.gz",
        ),
        modelAddresses(assertNotNull(models.files(ModelPair("en", "pt")).find { it.name == "en_in.ttpack.gz" })),
    )

    @Test fun theGraphHoldsOneStore() = assertSame(models, graph.get<DeviceModels>())
}
