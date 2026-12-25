@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.webview

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaque
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCClass
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.interpretObjCPointerOrNull
import kotlinx.cinterop.invoke
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.reinterpret
import platform.Foundation.NSArray
import platform.Foundation.NSSelectorFromString
import platform.Foundation.valueForKey
import platform.WebKit.WKPreferences
import platform.darwin.NSObject
import platform.objc.class_getClassMethod
import platform.objc.class_getInstanceMethod
import platform.objc.method_getImplementation
import platform.objc.objc_getClass

// why: WebRTC opens sockets of its own, and the system's player fetches what a playlist names by itself, even of a playlist written in the page
private val ALWAYS_THERE = listOf("PeerConnectionEnabled", "AVFoundationEnabled")

// why: an iOS that does not list these does not have them
private val WHERE_KNOWN = listOf("WebTransportEnabled", "DNSPrefetchingEnabled")

/**
 * Turns off in WebKit itself what sends past the page's proxy; throws when this iOS does not take it, so no page opens. A script or a content rule
 * would not do: neither reaches a worker, an empty frame a page uses at once, or a `data:` address. WebKit has no public name for these: it lists
 * its features, each under a key, and takes a change for an entry of that list.
 */
internal fun WKPreferences.leaveOutWhatPassesTheProxy() {
    val features = features().associateBy { it.valueForKey("key") as? String }
    val missing = ALWAYS_THERE - features.keys.filterNotNull().toSet()
    if (missing.isNotEmpty()) throw ExtensionRejected("this iOS cannot keep a web view to its proxy: it does not know ${missing.joinToString()}")
    for (key in ALWAYS_THERE + WHERE_KNOWN) {
        val feature = features[key]
        // why: a later iOS may have the feature under another name
        if (feature == null) println("tyba: WebKit does not list $key") else turnOff(feature)
    }
}

private fun features(): List<NSObject> {
    val owner = objc_getClass("WKPreferences") as ObjCClass
    val selector = NSSelectorFromString("_features")
    val method = class_getClassMethod(owner, selector) ?: throw ExtensionRejected("this iOS does not list what WebKit does")
    val list = method_getImplementation(method)!!.reinterpret<CFunction<(COpaquePointer?, COpaquePointer?) -> COpaquePointer?>>()
    val found = list(interpretCPointer<COpaque>(owner.objcPtr()), selector) ?: return emptyList()
    return interpretObjCPointerOrNull<NSArray>(found.rawValue).let { it as? List<*> }.orEmpty().filterIsInstance<NSObject>()
}

private fun WKPreferences.turnOff(feature: NSObject) {
    val self = interpretCPointer<COpaque>(objcPtr())
    val entry = interpretCPointer<COpaque>(feature.objcPtr())
    val set = NSSelectorFromString("_setEnabled:forFeature:")
    implementation(set).reinterpret<CFunction<(COpaquePointer?, COpaquePointer?, Boolean, COpaquePointer?) -> Unit>>()(self, set, false, entry)
    val read = NSSelectorFromString("_isEnabledForFeature:")
    val on = implementation(read).reinterpret<CFunction<(COpaquePointer?, COpaquePointer?, COpaquePointer?) -> Boolean>>()(self, read, entry)
    if (on) throw ExtensionRejected("WebKit kept ${feature.valueForKey("key")} on")
}

private fun implementation(selector: COpaquePointer?) = class_getInstanceMethod(objc_getClass("WKPreferences") as ObjCClass, selector)?.let { method_getImplementation(it) }
    ?: throw ExtensionRejected("this iOS does not let the app turn off what WebKit does")
