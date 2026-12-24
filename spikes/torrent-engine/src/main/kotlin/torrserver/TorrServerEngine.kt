package torrserver

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import layer.Route
import layer.Torrent
import layer.TorrentEngine
import layer.TorrentFile
import layer.TorrentReader
import layer.TorrentSettings
import layer.TorrentSource
import layer.TorrentStatus
import java.io.File
import java.io.InputStream
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

private const val CACHE_BYTES = 64L * 1024 * 1024

class TorrServerEngine(private val program: Path) : TorrentEngine {
    private val http = HttpClient.newHttpClient()
    private val password = UUID.randomUUID().toString()
    private val login = "Basic " + Base64.getEncoder().encodeToString("tyba:$password".toByteArray())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val opened = mutableMapOf<String, TorrentSource>()
    private lateinit var settings: TorrentSettings
    private var process: Process? = null
    private var port = 0

    override suspend fun start(settings: TorrentSettings) {
        this.settings = settings
        launchProcess()
    }

    override suspend fun changeRoute(route: Route) {
        // why: the route is a command line option, so a change is a new process that gets the open torrents again
        endProcess()
        settings = settings.copy(route = route)
        launchProcess()
        opened.values.forEach { add(it) }
    }

    private suspend fun launchProcess() = withContext(Dispatchers.IO) {
        val route = settings.route
        if (route == Route.Blocked) return@withContext
        val folder = settings.temporaryData.createDirectories()
        folder.resolve("accs.db").writeText("""{"tyba":"$password"}""")
        folder.resolve("settings.json").writeText(engineSettings(route).toString())
        port = ServerSocket(0).use { it.localPort }
        val command = mutableListOf(program.toString(), "-p", "$port", "--ip", "127.0.0.1", "-d", "$folder", "--httpauth")
        if (route is Route.Proxy) {
            val user = route.user?.let { "$it:${route.password}@" }.orEmpty()
            command += listOf("--proxyurl", "socks5h://$user${route.host}:${route.port}", "--proxymode", "full")
        }
        System.getProperty("spike.publicIp")?.let { command += listOf("--pubipv4", it) }
        process = ProcessBuilder(command).redirectErrorStream(true).redirectOutput(File("$folder/log.txt")).start()
        while (runCatching { call("/torrents", """{"action":"list"}""") }.isFailure) delay(50)
    }

    private fun engineSettings(route: Route) = buildJsonObject {
        val udp = route == Route.Direct || (route as? Route.Proxy)?.carriesUdp == true
        putJsonObject("BitTorr") {
            put("CacheSize", CACHE_BYTES)
            put("ReaderReadAHead", 95)
            put("PreloadCache", 0)
            put("RetrackersMode", 0)
            put("TorrentDisconnectTimeout", 3600)
            put("ConnectionsLimit", 50)
            put("ResponsiveMode", false)
            put("StoreSettingsInJson", true)
            put("DisableUPNP", true)
            put("DisableDHT", !udp)
            put("DisableUTP", !udp)
            put("EnableLPD", false)
            put("EnableBonjour", false)
            put("EnableDLNA", false)
            put("DisableUpload", false)
            put("UploadRateLimit", (settings.uploadLimit ?: 0) / 1024)
        }
    }

    private fun request(path: String) = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path")).header("Authorization", login)

    private fun call(path: String, body: String): String {
        val answer = http.send(request(path).POST(HttpRequest.BodyPublishers.ofString(body)).build(), BodyHandlers.ofString())
        check(answer.statusCode() == 200) { "TorrServer answered ${answer.statusCode()}: ${answer.body()}" }
        return answer.body()
    }

    private suspend fun add(source: TorrentSource): String = withContext(Dispatchers.IO) {
        val answer = when (source) {
            is TorrentSource.Link -> call("/torrents", buildJsonObject { put("action", "add"); put("link", source.magnet) }.toString())
            is TorrentSource.File -> upload(source.bytes)
        }
        Json.parseToJsonElement(answer).jsonObject.getValue("hash").jsonPrimitive.content
    }

    private fun upload(bytes: ByteArray): String {
        val edge = UUID.randomUUID().toString()
        val head = "--$edge\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.torrent\"\r\n\r\n".toByteArray()
        val body = head + bytes + "\r\n--$edge--\r\n".toByteArray()
        val post = request("/torrent/upload").header("Content-Type", "multipart/form-data; boundary=$edge")
        return http.send(post.POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(), BodyHandlers.ofString()).body()
    }

    override suspend fun open(source: TorrentSource): Torrent {
        check(settings.route != Route.Blocked) { "blocked" }
        return TorrServerTorrent(add(source).also { opened[it] = source })
    }

    override suspend fun stop() {
        scope.cancel()
        endProcess()
    }

    private suspend fun endProcess() = withContext(Dispatchers.IO) {
        process?.run {
            destroy()
            if (!waitFor(5, TimeUnit.SECONDS)) destroyForcibly().waitFor()
        }
        process = null
    }

    private inner class TorrServerTorrent(override val id: String) : Torrent {
        override val status = MutableStateFlow(TorrentStatus())
        private val watch = scope.launch {
            while (true) {
                runCatching { details() }.getOrNull()?.let { now ->
                    fun number(name: String) = now[name]?.jsonPrimitive?.content?.toDouble()?.toLong() ?: 0
                    status.value = TorrentStatus(
                        people = number("active_peers").toInt(),
                        downloadSpeed = number("download_speed"),
                        uploadSpeed = number("upload_speed"),
                        downloaded = number("bytes_read_useful_data"),
                        uploaded = number("bytes_written_data"),
                    )
                }
                delay(250)
            }
        }

        private suspend fun details(): JsonObject = withContext(Dispatchers.IO) {
            Json.parseToJsonElement(call("/torrents", """{"action":"get","hash":"$id"}""")).jsonObject
        }

        private suspend fun numbered(): Map<TorrentFile, Long> {
            while (true) {
                val found = details()["file_stats"]?.jsonArray
                if (found.isNullOrEmpty()) delay(50) else return found.map(JsonElement::jsonObject).associate {
                    // why: an empty file has no length
                    val size = it["length"]?.jsonPrimitive?.longOrNull ?: 0
                    TorrentFile(it.getValue("path").jsonPrimitive.content, size) to it.getValue("id").jsonPrimitive.long
                }
            }
        }

        override suspend fun files(): List<TorrentFile> = numbered().keys.filterNot { "/.pad/" in it.path }

        override suspend fun reader(file: TorrentFile): TorrentReader {
            val number = numbered().getValue(file)
            return TorrServerReader(file.size) { from ->
                val get = request("/stream/file?link=$id&index=$number&play").header("Range", "bytes=$from-")
                http.send(get.build(), BodyHandlers.ofInputStream()).also { check(it.statusCode() in 200..206) { "HTTP ${it.statusCode()}" } }.body()
            }
        }

        override suspend fun download(file: TorrentFile, target: Path) = withContext(Dispatchers.IO) {
            target.parent.createDirectories()
            // why: TorrServer keeps a moving cache and no finished file, so a download is a read from start to end
            reader(file).use { reader ->
                Files.newOutputStream(target).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    var position = 0L
                    while (position < file.size) {
                        val got = reader.read(position, buffer)
                        out.write(buffer, 0, got)
                        position += got
                    }
                }
            }
        }

        override suspend fun stopSharing() = withContext(Dispatchers.IO) {
            call("/torrents", """{"action":"drop","hash":"$id"}""")
            Unit
        }

        override suspend fun remove() = withContext(Dispatchers.IO) {
            watch.cancel()
            opened -= id
            call("/torrents", """{"action":"rem","hash":"$id"}""")
            Unit
        }
    }
}

private class TorrServerReader(override val size: Long, private val from: (Long) -> InputStream) : TorrentReader {
    private var stream: InputStream? = null
    private var at = -1L

    override suspend fun read(position: Long, into: ByteArray): Int = withContext(Dispatchers.IO) {
        if (position >= size) return@withContext -1
        if (position != at) {
            stream?.close()
            stream = from(position)
            at = position
        }
        stream!!.read(into).also { if (it > 0) at += it }
    }

    override fun close() {
        stream?.close()
    }
}
