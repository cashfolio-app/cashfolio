import XCTest
@testable import CashFolio

final class CoreTests: XCTestCase {
    func testVaultKeychainAndFilesWorkOnThisDevice() throws {
        try SelfCheck.run()
    }
}
