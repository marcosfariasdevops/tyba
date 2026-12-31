package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.modelFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ownCopy

internal const val CORE_MODEL = "core"
internal const val INPUT_SUFFIX = "_in"
internal const val OUTPUT_SUFFIX = "_out"
internal const val PACKED_SUFFIX = ".ttpack.gz"

/** The lines of [MODEL_FILES]. */
internal fun modelManifest(): List<ModelFile> = modelFiles(MODEL_FILES)

/** Where [file] can be fetched, the first first: the app's own copy, then the file of the models' author. */
internal fun modelAddresses(file: ModelFile): List<String> = listOf(
    ownCopy(MODEL_RELEASE, file),
    "https://raw.githubusercontent.com/dkaraush/tinytranslate/$MODEL_COMMIT/models/${file.name}",
)
