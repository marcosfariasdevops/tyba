package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.NativeLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewScriptStateKey
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

internal object WkWebViewDriver {
    private const val PROCESS_GRACE_MILLIS = 5_000L

    internal fun macDataStoreUuid(extensionId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(extensionId.encodeToByteArray())
        // Format as RFC 4122 v4-compatible deterministic UUID string for NSUUID
        digest[6] = ((digest[6].toInt() and 0x0f) or 0x40).toByte()
        digest[8] = ((digest[8].toInt() and 0x3f) or 0x80).toByte()
        val msb = (0 until 8).fold(0L) { acc, i -> (acc shl 8) or (digest[i].toLong() and 0xff) }
        val lsb = (8 until 16).fold(0L) { acc, i -> (acc shl 8) or (digest[i].toLong() and 0xff) }
        return UUID(msb, lsb).toString().uppercase()
    }

    internal fun macProxyEndpoint(command: HelperCommand): String = "${command.proxyHost}:${command.proxyPort}"

    internal fun isMacOS14OrLater(osVersion: String): Boolean {
        // OpenJDK on macOS reports NSProcessInfo.operatingSystemVersion (e.g. 14.6.1), not the uname -r Darwin kernel.
        val parts = osVersion.trim().split('.')
        if (parts.isEmpty() || parts.any { it.isEmpty() || it.toIntOrNull() == null }) return false
        val major = parts.first().toIntOrNull() ?: return false
        return major >= 14
    }

    fun isAvailable(): Boolean {
        if (DesktopOs.current() != DesktopOs.MACOS) return false
        if (!isMacOS14OrLater(System.getProperty("os.version").orEmpty())) return false
        return File("/usr/bin/osascript").canExecute() &&
            canLoad("/System/Library/Frameworks/WebKit.framework/WebKit") &&
            canLoad("/System/Library/Frameworks/Network.framework/Network")
    }

    private fun canLoad(path: String): Boolean = runCatching {
        NativeLibrary.getInstance(path)
        true
    }.getOrDefault(false)

    internal fun buildWkWebViewScript(command: HelperCommand): String {
        val storeUuid = macDataStoreUuid(command.extensionId)
        val pollScript = command.waitForSelector?.let(::selectorPollScript)
        val extractScript = extractPageScript(command.script, webViewScriptStateKey())
        val hookScript = interceptHookScript(command)
        val pendingLiteral = helperJson.encodeToString(WEBVIEW_SCRIPT_PENDING)
        return """
            ObjC.import('Cocoa');
            ObjC.import('WebKit');
            ObjC.import('Foundation');
            ObjC.import('Network');
            ObjC.import('stdlib');

            function run() {
              const env = $.NSProcessInfo.processInfo.environment;
              const cmdRaw = ObjC.unwrap(env.objectForKey('TYBA_WV_CMD'));
              const cmd = JSON.parse(cmdRaw);
              const domains = (cmd.domains || []).map(d => String(d).toLowerCase());
              const exactHosts = (cmd.exactHosts || []).map(h => String(h).toLowerCase());
              const isHostAllowed = (host) => {
                const h = String(host || '').toLowerCase().replace(/^\[|\]$/g, '').replace(/\.$/, '');
                if (!h) return false;
                if (exactHosts.includes(h)) return true;
                return domains.some(d => h === d || h.endsWith('.' + d));
              };
              const isUrlAllowed = (raw) => {
                try {
                  const u = $.NSURL.URLWithString(String(raw));
                  const scheme = ObjC.unwrap(u.scheme || '').toLowerCase();
                  if (scheme !== 'http' && scheme !== 'https') return false;
                  if (ObjC.unwrap(u.user) || ObjC.unwrap(u.password)) return false;
                  return isHostAllowed(ObjC.unwrap(u.host));
                } catch (_) { return false; }
              };

              const endpoint = $.nw_endpoint_create_host(cmd.proxyHost, String(cmd.proxyPort));
              const proxyCfg = $.nw_proxy_config_create_http_connect(endpoint, null);
              if (!proxyCfg) {
                return JSON.stringify({ ok: false, error: 'macOS 14+ Network.framework proxy configuration is required for fail-closed WebView routing' });
              }
              $.nw_proxy_config_set_username_and_password(proxyCfg, cmd.proxyUser, cmd.proxyPassword);

              const uuid = $.NSUUID.alloc.initWithUUIDString(${helperJson.encodeToString(storeUuid)});
              const store = $.WKWebsiteDataStore.respondsToSelector('dataStoreForIdentifier:')
                ? $.WKWebsiteDataStore.dataStoreForIdentifier(uuid)
                : $.WKWebsiteDataStore.nonPersistentDataStore;
              if (!store.respondsToSelector('setProxyConfigurations:')) {
                return JSON.stringify({ ok: false, error: 'macOS 14+ WKWebsiteDataStore.proxyConfigurations is required for fail-closed WebView routing' });
              }
              store.proxyConfigurations = $.NSArray.arrayWithObject(proxyCfg);

              const cfg = $.WKWebViewConfiguration.alloc.init;
              cfg.websiteDataStore = store;
              cfg.preferences.javaScriptCanOpenWindowsAutomatically = false;
              const userScript = $.WKUserScript.alloc.initWithSourceInjectionTimeForMainFrameOnly(${helperJson.encodeToString(hookScript)}, $.WKUserScriptInjectionTimeAtDocumentStart, false);
              cfg.userContentController.addUserScript(userScript);

              const cookieStore = store.httpCookieStore;
              (cmd.cookies || []).forEach(c => {
                if (!isHostAllowed(c.domain)) return;
                const props = $.NSMutableDictionary.alloc.init;
                props.setObjectForKey(c.name, $.NSHTTPCookieName);
                props.setObjectForKey(c.value, $.NSHTTPCookieValue);
                props.setObjectForKey(c.domain, $.NSHTTPCookieDomain);
                props.setObjectForKey(c.path || '/', $.NSHTTPCookiePath);
                if (c.secure) props.setObjectForKey('TRUE', $.NSHTTPCookieSecure);
                const cookie = $.NSHTTPCookie.cookieWithProperties(props);
                if (cookie) cookieStore.setCookieCompletionHandler(cookie, null);
              });

              const app = $.NSApplication.sharedApplication;
              app.setActivationPolicy(cmd.mode === 'interactive' ? $.NSApplicationActivationPolicyRegular : $.NSApplicationActivationPolicyAccessory);
              const frame = $.NSMakeRect(0, 0, 1024, 720);
              const webView = $.WKWebView.alloc.initWithFrameConfiguration(frame, cfg);

              let resultJson = null;
              const finishWith = (obj) => {
                if (resultJson !== null) return;
                resultJson = JSON.stringify(obj);
                app.stop(null);
              };
              const extractPayload = (target, onPayload) => {
                if (resultJson !== null) return;
                target.evaluateJavaScriptCompletionHandler(${helperJson.encodeToString(extractScript)}, (res, err) => {
                  if (resultJson !== null) return;
                  if (err) { onPayload(null); return; }
                  const raw = (res === null || res === undefined) ? "" : ObjC.unwrap(res);
                  const text = (raw === null || raw === undefined) ? "" : String(raw);
                  if (text !== $pendingLiteral) { onPayload(text); return; }
                  $.NSTimer.scheduledTimerWithTimeIntervalRepeatsBlock(0.05, false, (timer) => {
                    extractPayload(target, onPayload);
                  });
                });
              };

              ObjC.registerSubclass({
                name: 'TybaWkNavDelegate',
                superclass: 'NSObject',
                protocols: ['WKNavigationDelegate', 'NSWindowDelegate'],
                methods: {
                  'webView:decidePolicyForNavigationAction:decisionHandler:': {
                    types: ['void', ['id', 'id', 'id', 'id']],
                    implementation: function(wv, action, handler) {
                      const targetUrl = ObjC.unwrap(action.request.URL.absoluteString);
                      const allow = targetUrl === 'about:blank' || isUrlAllowed(targetUrl);
                      handler(allow ? $.WKNavigationActionPolicyAllow : $.WKNavigationActionPolicyCancel);
                    }
                  },
                  'webView:didReceiveAuthenticationChallenge:completionHandler:': {
                    types: ['void', ['id', 'id', 'id']],
                    implementation: function(wv, challenge, handler) {
                      const space = challenge.protectionSpace;
                      const host = ObjC.unwrap(space.host);
                      if (host === cmd.proxyHost && space.port === cmd.proxyPort) {
                        const cred = $.NSURLCredential.credentialWithUserPasswordPersistence(cmd.proxyUser, cmd.proxyPassword, $.NSURLCredentialPersistenceNone);
                        handler($.NSURLSessionAuthChallengeUseCredential, cred);
                      } else {
                        handler($.NSURLSessionAuthChallengeCancelAuthenticationChallenge, null);
                      }
                    }
                  },
                  'webView:didFinishNavigation:': {
                    types: ['void', ['id', 'id']],
                    implementation: function(wv, nav) {
                      if (cmd.mode !== 'headless') return;
                      const runExtract = () => {
                        extractPayload(wv, (text) => {
                          let payload = { url: cmd.url, html: '' };
                          if (text) {
                            try { payload = JSON.parse(text); } catch (_) {}
                          }
                          cookieStore.getAllCookies((nsCookies) => {
                            const outCookies = [];
                            for (let i = 0; i < nsCookies.count; i++) {
                              const c = nsCookies.objectAtIndex(i);
                              const dom = ObjC.unwrap(c.domain).replace(/^\./, '');
                              if (isHostAllowed(dom)) {
                                outCookies.push({ name: ObjC.unwrap(c.name), value: ObjC.unwrap(c.value), domain: dom, path: ObjC.unwrap(c.path) || '/', secure: Boolean(c.isSecure), httpOnly: Boolean(c.isHTTPOnly) });
                              }
                            }
                            finishWith({ ok: true, url: isUrlAllowed(payload.url) ? payload.url : cmd.url, html: payload.html || '', scriptResult: payload.scriptResult === undefined ? null : payload.scriptResult, intercepted: payload.intercepted || [], cookies: outCookies, userAgent: payload.userAgent || null });
                          });
                        });
                      };
                      const poll = ${helperJson.encodeToString(pollScript)};
                      if (!poll) { runExtract(); return; }
                      const tick = $.NSTimer.scheduledTimerWithTimeIntervalRepeatsBlock(0.15, true, (timer) => {
                        wv.evaluateJavaScriptCompletionHandler(poll, (found, _) => {
                          if (found === true || String(found) === 'true' || String(found) === '1') {
                            timer.invalidate;
                            runExtract();
                          }
                        });
                      });
                    }
                  },
                  'doneClicked:': {
                    types: ['void', ['id']],
                    implementation: function(_) {
                      extractPayload(webView, (text) => {
                        let payload = { url: cmd.url, html: '' };
                        if (text) {
                          try { payload = JSON.parse(text); } catch (_) {}
                        }
                        cookieStore.getAllCookies((nsCookies) => {
                          const outCookies = [];
                          for (let i = 0; i < nsCookies.count; i++) {
                            const c = nsCookies.objectAtIndex(i);
                            const dom = ObjC.unwrap(c.domain).replace(/^\./, '');
                            if (isHostAllowed(dom)) {
                              outCookies.push({ name: ObjC.unwrap(c.name), value: ObjC.unwrap(c.value), domain: dom, path: ObjC.unwrap(c.path) || '/', secure: Boolean(c.isSecure), httpOnly: Boolean(c.isHTTPOnly) });
                            }
                          }
                          finishWith({ ok: true, url: isUrlAllowed(payload.url) ? payload.url : cmd.url, html: payload.html || '', scriptResult: payload.scriptResult === undefined ? null : payload.scriptResult, intercepted: payload.intercepted || [], cookies: outCookies, userAgent: payload.userAgent || null, cancelled: false });
                        });
                      });
                    }
                  },
                  'windowWillClose:': {
                    types: ['void', ['id']],
                    implementation: function(_) {
                      finishWith({ ok: true, cancelled: true });
                    }
                  }
                }
              });

              const delegate = $.TybaWkNavDelegate.alloc.init;
              webView.navigationDelegate = delegate;

              if (cmd.mode === 'interactive') {
                const win = $.NSWindow.alloc.initWithContentRectStyleMaskBackingDefer(frame, $.NSTitledWindowMask | $.NSClosableWindowMask | $.NSResizableWindowMask, $.NSBackingStoreBuffered, false);
                win.title = cmd.title || cmd.extensionId;
                win.delegate = delegate;
                const container = $.NSView.alloc.initWithFrame(frame);
                const doneBtn = $.NSButton.alloc.initWithFrame($.NSMakeRect(12, 682, 80, 28));
                doneBtn.title = 'Done';
                doneBtn.target = delegate;
                doneBtn.action = 'doneClicked:';
                webView.frame = $.NSMakeRect(0, 0, 1024, 676);
                container.addSubview(doneBtn);
                container.addSubview(webView);
                win.contentView = container;
                win.makeKeyAndOrderFront(null);
                app.activateIgnoringOtherApps(true);
              }

              if (cmd.mode === 'headless' && cmd.timeoutMillis) {
                $.NSTimer.scheduledTimerWithTimeIntervalRepeatsBlock(cmd.timeoutMillis / 1000.0, false, () => {
                  finishWith({ ok: false, error: 'WKWebView timed out after ' + cmd.timeoutMillis + 'ms' });
                });
              }

              const req = $.NSMutableURLRequest.requestWithURL($.NSURL.URLWithString(cmd.url));
              const requestHeaders = cmd.headers || {};
              const headerKeys = Object.keys(requestHeaders);
              if (headerKeys.length > 0) {
                const fields = $.NSMutableDictionary.alloc.init;
                for (const key of headerKeys) fields.setObjectForKey(String(requestHeaders[key]), String(key));
                req.allHTTPHeaderFields = fields;
              }
              webView.loadRequest(req);
              app.run;
              const outText = resultJson || JSON.stringify({ ok: false, error: 'WKWebView exited without result' });
              const data = $(outText + '\n').dataUsingEncoding($.NSUTF8StringEncoding);
              $.NSFileHandle.fileHandleWithStandardOutput.writeData(data);
              $.exit(0);
            }
            run();
        """.trimIndent()
    }

    fun run(command: HelperCommand): HelperResult {
        if (DesktopOs.current() != DesktopOs.MACOS) {
            return HelperResult(ok = false, error = "WkWebViewDriver runs on macOS only")
        }
        if (!isAvailable()) {
            return HelperResult(ok = false, error = "macOS 14+ WebKit.framework / Network.framework / osascript is unavailable")
        }
        val script = buildWkWebViewScript(command)
        val process = ProcessBuilder("/usr/bin/osascript", "-l", "JavaScript", "-")
            .apply { environment()["TYBA_WV_CMD"] = helperJson.encodeToString(HelperCommand.serializer(), command) }
            .redirectErrorStream(false)
            .start()
        return try {
            process.outputStream.bufferedWriter().use { it.write(script) }
            val timeout = command.timeoutMillis?.plus(PROCESS_GRACE_MILLIS)
            if (timeout != null) {
                if (!process.waitFor(timeout, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly()
                    return HelperResult(ok = false, error = "WKWebView timed out after ${command.timeoutMillis}ms")
                }
            } else {
                process.waitFor()
            }
            val stdout = process.inputStream.bufferedReader().readText().trim()
            val stderr = process.errorStream.bufferedReader().readText().trim()
            if (stdout.isEmpty()) {
                HelperResult(ok = false, error = stderr.ifEmpty { "WKWebView exited with code ${process.exitValue()}" })
            } else {
                helperJson.decodeFromString(HelperResult.serializer(), stdout)
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
