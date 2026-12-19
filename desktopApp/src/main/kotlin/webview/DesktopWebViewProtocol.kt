package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopOsOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_STATE_KEY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewExtractPageScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInterceptHookScript
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

internal fun detectDesktopOs(osName: String): DesktopOs = desktopOsOf(osName)

@Serializable
internal data class HelperCommand(
    val mode: String,
    val extensionId: String,
    val url: String,
    val title: String,
    val proxyHost: String,
    val proxyPort: Int,
    val proxyUser: String,
    val proxyPassword: String,
    val domains: List<String> = emptyList(),
    val exactHosts: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val waitForSelector: String? = null,
    val script: String? = null,
    val intercept: List<String> = emptyList(),
    val captureResponseBody: Boolean = false,
    val timeoutMillis: Long? = null,
    val cookies: List<WebViewCookie> = emptyList(),
    val storageDir: String,
) {
    fun toPolicy(): WebViewPolicy = WebViewPolicy(extensionId, domains, exactHosts)
}

@Serializable
internal data class HelperResult(
    val ok: Boolean,
    val error: String? = null,
    val url: String = "",
    val html: String = "",
    val scriptResult: String? = null,
    val intercepted: List<InterceptedRequest> = emptyList(),
    val cookies: List<WebViewCookie> = emptyList(),
    val userAgent: String? = null,
    val cancelled: Boolean = false,
    // why: WebView2 is driven without its cookie manager, so it reports the page's document.cookie and cookieJarRead = false
    val pageCookie: String? = null,
    val cookieJarRead: Boolean = true,
)

/** Runs [builder] with [stdin] and its output sent to temp files, so a page larger than the pipe buffer cannot stall the helper. */
internal fun runCaptured(builder: ProcessBuilder, stdin: String, timeoutMillis: Long?): CapturedRun {
    val out = File.createTempFile("tyba-webview", ".out")
    val err = File.createTempFile("tyba-webview", ".err")
    try {
        val process = builder.redirectOutput(out).redirectError(err).start()
        try {
            process.outputStream.bufferedWriter().use { it.write(stdin) }
            val finished = if (timeoutMillis != null) {
                process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)
            } else {
                process.waitFor()
                true
            }
            if (!finished) return CapturedRun(timedOut = true, exitCode = null, stdout = "", stderr = "")
            return CapturedRun(timedOut = false, exitCode = process.exitValue(), stdout = out.readText().trim(), stderr = err.readText().trim())
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    } finally {
        out.delete()
        err.delete()
    }
}

internal data class CapturedRun(val timedOut: Boolean, val exitCode: Int?, val stdout: String, val stderr: String)

internal val helperJson: Json = Json { ignoreUnknownKeys = true }

internal fun selectorPollScript(selector: String): String {
    val quoted = helperJson.encodeToString(selector)
    return "Boolean(document.querySelector($quoted))"
}

internal fun extractPageScript(userScript: String?, stateKey: String = WEBVIEW_SCRIPT_STATE_KEY): String = webViewExtractPageScript(userScript, stateKey)

internal fun interceptHookScript(
    domains: List<String> = emptyList(),
    exactHosts: List<String> = emptyList(),
    patterns: List<String> = emptyList(),
    captureResponseBody: Boolean = false,
): String = webViewInterceptHookScript(domains, exactHosts, patterns, captureResponseBody)

internal fun interceptHookScript(command: HelperCommand): String = interceptHookScript(command.domains, command.exactHosts, command.intercept, command.captureResponseBody)

/** Escapes [value] as a C# string literal for generated WebView2 helper code. */
internal fun csharpStringLiteral(value: String): String = buildString {
    append('"')
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
        }
    }
    append('"')
}

internal fun helperProcessCommand(
    javaBin: String = defaultJavaBinary(),
    classpath: String = System.getProperty("java.class.path").orEmpty(),
): List<String> = listOf(
    javaBin,
    "--enable-native-access=ALL-UNNAMED",
    "-Xmx256m",
    "-cp",
    classpath,
    "io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewHelperKt",
)

internal fun defaultJavaBinary(): String {
    val home = System.getProperty("java.home").orEmpty()
    val exe = if (DesktopOs.current() == DesktopOs.WINDOWS) "java.exe" else "java"
    val candidate = File(File(home, "bin"), exe)
    return if (candidate.isFile) candidate.absolutePath else exe
}

internal fun parseCookieHeaderPairs(cookieHeader: String?, domain: String): List<WebViewCookie> {
    if (cookieHeader.isNullOrBlank()) return emptyList()
    val host = domain.trim().lowercase().trimStart('.').trimEnd('.')
    if (host.isEmpty()) return emptyList()
    return cookieHeader.split(';').mapNotNull { part ->
        val trimmed = part.trim()
        val eq = trimmed.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val name = trimmed.substring(0, eq).trim()
        if (name.isEmpty()) return@mapNotNull null
        WebViewCookie(name = name, value = trimmed.substring(eq + 1).trim(), domain = host, path = "/")
    }
}
