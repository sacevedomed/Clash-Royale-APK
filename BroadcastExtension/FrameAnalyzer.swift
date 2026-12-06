import CoreImage
import Foundation
import ImageIO
import RoyaleCore
import UniformTypeIdentifiers
import Vision

struct FrameResult {
    var timerText: String?
    var opponentCard: String?
}

/// Analiza un cuadro de la pantalla:
/// 1. Lee el reloj de la partida con reconocimiento de texto (Vision OCR).
/// 2. Si está activado, busca la carta jugada por el rival comparando la zona
///    configurada con las "huellas" de los íconos de las cartas.
///
/// El paso 2 depende de calibrar las zonas con capturas reales de tu teléfono:
/// por eso viene apagado por defecto y la extensión guarda capturas para ajustarlo.
final class FrameAnalyzer {
    static let ciContext = CIContext(options: [.useSoftwareRenderer: false])

    private let config: RecognitionConfig
    private let store: SharedStore
    private var references: [(name: String, print: VNFeaturePrintObservation)] = []
    private var lastRegionSignature: [UInt8] = []
    private var lastDetection: (card: String, at: Date)?

    init(config: RecognitionConfig, store: SharedStore) {
        self.config = config
        self.store = store
        if config.cardDetectionEnabled { loadReferences() }
    }

    private func loadReferences() {
        guard let data = try? Data(contentsOf: store.url("card-prints.plist")),
              let dict = try? PropertyListDecoder().decode([String: Data].self, from: data) else { return }
        references = dict.compactMap { name, archived in
            guard let fp = try? NSKeyedUnarchiver.unarchivedObject(ofClass: VNFeaturePrintObservation.self, from: archived)
            else { return nil }
            return (name, fp)
        }
    }

    func analyze(_ frame: CGImage) -> FrameResult {
        var result = FrameResult()
        result.timerText = readTimer(frame)
        if config.cardDetectionEnabled && !references.isEmpty {
            result.opponentCard = detectOpponentCard(frame)
        }
        return result
    }

    // MARK: - Reloj

    private func readTimer(_ frame: CGImage) -> String? {
        guard let crop = crop(frame, to: config.timerRegion) else { return nil }
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .fast
        request.usesLanguageCorrection = false
        let handler = VNImageRequestHandler(cgImage: crop, options: [:])
        try? handler.perform([request])
        let texts = (request.results ?? []).compactMap { $0.topCandidates(1).first?.string }
        for raw in texts {
            // Busca algo con forma "m:ss" dentro del texto (ej. "Tiempo restante 2:34").
            let cleaned = raw.replacingOccurrences(of: " ", with: "")
            if let range = cleaned.range(of: #"\d:\d\d"#, options: .regularExpression) {
                return String(cleaned[range])
            }
        }
        return nil
    }

    // MARK: - Carta del rival

    private func detectOpponentCard(_ frame: CGImage) -> String? {
        guard let region = crop(frame, to: config.opponentCardRegion) else { return nil }
        // Solo se compara cuando la zona cambió de forma visible, para ahorrar batería.
        let signature = Self.signature(of: region)
        defer { lastRegionSignature = signature }
        guard Self.difference(signature, lastRegionSignature) > 18 else { return nil }

        guard let print = Self.featurePrint(region) else { return nil }
        var best: (String, Float) = ("", .greatestFiniteMagnitude)
        for ref in references {
            var distance: Float = 0
            if (try? print.computeDistance(&distance, to: ref.print)) != nil, distance < best.1 {
                best = (ref.name, distance)
            }
        }
        guard Double(best.1) <= config.matchThreshold else { return nil }
        if let last = lastDetection, last.card == best.0, Date().timeIntervalSince(last.at) < 2 { return nil }
        lastDetection = (best.0, Date())
        return best.0
    }

    static func featurePrint(_ image: CGImage) -> VNFeaturePrintObservation? {
        let request = VNGenerateImageFeaturePrintRequest()
        let handler = VNImageRequestHandler(cgImage: image, options: [:])
        try? handler.perform([request])
        return request.results?.first as? VNFeaturePrintObservation
    }

    /// Miniatura de 8x8 en gris para detectar cambios rápido.
    static func signature(of image: CGImage) -> [UInt8] {
        var pixels = [UInt8](repeating: 0, count: 64)
        guard let ctx = CGContext(data: &pixels, width: 8, height: 8, bitsPerComponent: 8, bytesPerRow: 8,
                                  space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue)
        else { return pixels }
        ctx.interpolationQuality = .low
        ctx.draw(image, in: CGRect(x: 0, y: 0, width: 8, height: 8))
        return pixels
    }

    static func difference(_ a: [UInt8], _ b: [UInt8]) -> Double {
        guard a.count == b.count, !a.isEmpty else { return .infinity }
        let sum = zip(a, b).reduce(0) { $0 + abs(Int($1.0) - Int($1.1)) }
        return Double(sum) / Double(a.count)
    }

    // MARK: - Utilidades

    private func crop(_ image: CGImage, to r: NormalizedRect) -> CGImage? {
        let w = Double(image.width), h = Double(image.height)
        let rect = CGRect(x: r.x * w, y: r.y * h, width: r.width * w, height: r.height * h).integral
        return image.cropping(to: rect)
    }

    /// Guarda una captura en JPEG en el App Group para calibrar las zonas.
    func saveCalibrationFrame(_ image: CGImage) -> Bool {
        let dir = store.directory(SharedStore.calibrationDirectory)
        let name = String(format: "frame-%.0f.jpg", Date().timeIntervalSince1970 * 1000)
        let url = dir.appendingPathComponent(name) as CFURL
        guard let dest = CGImageDestinationCreateWithURL(url, UTType.jpeg.identifier as CFString, 1, nil) else { return false }
        CGImageDestinationAddImage(dest, image, [kCGImageDestinationLossyCompressionQuality: 0.6] as CFDictionary)
        return CGImageDestinationFinalize(dest)
    }
}
