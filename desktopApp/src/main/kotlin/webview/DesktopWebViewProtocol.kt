package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

internal enum class DesktopOs {
    LINUX,
    WINDOWS,
    MACOS,
    OTHER,
    ;

    companion object {
        fun current(): DesktopOs = detectDesktopOs(System.getProperty("os.name").orEmpty())
    }
}

internal fun detectDesktopOs(osName: String): DesktopOs {
    val n = osName.trim().lowercase()
    return when {
        "linux" in n -> DesktopOs.LINUX
        "mac" in n || "darwin" in n -> DesktopOs.MACOS
        "win" in n -> DesktopOs.WINDOWS
        else -> DesktopOs.OTHER
    }
}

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
    // why: WebView2 and WKWebView have no hook into the network layer here, so they report the page's document.cookie
    val pageCookie: String? = null,
)

internal val helperJson: Json = Json { ignoreUnknownKeys = true }

internal fun selectorPollScript(selector: String): String {
    val quoted = helperJson.encodeToString(selector)
    return "Boolean(document.querySelector($quoted))"
}

internal fun extractPageScript(userScript: String?): String {
    val runUser = if (userScript.isNullOrBlank()) {
        "null"
    } else {
        "(() => { try { const r = ($userScript); return r === undefined || r === null ? null : (typeof r === 'string' ? r : JSON.stringify(r)); } catch (e) { return null; } })()"
    }
    return """
        JSON.stringify({
          url: String(location.href || ""),
          html: document.documentElement ? document.documentElement.outerHTML : "",
          scriptResult: $runUser,
          userAgent: navigator.userAgent || null,
          intercepted: typeof globalThis.__tybaTakeIntercepted === "function" ? globalThis.__tybaTakeIntercepted() : [],
          pageCookie: String(document.cookie || "")
        })
    """.trimIndent()
}

internal fun interceptHookScript(): String = """
    (() => {
      if (globalThis.__tybaHooked) return;
      globalThis.__tybaHooked = true;
      const seen = [];
      globalThis.__tybaTakeIntercepted = () => seen.splice(0, seen.length);
      const record = (url, method, headers) => {
        try {
          seen.push({ url: new URL(String(url), location.href).href, method: String(method || "GET").toUpperCase(), headers: headers || {} });
        } catch (_) {}
      };
      const origFetch = globalThis.fetch;
      if (typeof origFetch === "function") {
        globalThis.fetch = function(input, init) {
          const u = typeof input === "string" ? input : (input && input.url ? input.url : "");
          const m = (init && init.method) || (input && input.method) || "GET";
          record(u, m, {});
          return origFetch.apply(this, arguments);
        };
      }
      const origOpen = XMLHttpRequest.prototype.open;
      XMLHttpRequest.prototype.open = function(method, url) {
        record(url, method, {});
        return origOpen.apply(this, arguments);
      };
    })();
""".trimIndent()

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
