package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.resolveSubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.toWebVtt
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.encoding.Base64
import kotlin.system.exitProcess

private const val USAGE = """usage: tyba-harness <command>
  replay [--setting=<key>=<value>]... <ext-dir>...
                                            run every tests/*.json recording offline; --setting gives the values a recording lacks (secrets),
                                            to the extensions that declare the key; a value "@env:NAME" reads environment variable NAME
  record [--grant=<host>]... [--setting=<key>=<value>]... [--source=<id>]
         [--cookies=<host>:<name>=<value>[; ...]]... [--user-agent=<text>] <ext-dir> <name> <call> [arg...]
                                            run a call live and save tests/<name>.json ("-" is a null arg);
                                            secret settings are used but not saved: their literal and URL-encoded values are
                                            replaced by placeholders, a derived form (base64 Basic header, hash) is not, so read
                                            the recording before you commit it
                                            --cookies and --user-agent give the session of a browser signed in to the site, for an
                                            extension with webview; "@env:NAME" after the host reads the cookies from a variable.
                                            Values of 6 characters or more that those cookie names take are not saved
                                            as they are; a derived form, or a cookie the server adds under another name, is.
                                            The pages of an extension with webview open in the system's web engine: WebKitGTK on
                                            Linux (which needs a display), WebView2 on Windows, WKWebView on macOS. Its cookies of
                                            any name, and the Cookie and Authorization of the requests it saw, are not saved as
                                            they are either; the rest of a page is, so read the recording before you commit it
  record-chat [--grant=<host>]... [--source=<id>] [--seconds=<n>] [--frames=<file>] <ext-dir> <name> <item-id>
                                            connect to the item's chat and record what arrives for n seconds (default 30),
                                            or parse the frames in <file> instead (one per line, a blank line ends a batch;
                                            for a binary endpoint every line is base64);
                                            saves tests/<name>.json
  subtitle <file|url> [format]   print the WebVTT the app plays for a subtitle track (format: vtt, srt, ass, ttml, bcc)
  keygen <secret-file>                      write a new repo key and print the public key
  index <out-dir> <secret-file> <ext-dir>...  sign the extensions and write <out-dir>/index.json
An <ext-dir> holds manifest.json, dist/index.js and tests/."""

fun main(args: Array<String>): Unit = runBlocking {
    // why: the command line reports any failure, an Error included, as its one line and exit code 1
    val code = runCatchingContained { run(args.toList()) }.getOrElse {
        System.err.println("error: ${it.message}")
        1
    }
    exitProcess(code)
}

private suspend fun run(args: List<String>): Int {
    val rest = args.drop(1)
    when (args.firstOrNull()) {
        "replay" -> {
            val opts = rest.takeWhile { it.startsWith("--setting=") }
            val dirs = rest.drop(opts.size)
            if (dirs.isNotEmpty()) return replayAll(dirs.map { ExtensionDir(File(it)) }, settingsOf(opts))
        }

        "record" -> {
            val opts = rest.takeWhile { it.startsWith("--grant=") || it.startsWith("--setting=") || it.startsWith("--source=") || it.startsWith("--cookies=") || it.startsWith("--user-agent=") }
            val grants = opts.filter { it.startsWith("--grant=") }.map { it.removePrefix("--grant=") }
            val settings = settingsOf(opts)
            val source = opts.lastOrNull { it.startsWith("--source=") }?.removePrefix("--source=")
            val pos = rest.drop(opts.size)
            if (pos.size < 3) return usage()
            val ext = ExtensionDir(File(pos[0]))
            val loaded = ext.load()
            val cookies = cookiesOf(opts)
            val userAgent = opts.lastOrNull { it.startsWith("--user-agent=") }?.removePrefix("--user-agent=")
            require((cookies.isEmpty() && userAgent == null) || Capability.WEBVIEW in loaded.manifest.capabilities) { "--cookies and --user-agent need an extension with the webview capability" }
            val rec = record(loaded, pos[2], pos.drop(3).map { it.takeUnless { a -> a == "-" } }, KtorFetcher(harnessNetwork), grants, checkedSettings(loaded.manifest, settings), source, systemWebView(), cookies, userAgent)
            val file = File(ext.testsDir, "${pos[1]}.json").also { it.parentFile.mkdirs() }
            file.writeText(json.encodeToString(rec) + "\n")
            println("wrote $file (${rec.exchanges.size} requests)")
            val left = settings.keys - rec.settings.keys
            if (left.isNotEmpty()) println("secret setting(s) ${left.sorted().joinToString(", ")} not saved; pass them to replay with --setting=<key>=<value>")
            return 0
        }

        "record-chat" -> {
            val opts = rest.takeWhile { it.startsWith("--") }
            val pos = rest.drop(opts.size)
            if (pos.size != 3) return usage()
            fun opt(name: String) = opts.filter { it.startsWith("--$name=") }.map { it.substringAfter('=') }
            val grants = opt("grant")
            val frames = opt("frames").lastOrNull()
            val seconds = opt("seconds").lastOrNull()?.toInt() ?: 30
            val ext = ExtensionDir(File(pos[0]))
            val rec = if (frames != null) {
                val batches = File(frames).readLines().fold(mutableListOf(mutableListOf<String>())) { acc, l ->
                    if (l.isEmpty()) acc.add(mutableListOf()) else acc.last().add(l)
                    acc
                }.filter { it.isNotEmpty() }
                recordChatFrames(ext.load(), pos[2], batches, KtorFetcher(harnessNetwork), grants, opt("source").lastOrNull(), systemWebView())
            } else {
                recordChatLive(ext.load(), pos[2], seconds, KtorChatConnector(harnessNetwork), KtorFetcher(harnessNetwork), grants, opt("source").lastOrNull(), systemWebView())
            }
            val file = File(ext.testsDir, "${pos[1]}.json").also { it.parentFile.mkdirs() }
            file.writeText(json.encodeToString(rec) + "\n")
            println("wrote $file (${rec.chatBatches.size} batches, ${rec.chatOutputs.sumOf { it.jsonObject["messages"]?.jsonArray?.size ?: 0 }} messages)")
            return 0
        }

        "subtitle" -> if (rest.size in 1..2) {
            print(subtitleCommand(rest[0], rest.getOrNull(1)) { System.err.println(it) })
            return 0
        }

        "keygen" -> if (rest.size == 1) {
            val file = File(rest[0])
            if (file.exists()) throw IllegalStateException("$file exists; refusing to overwrite a key")
            val (secret, public) = keygen()
            Files.createFile(file.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
            file.writeText(Base64.encode(secret) + "\n")
            println("public key  ${Base64.encode(public)}\nfingerprint ${fingerprint(public)}")
            return 0
        }

        "index" -> if (rest.size >= 3) {
            val secret = Base64.decode(File(rest[1]).readText().trim())
            val index = buildIndex(File(rest[0]).also { it.mkdirs() }, secret, rest.drop(2).map { ExtensionDir(File(it)) })
            println("signed ${index.extensions.size} extension(s) into ${rest[0]}/index.json")
            return 0
        }
    }
    return usage()
}

private fun usage(): Int {
    System.err.println(USAGE)
    return 2
}

// why: the key is the text between the first and second `=`, the value everything after the second, so a value may hold `=`; `@env:NAME` reads the environment, keeping a secret out of process lists and shell history
internal fun settingsOf(opts: List<String>, env: (String) -> String? = System::getenv): Map<String, String> = opts.filter { it.startsWith("--setting=") }.associate {
    val spec = it.removePrefix("--setting=")
    val value = spec.substringAfter('=')
    spec.substringBefore('=') to if (value.startsWith("@env:")) requireNotNull(env(value.removePrefix("@env:"))) { "environment variable ${value.removePrefix("@env:")} is not set" } else value
}

// why: the host is before the first `:`, the cookies are what a browser puts in its Cookie header, or `@env:NAME` to keep them out of the shell history
internal fun cookiesOf(opts: List<String>, env: (String) -> String? = System::getenv): List<WebViewCookie> = opts.filter { it.startsWith("--cookies=") }.flatMap { opt ->
    val spec = opt.removePrefix("--cookies=")
    val host = spec.substringBefore(':', "")
    require(host.isNotEmpty() && '=' !in host) { "--cookies takes <host>:<name>=<value>" }
    val rest = spec.substringAfter(':')
    require(!rest.startsWith("//")) { "--cookies takes a host, not an address" }
    val header = if (rest.startsWith("@env:")) requireNotNull(env(rest.removePrefix("@env:"))) { "environment variable ${rest.removePrefix("@env:")} is not set" } else rest
    header.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map {
        require('=' in it) { "--cookies: a cookie is <name>=<value>" }
        WebViewCookie(it.substringBefore('='), it.substringAfter('='), host)
    }
}

internal suspend fun replayAll(dirs: List<ExtensionDir>, settings: Map<String, String> = emptyMap()): Int {
    var failed = 0
    var total = 0
    val loaded = dirs.map { it to it.load() }
    val unknown = settings.keys.filter { k -> loaded.none { (_, e) -> e.manifest.settings.any { it.key == k } } }
    require(unknown.isEmpty()) { "no extension declares setting ${unknown.sorted().joinToString(", ")}" }
    for ((dir, ext) in loaded) {
        val given = checkedSettings(ext.manifest, settings.filterKeys { k -> ext.manifest.settings.any { it.key == k } })
        val cases = dir.testsDir.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }
        if (cases.isEmpty()) {
            System.err.println("FAIL ${ext.manifest.id}: no recordings in ${dir.testsDir}")
            failed++
        }
        for (case in cases) {
            total++
            // why: a case that fails, whatever the extension throws, is one failed case and the run goes on
            val result = runCatchingContained { replay(ext, json.decodeFromString(case.readText()), given) }
            if (result.isSuccess) {
                println("ok   ${ext.manifest.id} ${case.nameWithoutExtension}")
            } else {
                failed++
                println("FAIL ${ext.manifest.id} ${case.nameWithoutExtension}: ${result.exceptionOrNull()?.message}")
            }
        }
    }
    println("$total case(s), $failed failure(s)")
    return if (failed == 0) 0 else 1
}

/** Reads [input] (file or http(s) URL), reports the resolved format through [log], returns the WebVTT. */
internal suspend fun subtitleCommand(input: String, format: String? = null, log: (String) -> Unit): String {
    val text = if (input.startsWith("http://") || input.startsWith("https://")) {
        KtorFetcher(harnessNetwork).fetchWithoutRedirects(HttpRequest(input)).body
    } else {
        File(input).readText()
    }
    val f = resolveSubtitleFormat(format, input, text) ?: error("unknown subtitle format")
    log("format: ${f.name.lowercase()}")
    return if (f == SubtitleFormat.VTT) text else toWebVtt(text, f)
}
