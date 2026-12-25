package trial

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.ErrorCode
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.TorrentBuilder
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.swig.error_code
import com.frostwire.jlibtorrent.swig.settings_pack
import jlibtorrent.JlibtorrentEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import layer.LoopbackServer
import layer.Route
import layer.Torrent
import layer.TorrentEngine
import layer.TorrentSettings
import layer.TorrentSource
import layer.shareUntil
import torrserver.TorrServerEngine
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.system.exitProcess

// The only line that knows which engines exist.
private fun engine(name: String): TorrentEngine = if (name == "jlibtorrent") JlibtorrentEngine() else TorrServerEngine(Path.of(System.getProperty("spike.torrserver")))

fun main(args: Array<String>) {
    when (args[0]) {
        "seed" -> seed(args)
        "check" -> runBlocking { check(args[1], args[2], File(args[3]), route(args.getOrElse(4) { "direct" })) }
        "serve" -> runBlocking { serve(args[1], args[2], args[3], route(args[4])) }
        "leak" -> runBlocking { leak(args[1], args[2], args[3].toLong(), args.drop(4).map(::route)) }
    }
    exitProcess(0)
}

/** direct, blocked, or socks:host:port[:user:password][:udp] */
private fun route(text: String): Route {
    val part = text.split(":")
    return when (part[0]) {
        "direct" -> Route.Direct
        "blocked" -> Route.Blocked
        else -> Route.Proxy(part[1], part[2].toInt(), part.getOrNull(3)?.ifEmpty { null }, part.getOrNull(4), part.getOrNull(5) == "udp")
    }
}

private fun source(text: String) = if (text.startsWith("magnet:")) TorrentSource.Link(text) else TorrentSource.File(File(text).readBytes())

/** seed <folder> <torrent out> <ip:port> <bytes per second, 0 = none> <tracker,tracker> [web seed] */
private fun seed(args: Array<String>) {
    val folder = File(args[1])
    val out = File(args[2])
    if (!out.exists()) {
        val builder = TorrentBuilder().path(folder).pieceSize(System.getProperty("spike.piece")?.toInt() ?: 0)
        args[5].split(",").forEach(builder::addTracker)
        args.getOrNull(6)?.let(builder::addUrlSeed)
        out.writeBytes(builder.generate().entry().bencode())
    }
    val session = SessionManager(false)
    val pack = SettingsPack().listenInterfaces(args[3]).uploadRateLimit(args[4].toInt())
    // why: every client of the trial has the same address
    pack.setBoolean(settings_pack.bool_types.allow_multiple_connections_per_ip.swigValue(), true)
    pack.setEnableDht(false)
    pack.setEnableLsd(false)
    session.start(SessionParams(pack))
    val info = TorrentInfo(out)
    val params = AddTorrentParams().apply { torrentInfo(info); savePath(folder.parent); flags(TorrentFlags.SEED_MODE) }
    val handle = SessionHandle(session.swig()).addTorrent(params, ErrorCode(error_code()))
    File("$out.magnet").writeText(info.makeMagnetUri())
    println("seeding ${info.infoHashes().best.toHex()} piece ${info.pieceLength()} pieces ${info.numPieces()}")
    while (true) {
        Thread.sleep(5000)
        println("peers ${handle.status().numPeers()} up ${handle.status().totalPayloadUpload()}")
    }
}

private suspend fun open(name: String, link: String, route: Route, work: Path): Pair<TorrentEngine, Torrent> {
    val engine = engine(name)
    val began = System.nanoTime()
    engine.start(TorrentSettings(work, route))
    println("started_ms ${since(began)}")
    val torrent = engine.open(source(link))
    return engine to torrent
}

private fun since(began: Long) = (System.nanoTime() - began) / 1_000_000

/** The same checks for any engine: what comes out must be the file that went in, whatever the order it is read in. */
private suspend fun check(name: String, link: String, original: File, route: Route) {
    val work = Files.createTempDirectory("spike")
    val began = System.nanoTime()
    val (engine, torrent) = open(name, link, route, work)
    val files = torrent.files()
    println("details_ms ${since(began)}")
    files.forEach { println("file ${it.size} ${it.path}") }
    println("id ${torrent.id}")
    val file = files.first { it.path.endsWith(original.name) }
    val truth = RandomAccessFile(original, "r")
    var bad = 0
    val random = Random(1)
    torrent.reader(file).use { reader ->
        check(reader.size == original.length())
        val got = ByteArray(200_000)
        val places = listOf(0L, file.size - 1, file.size - 200_000) + List(40) { random.nextLong(file.size) }
        places.forEach { place ->
            val count = reader.read(place, got)
            val expected = ByteArray(count).also { truth.seek(place); truth.readFully(it) }
            if (!expected.contentEquals(got.copyOf(count))) bad++
        }
        check(reader.read(file.size, got) == -1)
        println("random_reads ${places.size} wrong $bad")
    }
    val target = work.resolve("out/${original.name}")
    val from = System.nanoTime()
    torrent.download(file, target)
    println("download_ms ${since(from)} same ${sha(target.toFile()) == sha(original)}")
    println("status ${torrent.status.value}")
    val next = files.filter { it.size > 1_000_000 && it != file }.first()
    delay(7000)
    println("idle ${torrent.status.value}")
    val second = System.nanoTime()
    torrent.reader(next).use { it.read(next.size / 2, ByteArray(1000)) }
    println("next_file_ms ${since(second)}")
    println("ratio_reached ${withTimeoutOrNull(1000) { torrent.shareUntil(0.0, file.size) } != null}")
    torrent.remove()
    engine.stop()
    delay(500)
    println("left_behind ${Files.walk(work).filter { Files.isRegularFile(it) && it.fileName.toString() == original.name && !it.startsWith(work.resolve("out")) }.count()}")
    work.toFile().deleteRecursively()
    println(if (bad == 0) "PASS" else "FAIL")
}

private fun sha(file: File) = MessageDigest.getInstance("SHA-256").let { hash ->
    file.inputStream().use { input -> val part = ByteArray(1 shl 20); while (true) { val got = input.read(part); if (got < 0) break; hash.update(part, 0, got) } }
    hash.digest().toHexString()
}

/** Puts the file on a loopback address for a player, and prints memory and disk use until stdin closes. */
private suspend fun serve(name: String, link: String, file: String, route: Route) {
    val work = Files.createTempDirectory("spike")
    val began = System.nanoTime()
    val (engine, torrent) = open(name, link, route, work)
    val chosen = torrent.files().first { it.path.endsWith(file) }
    println("details_ms ${since(began)}")
    val server = LoopbackServer { torrent.reader(chosen) }
    println("url ${server.url}")
    println("work $work")
    while (System.`in`.available() == 0) {
        delay(1000)
        val now = torrent.status.value
        println("now people ${now.people} down ${now.downloadSpeed} got ${now.downloaded} up ${now.uploaded}")
    }
    server.close()
    engine.stop()
    work.toFile().deleteRecursively()
}

/** Reads for a while on each route in turn; the capture outside decides whether it leaked. */
private suspend fun leak(name: String, link: String, seconds: Long, routes: List<Route>) {
    val work = Files.createTempDirectory("spike")
    val (engine, torrent) = open(name, link, routes.first(), work)
    routes.forEachIndexed { step, route ->
        if (step > 0) engine.changeRoute(route)
        println("step $route at ${System.currentTimeMillis()}")
        val before = torrent.status.value.downloaded
        withTimeoutOrNull(seconds * 1000) {
            val file = torrent.files().maxBy { it.size }
            torrent.reader(file).use { reader ->
                val buffer = ByteArray(1 shl 16)
                var position = step * 40_000_000L
                while (true) { position += reader.read(position, buffer).coerceAtLeast(0); delay(5) }
            }
        }
        println("step $route got ${torrent.status.value.downloaded - before} people ${torrent.status.value.people}")
    }
    engine.stop()
    work.toFile().deleteRecursively()
}
