import UIKit
import SwiftUI
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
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
