import UIKit
import SwiftUI
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeCoordinator() -> IosViewModelStoreOwner {
        IosViewModelStoreOwner()
    }

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(owner: context.coordinator)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}

    static func dismantleUIViewController(
        _ uiViewController: UIViewController,
        coordinator: IosViewModelStoreOwner
    ) {
        // Disappearance can be temporary; dismantling ends this host's ownership.
        coordinator.close()
    }
}

struct ContentView: View {
    @State private var isShowingLaunchScreen = true
    @State private var launchDeadline = ContinuousClock.now.advanced(by: .seconds(1))

    var body: some View {
        ZStack {
            ComposeView()
                .accessibilityHidden(isShowingLaunchScreen)
            if isShowingLaunchScreen {
                LaunchScreenView()
            }
        }
        .ignoresSafeArea()
        .task {
            do {
                try await ContinuousClock().sleep(until: launchDeadline)
            } catch {
                return
            }
            isShowingLaunchScreen = false
        }
    }
}

private struct LaunchScreenView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        guard let controller = UIStoryboard(name: "LaunchScreen", bundle: nil)
            .instantiateInitialViewController() else {
            preconditionFailure("LaunchScreen storyboard must define an initial view controller")
        }
        return controller
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
