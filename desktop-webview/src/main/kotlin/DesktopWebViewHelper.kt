package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import kotlin.system.exitProcess

/**
 * Isolated child-process entrypoint for desktop WebView execution (ADR 0003).
 * Reads [HelperCommand] JSON lines from stdin and writes one [HelperResult] JSON line per request.
 */
fun main() {
    val stdout = System.out
    val output = if (DesktopOs.current() == DesktopOs.LINUX) LinuxWebViewProcess.protocolOutput() else stdout
    System.setOut(System.err)
    val input = System.`in`.bufferedReader(Charsets.UTF_8)
    val writer = output.bufferedWriter(Charsets.UTF_8)
    while (true) {
        val line = input.readHelperFrame() ?: break
        val result = executeHelperCommand(line)
        writer.write(helperJson.encodeToString(HelperResult.serializer(), result))
        writer.write("\n")
        writer.flush()
        if (!result.ok || result.cancelled || (output === stdout && stdout.checkError())) break
    }
    writer.close()
    exitProcess(0)
}

internal fun executeHelperCommand(
    input: String,
    os: DesktopOs = DesktopOs.current(),
    runner: (DesktopOs, HelperCommand) -> HelperResult = ::dispatchNativeDriver,
): HelperResult = runCatchingContained {
    val command = helperJson.decodeFromString(HelperCommand.serializer(), input)
    runner(os, command)
}.getOrElse { e ->
    // why: helper process boundary converts any native/JNA or JSON failure, an Error included (a missing library is an UnsatisfiedLinkError), into a structured HelperResult on stdout
    val error = if (e is ExtensionRejected) e.message else null
    HelperResult(ok = false, error = error ?: "WebView helper failed (${e::class.simpleName ?: "unknown error"})")
}

private fun dispatchNativeDriver(os: DesktopOs, command: HelperCommand): HelperResult = when (os) {
    DesktopOs.LINUX -> WebKitGtkDriver.run(command)
    DesktopOs.WINDOWS -> WebView2Driver.run(command)
    DesktopOs.MACOS -> WkWebViewDriver.run(command)
    DesktopOs.OTHER -> HelperResult(ok = false, error = "Unsupported desktop OS")
}
