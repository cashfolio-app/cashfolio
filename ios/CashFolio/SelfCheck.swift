#if DEBUG
import CashFolioShared
import Foundation

/// Used by the tests: runs the real Rust core, Keychain and file storage on the device.
enum SelfCheck {
    struct Failure: Error { let message: String }

    static func run() throws {
        let platform = IosPlatformKt.iosPlatform(transport: RustTransport())
        let file = "selfcheck.sqlite", keyName = "selfcheck.key"
        func clean() {
            for suffix in ["", "-wal", "-shm", ".lock"] { platform.files.delete(name: file + suffix) }
            platform.vaultKeys.delete(name: keyName)
        }
        clean()
        defer { clean() }

        try require(platform.vaultKeys.load(name: keyName) == nil, "a deleted key must be gone")
        let key = platform.vaultKeys.create(name: keyName)
        try require(key.size == 32, "the key must have 32 bytes")

        let first = platform.core.openVault(path: platform.files.path(name: file), key: key)
        _ = first.seedDemoData()
        let accounts = first.listAccounts().count
        try require(accounts > 0, "the demo vault must have accounts")
        first.close()

        guard let stored = platform.vaultKeys.load(name: keyName) else { throw Failure(message: "the key was not stored") }
        let second = platform.core.openVault(path: platform.files.path(name: file), key: stored)
        defer { second.close() }
        try require(second.listAccounts().count == accounts, "the data must survive reopening")

        let folder = URL(fileURLWithPath: platform.files.path(name: file)).deletingLastPathComponent()
        let values = try folder.resourceValues(forKeys: [.isExcludedFromBackupKey])
        try require(values.isExcludedFromBackup == true, "the vault must stay out of device backups")
    }

    private static func require(_ condition: Bool, _ message: String) throws {
        if !condition { throw Failure(message: message) }
    }
}
#endif
