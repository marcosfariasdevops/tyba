package io.gitlab.marcosfariasdev.tyba.desktop.voice

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs

/** What this system says of the app's use of the microphone: null while the person was not asked. Linux has no such permission. */
internal fun microphonePermission(os: DesktopOs = DesktopOs.current()): () -> Boolean? = when (os) {
    DesktopOs.MACOS -> macMicrophonePermission()
    DesktopOs.WINDOWS -> windowsMicrophonePermission()
    DesktopOs.LINUX, DesktopOs.OTHER -> ({ true })
}

// why: AVAuthorizationStatus; the other two are restricted and denied
private const val NOT_DETERMINED = 0L
private const val AUTHORIZED = 3L

/** macOS gives an app without the permission silence and no error, so it has to be asked. [status] is AVFoundation's `AVAuthorizationStatus`. */
internal fun macMicrophonePermission(status: () -> Long = ::captureStatus): () -> Boolean? = {
    when (status()) {
        NOT_DETERMINED -> null
        AUTHORIZED -> true
        else -> false
    }
}

// why: JNA binds a method to the C function of the same name, so the names are the runtime's, not camel case
@Suppress("FunctionName")
private interface ObjectiveC : Library {
    fun objc_getClass(name: String): Pointer?
    fun sel_registerName(name: String): Pointer
    fun objc_msgSend(receiver: Pointer?, selector: Pointer, argument: Pointer): Long
}

private object AvFoundation {
    // why: AVFoundation is linked with the Objective-C runtime, so its functions are found through it
    private val runtime: ObjectiveC by lazy { Native.load("AVFoundation", ObjectiveC::class.java) }
    private val audio: Pointer by lazy { NativeLibrary.getInstance("AVFoundation").getGlobalVariableAddress("AVMediaTypeAudio").getPointer(0) }

    fun audioStatus(): Long = runtime.objc_msgSend(runtime.objc_getClass("AVCaptureDevice"), runtime.sel_registerName("authorizationStatusForMediaType:"), audio)
}

private fun captureStatus(): Long = AvFoundation.audioStatus()

private const val CONSENT = """Software\Microsoft\Windows\CurrentVersion\CapabilityAccessManager\ConsentStore\microphone"""

/** A root of the Windows registry, by the number of its handle. */
internal enum class Hive(val handle: Int) { DEVICE(0x80000002.toInt()), PERSON(0x80000001.toInt()) }

// why: Settings > Privacy > Microphone has a switch for the device, one for the person's apps and one for their desktop apps
private val SWITCHES = listOf(Hive.DEVICE to CONSENT, Hive.PERSON to CONSENT, Hive.PERSON to """$CONSENT\NonPackaged""")

/** Windows asks nobody for a desktop app: it allows them all until a switch in its settings is off. [consent] reads one switch, null when it is not there. */
internal fun windowsMicrophonePermission(consent: (Hive, String) -> String? = ::storedConsent): () -> Boolean? = {
    SWITCHES.none { (hive, key) -> consent(hive, key) == "Deny" }
}

// why: JNA binds a method to the C function of the same name, so the names are the Windows API's, not camel case
@Suppress("FunctionName", "LongParameterList")
private interface Registry : StdCallLibrary {
    fun RegGetValueW(root: Pointer, key: WString, value: WString, flags: Int, type: Pointer?, data: Pointer, size: IntByReference): Int
}

private val registry: Registry by lazy { Native.load("Advapi32", Registry::class.java) }

// why: RRF_RT_REG_SZ, only a string is read
private const val STRING_ONLY = 2
private const val VALUE_BYTES = 64L

private fun storedConsent(hive: Hive, key: String): String? = Memory(VALUE_BYTES).use { data ->
    val found = registry.RegGetValueW(Pointer.createConstant(hive.handle), WString(key), WString("Value"), STRING_ONLY, null, data, IntByReference(VALUE_BYTES.toInt())) == 0
    if (found) data.getWideString(0) else null
}
