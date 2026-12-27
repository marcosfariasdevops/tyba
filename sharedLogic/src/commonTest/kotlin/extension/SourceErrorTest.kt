package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyAuthException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceErrorTest {
    private fun challenge(kind: ChallengeKind) = ExtensionChallengeException("test.ext", "https://example.org/secret?token=x", kind)

    @Test
    fun everyCategoryIsDiagnosed() {
        assertEquals(SourceErrorKind.VERIFY, diagnoseSourceError(challenge(ChallengeKind.VERIFY)))
        assertEquals(SourceErrorKind.SIGN_IN, diagnoseSourceError(challenge(ChallengeKind.SIGN_IN)))
        assertEquals(SourceErrorKind.ALLOWLIST, diagnoseSourceError(ExtensionRejected("host not in manifest domains: blocked.example")))
        assertEquals(SourceErrorKind.RATE_LIMIT, diagnoseSourceError(ExtensionRejected("rate limited by example.org; try again in 1 min")))
        assertEquals(SourceErrorKind.TUNNEL_DOWN, diagnoseSourceError(TunnelDownException("The WireGuard tunnel is not up")))
        assertEquals(SourceErrorKind.PROXY_AUTH, diagnoseSourceError(ProxyAuthException("proxy rejected credentials")))
        assertEquals(SourceErrorKind.WEBVIEW_UNAVAILABLE, diagnoseSourceError(ExtensionRejected("No WebView engine is available on this device")))
        assertEquals(SourceErrorKind.WEBVIEW_UNAVAILABLE, diagnoseSourceError(ExtensionRejected("test.ext does not declare webview capability")))
        assertEquals(SourceErrorKind.OTHER, diagnoseSourceError(ExtensionRejected("source refused the request")))
        assertEquals(SourceErrorKind.OTHER, diagnoseSourceError(IllegalStateException("boom")))
    }

    @Test
    fun wrappedCausesKeepTheirCategory() {
        val cases = listOf(
            SourceErrorKind.VERIFY to challenge(ChallengeKind.VERIFY),
            SourceErrorKind.SIGN_IN to challenge(ChallengeKind.SIGN_IN),
            SourceErrorKind.ALLOWLIST to ExtensionRejected("webview host not in manifest domains: blocked.example"),
            SourceErrorKind.RATE_LIMIT to ExtensionRejected("rate limited by example.org; try again in 1 min"),
            SourceErrorKind.TUNNEL_DOWN to TunnelDownException("wireproxy stopped"),
            SourceErrorKind.PROXY_AUTH to ProxyAuthException("proxy rejected credentials"),
            SourceErrorKind.WEBVIEW_UNAVAILABLE to ExtensionRejected("No WebView engine is available on this device"),
            SourceErrorKind.OTHER to IllegalArgumentException("other"),
        )
        for ((kind, cause) in cases) {
            val wrapped = IllegalArgumentException("outer", IllegalArgumentException("middle", cause))
            assertEquals(kind, diagnoseSourceError(wrapped), "$kind")
        }
    }
}
