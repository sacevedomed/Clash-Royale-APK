import Foundation

/// Almacén compartido entre la app, la extensión de grabación y el widget (App Group).
public struct SharedStore: Sendable {
    /// Debe coincidir con el App Group configurado en project.yml y en Apple Developer.
    public static let defaultGroupID = "group.com.royalecoach.shared"

    public let baseURL: URL

    public init(baseURL: URL) {
        self.baseURL = baseURL
    }

    /// Carpeta del App Group; si no existe (ej. en tests), usa una carpeta temporal.
    public static func appGroup(_ id: String = defaultGroupID) -> SharedStore {
        #if canImport(Darwin)
        if let url = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: id) {
            return SharedStore(baseURL: url)
        }
        #endif
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("RoyaleCoachShared", isDirectory: true)
        try? FileManager.default.createDirectory(at: tmp, withIntermediateDirectories: true)
        return SharedStore(baseURL: tmp)
    }

    public func url(_ name: String) -> URL { baseURL.appendingPathComponent(name) }

    public func load<T: Decodable>(_ type: T.Type, from name: String) -> T? {
        guard let data = try? Data(contentsOf: url(name)) else { return nil }
        return try? JSONDecoder().decode(T.self, from: data)
    }

    public func save<T: Encodable>(_ value: T, to name: String) {
        guard let data = try? JSONEncoder().encode(value) else { return }
        try? data.write(to: url(name), options: .atomic)
    }

    public func directory(_ name: String) -> URL {
        let dir = url(name)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    // Archivos conocidos
    public static let liveStateFile = "live-state.json"
    public static let configFile = "recognition-config.json"
    public static let myDeckFile = "my-deck.json"
    public static let cardCatalogFile = "card-catalog.json"
    public static let iconsDirectory = "icons"
    public static let calibrationDirectory = "calibration"
}
