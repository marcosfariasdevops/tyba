package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.DigestAlgorithm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.newDigest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalFileException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fetchTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.onDisk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.renameOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.totalFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.excludeFromBackup
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.GzipSource
import okio.IOException
import okio.Path
import okio.Source
import okio.buffer
import okio.use

private const val UNPACKED_SUFFIX = ".ttpack"
private const val PART_SUFFIX = ".part"
private const val TEMPORARY_SUFFIX = ".tmp"
private const val READ_BYTES = 64L * 1024

/** The bytes are not those of the file the manifest names. */
private class MismatchException : IOException("not the expected file")

/** The connection became metered, which the person did not allow. */
private class MeteredException : IOException("the connection is metered")

/**
 * [DeviceModels] in [root], in a folder named after the release of the models, so the files of an older one are never loaded. A file has its
 * final name only once it was checked and unpacked, so what has one is ready.
 */
internal class StoredDeviceModels(
    private val http: HttpClient,
    private val device: DeviceState,
    private val root: Path,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val manifest: List<ModelFile> = modelManifest(),
    release: String = MODEL_RELEASE,
    private val addresses: (ModelFile) -> List<String> = ::modelAddresses,
    private val keepOutOfBackup: (Path) -> Unit = ::excludeFromBackup,
) : DeviceModels {
    private val folder = root / release
    private val byName = manifest.associateBy { it.name }
    private val largest = manifest.maxOf { it.bytes }

    override val languages: Set<String> = manifest.map { it.name.removeSuffix(PACKED_SUFFIX) }
        .filter { it != CORE_MODEL && (it + INPUT_SUFFIX + PACKED_SUFFIX) in byName && (it + OUTPUT_SUFFIX + PACKED_SUFFIX) in byName }.toSet()

    private val _installed = MutableStateFlow(manifest.map { it.name to unpacked(it) }.filter { it.second.isFile() }.associate { (name, path) -> name to path.size() })
    override val installed: StateFlow<Map<String, Long>> = _installed
    private val _downloads = MutableStateFlow(emptyMap<ModelPair, ModelDownload>())
    override val downloads: StateFlow<Map<ModelPair, ModelDownload>> = _downloads

    /** Guards [jobs] and with it what [_downloads] says of a pair, so a download that was ended writes nothing over the next one. */
    private val lock = newLock()
    private val jobs = mutableMapOf<ModelPair, Job>()

    /** Held by the pair that is fetched, so two of them never write one file. */
    private val turn = Mutex()

    /** Held while files are unpacked, taken in or deleted. */
    private val disk = Mutex()

    override fun pair(sourceTag: String, targetTag: String): ModelPair? {
        val pair = ModelPair(modelLanguage(sourceTag), modelLanguage(targetTag))
        return pair.takeIf { it.source in languages && it.target in languages && it.source != it.target }
    }

    override fun files(pair: ModelPair): List<ModelFile> {
        require(pair.source in languages && pair.target in languages && pair.source != pair.target) { "no models for $pair" }
        return listOf(CORE_MODEL, pair.source, pair.source + INPUT_SUFFIX, pair.target, pair.target + OUTPUT_SUFFIX).map { byName.getValue(it + PACKED_SUFFIX) }
    }

    override fun paths(pair: ModelPair): ModelPaths? {
        if (missing(pair).isNotEmpty()) return null
        val (core, source, input, target, output) = files(pair).map(::unpacked)
        return ModelPaths(core, source, input, target, output)
    }

    private fun unpacked(file: ModelFile): Path = folder / (file.name.removeSuffix(PACKED_SUFFIX) + UNPACKED_SUFFIX)

    private fun part(file: ModelFile): Path = folder / (file.name + PART_SUFFIX)

    private fun missing(pair: ModelPair): List<ModelFile> = files(pair).filter { it.name !in _installed.value }

    override fun download(pair: ModelPair, overMetered: Boolean) {
        val missing = missing(pair)
        if (missing.isEmpty()) return
        lock.withLock {
            if (pair in jobs) return@withLock
            val job = scope.launch(start = CoroutineStart.LAZY) {
                val self = currentCoroutineContext().job
                val problem = fetchMissing(pair, overMetered, self)
                lock.withLock {
                    if (jobs[pair] === self) {
                        jobs -= pair
                        // why: a file the person picked may have completed the pair just as its download failed
                        val failed = problem?.takeIf { missing(pair).isNotEmpty() }
                        _downloads.update { if (failed == null) it - pair else it + (pair to ModelDownload.Failed(failed)) }
                    }
                }
            }
            jobs[pair] = job
            _downloads.update { it + (pair to ModelDownload.Running(0, missing.sumOf { file -> file.bytes })) }
            job.start()
        }
    }

    override fun cancel(pair: ModelPair) {
        end { it == pair }
    }

    /** Ends the downloads of [which] pairs and forgets those that failed; the jobs still have their files to put away. */
    private fun end(which: (ModelPair) -> Boolean): List<Job> {
        val (stopped, pairs) = lock.withLock {
            val running = jobs.filterKeys(which)
            val known = _downloads.value.keys.filter(which)
            running.values.forEach { it.cancel() }
            jobs -= running.keys
            _downloads.update { it - known.toSet() }
            running.values.toList() to known
        }
        // why: a download that runs puts its own file away, but one that failed, or waits for its turn, may have left one from an earlier try
        if (pairs.isNotEmpty()) scope.launch(ioDispatcher) { turn.withLock { deletePartsOf(pairs) } }
        return stopped
    }

    /** Deletes what arrived of the files [pairs] lack, but for those another download goes on from; under [turn]. */
    private fun deletePartsOf(pairs: List<ModelPair>) {
        val wanted = _downloads.value.keys.flatMap(::files).toSet()
        pairs.flatMap(::missing).filter { it !in wanted }.forEach(::deletePart)
    }

    /** Fetches what [pair] lacks in [job]; the result is what went wrong. */
    private suspend fun fetchMissing(pair: ModelPair, overMetered: Boolean, job: Job): ModelProblem? = try {
        unlessMetered(overMetered) {
            turn.withLock {
                val total = missing(pair).sumOf { it.bytes }
                var problem = runCatchingExceptions { prepare() }.exceptionOrNull()?.let { ModelProblem.STORAGE }
                while (problem == null) {
                    // why: asked again for each file, since the person may take one in or delete one meanwhile
                    val left = missing(pair)
                    val next = left.firstOrNull() ?: break
                    val before = (total - left.sumOf { it.bytes }).coerceAtLeast(0)
                    problem = fetch(next, job) { done ->
                        lock.withLock { if (jobs[pair] === job) _downloads.update { it + (pair to ModelDownload.Running(before + done, total)) } }
                    }
                }
                problem
            }
        }
    } catch (_: MeteredException) {
        ModelProblem.METERED
    }

    /** [block]'s result; ends it with a [MeteredException] while the connection is metered, unless [allowed]. */
    private suspend fun <T> unlessMetered(allowed: Boolean, block: suspend () -> T): T {
        if (allowed) return block()
        if (device.metered.value) throw MeteredException()
        return coroutineScope {
            val watch = launch {
                device.metered.first { it }
                throw MeteredException()
            }
            block().also { watch.cancel() }
        }
    }

    /** Fetches [file] from the first address that gives the right one; the result is what went wrong. */
    private suspend fun fetch(file: ModelFile, job: Job, onProgress: (Long) -> Unit): ModelProblem? {
        val part = part(file)
        var problem = ModelProblem.STOPPED
        try {
            for (address in addresses(file)) {
                val failure = runCatchingExceptions {
                    fetchTo(
                        http,
                        address,
                        emptyMap(),
                        part,
                        ioDispatcher,
                        onAnswer = { _, total -> if (total != null && total != file.bytes) throw MismatchException() },
                    ) { done, _ ->
                        if (done > file.bytes) throw MismatchException()
                        onProgress(done)
                    }
                    withContext(ioDispatcher) {
                        if (onDisk { sha256Of(part) } != file.sha256) throw MismatchException()
                        disk.withLock {
                            // why: the lock is taken without a pause when it is free, and a file must not come back after it was removed
                            currentCoroutineContext().ensureActive()
                            install(part, file)
                        }
                        deletePart(file)
                    }
                }.exceptionOrNull()
                when (failure) {
                    null -> return null

                    is LocalFileException -> return ModelProblem.STORAGE

                    is MismatchException -> {
                        deletePart(file)
                        problem = ModelProblem.MISMATCH
                    }

                    // why: what arrived stays for the next address or the next try, and the check at the end covers all of it
                    else -> Unit
                }
            }
        } finally {
            if (job.isCancelled) deletePart(file)
        }
        return problem
    }

    private fun deletePart(file: ModelFile) {
        val part = part(file)
        part.deleteQuietly()
        totalFile(part).deleteQuietly()
    }

    private fun sha256Of(file: Path): String {
        val digest = newDigest(DigestAlgorithm.SHA256)
        file.openSource().use { source ->
            val chunk = Buffer()
            while (source.read(chunk, READ_BYTES) >= 0) digest.update(chunk.readByteArray())
        }
        return digest.finish().toHexString()
    }

    /** Makes the folder, out of the backup from its start, and clears what an older release or an app that was ended left in it. */
    private suspend fun prepare() = withContext(ioDispatcher) { disk.withLock { prepareFolder() } }

    private fun prepareFolder() = onDisk {
        if (!root.mkdirs()) throw IOException("cannot make $root")
        keepOutOfBackup(root)
        if (!folder.mkdirs()) throw IOException("cannot make $folder")
        root.children().filter { it != folder }.forEach { it.deleteTree() }
        folder.children().filter { it.name.endsWith(TEMPORARY_SUFFIX) }.forEach { it.deleteQuietly() }
    }

    /** Unpacks the checked [packed] to its final name, under [disk]. */
    private fun install(packed: Path, file: ModelFile) = onDisk {
        val target = unpacked(file)
        if (!target.isFile()) {
            val temporary = folder / (target.name + TEMPORARY_SUFFIX)
            try {
                GzipSource(packed.openSource()).use { source -> temporary.openSink(append = false).buffer().use { it.writeAll(source) } }
                if (!temporary.renameOver(target)) throw IOException("cannot store ${target.name}")
            } finally {
                temporary.deleteQuietly()
            }
        }
        _installed.update { it + (file.name to target.size()) }
        lock.withLock { _downloads.update { all -> all.filterNot { (pair, state) -> state is ModelDownload.Failed && missing(pair).isEmpty() } } }
    }

    override suspend fun import(input: Source): ModelImport = withContext(ioDispatcher) {
        input.use {
            disk.withLock {
                val picked = folder / ("picked" + TEMPORARY_SUFFIX)
                try {
                    runCatchingExceptions {
                        prepareFolder()
                        val sha256 = copyChecked(input, picked)
                        val file = manifest.find { it.sha256 == sha256 } ?: throw MismatchException()
                        install(picked, file)
                        file
                    }.fold({ ModelImport.Done(it) }) { failure ->
                        ModelImport.Failed(
                            when (failure) {
                                is MismatchException -> ModelProblem.MISMATCH
                                is LocalFileException -> ModelProblem.STORAGE
                                else -> ModelProblem.STOPPED
                            },
                        )
                    }
                } finally {
                    picked.deleteQuietly()
                }
            }
        }
    }

    /** Copies [input] to [target]; the result is its SHA-256. Stops at the first byte no file of the models has. */
    private suspend fun copyChecked(input: Source, target: Path): String {
        val digest = newDigest(DigestAlgorithm.SHA256)
        val chunk = Buffer()
        var total = 0L
        val out = onDisk { target.openSink(append = false) }
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(chunk, READ_BYTES)
                if (read < 0) break
                total += read
                if (total > largest) throw MismatchException()
                val bytes = chunk.readByteArray()
                digest.update(bytes)
                onDisk { out.write(chunk.write(bytes), bytes.size.toLong()) }
            }
        } finally {
            onDisk { out.close() }
        }
        return digest.finish().toHexString()
    }

    override suspend fun remove(language: String) {
        end { it.source == language || it.target == language }.joinAll()
        withContext(ioDispatcher) {
            disk.withLock {
                delete(listOf(language, language + INPUT_SUFFIX, language + OUTPUT_SUFFIX))
                // why: a pair that is being fetched may have the core already and needs it at the end
                val coreAlone = _installed.value.keys.all { it == CORE_MODEL + PACKED_SUFFIX } && lock.withLock { jobs.isEmpty() }
                if (coreAlone) delete(listOf(CORE_MODEL))
            }
        }
    }

    private fun delete(models: List<String>) {
        val leaving = models.mapNotNull { byName[it + PACKED_SUFFIX] }
        leaving.forEach {
            unpacked(it).deleteQuietly()
            deletePart(it)
        }
        // why: a file another program holds open stays on Windows, and then it is still here
        _installed.update { here -> here - leaving.filterNot { unpacked(it).exists() }.map { it.name }.toSet() }
    }

    override suspend fun removeAll() {
        end { true }.joinAll()
        withContext(ioDispatcher) {
            disk.withLock {
                delete(byName.keys.map { it.removeSuffix(PACKED_SUFFIX) })
                root.deleteTree()
            }
        }
    }
}
