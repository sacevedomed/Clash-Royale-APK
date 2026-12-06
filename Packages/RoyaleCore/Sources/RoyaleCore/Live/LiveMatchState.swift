import Foundation

/// Zona de la pantalla en coordenadas normalizadas (0...1), origen arriba a la izquierda.
public struct NormalizedRect: Codable, Sendable, Hashable {
    public var x: Double
    public var y: Double
    public var width: Double
    public var height: Double

    public init(x: Double, y: Double, width: Double, height: Double) {
        self.x = x; self.y = y; self.width = width; self.height = height
    }
}

/// Configuración del reconocimiento de pantalla. Se guarda en el App Group para que
/// la app y la extensión de grabación la compartan. Las zonas por defecto son una
/// primera aproximación y hay que calibrarlas con capturas reales.
public struct RecognitionConfig: Codable, Sendable, Hashable {
    /// Zona del reloj de la partida (arriba a la derecha).
    public var timerRegion = NormalizedRect(x: 0.72, y: 0.0, width: 0.28, height: 0.09)
    /// Zona donde se busca la carta que juega el rival.
    public var opponentCardRegion = NormalizedRect(x: 0.0, y: 0.08, width: 1.0, height: 0.42)
    /// Distancia máxima (Vision feature print) para aceptar una carta.
    public var matchThreshold: Double = 0.55
    /// Si está activo, la extensión guarda capturas para calibrar.
    public var saveCalibrationFrames = true
    /// Detección automática de cartas del rival (apagada hasta calibrar).
    public var cardDetectionEnabled = false
    /// Cuadros por segundo analizados.
    public var framesPerSecond: Double = 3

    public init() {}
}

/// Estado de la partida en curso que la extensión escribe y la app lee.
public struct LiveMatchState: Codable, Sendable, Hashable {
    public var isActive: Bool = false
    public var startedAt: Date?
    public var updatedAt: Date = Date()
    public var timerText: String?
    public var tracker = OpponentTracker()
    public var myDeck: [String] = []
    public var tips: [String] = []
    public var framesAnalyzed: Int = 0
    public var calibrationFramesSaved: Int = 0

    public init() {}
}

/// Lectura de "m:ss" del reloj de Clash Royale → segundos transcurridos.
public enum MatchClock {
    /// Convierte el texto del reloj ("2:34") en segundos restantes.
    public static func remainingSeconds(from text: String) -> Int? {
        let cleaned = text.trimmingCharacters(in: .whitespaces)
        let parts = cleaned.split(separator: ":")
        guard parts.count == 2,
              let m = Int(parts[0]), let s = Int(parts[1]),
              (0...5).contains(m), (0...59).contains(s), parts[1].count == 2 else { return nil }
        return m * 60 + s
    }

    /// Segundos transcurridos. En tiempo regular el reloj baja desde 3:00.
    /// En tiempo extra el reloj vuelve a empezar, por eso se indica si ya estamos en él.
    public static func elapsed(remaining: Int, overtime: Bool, regular: Int = 180, overtimeLength: Int = 120) -> TimeInterval {
        if overtime {
            return TimeInterval(regular + (overtimeLength - remaining))
        }
        return TimeInterval(regular - remaining)
    }
}
