import XCTest

final class LaunchTests: XCTestCase {
    /// A new user gets past the welcome screen, and the vault opens again after a restart.
    func testLaunchAndRelaunch() {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 30))
        XCTAssertTrue(anyText(app, "CashFolio").waitForExistence(timeout: 60))
        capture("first-launch")

        app.terminate()
        app.launch()
        XCTAssertTrue(anyText(app, "CashFolio").waitForExistence(timeout: 60))
        XCTAssertFalse(anyText(app, "key for this vault is missing").exists)
        capture("second-launch")
    }

    private func anyText(_ app: XCUIApplication, _ text: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    }

    private func capture(_ name: String) {
        let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }
}
