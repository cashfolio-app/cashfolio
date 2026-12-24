import CashFolioShared
import Foundation
import GiroCrabCore

/// Passes JSON between the shared Kotlin code and the Rust core. Errors travel inside the
/// JSON, so there is nothing to catch here.
final class RustTransport: CoreTransport {
    private let bridge = WalletBridge()

    func openVault(path: String, key: KotlinByteArray) -> String {
        var data = Data(count: Int(key.size))
        for index in 0..<key.size {
            data[Int(index)] = UInt8(bitPattern: key.get(index: index))
        }
        defer { data.resetBytes(in: 0..<data.count) }
        return bridge.openVault(path: path, key: data)
    }

    func call(request: String) -> String {
        bridge.call(request: request)
    }

    func callAsync(request: String, onResult: @escaping (String) -> Void) {
        let bridge = bridge
        Task.detached { onResult(await bridge.callAsync(request: request)) }
    }

    func release(handle: Int64) {
        bridge.release(handle: UInt64(bitPattern: handle))
    }
}
