package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlin.random.Random

/** Default page-global key of the async script state; drivers use [webViewScriptStateKey] to make it unpredictable. */
public const val WEBVIEW_SCRIPT_STATE_KEY: String = "__tybaScriptState"

/** Marker the extraction script returns while an awaited user script Promise is still pending. */
public const val WEBVIEW_SCRIPT_PENDING: String = "__tybaScriptPending"

// why: a check that needs no one solves itself in a few seconds, so only one that stays is handed back as the page
private const val BROWSER_CHECK_WAIT_MILLIS = 10_000L

/**
 * Builds the expression a driver polls until it is true: [selector] matches, or a browser check has stayed on the page for
 * [checkMillis], which no wait would get past. The host then reports the check.
 */
public fun webViewPageReadyScript(selector: String?, checkMillis: Long = BROWSER_CHECK_WAIT_MILLIS): String {
    val quoted = selector?.takeIf { it.isNotBlank() }?.let { lenientJson.encodeToString(it) } ?: "null"
    return """
        (() => {
          const selector = $quoted;
          if (selector && document.querySelector(selector)) return true;
          if (typeof globalThis._cf_chl_opt !== "object" && !document.querySelector(".cf-browser-verification")) {
            delete globalThis.__tybaCheckSince;
            return false;
          }
          if (globalThis.__tybaCheckSince === undefined) globalThis.__tybaCheckSince = Date.now();
          return Date.now() - globalThis.__tybaCheckSince >= $checkMillis;
        })()
    """.trimIndent()
}

/** [source] as a document-start script of the top frame only: other frames are someone else's pages. */
public fun webViewInitScript(source: String): String = "(() => {\nif (window !== window.top) return;\n$source\n})();"

/** A fresh non-enumerable page-global key for one headless load's async script state. */
public fun webViewScriptStateKey(): String = "__tybaScript_" + Random.nextLong().and(Long.MAX_VALUE).toString(16)

/** JSON payload returned by [webViewExtractPageScript] once the page and optional user script have settled. */
@Serializable
public data class WebViewPagePayload(
    val url: String = "",
    val html: String = "",
    val scriptResult: String? = null,
    val userAgent: String? = null,
    val intercepted: List<InterceptedRequest> = emptyList(),
    val pageCookie: String? = null,
    val scriptError: String? = null,
)

/**
 * Builds the expression a driver evaluates to read the page and its user script. A returned Promise is awaited
 * across evaluations through a temporary non-enumerable global state keyed by [stateKey]; a pending Promise
 * returns [WEBVIEW_SCRIPT_PENDING], rejection or a thrown error resolves to a null script result with its message as the script error, and the state
 * global is deleted once read. Values serialize as strings, other non-null values as JSON, null/undefined as null.
 */
public fun webViewExtractPageScript(userScript: String?, stateKey: String = WEBVIEW_SCRIPT_STATE_KEY): String {
    val key = lenientJson.encodeToString(stateKey)
    val pending = lenientJson.encodeToString(WEBVIEW_SCRIPT_PENDING)
    val userBlock = if (userScript.isNullOrBlank()) {
        "return payload(null);"
    } else {
        """
        const state = { __tyba: 1, done: false, value: null, error: null };
        const why = (e) => {
          try { return String((e && e.message) || e).slice(0, 1000); } catch (_) { return "script failed"; }
        };
        const fail = (e) => { state.value = null; state.error = why(e); state.done = true; };
        const finish = (r) => {
          try { state.value = take(r); } catch (e) { fail(e); }
          state.done = true;
        };
        try {
          Object.defineProperty(globalThis, key, { value: state, configurable: true, enumerable: false, writable: false });
        } catch (_) {
          try { globalThis[key] = state; } catch (_) {}
        }
        let run = null;
        try {
          run = (async () => (
$userScript
          ))();
        } catch (e) {
          fail(e);
        }
        if (run && (typeof run === "object" || typeof run === "function") && typeof run.then === "function") {
          try {
            run.then((v) => finish(v), fail);
          } catch (e) {
            fail(e);
          }
        } else if (!state.done) {
          finish(run);
        }
        if (!state.done) return pending;
        try { delete globalThis[key]; } catch (_) {}
        return payload(state.value, state.error);
        """.trimIndent()
    }
    return """
        (() => {
          const key = $key;
          const pending = $pending;
          const take = (r) => r === undefined || r === null ? null : (typeof r === "string" ? r : JSON.stringify(r));
          const payload = (result, error) => JSON.stringify({
            url: String(location.href || ""),
            html: document.documentElement ? document.documentElement.outerHTML : "",
            scriptResult: result,
            scriptError: error || null,
            userAgent: navigator.userAgent || null,
            intercepted: typeof globalThis.__tybaTakeIntercepted === "function" ? globalThis.__tybaTakeIntercepted() : [],
            pageCookie: String(document.cookie || "")
          });
          const previous = globalThis[key];
          if (previous && previous.__tyba === 1) {
            if (!previous.done) return pending;
            try { delete globalThis[key]; } catch (_) {}
            return payload(previous.value, previous.error);
          }
          $userBlock
        })()
    """.trimIndent()
}

/**
 * Document-start hook recording allowlisted SPA fetch/XHR requests matching [patterns] with URL, method, request
 * headers and, when [captureResponseBody] is true, a bounded response status/body. All hook failures are swallowed
 * and original fetch/XHR behavior is preserved.
 */
public fun webViewInterceptHookScript(
    domains: List<String>,
    exactHosts: List<String>,
    patterns: List<String>,
    captureResponseBody: Boolean,
    maxEntries: Int = MAX_WEBVIEW_INTERCEPTED,
    maxBodyChars: Int = MAX_WEBVIEW_INTERCEPT_BODY_CHARS,
    maxTotalBodyChars: Int = MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS,
): String {
    val domainsJson = lenientJson.encodeToString(domains)
    val exactJson = lenientJson.encodeToString(exactHosts)
    val patternsJson = lenientJson.encodeToString(patterns)
    val capture = if (captureResponseBody) "true" else "false"
    return """
        (() => {
          if (globalThis.__tybaHooked) return;
          try { Object.defineProperty(globalThis, "__tybaHooked", { value: true, configurable: false, enumerable: false, writable: false }); } catch (_) {}
          const domains = $domainsJson;
          const exactHosts = $exactJson;
          const patterns = $patternsJson;
          const captureBodies = $capture;
          const MAX_ENTRIES = $maxEntries;
          const MAX_BODY = $maxBodyChars;
          const MAX_URL = 8192;
          const MAX_HEADERS = 64;
          const MAX_HEADER_NAME = 128;
          const MAX_HEADER_VALUE = 4096;
          const seen = [];
          let bodyBudget = $maxTotalBodyChars;
          const normalizeHost = (h) => {
            let s = String(h || "").trim().toLowerCase();
            if (s.startsWith("[")) s = s.slice(1);
            if (s.endsWith("]")) s = s.slice(0, -1);
            while (s.endsWith(".")) s = s.slice(0, -1);
            return s;
          };
          const allowedDomains = domains.map((d) => normalizeHost(d)).filter((d) => d.length > 0);
          const allowedExact = exactHosts.map((h) => normalizeHost(h)).filter((h) => h.length > 0);
          const isHostAllowed = (host) => {
            const h = normalizeHost(host);
            if (!h) return false;
            if (allowedExact.indexOf(h) >= 0) return true;
            for (const d of allowedDomains) {
              if (h === d || h.endsWith("." + d)) return true;
            }
            return false;
          };
          const parseUrl = (raw) => {
            try {
              const text = String(raw || "");
              if (!text || text.length > MAX_URL) return null;
              const u = new URL(text, location.href);
              const scheme = String(u.protocol || "").toLowerCase();
              if (scheme !== "http:" && scheme !== "https:") return null;
              if (u.username || u.password) return null;
              if (!isHostAllowed(u.hostname)) return null;
              return u.href;
            } catch (_) { return null; }
          };
          const matchesPattern = (url, raw) => {
            try {
              const pattern = String(raw || "").trim();
              if (!pattern) return false;
              let regex = null;
              if (pattern.startsWith("/") && pattern.endsWith("/i") && pattern.length > 3) {
                const body = pattern.slice(1, -2);
                if (body.length <= 256) { try { regex = new RegExp(body, "i"); } catch (_) {} }
              } else if (pattern.startsWith("/") && pattern.endsWith("/") && pattern.length > 2) {
                const body = pattern.slice(1, -1);
                if (body.length <= 256) { try { regex = new RegExp(body); } catch (_) {} }
              }
              if (regex) {
                try { return regex.test(url); } catch (_) { return false; }
              }
              return url.toLowerCase().indexOf(pattern.toLowerCase()) >= 0;
            } catch (_) { return false; }
          };
          const matches = (url) => {
            for (const p of patterns) {
              if (matchesPattern(url, p)) return true;
            }
            return false;
          };
          const headerMap = (h) => {
            const out = {};
            try {
              if (!h) return out;
              let count = 0;
              const add = (k, v) => {
                if (count >= MAX_HEADERS) return;
                const name = String(k === undefined || k === null ? "" : k).trim();
                if (!name || name.length > MAX_HEADER_NAME) return;
                const value = String(v === undefined || v === null ? "" : v);
                if (value.length > MAX_HEADER_VALUE) return;
                out[name] = value;
                count++;
              };
              if (typeof h.forEach === "function" && typeof h.get === "function") {
                h.forEach((v, k) => add(k, v));
              } else if (Array.isArray(h)) {
                for (const pair of h) {
                  if (Array.isArray(pair) && pair.length >= 2) add(pair[0], pair[1]);
                }
              } else if (typeof h === "object") {
                for (const k of Object.keys(h)) add(k, h[k]);
              }
            } catch (_) {}
            return out;
          };
          const rawHeaderMap = (xhr) => {
            try {
              const lines = String(xhr.getAllResponseHeaders() || "").split("\r\n");
              return headerMap(lines.filter((l) => l.indexOf(":") > 0).map((l) => [l.slice(0, l.indexOf(":")), l.slice(l.indexOf(":") + 1).trim()]));
            } catch (_) { return {}; }
          };
          const mergeHeaders = (a, b) => {
            const out = {};
            for (const k of Object.keys(a || {})) out[k] = a[k];
            for (const k of Object.keys(b || {})) out[k] = b[k];
            return out;
          };
          const canReadBounded = (response) => {
            try {
              return Boolean(response && response.body && typeof response.body.getReader === "function" && typeof TextDecoder === "function");
            } catch (_) {
              return false;
            }
          };
          const readBounded = async (response, limit) => {
            try {
              if (!(limit > 0)) return { body: "", truncated: true };
              if (!canReadBounded(response)) return { body: null, truncated: false };
              const reader = response.body.getReader();
              const chunks = [];
              let total = 0;
              let truncated = false;
              while (true) {
                const step = await reader.read();
                if (step.done) break;
                const value = step.value;
                if (!value || value.length === 0) continue;
                const remaining = limit - total;
                if (remaining <= 0) {
                  truncated = true;
                  try { await reader.cancel(); } catch (_) {}
                  break;
                }
                if (value.length > remaining) {
                  chunks.push(value.subarray(0, remaining));
                  total += remaining;
                  truncated = true;
                  try { await reader.cancel(); } catch (_) {}
                  break;
                }
                chunks.push(value);
                total += value.length;
              }
              const bytes = new Uint8Array(total);
              let offset = 0;
              for (const chunk of chunks) {
                bytes.set(chunk, offset);
                offset += chunk.length;
              }
              let text = new TextDecoder("utf-8").decode(bytes);
              if (text.length > limit) {
                text = text.slice(0, limit);
                truncated = true;
              }
              return { body: text, truncated: truncated };
            } catch (_) {
              return { body: null, truncated: false };
            }
          };
          const record = (rawUrl, method, headers) => {
            try {
              const url = parseUrl(rawUrl);
              if (!url || !matches(url)) return null;
              if (seen.length >= MAX_ENTRIES) return null;
              const entry = {
                url: url,
                method: String(method || "GET").toUpperCase().slice(0, 16),
                headers: headerMap(headers),
                responseStatus: null,
                responseBody: null,
                responseBodyTruncated: false,
                responseHeaders: {}
              };
              seen.push(entry);
              return entry;
            } catch (_) { return null; }
          };
          const reserveBody = () => {
            if (!captureBodies) return 0;
            const limit = Math.min(MAX_BODY, bodyBudget);
            if (limit > 0) bodyBudget -= limit;
            return limit;
          };
          const refundBody = (amount) => {
            if (amount > 0 && bodyBudget < $maxTotalBodyChars) {
              bodyBudget = Math.min($maxTotalBodyChars, bodyBudget + amount);
            }
          };
          const commitBody = (entry, status, text, truncated, reserved) => {
            try {
              if (!entry) {
                refundBody(reserved);
                return;
              }
              if (typeof status === "number" && status > 0) entry.responseStatus = status;
              if (text === undefined || text === null) {
                refundBody(reserved);
                return;
              }
              if (!(reserved > 0)) {
                entry.responseBody = "";
                entry.responseBodyTruncated = true;
                return;
              }
              let value = String(text);
              let cut = Boolean(truncated);
              if (value.length > reserved) {
                value = value.slice(0, reserved);
                cut = true;
              }
              if (value.length < reserved) refundBody(reserved - value.length);
              entry.responseBody = value;
              entry.responseBodyTruncated = cut;
            } catch (_) {}
          };
          try {
            Object.defineProperty(globalThis, "__tybaTakeIntercepted", {
              value: () => seen.splice(0, seen.length),
              configurable: false,
              enumerable: false,
              writable: false
            });
          } catch (_) {
            globalThis.__tybaTakeIntercepted = () => seen.splice(0, seen.length);
          }
          const origFetch = globalThis.fetch;
          if (typeof origFetch === "function") {
            globalThis.fetch = function(input, init) {
              let entry = null;
              try {
                const inputUrl = typeof input === "string" ? input : (input && input.url ? input.url : String(input));
                const method = (init && init.method) || (input && input.method) || "GET";
                const headers = mergeHeaders(headerMap(input && input.headers), headerMap(init && init.headers));
                entry = record(inputUrl, method, headers);
              } catch (_) {}
              const promise = origFetch.apply(this, arguments);
              if (entry && captureBodies) {
                try {
                  Promise.resolve(promise).then((response) => {
                    let status = null;
                    let reserved = 0;
                    try {
                      if (!response) return;
                      status = response.status;
                      entry.responseHeaders = headerMap(response.headers);
                      if (!canReadBounded(response)) {
                        commitBody(entry, status, null, false, 0);
                        return;
                      }
                      reserved = reserveBody();
                      if (!(reserved > 0)) {
                        commitBody(entry, status, "", true, 0);
                        return;
                      }
                      let clone = null;
                      try { clone = response.clone(); } catch (_) {}
                      if (!clone) {
                        commitBody(entry, status, null, false, reserved);
                        return;
                      }
                      readBounded(clone, reserved).then((bounded) => {
                        commitBody(entry, status, bounded.body, bounded.truncated, reserved);
                      }, () => {
                        commitBody(entry, status, null, false, reserved);
                      });
                    } catch (_) {
                      try { commitBody(entry, status, null, false, reserved); } catch (_) {}
                    }
                  }, () => {});
                } catch (_) {}
              }
              return promise;
            };
          }
          const XHR = globalThis.XMLHttpRequest;
          if (XHR && XHR.prototype) {
            const states = typeof WeakMap === "function" ? new WeakMap() : null;
            const origOpen = XHR.prototype.open;
            const origSetHeader = XHR.prototype.setRequestHeader;
            const origSend = XHR.prototype.send;
            if (typeof origOpen === "function") {
              XHR.prototype.open = function(method, url) {
                if (!states) return origOpen.apply(this, arguments);
                const previous = states.get(this);
                const state = { method: method, url: url, headers: {}, detach: null };
                // OPENED can synchronously call page handlers that set headers, send or reopen.
                states.set(this, state);
                let result;
                try {
                  result = origOpen.apply(this, arguments);
                } catch (error) {
                  if (states.get(this) === state) {
                    if (previous) states.set(this, previous);
                    else states.delete(this);
                  }
                  throw error;
                }
                if (previous && previous.detach) previous.detach();
                return result;
              };
            }
            if (typeof origSetHeader === "function") {
              XHR.prototype.setRequestHeader = function(name, value) {
                try {
                  const state = states ? states.get(this) : null;
                  if (state) state.headers[String(name)] = String(value);
                } catch (_) {}
                return origSetHeader.apply(this, arguments);
              };
            }
            if (typeof origSend === "function") {
              XHR.prototype.send = function() {
                let entry = null;
                let state = null;
                let detach = null;
                try {
                  state = states ? states.get(this) : null;
                  if (state && state.detach) state = null;
                  if (state) entry = record(state.url, state.method, state.headers);
                } catch (_) {}
                if (entry && captureBodies) {
                  try {
                    const xhr = this;
                    let active = false;
                    let listener = null;
                    let previous = null;
                    let wrapper = null;
                    detach = () => {
                      if (!active) return;
                      active = false;
                      if (state && state.detach === detach) state.detach = null;
                      try {
                        if (listener && typeof xhr.removeEventListener === "function") {
                          xhr.removeEventListener("loadend", listener);
                        }
                      } catch (_) {}
                      try {
                        if (wrapper && xhr.onloadend === wrapper) xhr.onloadend = previous;
                      } catch (_) {}
                    };
                    const finish = () => {
                      if (!active || states.get(xhr) !== state) return;
                      if (xhr.readyState !== undefined && xhr.readyState !== 4) return;
                      detach();
                      let status = null;
                      let reserved = 0;
                      try {
                        if (!xhr) return;
                        status = xhr.status;
                        if (!status) return;
                        entry.responseHeaders = rawHeaderMap(xhr);
                        reserved = reserveBody();
                        if (!(reserved > 0)) {
                          commitBody(entry, status, "", true, 0);
                          return;
                        }
                        const responseType = xhr.responseType || "";
                        let body = null;
                        if (responseType === "" || responseType === "text") {
                          const text = xhr.responseText;
                          if (typeof text === "string") body = text;
                        } else if (responseType === "json" && xhr.response !== undefined && xhr.response !== null) {
                          try {
                            const text = JSON.stringify(xhr.response);
                            if (typeof text === "string") body = text;
                          } catch (_) {}
                        }
                        commitBody(entry, status, body, false, reserved);
                      } catch (_) {
                        try { commitBody(entry, status, null, false, reserved); } catch (_) {}
                      }
                    };
                    if (typeof xhr.addEventListener === "function") {
                      listener = finish;
                      active = true;
                      xhr.addEventListener("loadend", listener);
                    } else {
                      previous = xhr.onloadend;
                      wrapper = function() {
                        if (!active) return;
                        try { if (typeof previous === "function") previous.apply(this, arguments); } catch (_) {}
                        finish();
                      };
                      active = true;
                      xhr.onloadend = wrapper;
                    }
                    if (state) state.detach = detach;
                  } catch (_) {
                    try { if (detach) detach(); } catch (_) {}
                    detach = null;
                  }
                }
                let result;
                try {
                  result = origSend.apply(this, arguments);
                } catch (error) {
                  try { if (detach) detach(); } catch (_) {}
                  if (state && state.detach === detach) state.detach = null;
                  throw error;
                }
                return result;
              };
            }
          }
        })();
    """.trimIndent()
}
