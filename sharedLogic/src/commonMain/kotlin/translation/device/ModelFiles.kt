package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

internal const val CORE_MODEL = "core"
internal const val INPUT_SUFFIX = "_in"
internal const val OUTPUT_SUFFIX = "_out"
internal const val PACKED_SUFFIX = ".ttpack.gz"

/** The lines of [MODEL_FILES]. */
internal fun modelManifest(): List<ModelFile> = MODEL_FILES.lines().map { line ->
    val (name, bytes, sha256) = line.split(' ')
    ModelFile(name, bytes.toLong(), sha256)
}

/** Where [file] can be fetched, the first first: the app's own copy, then the file of the models' author. */
internal fun modelAddresses(file: ModelFile): List<String> = listOf(
    "https://github.com/marcosfariasdevops/tyba/releases/download/$MODEL_RELEASE/${file.name}",
    "https://raw.githubusercontent.com/dkaraush/tinytranslate/$MODEL_COMMIT/models/${file.name}",
)

/** Codes that name a language whose files go by another one, from the `models.json` of the models' author. */
private val otherCodes = mapOf("fil" to "tl", "in" to "id", "iw" to "he", "kmr" to "ku", "nb" to "no", "nn" to "no", "ory" to "or")

/** The code the files of the language of [tag] go by, whether or not there are any. */
// why: the author lists zh-HK under Chinese and under Cantonese; it goes to Chinese here, as the primary subtag says
internal fun modelLanguage(tag: String): String = tag.trim().lowercase().substringBefore('-').substringBefore('_').let { otherCodes[it] ?: it }
