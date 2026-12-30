package io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels

/** The files of one kind of models as one release of them has it; [name] is also the tag of the app's own copy. */
internal data class ModelRelease(
    val name: String,
    val files: List<ModelFile>,
    /** Those of [files] that every download needs, which go with the last of the others. */
    val shared: List<ModelFile>,
    /** Where a file can be fetched, the first first. */
    val addresses: (ModelFile) -> List<String>,
)

/** The files of [manifest]: a line each, with the name, the size in bytes and the SHA-256. */
internal fun modelFiles(manifest: String): List<ModelFile> = manifest.lines().map { line ->
    val (name, bytes, sha256) = line.split(' ')
    ModelFile(name, bytes.toLong(), sha256)
}

/** Where the app's own copy of [file] is, which `scripts/release/publish-models.sh` makes. */
internal fun ownCopy(release: String, file: ModelFile): String = "https://github.com/marcosfariasdevops/tyba/releases/download/$release/${file.name}"
