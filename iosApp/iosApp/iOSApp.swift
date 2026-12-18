import SwiftUI
import SharedUI

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup { ComposeView().ignoresSafeArea(.keyboard) }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let info = Bundle.main.infoDictionary ?? [:]
        return MainViewControllerKt.MainViewController(
            managementUrl: info["STUVCOMMERCE_MANAGEMENT_URL"] as? String ?? "http://localhost:8080",
            commerceUrl: info["STUVCOMMERCE_COMMERCE_URL"] as? String ?? "http://localhost:8081"
        )
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
