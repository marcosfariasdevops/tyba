import TybaKit

/// The speech recognition library that `scripts/package/device-library.sh` builds from `core/sharedLogic/speech`, which Kotlin cannot reach from a Linux build.
final class LinkedTinyAsr: TinyAsrClient {
    func load(speech: String, activity: String, failed: @escaping (String) -> Void) -> Int64 {
        made(failed) { reason, size in tyba_speech_load(speech, activity, reason, size) }
    }

    func open(model: Int64, language: String, failed: @escaping (String) -> Void) -> Int64 {
        made(failed) { reason, size in tyba_speech_open(pointer(model), language, reason, size) }
    }

    func hear(session: Int64, samples: UnsafeMutableRawPointer, count: Int32) -> Bool {
        tyba_speech_hear(pointer(session), samples.assumingMemoryBound(to: Float.self), Int(count)) != 0
    }

    func finish(session: Int64) -> Bool {
        tyba_speech_finish(pointer(session)) != 0
    }

    func text(session: Int64, committed: Bool) -> String? {
        guard let text = tyba_speech_text(pointer(session), committed ? 1 : 0) else { return nil }
        defer { tyba_speech_text_free(text) }
        return String(cString: text)
    }

    func close(session: Int64) {
        tyba_speech_close(pointer(session))
    }

    func free(model: Int64) {
        tyba_speech_free(pointer(model))
    }

    /// The number of what `make` returns, or 0 after telling `failed` the reason it wrote.
    private func made(_ failed: (String) -> Void, _ make: (UnsafeMutablePointer<CChar>, Int) -> UnsafeMutableRawPointer?) -> Int64 {
        let size = 256
        var reason = [CChar](repeating: 0, count: size)
        guard let made = make(&reason, size) else {
            failed(String(cString: reason))
            return 0
        }
        return Int64(Int(bitPattern: made))
    }

    private func pointer(_ number: Int64) -> UnsafeMutableRawPointer? {
        UnsafeMutableRawPointer(bitPattern: Int(number))
    }
}
