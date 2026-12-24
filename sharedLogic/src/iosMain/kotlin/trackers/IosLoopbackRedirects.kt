package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

/** The desktop's sign-in redirect, which iOS does not need: a tracker's sign-in there returns through the app's URL scheme. Every call fails. */
public class IosLoopbackRedirects : LoopbackRedirects {
    override fun open(port: Int): LoopbackRedirect = throw NotImplementedError("Not implemented on iOS yet: a loopback sign-in redirect; ASWebAuthenticationSession takes its place")
}
