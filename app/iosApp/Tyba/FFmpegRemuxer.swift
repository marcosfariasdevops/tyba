import TybaKit

/// Copies streams for downloads with the FFmpeg that libmpv comes with (`Remux.c`), which Kotlin cannot reach from a Linux build.
final class FFmpegRemuxer: Remuxer {
    /// Holds the Kotlin object for C, which takes only a pointer.
    private final class Context {
        let watch: any RemuxWatch

        init(_ watch: any RemuxWatch) {
            self.watch = watch
        }

        static func of(_ pointer: UnsafeMutableRawPointer?) -> any RemuxWatch {
            Unmanaged<Context>.fromOpaque(pointer!).takeUnretainedValue().watch
        }
    }

    private static let proceed: tyba_proceed = { context, written in Context.of(context).mayGoOn(written: written) }

    func join(video: String, audio: String, out: String, watch: any RemuxWatch) -> String? {
        run(watch) { context, error, size in tyba_join(video, audio, out, Self.proceed, context, error, size) }
    }

    func streams(url: String, proxy: String, watch: any RemuxWatch) -> String? {
        let found: tyba_found = { context, index, type, height, bitrate in
            Context.of(context).found(index: index, type: String(cString: type!), height: height, bitrate: bitrate)
        }
        let member: tyba_member = { context, program, index in Context.of(context).inProgram(program: program, index: index) }
        return run(watch) { context, error, size in tyba_streams(url, proxy, found, member, Self.proceed, context, error, size) }
    }

    func save(url: String, proxy: String, indexes: [KotlinInt], out: String, watch: any RemuxWatch) -> String? {
        let numbers = indexes.map(\.int32Value)
        return run(watch) { context, error, size in tyba_save(url, proxy, numbers, Int32(numbers.count), out, Self.proceed, context, error, size) }
    }

    /// Runs `work` with a context for `watch` and room for an error; returns that error when it fails.
    private func run(_ watch: any RemuxWatch, _ work: (UnsafeMutableRawPointer, UnsafeMutablePointer<CChar>, Int) -> Int32) -> String? {
        let context = Context(watch)
        var error = [CChar](repeating: 0, count: 256)
        return error.withUnsafeMutableBufferPointer { buffer in
            // why: C gets a pointer that keeps nothing alive
            let result = withExtendedLifetime(context) { work(Unmanaged.passUnretained(context).toOpaque(), buffer.baseAddress!, buffer.count) }
            return result == 0 ? nil : String(cString: buffer.baseAddress!)
        }
    }
}
