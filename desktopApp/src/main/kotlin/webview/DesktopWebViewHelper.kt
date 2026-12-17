package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import kotlin.system.exitProcess

/**
 * Isolated child-process entrypoint for desktop WebView execution (ADR 0003).
 * Reads a single [HelperCommand] JSON from stdin, runs the OS native driver, and prints [HelperResult] JSON to stdout.
 */
fun main() {
    val input = System.`in`.bufferedReader().readText()
    val result = executeHelperCommand(input)
    println(helperJson.encodeToString(HelperResult.serializer(), result))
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
    HelperResult(ok = false, error = e.message ?: e::class.simpleName ?: "WebView helper failed")
}

private fun dispatchNativeDriver(os: DesktopOs, command: HelperCommand): HelperResult = when (os) {
    DesktopOs.LINUX -> WebKitGtkDriver.run(command)
    DesktopOs.WINDOWS -> WebView2Driver.run(command)
    DesktopOs.MACOS -> WkWebViewDriver.run(command)
    DesktopOs.OTHER -> HelperResult(ok = false, error = "Unsupported desktop OS")
}
