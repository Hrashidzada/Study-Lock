import SwiftUI

@main
struct StudyLockApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}

struct ContentView: View {
    @StateObject private var screenTime = ScreenTimeManager.shared
    @State private var showSetup = false

    var body: some View {
        NavigationStack {
            HomeView()
        }
        .task {
            await screenTime.requestAuthorization()
        }
    }
}
