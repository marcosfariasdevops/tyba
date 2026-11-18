package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.core.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.core.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.fingerprint
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.encoding.Base64
import kotlin.system.exitProcess

private const val USAGE = """usage: tyba-harness <command>
  replay <ext-dir>...                       run every tests/*.json recording offline
  record [--grant=<host>]... [--setting=<key>=<value>]... [--source=<id>] <ext-dir> <name> <call> [arg...]
                                            run a call live and save tests/<name>.json ("-" is a null arg)
  record-chat [--grant=<host>]... [--source=<id>] [--seconds=<n>] [--frames=<file>] <ext-dir> <name> <item-id>
                                            connect to the item's chat and record what arrives for n seconds (default 30),
                                            or parse the frames in <file> instead (one per line, a blank line ends a batch;
                                            for a binary endpoint every line is base64);
                                            saves tests/<name>.json
  keygen <secret-file>                      write a new repo key and print the public key
  index <out-dir> <secret-file> <ext-dir>...  sign the extensions and write <out-dir>/index.json
An <ext-dir> holds manifest.json, dist/index.js and tests/."""

fun main(args: Array<String>): Unit = runBlocking {
    val code = runCatching { run(args.toList()) }.getOrElse {
        System.err.println("error: ${it.message}")
        1
    }
    exitProcess(code)
}

private suspend fun run(args: List<String>): Int {
    val rest = args.drop(1)
    when (args.firstOrNull()) {
        "replay" -> if (rest.isNotEmpty()) return replayAll(rest.map { ExtensionDir(File(it)) })
        "record" -> {
            val opts = rest.takeWhile { it.startsWith("--grant=") || it.startsWith("--setting=") || it.startsWith("--source=") }
            val grants = opts.filter { it.startsWith("--grant=") }.map { it.removePrefix("--grant=") }
            val settings = opts.filter { it.startsWith("--setting=") }.associate { it.removePrefix("--setting=").substringBefore('=') to it.substringAfter('=').substringAfter('=') }
            val source = opts.lastOrNull { it.startsWith("--source=") }?.removePrefix("--source=")
            val pos = rest.drop(opts.size)
            if (pos.size < 3) return usage()
            val ext = ExtensionDir(File(pos[0]))
            val rec = record(ext.load(), pos[2], pos.drop(3).map { it.takeUnless { a -> a == "-" } }, KtorFetcher(), grants, settings, source)
            val file = File(ext.testsDir, "${pos[1]}.json").also { it.parentFile.mkdirs() }
            file.writeText(json.encodeToString(rec) + "\n")
            println("wrote $file (${rec.exchanges.size} requests)")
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
                recordChatFrames(ext.load(), pos[2], batches, KtorFetcher(), grants, opt("source").lastOrNull())
            } else {
                recordChatLive(ext.load(), pos[2], seconds, KtorChatConnector(), KtorFetcher(), grants, opt("source").lastOrNull())
            }
            val file = File(ext.testsDir, "${pos[1]}.json").also { it.parentFile.mkdirs() }
            file.writeText(json.encodeToString(rec) + "\n")
            println("wrote $file (${rec.chatBatches.size} batches, ${rec.chatOutputs.sumOf { it.jsonObject["messages"]?.jsonArray?.size ?: 0 }} messages)")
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

private suspend fun replayAll(dirs: List<ExtensionDir>): Int {
    var failed = 0
    var total = 0
    for (dir in dirs) {
        val ext = dir.load()
        val cases = dir.testsDir.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }
        if (cases.isEmpty()) {
            System.err.println("FAIL ${ext.manifest.id}: no recordings in ${dir.testsDir}")
            failed++
        }
        for (case in cases) {
            total++
            val result = runCatching { replay(ext, json.decodeFromString(case.readText())) }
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
