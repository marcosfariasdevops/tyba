package trial

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import layer.ApiKey
import layer.LoopbackServer
import layer.RangeReader
import layer.Route
import layer.SignIn
import layer.Storage
import layer.Telegram
import layer.TelegramException
import layer.VideoItem
import tdl.TdlTelegram
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.SecureRandom
import java.util.Properties
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.system.exitProcess
import kotlin.time.TimeSource

private val work = Path(System.getProperty("spike.work", "work"))

/**
 * - `offline <seconds> <route> [<route> ...]`: starts with a made-up key and follows each route, for lab/leak.sh. No sign-in.
 * - `play [<route>]`: signs in, asks for a channel and a video, measures, and serves it on 127.0.0.1.
 * - `signout`: ends the session and deletes it.
 * - `selftest`: serves made-up bytes and measures them, to check the server and the measuring. No network.
 *
 * A route is `direct`, `blocked` or `socks:<host>:<port>[:<user>:<password>]`.
 */
fun main(args: Array<String>): Unit = runBlocking {
    try {
        when (args.firstOrNull()) {
            "offline" -> offline(args[1].toInt(), args.drop(2).map(::route))
            "play" -> play(route(args.getOrElse(1) { "direct" }))
            "signout" -> signOut()
            "selftest" -> selfTest()
            else -> println("usage: offline <seconds> <route>... | play [<route>] | signout | selftest")
        }
    } catch (e: TelegramException) {
        println("Telegram refused: ${e.message} (${e.code})")
        exitProcess(1)
    }
    exitProcess(0)
}

private fun route(text: String): Route = when {
    text == "direct" -> Route.Direct
    text == "blocked" -> Route.Blocked
    else -> text.split(":").let { Route.Socks(it[1], it[2].toInt(), it.getOrElse(3) { "" }, it.getOrElse(4) { "" }) }
}

private suspend fun offline(seconds: Int, routes: List<Route>) = coroutineScope {
    val began = TimeSource.Monotonic.markNow()
    val folder = work.resolve("offline-${ProcessHandle.current().pid()}").createDirectories()
    val telegram = TdlTelegram(guarded = System.getProperty("spike.guarded") != "false")
    println("library_ms ${began.elapsedNow().inWholeMilliseconds}")
    val watch = launch(start = CoroutineStart.UNDISPATCHED) { telegram.link.collect { println("link $it") } }
    telegram.start(ApiKey(12345, "0".repeat(32)), Storage(folder, ByteArray(32) { 7 }), routes.first())
    withTimeout(10_000) { telegram.signIn.first { it != SignIn.Starting } }
    println("started_ms ${began.elapsedNow().inWholeMilliseconds} state ${telegram.signIn.value::class.simpleName}")
    delay(seconds * 1000L)
    routes.drop(1).forEach {
        println("route ${it::class.simpleName}")
        telegram.changeRoute(it)
        delay(seconds * 1000L)
    }
    telegram.stop()
    watch.cancel()
    folder.toFile().deleteRecursively()
    println("stopped")
}

private fun ask(what: String): String {
    print("$what: ")
    return readln().trim()
}

private fun askHidden(what: String): String = System.console()?.readPassword("$what: ")?.concatToString() ?: ask(what)

/** From the environment, else from local.properties, else asked for and kept only in memory. */
private fun key(): ApiKey {
    val properties = Properties()
    File(System.getProperty("spike.properties", "local.properties")).takeIf { it.exists() }?.reader()?.use(properties::load)
    val id = System.getenv("TELEGRAM_API_ID") ?: properties.getProperty("telegram.apiId") ?: askHidden("api_id (not shown, not saved)")
    val hash = System.getenv("TELEGRAM_API_HASH") ?: properties.getProperty("telegram.apiHash") ?: askHidden("api_hash (not shown, not saved)")
    if (id.trim().toIntOrNull() == null || !hash.trim().matches(Regex("[0-9a-f]{32}"))) {
        println("The api_id has only digits, and the api_hash has 32 letters and digits. Copy both again.")
        exitProcess(2)
    }
    return ApiKey(id.trim().toInt(), hash.trim())
}

private fun storage(): Storage {
    val folder = work.resolve("session").createDirectories()
    folder.toFile().apply { setReadable(false, false); setReadable(true, true); setExecutable(false, false); setExecutable(true, true) }
    val file = folder.resolve("key")
    if (!file.exists()) file.writeBytes(ByteArray(32).also(SecureRandom()::nextBytes))
    return Storage(folder, file.readBytes())
}

private suspend fun signedIn(route: Route): Telegram {
    val telegram = TdlTelegram()
    telegram.start(key(), storage(), route)
    while (true) {
        val now = telegram.signIn.first { it != SignIn.Starting }
        if (now == SignIn.Done) return telegram
        try {
            when (now) {
                SignIn.NeedsPhoneOrQr -> telegram.sendPhoneNumber(ask("Phone number, with the country code"))
                SignIn.NeedsCode -> telegram.sendCode(askHidden("Code Telegram sent to your other devices"))
                is SignIn.NeedsPassword -> telegram.sendPassword(askHidden("Two-step password (hint: ${now.hint})"))
                else -> {
                    println("Stopped at ${now::class.simpleName}")
                    exitProcess(1)
                }
            }
            withTimeout(60_000) { telegram.signIn.first { it !== now } }
        } catch (e: TelegramException) {
            println("Telegram refused: ${e.message} (${e.code})")
            if (e.code != 400) exitProcess(1)
        }
    }
}

private suspend fun play(route: Route) {
    val began = TimeSource.Monotonic.markNow()
    val telegram = signedIn(route)
    println("signed in after ${began.elapsedNow().inWholeMilliseconds} ms")
    val channels = telegram.channels()
    channels.forEachIndexed { i, it -> println("${i + 1}. ${it.title}${if (it.savingForbidden) " (saving forbidden)" else ""}") }
    val channel = channels[ask("Channel number").toInt() - 1]
    val videos = mutableListOf<VideoItem>()
    var next: Long? = null
    do {
        val page = telegram.videos(channel, next)
        page.items.forEach { println("${videos.size + 1}. ${it.title.take(60)} · ${it.seconds / 60} min · ${it.file.size / 1_000_000} MB"); videos += it }
        next = page.next
        val answer = ask(if (next == null) "Video number" else "Video number, or Enter for older ones")
        if (answer.isNotEmpty()) {
            serve(telegram, videos[answer.toInt() - 1])
            next = null
        }
    } while (next != null)
    telegram.stop()
}

private suspend fun serve(telegram: Telegram, video: VideoItem) {
    LoopbackServer(video.file.mime) { telegram.open(video.file) }.use { server ->
        println("\nresult size_mb ${video.file.size / 1_000_000}")
        // why: a place already on disk would read as instant, so a second run needs another video
        listOf(0, 70, 35, 95).forEach { percent -> println("result at_${percent}_percent ${measure(server.url, video.file.size * percent / 100)}") }
        println("result memory_mb ${File("/proc/self/status").takeIf { it.exists() }?.readLines()?.first { it.startsWith("VmRSS") }?.filter(Char::isDigit)?.toLong()?.div(1024)}")
        println("\nPlay this address, in mpv for example, and seek around:\n${server.url}")
        if (System.getProperty("spike.mpv") == "true") ProcessBuilder("mpv", "--really-quiet", server.url).inheritIO().start().waitFor()
        ask("Enter to finish")
    }
}

/** Milliseconds to the first byte and to the first megabyte from [from] on. */
private fun measure(url: String, from: Long): String {
    val began = TimeSource.Monotonic.markNow()
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    connection.setRequestProperty("Range", "bytes=$from-")
    connection.readTimeout = 60_000
    return connection.inputStream.use { stream ->
        val buffer = ByteArray(65_536)
        var got = stream.read(buffer).toLong()
        val first = began.elapsedNow().inWholeMilliseconds
        while (got < 1_000_000) got += stream.read(buffer).takeIf { it > 0 } ?: break
        connection.disconnect()
        "first_byte_ms $first first_mb_ms ${began.elapsedNow().inWholeMilliseconds}"
    }
}

private suspend fun signOut() {
    val telegram = TdlTelegram()
    telegram.start(key(), storage(), Route.Direct)
    if (telegram.signIn.first { it != SignIn.Starting } == SignIn.Done) telegram.signOut() else telegram.stop()
    work.resolve("session").toFile().deleteRecursively()
    println("signed out, session deleted")
}

private fun selfTest() {
    val bytes = ByteArray(5_000_000) { (it * 31 % 251).toByte() }
    val reader = object : RangeReader {
        override val size = bytes.size.toLong()

        override suspend fun read(position: Long, into: ByteArray): Int {
            if (position >= size) return -1
            delay(1)
            val count = minOf(into.size.toLong(), size - position, 100_000L).toInt()
            bytes.copyInto(into, 0, position.toInt(), position.toInt() + count)
            return count
        }

        override fun close() = Unit
    }
    LoopbackServer("video/mp4") { reader }.use { server ->
        listOf(0L, 3_500_000L, 4_999_999L).forEach { from ->
            val connection = URI(server.url).toURL().openConnection() as HttpURLConnection
            connection.setRequestProperty("Range", "bytes=$from-")
            val got = connection.inputStream.use { it.readBytes() }
            check(connection.responseCode == 206 && got.contentEquals(bytes.copyOfRange(from.toInt(), bytes.size))) { "wrong bytes from $from" }
        }
        println("bytes equal, ${measure(server.url, 1_000_000)}")
    }
}
