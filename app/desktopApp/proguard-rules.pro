# why: shrink only (no obfuscation or optimization, set in app/desktopApp/build.gradle.kts), so stack traces in crash reports
# stay readable. The win is the unused Compose and icon classes (material-icons-extended alone is 38 MB);
# libraries reached through reflection, JNI, JNA, D-Bus proxies or ServiceLoader are kept whole.

-keep class io.gitlab.marcosfariasdev.tyba.** { *; }

# JNI and JNA
-keep class com.dokar.quickjs.** { *; }
-keep class androidx.sqlite.** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure { *; }
-keep class com.guyuuan.kmp.mpv.** { *; }
-keep class com.frostwire.jlibtorrent.** { *; }
# why: Telegram's native library looks its class up by name (ADR 0029)
-keep class dev.g000sha256.tdl.internal.** { *; }
-keep class com.jogamp.** { *; }
-keep class jogamp.** { *; }

# reflection and ServiceLoader
-keep class org.bouncycastle.** { *; }
-keep class org.freedesktop.dbus.** { *; }
-keep class * implements org.freedesktop.dbus.interfaces.DBusInterface { *; }
-keep class javax.jmdns.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class io.ktor.** { *; }
-keep class coil3.** { *; }
-keep class org.slf4j.** { *; }
-keep class io.github.vinceglb.filekit.** { *; }
-keep class com.fleeksoft.ksoup.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# why: shrinking dropped a superinterface that a default-method super call names (VerifyError in kotlinx.coroutines.JobSupport at start),
# so the interface hierarchy stays whole; interfaces weigh little next to the classes that go
-keep interface * { *; }
-keep class kotlinx.coroutines.** { *; }

# why: Enum.valueOf finds the constants by calling values() through reflection, and shrinking drops an unused values(),
# so a library's valueOf (zxing's ErrorCorrectionLevel in the pair dialog QR code, #206) threw "is not an enum class"
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
-dontnote **
-ignorewarnings
