import SwiftUI
import Shared

/// Piano Weave on iPhone and iPad: the whole app is the shared Compose UI (the `shared` Kotlin module).
@main
struct PianoWeaveApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
                // A MIDI file opened with Piano Weave from Files, AirDrop or Mail
                .onOpenURL { url in
                    IosAppKt.openFile(url: url)
                }
        }
    }
}

/// The Kotlin side's view controller in SwiftUI.
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosAppKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
