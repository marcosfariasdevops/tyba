import TybaKit

/// The translation library that `scripts/package/device-library.sh` builds from `core/sharedLogic/translation`, which Kotlin cannot reach from a Linux build.
final class LinkedTinyTranslate: TinyTranslateClient {
    func load(files: [String], language: String, failed: @escaping (String) -> Void) -> Int64 {
        let size = 256
        var reason = [CChar](repeating: 0, count: size)
        guard let model = tyba_translation_load(files[0], files[1], files[2], files[3], files[4], language, &reason, size) else {
            failed(String(cString: reason))
            return 0
        }
        return Int64(Int(bitPattern: model))
    }

    func translate(model: Int64, text: String) -> String? {
        guard let translated = tyba_translation_translate(pointer(model), text) else { return nil }
        defer { tyba_translation_text_free(translated) }
        return String(cString: translated)
    }

    func free(model: Int64) {
        tyba_translation_free(pointer(model))
    }

    private func pointer(_ model: Int64) -> UnsafeMutableRawPointer? {
        UnsafeMutableRawPointer(bitPattern: Int(model))
    }
}
