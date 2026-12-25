import TybaKit

/// Joins files for downloads with the FFmpeg that libmpv comes with (`Remux.c`), which Kotlin cannot reach from a Linux build.
final class FFmpegRemuxer: Remuxer {
    private final class Proceed {
        let ask: () -> KotlinBoolean

        init(_ ask: @escaping () -> KotlinBoolean) {
            self.ask = ask
        }
    }

    func join(video: String, audio: String, out: String, proceed: @escaping () -> KotlinBoolean) -> String? {
        let context = Proceed(proceed)
        let size = 256
        var error = [CChar](repeating: 0, count: size)
        // why: C gets a pointer that keeps nothing alive
        let result = withExtendedLifetime(context) {
            tyba_join(video, audio, out, { Unmanaged<Proceed>.fromOpaque($0!).takeUnretainedValue().ask().boolValue }, Unmanaged.passUnretained(context).toOpaque(), &error, size)
        }
        return result == 0 ? nil : String(cString: error)
    }
}
