package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopOsOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_STATE_KEY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewExtractPageScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInitScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInterceptHookScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewPageReadyScript
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.EOFException
import java.io.File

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
    val initScript: String? = null,
    val timeoutMillis: Long? = null,
    val cookies: List<WebViewCookie> = emptyList(),
    val storageDir: String,
    val keepsSessions: Boolean = true,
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
    val scriptError: String? = null,
    val intercepted: List<InterceptedRequest> = emptyList(),
    val cookies: List<WebViewCookie> = emptyList(),
    val userAgent: String? = null,
    val cancelled: Boolean = false,
    // why: WebView2 is driven without its cookie manager, so it reports the page's document.cookie and cookieJarRead = false
    val pageCookie: String? = null,
    val cookieJarRead: Boolean = true,
    // why: what the engine wrote to its error output, for the diagnostics only: it can name pages, so it stays out of error
    val detail: String? = null,
)

/** A failed result with [output], what the engine wrote to its error output. */
internal fun HelperResult.withDetail(output: String): HelperResult = if (ok) this else copy(detail = output)

internal val helperJson: Json = Json { ignoreUnknownKeys = true }

internal fun BufferedReader.readHelperFrame(): String? {
    val frame = StringBuilder()
    while (true) {
        when (val next = read()) {
            -1 -> {
                if (frame.isEmpty()) return null
                throw EOFException("Incomplete WebView helper frame")
            }

            '\n'.code -> return frame.toString()

            else -> frame.append(next.toChar())
        }
    }
}

internal fun selectorPollScript(selector: String): String = webViewPageReadyScript(selector)

/** The command's `initScript` as a document-start script; a sign-in window, where the person types, never gets one. */
internal fun initScriptOf(command: HelperCommand): String? = command.initScript?.takeIf { command.mode == "headless" && it.isNotBlank() }?.let(::webViewInitScript)

internal fun extractPageScript(userScript: String?, stateKey: String = WEBVIEW_SCRIPT_STATE_KEY): String = webViewExtractPageScript(userScript, stateKey)

internal fun interceptHookScript(
    domains: List<String> = emptyList(),
    exactHosts: List<String> = emptyList(),
    patterns: List<String> = emptyList(),
    captureResponseBody: Boolean = false,
): String = webViewInterceptHookScript(domains, exactHosts, patterns, captureResponseBody)

internal fun interceptHookScript(command: HelperCommand): String = interceptHookScript(command.domains, command.exactHosts, command.intercept, command.captureResponseBody)

/** Escapes [value] as a C# string literal for a constant in the WebView2 helper code. */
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
    webView2Loader: String? = System.getProperty(WEBVIEW2_LOADER),
): List<String> = listOfNotNull(
    javaBin,
    "--enable-native-access=ALL-UNNAMED",
    "-Xmx256m",
    webView2Loader?.let { "-D$WEBVIEW2_LOADER=$it" },
    "-cp",
    classpath,
    "io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewHelperKt",
)

private val ADDRESS = Regex("""\b[a-z][a-z0-9+.-]*://\S+""", RegexOption.IGNORE_CASE)
private val LINE_ENDS = Regex("""\s*[\r\n]+\s*""")

// why: a home folder names the person; the pattern catches one written another way than this process knows it
private val HOME = Regex("""([a-z]:)?[\\/]+(users|home)[\\/]+[^\\/\s:"']+""", RegexOption.IGNORE_CASE)
private const val FAILURE_CHARS = 2_000

/**
 * One line about a failed load for the diagnostics the person can copy: [error] and the end of the engine's own [output], without addresses, the
 * proxy's login or the person's [home] folder. What is private is taken out before the text is cut, so no half of it stays.
 */
internal fun webViewFailure(command: HelperCommand, error: String?, output: String?, home: String = System.getProperty("user.home").orEmpty()): String = listOfNotNull(error, output?.let { withoutPrivateParts(it, command, home).trim().takeLast(FAILURE_CHARS) }?.takeIf { it.isNotEmpty() })
    .joinToString(": ") { withoutPrivateParts(it, command, home) }
    .replace(LINE_ENDS, " | ")

private fun withoutPrivateParts(text: String, command: HelperCommand, home: String): String = listOf(command.proxyPassword to "<login>", home to "<home>")
    .filter { (secret, _) -> secret.length > 1 }
    .fold(text.replace(ADDRESS, "<address>")) { left, (secret, name) -> left.replace(secret, name, ignoreCase = true) }
    .replace(HOME, "<home>")

/**
 * Removes the JVM options the Linux launcher (`packaging/flatpak/tyba.sh`) hands the app through the environment: with them the helper would
 * write over the app's AOT training data, and a cache it cannot read makes the JVM print warnings to stdout, where the replies go.
 */
internal fun dropLauncherOptions(environment: MutableMap<String, String>) {
    environment.remove("JAVA_TOOL_OPTIONS")
}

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
