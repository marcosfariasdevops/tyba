package io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels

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

private const val PACKED_SUFFIX = ".gz"
private const val PART_SUFFIX = ".part"
private const val TEMPORARY_SUFFIX = ".tmp"
private const val READ_BYTES = 64L * 1024

/** The bytes are not those of the file the manifest names. */
private class MismatchException : IOException("not the expected file")

/** The connection became metered, which the person did not allow. */
private class MeteredException : IOException("the connection is metered")

/**
 * The files of one kind of models on this device, in [root], in a folder named after their release, so the files of an older one are never
 * loaded. A [K] is what the person downloads at once, and [needed] says which files that takes. A file has its final name only once it was
 * checked and unpacked, so what has one is ready.
 */
internal class ModelStore<K : Any>(
    private val http: HttpClient,
    private val device: DeviceState,
    private val root: Path,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val release: ModelRelease,
    private val keepOutOfBackup: (Path) -> Unit = ::excludeFromBackup,
    private val needed: (K) -> List<ModelFile>,
) {
    private val folder = root / release.name
    private val largest = release.files.maxOf { it.bytes }

    private val _installed =
        MutableStateFlow(release.files.map { it.name to unpacked(it) }.filter { it.second.isFile() }.associate { (name, path) -> name to path.size() })

    /** The size on this device of each file that is here and ready, by [ModelFile.name]. */
    val installed: StateFlow<Map<String, Long>> = _installed
    private val _downloads = MutableStateFlow(emptyMap<K, ModelDownload>())

    /** The downloads that run and those that failed; one that ended well, or whose files came another way, is no longer in it. */
    val downloads: StateFlow<Map<K, ModelDownload>> = _downloads

    /** Guards [jobs] and with it what [_downloads] says, so a download that was ended writes nothing over the next one. */
    private val lock = newLock()
    private val jobs = mutableMapOf<K, Job>()

    /** Held by the download that is fetched, so two of them never write one file. */
    private val turn = Mutex()

    /** Held while files are unpacked, taken in or deleted. */
    private val disk = Mutex()

    /** Where the files of [key] are, in the order it needs them; null while one is missing. */
    fun paths(key: K): List<Path>? = if (missing(key).isEmpty()) needed(key).map(::unpacked) else null

    private fun unpacked(file: ModelFile): Path = folder / file.name.removeSuffix(PACKED_SUFFIX)

    private fun part(file: ModelFile): Path = folder / (file.name + PART_SUFFIX)

    private fun missing(key: K): List<ModelFile> = needed(key).filter { it.name !in _installed.value }

    /**
     * Starts to fetch what [key] lacks, and goes on while the app runs, whatever screen asked; does nothing while it already runs. They are
     * fetched one after the other. On a metered connection, from the start or from halfway, it fails with [ModelProblem.METERED] unless [overMetered].
     */
    fun download(key: K, overMetered: Boolean) {
        val missing = missing(key)
        if (missing.isEmpty()) return
        lock.withLock {
            if (key in jobs) return@withLock
            val job = scope.launch(start = CoroutineStart.LAZY) {
                val self = currentCoroutineContext().job
                val problem = fetchMissing(key, overMetered, self)
                lock.withLock {
                    if (jobs[key] === self) {
                        jobs -= key
                        // why: a file the person picked may have completed it just as its download failed
                        val failed = problem?.takeIf { missing(key).isNotEmpty() }
                        _downloads.update { if (failed == null) it - key else it + (key to ModelDownload.Failed(failed)) }
                    }
                }
            }
            jobs[key] = job
            _downloads.update { it + (key to ModelDownload.Running(0, missing.sumOf { file -> file.bytes })) }
            job.start()
        }
    }

    /** Ends the download of [key], or forgets that it failed, and deletes the file it was at unless another download goes on from it. The files that arrived whole stay. */
    fun cancel(key: K) {
        end { it == key }
    }

    /** Ends the downloads of [which] and forgets those that failed; the jobs still have their files to put away. */
    private fun end(which: (K) -> Boolean): List<Job> {
        val (stopped, keys) = lock.withLock {
            val running = jobs.filterKeys(which)
            val known = _downloads.value.keys.filter(which)
            running.values.forEach { it.cancel() }
            jobs -= running.keys
            _downloads.update { it - known.toSet() }
            running.values.toList() to known
        }
        // why: a download that runs puts its own file away, but one that failed, or waits for its turn, may have left one from an earlier try
        if (keys.isNotEmpty()) scope.launch(ioDispatcher) { turn.withLock { deletePartsOf(keys) } }
        return stopped
    }

    /** Deletes what arrived of the files [keys] lack, but for those another download goes on from; under [turn]. */
    private fun deletePartsOf(keys: List<K>) {
        val wanted = _downloads.value.keys.flatMap(needed).toSet()
        keys.flatMap(::missing).filter { it !in wanted }.forEach(::deletePart)
    }

    /** Fetches what [key] lacks in [job]; the result is what went wrong. */
    private suspend fun fetchMissing(key: K, overMetered: Boolean, job: Job): ModelProblem? = try {
        unlessMetered(overMetered) {
            turn.withLock {
                val total = missing(key).sumOf { it.bytes }
                var problem = runCatchingExceptions { prepare() }.exceptionOrNull()?.let { ModelProblem.STORAGE }
                while (problem == null) {
                    // why: asked again for each file, since the person may take one in or delete one meanwhile
                    val left = missing(key)
                    val next = left.firstOrNull() ?: break
                    val before = (total - left.sumOf { it.bytes }).coerceAtLeast(0)
                    problem = fetch(next, job) { done ->
                        lock.withLock { if (jobs[key] === job) _downloads.update { it + (key to ModelDownload.Running(before + done, total)) } }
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
            for (address in release.addresses(file)) {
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
        lock.withLock { _downloads.update { all -> all.filterNot { (key, state) -> state is ModelDownload.Failed && missing(key).isEmpty() } } }
    }

    /** Takes in a file the person picked, packed as it is published, and closes [input]. The content says which file it is, not its name. */
    suspend fun import(input: Source): ModelImport = withContext(ioDispatcher) {
        input.use {
            disk.withLock {
                val picked = folder / ("picked" + TEMPORARY_SUFFIX)
                try {
                    runCatchingExceptions {
                        prepareFolder()
                        val sha256 = copyChecked(input, picked)
                        val file = release.files.find { it.sha256 == sha256 } ?: throw MismatchException()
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

    /** Deletes [files], and the shared ones with the last of the others; ends the downloads that need one of [files]. */
    suspend fun remove(files: List<ModelFile>) {
        end { key -> needed(key).any { it in files } }.joinAll()
        withContext(ioDispatcher) {
            disk.withLock {
                delete(files)
                // why: a download that runs may have the shared files already and needs them at the end
                val sharedAlone = _installed.value.keys.all { name -> release.shared.any { it.name == name } } && lock.withLock { jobs.isEmpty() }
                if (sharedAlone) delete(release.shared)
            }
        }
    }

    private fun delete(leaving: List<ModelFile>) {
        leaving.forEach {
            unpacked(it).deleteQuietly()
            deletePart(it)
        }
        // why: a file another program holds open stays on Windows, and then it is still here
        _installed.update { here -> here - leaving.filterNot { unpacked(it).exists() }.map { it.name }.toSet() }
    }

    /** Deletes every file and ends every download. */
    suspend fun removeAll() {
        end { true }.joinAll()
        withContext(ioDispatcher) {
            disk.withLock {
                delete(release.files)
                root.deleteTree()
            }
        }
    }
}
