package io.gitlab.marcosfariasdev.tyba.desktop.webview

import kotlin.system.exitProcess

/**
 * Isolated child-process entrypoint for desktop WebView execution (ADR 0158).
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
): HelperResult = try {
    val command = helperJson.decodeFromString(HelperCommand.serializer(), input)
    runner(os, command)
} catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
    // why: helper process boundary converts any native/JNA or JSON failure into a structured HelperResult on stdout
    HelperResult(ok = false, error = e.message ?: e::class.simpleName ?: "WebView helper failed")
}

private fun dispatchNativeDriver(os: DesktopOs, command: HelperCommand): HelperResult = when (os) {
    DesktopOs.LINUX -> WebKitGtkDriver.run(command)
    DesktopOs.WINDOWS -> WebView2Driver.run(command)
    DesktopOs.MACOS -> WkWebViewDriver.run(command)
    DesktopOs.OTHER -> HelperResult(ok = false, error = "Unsupported desktop OS")
}
