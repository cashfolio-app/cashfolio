import CashFolioShared
import SwiftUI

@main
struct CashFolioMain: App {
    private static let shared = CashFolioApp(transport: RustTransport())

    var body: some Scene {
        WindowGroup {
            SharedScreen(app: Self.shared)
                .ignoresSafeArea()
                .onOpenURL { _ = Self.shared.openUrl(url: $0.absoluteString) }
        }
    }
}

/// The whole user interface comes from the shared Kotlin code.
private struct SharedScreen: UIViewControllerRepresentable {
    let app: CashFolioApp

    func makeUIViewController(context: Context) -> UIViewController { app.viewController() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
