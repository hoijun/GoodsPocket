import SwiftUI
import UIKit
import ComposeApp

@MainActor final class ProbeState: ObservableObject {
    @Published var showCompose = true
    @Published var showCover = false
    var isCoverVisible = false
    private var started = false

    func start() {
        guard !started else { return }
        started = true
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            HostLifecycleProbe.shared.assertRetained()
            record("mounted: PASS")
            HostLifecycleProbe.shared.openTutorial()
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            HostLifecycleProbe.shared.skipTutorial()
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            HostLifecycleProbe.shared.assertTutorialClosed()
            record("tutorial closed: PASS")
            HostLifecycleProbe.shared.switchTab(index: 1)
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.setQuery()
            HostLifecycleProbe.shared.switchTab(index: 2)
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.switchTab(index: 1)
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.assertQueryRetained()
            record("tab switching: PASS (same ViewModels and query)")
            for _ in 1...2 {
                HostLifecycleProbe.shared.openSettings()
                try? await Task.sleep(nanoseconds: 500_000_000)
                HostLifecycleProbe.shared.captureSettings()
                HostLifecycleProbe.shared.closeSettings()
                try? await Task.sleep(nanoseconds: 500_000_000)
                HostLifecycleProbe.shared.assertSettingsClosed()
            }
            record("settings close and fresh reopen: PASS")
            for _ in 1...2 {
                HostLifecycleProbe.shared.openNotificationSettings()
                try? await Task.sleep(nanoseconds: 500_000_000)
                HostLifecycleProbe.shared.captureNotificationSettings()
                HostLifecycleProbe.shared.closeNotificationSettings()
                try? await Task.sleep(nanoseconds: 500_000_000)
                HostLifecycleProbe.shared.assertNotificationSettingsClosed()
            }
            record("notification settings close and fresh reopen: PASS (runtime retained)")
            showCover = true
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            HostLifecycleProbe.shared.assertRetained()
            precondition(isCoverVisible, "Full-screen cover must actually appear")
            record("covered: PASS (same ViewModels)")
            showCover = false
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            HostLifecycleProbe.shared.assertRetained()
            precondition(!isCoverVisible, "Full-screen cover must actually disappear")
            record("returned: PASS (same ViewModels)")
            showCompose = false
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            HostLifecycleProbe.shared.assertCleared()
            record("removed: PASS")
            record("RESULT: PASS")
        }
    }

    func record(_ phase: String) {
        let line = "\(phase) \(HostLifecycleProbe.shared.status())\n"
        print(line)
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("lifecycle.txt")
        let existing = (try? String(contentsOf: url, encoding: .utf8)) ?? ""
        try? (existing + line).write(to: url, atomically: true, encoding: .utf8)
    }
}

@main struct LifecycleApp: App {
    @StateObject private var state = ProbeState()
    var body: some Scene {
        WindowGroup {
            ZStack {
                if state.showCompose { ComposeView() }
                else { Text("Compose host removed") }
            }
            .ignoresSafeArea()
            .fullScreenCover(isPresented: $state.showCover) {
                Text("Temporary cover")
                    .onAppear { state.isCoverVisible = true }
                    .onDisappear { state.isCoverVisible = false }
            }
            .onAppear { state.start() }
        }
    }
}
