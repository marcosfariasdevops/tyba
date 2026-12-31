package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.use

private const val MB = 1_000_000L

/**
 * [DeviceModels] in memory, for [languages]: a language is 10 MB, half for its own file and the rest for one direction, and the core 32 MB. A download stays where it is until [arrive]
 * or [fail], and [import] takes a file by its name written as text.
 */
public class FakeDeviceModels(override val languages: Set<String> = setOf("en", "ja", "es", "de", "pt", "fr", "no")) : DeviceModels {
    override val installed: MutableStateFlow<Map<String, Long>> = MutableStateFlow(emptyMap())
    override val downloads: MutableStateFlow<Map<ModelPair, ModelDownload>> = MutableStateFlow(emptyMap())

    /** The pairs asked for over a metered connection, in order. */
    public val overMetered: MutableList<ModelPair> = mutableListOf()

    private val names = mapOf("nb" to "no", "nn" to "no")

    override fun pair(sourceTag: String, targetTag: String): ModelPair? {
        val pair = ModelPair(code(sourceTag), code(targetTag))
        return pair.takeIf { it.source in languages && it.target in languages && it.source != it.target }
    }

    private fun code(tag: String): String = tag.lowercase().substringBefore('-').let { names[it] ?: it }

    override fun files(pair: ModelPair): List<ModelFile> = listOf(file("core", 32), file(pair.source, 5), file(pair.source + "_in", 5), file(pair.target, 5), file(pair.target + "_out", 5))

    private fun file(name: String, megabytes: Int) = ModelFile("$name.ttpack.gz", megabytes * MB, name)

    override fun paths(pair: ModelPair): ModelPaths? {
        if (missing(pair).isNotEmpty()) return null
        val (core, source, input, target, output) = files(pair).map { path(it.name) }
        return ModelPaths(core, source, input, target, output)
    }

    private fun path(name: String): Path = "/models".toPath() / name.removeSuffix(".gz")

    private fun missing(pair: ModelPair) = files(pair).filter { it.name !in installed.value }

    override fun download(pair: ModelPair, overMetered: Boolean) {
        if (missing(pair).isEmpty()) return
        if (overMetered) this.overMetered += pair
        progress(pair, 0)
    }

    /** Moves the download of [pair] to [doneBytes]. */
    public fun progress(pair: ModelPair, doneBytes: Long): Unit = downloads.update { it + (pair to ModelDownload.Running(doneBytes, missing(pair).sumOf(ModelFile::bytes))) }

    /** Ends the download of [pair] well, or puts its files here without one. */
    public fun arrive(pair: ModelPair) {
        // why: in the order of the app's store, whose files are here before the download is over
        installed.update { here -> here + files(pair).associate { it.name to it.bytes } }
        downloads.update { it - pair }
    }

    /** Ends the download of [pair] with [problem]. */
    public fun fail(pair: ModelPair, problem: ModelProblem): Unit = downloads.update { it + (pair to ModelDownload.Failed(problem)) }

    override fun cancel(pair: ModelPair): Unit = downloads.update { it - pair }

    override suspend fun import(input: Source): ModelImport {
        val name = input.buffer().use { it.readUtf8() }
        val file = languages.flatMap { language -> languages.filter { it != language }.flatMap { files(ModelPair(language, it)) } }.firstOrNull { it.name == name } ?: return ModelImport.Failed(ModelProblem.MISMATCH)
        installed.update { it + (file.name to file.bytes) }
        return ModelImport.Done(file)
    }

    override suspend fun remove(language: String) {
        downloads.update { all -> all.filterKeys { it.source != language && it.target != language } }
        installed.update { here ->
            val left = here.filterKeys { it.substringBefore('.').substringBefore('_') != language }
            left.takeIf { it.keys != setOf("core.ttpack.gz") }.orEmpty()
        }
    }

    override suspend fun removeAll() {
        downloads.value = emptyMap()
        installed.value = emptyMap()
    }
}
