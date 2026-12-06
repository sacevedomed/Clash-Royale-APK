import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public enum RoyaleAPIError: Error, LocalizedError, Sendable {
    case missingToken
    case invalidTag
    case http(status: Int, reason: String?, message: String?)
    case decoding(String)

    public var errorDescription: String? {
        switch self {
        case .missingToken:
            return "Falta la API key. Agrégala en Ajustes."
        case .invalidTag:
            return "El tag de jugador no es válido."
        case let .http(status, reason, message):
            switch status {
            case 403:
                return "Acceso denegado (403). Revisa que tu API key esté creada con la IP 45.79.218.79 (proxy de RoyaleAPI). \(message ?? "")"
            case 404:
                return "No se encontró el jugador. Revisa el tag."
            case 429:
                return "Demasiadas peticiones. Espera un momento."
            case 503:
                return "La API de Clash Royale está en mantenimiento."
            default:
                return "Error \(status): \(reason ?? "") \(message ?? "")"
            }
        case let .decoding(detail):
            return "Respuesta inesperada de la API: \(detail)"
        }
    }
}

/// Cliente de la API oficial. Por defecto usa el proxy de RoyaleAPI, que tiene una IP fija
/// (45.79.218.79) para que la key funcione aunque el teléfono cambie de red.
public struct RoyaleAPIClient: Sendable {
    public static let proxyBaseURL = URL(string: "https://proxy.royaleapi.dev/v1")!
    public static let officialBaseURL = URL(string: "https://api.clashroyale.com/v1")!

    public var baseURL: URL
    public var token: String
    private let session: URLSession

    public init(token: String, baseURL: URL = RoyaleAPIClient.proxyBaseURL, session: URLSession = .shared) {
        self.token = token
        self.baseURL = baseURL
        self.session = session
    }

    /// Normaliza un tag: mayúsculas, sin '#', y la letra O se cambia por cero
    /// (los tags de Supercell no usan la letra O).
    public static func normalize(tag: String) -> String? {
        let cleaned = tag.trimmingCharacters(in: .whitespacesAndNewlines)
            .uppercased()
            .replacingOccurrences(of: "#", with: "")
            .replacingOccurrences(of: "O", with: "0")
        let allowed = CharacterSet(charactersIn: "0289PYLQGRJCUV")
        guard !cleaned.isEmpty, cleaned.unicodeScalars.allSatisfy({ allowed.contains($0) }) else {
            return nil
        }
        return cleaned
    }

    public func player(tag: String) async throws -> Player {
        try await get(["players", try encoded(tag)])
    }

    public func battleLog(tag: String) async throws -> [Battle] {
        try await get(["players", try encoded(tag), "battlelog"])
    }

    public func cards() async throws -> [Card] {
        let list: CardList = try await get(["cards"])
        return list.items
    }

    // MARK: - Internos

    private func encoded(_ tag: String) throws -> String {
        guard let t = Self.normalize(tag: tag) else { throw RoyaleAPIError.invalidTag }
        return "#" + t
    }

    private struct APIErrorBody: Decodable {
        let reason: String?
        let message: String?
    }

    private func get<T: Decodable>(_ path: [String]) async throws -> T {
        guard !token.isEmpty else { throw RoyaleAPIError.missingToken }
        // Se arma la ruta a mano para que el '#' del tag quede como %23.
        let encodedPath = path
            .map { $0.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? $0 }
            .joined(separator: "/")
        guard let url = URL(string: baseURL.absoluteString + "/" + encodedPath) else {
            throw RoyaleAPIError.invalidTag
        }
        var request = URLRequest(url: url)
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.timeoutInterval = 20

        let (data, response) = try await session.data(for: request)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else {
            let body = try? JSONDecoder().decode(APIErrorBody.self, from: data)
            throw RoyaleAPIError.http(status: status, reason: body?.reason, message: body?.message)
        }
        do {
            return try JSONDecoder().decode(T.self, from: data)
        } catch {
            throw RoyaleAPIError.decoding(String(describing: error))
        }
    }
}
