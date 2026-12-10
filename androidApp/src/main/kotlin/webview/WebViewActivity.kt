package io.gitlab.marcosfariasdev.tyba.webview

import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import kotlinx.coroutines.launch
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * Interactive browser session Activity for extensions declaring `Capability.WEBVIEW` (ADR 0158).
 * Enforces the extension's domain allowlist and syncs cleared/updated cookies and `User-Agent` back on Done.
 */
class WebViewActivity : ComponentActivity() {
    private var session: InteractiveWebViewRequest? = null
    private var webView: WebView? = null
    private var cookieManager: CookieManager? = null
    private var webStorage: WebStorage? = null
    private val visitedHosts: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var finished = false

    private lateinit var titleView: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var backButton: Button
    private lateinit var forwardButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getStringExtra(EXTRA_SESSION_ID)
        val req = id?.let(WebViewSessionRegistry::get)
        if (req == null) {
            finish()
            return
        }
        session = req
        runCatching { URI(req.url).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts += it }

        val dp = { value: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setBackgroundColor(0xFFF3F3F5.toInt())
        }
        val cancelButton = toolbarButton("✕", getString(R.string.webview_cancel)) { cancelAndFinish() }
        titleView = TextView(this).apply {
            text = req.title
            textSize = 16f
            setTextColor(0xFF1A1A1A.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), 0)
        }
        backButton = toolbarButton("‹", getString(R.string.webview_back)) { webView?.goBack() }.apply { isEnabled = false }
        forwardButton = toolbarButton("›", getString(R.string.webview_forward)) { webView?.goForward() }.apply { isEnabled = false }
        val reloadButton = toolbarButton("↻", getString(R.string.webview_reload)) { webView?.reload() }
        val clearButton = toolbarButton("⌫", getString(R.string.webview_clear_cookies)) { clearSessionCookies() }
        val doneButton = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = getString(R.string.webview_done)
            setTextColor(0xFF0B57D0.toInt())
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { completeAndFinish() }
        }
        toolbar.addView(cancelButton)
        toolbar.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        toolbar.addView(backButton)
        toolbar.addView(forwardButton)
        toolbar.addView(reloadButton)
        toolbar.addView(clearButton)
        toolbar.addView(doneButton)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        val wv = WebView(this).also { webView = it }

        root.addView(toolbar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(progressBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(3)))
        root.addView(wv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (wv.canGoBack()) wv.goBack() else cancelAndFinish()
                }
            },
        )

        val storage = attachProfileStorage(wv, req.policy.extensionId)
        val cm = storage.cookieManager.also { cookieManager = it }
        val ws = storage.webStorage.also { webStorage = it }
        lifecycleScope.launch {
            if (storage.profile == null) {
                clearFallbackStorage(cm, ws)
            } else {
                clearCookiesOnly(cm)
            }
            seedCookies(cm, req.policy, req.cookies)
            configureSandboxedSettings(wv.settings)
            wv.webViewClient = createPolicyClient(
                policy = req.policy,
                proxy = req.proxy,
                visitedHosts = visitedHosts,
                onBlockedNavigation = { blocked ->
                    val host = runCatching { URI(blocked).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: blocked
                    Toast.makeText(this@WebViewActivity, getString(R.string.webview_blocked_domain, host), Toast.LENGTH_SHORT).show()
                },
                onPageFinishedCallback = {
                    backButton.isEnabled = wv.canGoBack()
                    forwardButton.isEnabled = wv.canGoForward()
                    titleView.text = wv.title?.takeIf { t -> t.isNotBlank() } ?: req.title
                },
                onRenderProcessGoneCallback = { cancelAndFinish() },
            )
            wv.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    progressBar.progress = newProgress
                }
            }
            wv.loadUrl(req.url)
        }
    }

    private fun toolbarButton(label: String, description: String, onClick: () -> Unit): Button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        text = label
        contentDescription = description
        textSize = 18f
        setTextColor(0xFF1A1A1A.toInt())
        minWidth = 0
        minimumWidth = 0
        val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, resources.displayMetrics).toInt()
        setPadding(pad, pad, pad, pad)
        setOnClickListener { onClick() }
    }

    private fun clearSessionCookies() {
        val cm = cookieManager ?: return
        val ws = webStorage ?: return
        lifecycleScope.launch {
            clearFallbackStorage(cm, ws)
            webView?.reload()
        }
    }

    private fun completeAndFinish() {
        if (finished) return
        finished = true
        val req = session
        val cm = cookieManager
        val ua = webView?.settings?.userAgentString
        if (req != null && cm != null) {
            val cookies = readCookies(cm, req.policy, visitedHosts.toList(), req.cookies)
            req.completion.complete(WebViewSessionSnapshot(cookies = cookies, userAgent = ua, cancelled = false))
        } else {
            req?.completion?.complete(WebViewSessionSnapshot(cancelled = true))
        }
        finish()
    }

    private fun cancelAndFinish() {
        if (finished) return
        finished = true
        session?.completion?.complete(WebViewSessionSnapshot(cancelled = true))
        finish()
    }

    override fun onDestroy() {
        if (!finished) {
            session?.completion?.complete(WebViewSessionSnapshot(cancelled = true))
        }
        webView?.stopLoading()
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SESSION_ID = "session_id"
    }
}
