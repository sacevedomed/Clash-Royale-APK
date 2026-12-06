import ActivityKit
import Foundation

/// Datos de la Live Activity (Dynamic Island / pantalla bloqueada) durante la partida.
/// Este archivo se compila en la app, en la extensión de grabación y en el widget.
struct MatchActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var elixir: Double
        var hand: [String]
        var unknownSlots: Int
        var next: String?
        var tip: String
        var clock: String
        var phase: String
    }

    var playerName: String
}

enum AppConstants {
    /// Debe coincidir con el bundle id de la extensión en project.yml.
    static let broadcastExtensionBundleID = "com.royalecoach.app.BroadcastExtension"
}
