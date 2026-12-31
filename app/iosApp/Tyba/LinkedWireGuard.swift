import TybaKit

/// The WireGuard client that `scripts/ios/tunnel.sh` builds from `app/iosApp/tunnel`, which Kotlin cannot reach from a Linux build.
final class LinkedWireGuard: WireGuardClient {
    /// What `tyba_tunnel_start` returns when it says why it could not start.
    private static let refused: Int32 = -1

    func start(config: String, timeoutMillis: Int32, failed: @escaping (String) -> Void) -> Int32 {
        var reason = [CChar](repeating: 0, count: 256)
        let port = reason.withUnsafeMutableBufferPointer { room in
            config.withCString { text in
                // why: Go writes no `const` in the header it makes, and only reads the text
                tyba_tunnel_start(UnsafeMutablePointer(mutating: text), timeoutMillis, room.baseAddress, Int32(room.count))
            }
        }
        if port == Self.refused { failed(String(cString: reason)) }
        return port
    }

    func resume() -> Bool {
        tyba_tunnel_resume() == 0
    }

    func stop() {
        tyba_tunnel_stop()
    }
}
