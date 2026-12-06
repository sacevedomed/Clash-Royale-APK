import SwiftUI

@main
struct RoyaleCoachApp: App {
    @StateObject private var model = AppModel()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(model)
                .preferredColorScheme(.dark)
        }
    }
}

struct ContentView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        TabView {
            PreMatchView()
                .tabItem { Label("Antes", systemImage: "rectangle.stack") }
            LiveView()
                .tabItem { Label("Durante", systemImage: "dot.radiowaves.left.and.right") }
            PostMatchView()
                .tabItem { Label("Después", systemImage: "chart.bar") }
            SettingsView()
                .tabItem { Label("Ajustes", systemImage: "gearshape") }
        }
        .tint(.orange)
        .task {
            if model.player == nil && !model.apiKey.isEmpty { await model.refresh() }
        }
    }
}
