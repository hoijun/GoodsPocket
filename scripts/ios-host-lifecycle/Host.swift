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
            HostLifecycleProbe.shared.assertInitiallyLazy()
            record("mounted lazily: PASS (only Home and app scopes)")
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
            HostLifecycleProbe.shared.switchTab(index: 3)
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.assertAllTabsCreated()
            record("tab switching: PASS (lazy creation, retained ViewModels and query)")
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
            HostLifecycleProbe.shared.openNotificationSettings()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.captureNotificationSettings()
            HostLifecycleProbe.shared.saveNotificationTime()
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            HostLifecycleProbe.shared.assertNotificationSettingsClosed()
            record("notification save closes its own sheet: PASS")
            HostLifecycleProbe.shared.openCollectionEditor()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.captureCollectionEditor()
            HostLifecycleProbe.shared.closeEditor()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.assertEditorClosed()
            HostLifecycleProbe.shared.openEventEditor()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.captureEventEditor()
            HostLifecycleProbe.shared.closeEditor()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.assertEditorClosed()
            record("editor scopes close independently: PASS")
            HostLifecycleProbe.shared.openQuickAdd()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.captureQuickCollection()
            HostLifecycleProbe.shared.switchQuickToEvent()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.captureQuickEvent()
            HostLifecycleProbe.shared.closeQuickAdd()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.assertQuickClosed()
            HostLifecycleProbe.shared.openQuickAdd()
            try? await Task.sleep(nanoseconds: 500_000_000)
            HostLifecycleProbe.shared.captureQuickCollection()
            record("quick-add close and fresh reopen: PASS")
            showCover = true
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            HostLifecycleProbe.shared.assertRetained()
            HostLifecycleProbe.shared.assertQuickRetained()
            precondition(isCoverVisible, "Full-screen cover must actually appear")
            record("covered: PASS (same ViewModels)")
            showCover = false
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            HostLifecycleProbe.shared.assertRetained()
            HostLifecycleProbe.shared.assertQuickRetained()
            precondition(!isCoverVisible, "Full-screen cover must actually disappear")
            record("returned: PASS (same ViewModels)")
            showCompose = false
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            HostLifecycleProbe.shared.assertCleared()
            record("removed: PASS")
            HostLifecycleProbe.shared.prepareForRestoredHost()
            showCompose = true
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            HostLifecycleProbe.shared.assertRestoredQuick()
            record("fresh host restores quick-add identity, tutorial history and notification time: PASS")
            showCompose = false
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            HostLifecycleProbe.shared.assertCleared()
            record("restored host removed: PASS")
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
