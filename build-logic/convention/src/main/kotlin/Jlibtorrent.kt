/**
 * The jlibtorrent release the torrent engine uses (ADR 0028), each file pinned by sha256: [CLASSES], and the native library for each Android ABI
 * and desktop target. They come from its GitHub releases, since no Maven repository the build uses has them.
 */
object Jlibtorrent {
    private const val VERSION = "2.1.3.5"

    /** A file of the release and its sha256. */
    class Artifact(private val name: String, val sha256: String) {
        val url: String get() = "https://github.com/frostwire/frostwire-jlibtorrent/releases/download/release%2F$VERSION/$file"
        val file: String get() = "$name-$VERSION.jar"
    }

    val CLASSES = Artifact("jlibtorrent", "fab28d84e88b8b691c9aaa1d2a19e1d12eea7dabd9b7644ca323a8319a818a9d")

    /** By ABI; the library is in `lib/<abi>`. */
    val ANDROID = mapOf(
        "arm64-v8a" to Artifact("jlibtorrent-android-arm64", "fc67dc5870aacf47b61247f17b89f908d347de369feb172f42b1c58a4a558889"),
        "armeabi-v7a" to Artifact("jlibtorrent-android-arm", "9aca72bd011fe8873ebfcddd5946032d92e76b4c3d108cd4bb1c442f0dcb6dcf"),
        "x86_64" to Artifact("jlibtorrent-android-x86_64", "e80a9b365071e9b1cbb75cfa8dfd4d30d81a3fcd5380b161f9d1693b5f8be9eb"),
        "x86" to Artifact("jlibtorrent-android-x86", "b4cdeb53eb9ff62815f1188792f0605dcf30846ba030d8eb8dd7e6339ae1b4ae"),
    )

    /** By operating system and architecture; the classes find the library in these jars on the class path. */
    val DESKTOP = mapOf(
        "linux-x64" to Artifact("jlibtorrent-linux-x86_64", "71e25cd122dcccfddcf40f5f10e50804d0bb8fa3eb5618137cf32c50c618e86f"),
        "linux-arm64" to Artifact("jlibtorrent-linux-arm64", "9b82b707bca50a5a9b8b8b7021f0022661f098b17d4396dd720f28b9c17d3c36"),
        "macos-x64" to Artifact("jlibtorrent-macosx-x86_64", "946deb9558fc00d6e12ed1ebe24986662b1647787465b141b538c3810e3a219f"),
        "macos-arm64" to Artifact("jlibtorrent-macosx-arm64", "597e3ccda141b204bda0e2b50de234cdac387956c3b9f95e0a0555f62343dc41"),
        "windows-x64" to Artifact("jlibtorrent-windows", "d2237b7d332bca81d6f5c978fdf6c5db6fcd9343bdefbd02588703fb3e4a2402"),
    )
}
