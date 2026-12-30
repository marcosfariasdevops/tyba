package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.NativeLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewScriptStateKey
import java.io.File
import java.security.MessageDigest
import java.util.UUID

internal object WkWebViewDriver {
    private const val PROCESS_GRACE_MILLIS = 5_000L
    private const val SANDBOX = "/usr/bin/sandbox-exec"
    private const val OSASCRIPT = "/usr/bin/osascript"
    private const val WEBKIT = "/System/Library/Frameworks/WebKit.framework/WebKit"
    private const val NETWORK = "/System/Library/Frameworks/Network.framework/Network"

    // why: with no navigation handler, which JXA cannot give, WebKit opens every address it cannot load (mailto:, an app's own scheme) in
    // another app, also from a frame or a page nobody sees. In this sandbox the system refuses to open anything for the process
    private const val OPENS_NO_APP = "(version 1)(allow default)(deny lsopen)"

    internal fun hostCommand(): List<String> = listOf(SANDBOX, "-p", OPENS_NO_APP, OSASCRIPT, "-l", "JavaScript", "-")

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

    /** What this system lacks to run the driver, or null when nothing; [usable] says whether a program or framework at a path is there. */
    fun missing(osVersion: String = System.getProperty("os.version").orEmpty(), usable: (String) -> Boolean = ::isUsable): String? {
        if (!isMacOS14OrLater(osVersion)) return "WKWebView needs macOS 14 or later, this is $osVersion"
        val lacking = listOf(SANDBOX, OSASCRIPT, WEBKIT, NETWORK).filterNot(usable)
        return if (lacking.isEmpty()) null else "WKWebView needs ${lacking.joinToString(", ")}"
    }

    private fun isUsable(path: String): Boolean = if (path.startsWith("/usr/bin/")) File(path).canExecute() else canLoad(path)

    private fun canLoad(path: String): Boolean = runCatching {
        NativeLibrary.getInstance(path)
        true
    }.getOrDefault(false)

    internal fun buildWkWebViewScript(command: HelperCommand): String {
        val pollScript = command.waitForSelector?.let(::selectorPollScript)
        val extractScript = extractPageScript(command.script, webViewScriptStateKey())
        val initScript = initScriptOf(command)?.let {
            "cfg.userContentController.addUserScript($.WKUserScript.alloc.initWithSourceInjectionTimeForMainFrameOnly(${helperJson.encodeToString(it)}, $.WKUserScriptInjectionTimeAtDocumentStart, true));"
        }.orEmpty()
        // why: a store by name stays on the disk and is the same one for every program that runs osascript, the app included
        val dataStore = if (command.keepsSessions) "dataStoreForIdentifier(uuid)" else "nonPersistentDataStore"
        val pendingLiteral = helperJson.encodeToString(WEBVIEW_SCRIPT_PENDING)
        return """
            ObjC.import('Cocoa');
            ObjC.import('WebKit');
            ObjC.import('Foundation');
            ObjC.import('Network');
            ObjC.import('stdlib');

            const isNil = (value) => value === null || value === undefined || (typeof value.isNil === 'function' && value.isNil());
            const errorText = (error) => String(ObjC.unwrap(error.localizedDescription));
            const report = (text) => $.NSFileHandle.fileHandleWithStandardError.writeData($(text + '\n').dataUsingEncoding($.NSUTF8StringEncoding));
            let ended = false;
            const finishWith = (obj) => {
              if (ended) return;
              ended = true;
              const data = $(JSON.stringify(obj) + '\n').dataUsingEncoding($.NSUTF8StringEncoding);
              $.NSFileHandle.fileHandleWithStandardOutput.writeData(data);
              $.exit(0);
            };
            const fail = (error) => finishWith({ ok: false, error: error });
            // An exception inside a callback would leave the app running until the timeout.
            const guard = (action) => function () {
              try { return action.apply(this, arguments); } catch (e) { report(String(e)); fail('WKWebView failed: ' + e); }
            };

            guard(() => {
              const cmd = JSON.parse(ObjC.unwrap($.NSProcessInfo.processInfo.environment.objectForKey('TYBA_WV_CMD')));
              const domains = (cmd.domains || []).map(d => String(d).toLowerCase());
              const exactHosts = (cmd.exactHosts || []).map(h => String(h).toLowerCase());
              const isHostAllowed = (host) => {
                const h = String(host || '').toLowerCase().replace(/^\[|\]$/g, '').replace(/\.$/, '');
                if (!h) return false;
                if (exactHosts.includes(h)) return true;
                return domains.some(d => h === d || h.endsWith('.' + d));
              };

              // These C functions are in no BridgeSupport file, so JXA learns their types here.
              ObjC.bindFunction('nw_endpoint_create_host', ['id', ['char *', 'char *']]);
              ObjC.bindFunction('nw_proxy_config_create_http_connect', ['id', ['id', 'id']]);
              ObjC.bindFunction('nw_proxy_config_set_username_and_password', ['void', ['id', 'char *', 'char *']]);
              const endpoint = $.nw_endpoint_create_host(cmd.proxyHost, String(cmd.proxyPort));
              const proxyCfg = $.nw_proxy_config_create_http_connect(endpoint, $());
              if (isNil(proxyCfg)) return fail('macOS 14+ Network.framework proxy configuration is required for fail-closed WebView routing');
              $.nw_proxy_config_set_username_and_password(proxyCfg, cmd.proxyUser, cmd.proxyPassword);

              const uuid = $.NSUUID.alloc.initWithUUIDString(${helperJson.encodeToString(macDataStoreUuid(command.extensionId))});
              const store = $.WKWebsiteDataStore.$dataStore;
              if (!store.respondsToSelector('setProxyConfigurations:')) return fail('macOS 14+ WKWebsiteDataStore.proxyConfigurations is required for fail-closed WebView routing');
              store.proxyConfigurations = $.NSArray.arrayWithObject(proxyCfg);

              const cfg = $.WKWebViewConfiguration.alloc.init;
              cfg.websiteDataStore = store;
              cfg.preferences.javaScriptCanOpenWindowsAutomatically = false;
              cfg.preferences.fraudulentWebsiteWarningEnabled = false;
              // WebKit sends these past the proxy, and only its own list of features turns them off (as on iOS, WebKitFeatures.kt).
              const features = $.WKPreferences._features;
              const known = {};
              for (let i = 0; i < features.count; i++) known[ObjC.unwrap(features.objectAtIndex(i).key)] = features.objectAtIndex(i);
              for (const key of ['PeerConnectionEnabled', 'AVFoundationEnabled', 'WebTransportEnabled', 'DNSPrefetchingEnabled']) {
                const feature = known[key];
                if (feature) cfg.preferences._setEnabledForFeature(false, feature);
                const optional = key === 'WebTransportEnabled' || key === 'DNSPrefetchingEnabled';
                if (feature ? cfg.preferences._isEnabledForFeature(feature) : !optional) return fail('this macOS cannot keep a web view to its proxy: ' + key);
              }
              const userScript = $.WKUserScript.alloc.initWithSourceInjectionTimeForMainFrameOnly(${helperJson.encodeToString(interceptHookScript(command))}, $.WKUserScriptInjectionTimeAtDocumentStart, false);
              cfg.userContentController.addUserScript(userScript);
              $initScript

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
                if (!isNil(cookie)) cookieStore.setCookieCompletionHandler(cookie, () => {});
              });

              const app = $.NSApplication.sharedApplication;
              app.setActivationPolicy(cmd.mode === 'interactive' ? $.NSApplicationActivationPolicyRegular : $.NSApplicationActivationPolicyAccessory);
              const frame = $.NSMakeRect(0, 0, 1024, 720);
              const after = (seconds, action) => $.NSTimer.scheduledTimerWithTimeIntervalRepeatsBlock(seconds, false, guard(action));
              let webView = null;

              const evaluate = (script, onText) => webView.evaluateJavaScriptCompletionHandler(script, guard((res) => {
                onText(isNil(res) ? null : String(ObjC.unwrap(res)));
              }));
              const extract = () => evaluate(${helperJson.encodeToString(extractScript)}, (text) => {
                if (text === $pendingLiteral) { after(0.05, extract); return; }
                let payload = {};
                if (text) {
                  try { payload = JSON.parse(text); } catch (_) {}
                }
                cookieStore.getAllCookies(guard((nsCookies) => {
                  const outCookies = [];
                  for (let i = 0; i < nsCookies.count; i++) {
                    const c = nsCookies.objectAtIndex(i);
                    const dom = ObjC.unwrap(c.domain).replace(/^\./, '');
                    if (isHostAllowed(dom)) {
                      outCookies.push({ name: ObjC.unwrap(c.name), value: ObjC.unwrap(c.value), domain: dom, path: ObjC.unwrap(c.path) || '/', secure: Boolean(c.isSecure), httpOnly: Boolean(c.isHTTPOnly) });
                    }
                  }
                  finishWith({ ok: true, url: payload.url || cmd.url, html: payload.html || '', scriptResult: payload.scriptResult === undefined ? null : payload.scriptResult, scriptError: payload.scriptError || null, intercepted: payload.intercepted || [], cookies: outCookies, userAgent: payload.userAgent || null });
                }));
              });
              const poll = ${helperJson.encodeToString(pollScript)};
              const waitThenExtract = () => {
                if (!poll) { extract(); return; }
                evaluate(poll, (found) => {
                  if (found === 'true' || found === '1') extract(); else after(0.15, waitThenExtract);
                });
              };
              let loaded = false;
              const loadFailed = (error) => {
                if (cmd.mode !== 'headless') return;
                const domain = ObjC.unwrap(error.domain);
                // A page that moves on before it finished ends its first load this way, and the next one tells how it went.
                if (domain === 'NSURLErrorDomain' && Number(error.code) === -999) return;
                fail('the web view did not load the page: ' + errorText(error));
              };

              // JXA refuses a delegate method that takes a block (decisionHandler), so the content rules below keep each page to the
              // allowlist, the sandbox this runs in (hostCommand) keeps it from opening other apps, and the store's proxy configuration
              // holds the proxy's login.
              ObjC.registerSubclass({
                name: 'TybaWkNavDelegate',
                superclass: 'NSObject',
                protocols: ['WKNavigationDelegate', 'NSWindowDelegate'],
                methods: {
                  'webView:didFinishNavigation:': {
                    types: ['void', ['id', 'id']],
                    implementation: guard(() => {
                      if (cmd.mode !== 'headless' || loaded) return;
                      loaded = true;
                      waitThenExtract();
                    })
                  },
                  'webView:didFailProvisionalNavigation:withError:': {
                    types: ['void', ['id', 'id', 'id']],
                    implementation: guard((wv, nav, error) => loadFailed(error))
                  },
                  'webView:didFailNavigation:withError:': {
                    types: ['void', ['id', 'id', 'id']],
                    implementation: guard((wv, nav, error) => loadFailed(error))
                  },
                  'doneClicked:': {
                    types: ['void', ['id']],
                    implementation: guard(() => extract())
                  },
                  'windowWillClose:': {
                    types: ['void', ['id']],
                    implementation: guard(() => finishWith({ ok: true, cancelled: true }))
                  }
                }
              });
              const delegate = $.TybaWkNavDelegate.alloc.init;

              const open = () => {
                webView = $.WKWebView.alloc.initWithFrameConfiguration(frame, cfg);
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
                const req = $.NSMutableURLRequest.requestWithURL($.NSURL.URLWithString(cmd.url));
                const requestHeaders = cmd.headers || {};
                const headerKeys = Object.keys(requestHeaders);
                if (headerKeys.length > 0) {
                  const fields = $.NSMutableDictionary.alloc.init;
                  for (const key of headerKeys) fields.setObjectForKey(String(requestHeaders[key]), String(key));
                  req.allHTTPHeaderFields = fields;
                }
                webView.loadRequest(req);
              };

              if (cmd.mode === 'headless' && cmd.timeoutMillis) {
                after(cmd.timeoutMillis / 1000.0, () => fail('WKWebView timed out after ' + cmd.timeoutMillis + 'ms'));
              }
              // WebKit reaches this device's own addresses past the proxy, so nothing loads before it has taken the allowlist.
              $.WKContentRuleListStore.defaultStore.compileContentRuleListForIdentifierEncodedContentRuleListCompletionHandler('tyba-' + ObjC.unwrap(uuid.UUIDString), ${helperJson.encodeToString(WebViewRules(command.toPolicy()).contentRules())}, guard((list, error) => {
                if (isNil(list)) return fail('the web view did not take its allowlist: ' + errorText(error));
                cfg.userContentController.addContentRuleList(list);
                open();
              }));
              app.run;
              fail('WKWebView exited without a result');
            })();
        """.trimIndent()
    }

    fun run(command: HelperCommand): HelperResult {
        if (DesktopOs.current() != DesktopOs.MACOS) {
            return HelperResult(ok = false, error = "WkWebViewDriver runs on macOS only")
        }
        missing()?.let { return HelperResult(ok = false, error = it) }
        if (!WebViewRules(command.toPolicy()).allows(command.url)) {
            return HelperResult(ok = false, error = "a web view on macOS does not open an address of this device or its network")
        }
        val script = buildWkWebViewScript(command)
        val builder = ProcessBuilder(hostCommand())
            .apply { environment()["TYBA_WV_CMD"] = helperJson.encodeToString(HelperCommand.serializer(), command) }
        val run = runCaptured(builder, script, command.timeoutMillis?.plus(PROCESS_GRACE_MILLIS))
        return when {
            run.timedOut -> HelperResult(ok = false, error = "WKWebView timed out after ${command.timeoutMillis}ms", detail = run.stderr)
            run.exitCode != 0 || run.stdout.isEmpty() -> HelperResult(ok = false, error = "WKWebView exited with code ${run.exitCode}", detail = run.stderr)
            else -> helperJson.decodeFromString(HelperResult.serializer(), run.stdout).withDetail(run.stderr)
        }
    }
}
