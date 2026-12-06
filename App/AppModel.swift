import ActivityKit
import Foundation
import RoyaleCore
import SwiftUI
import UIKit
import Vision

@MainActor
final class AppModel: ObservableObject {
    @AppStorage("playerTag") var playerTag: String = "#Q0L0PVLR2"
    @Published var apiKey: String = Keychain.load()

    @Published var player: Player?
    @Published var deckAnalysis: DeckAnalysis?
    @Published var report: BattleLogReport?
    @Published var catalog: [Card] = []
    @Published var isLoading = false
    @Published var errorMessage: String?

    @Published var liveState = LiveMatchState()
    @Published var config: RecognitionConfig
    @Published var recognitionStatus: String?

    /// Rastreador manual (tocar las cartas del rival a mano) para practicar o si el reconocimiento falla.
    @Published var manualTracker = OpponentTracker()
    @Published var manualStart: Date?

    let store = SharedStore.appGroup()
    private var pollTimer: Timer?

    init() {
        config = SharedStore.appGroup().load(RecognitionConfig.self, from: SharedStore.configFile) ?? RecognitionConfig()
    }

    var client: RoyaleAPIClient { RoyaleAPIClient(token: apiKey) }

    func saveAPIKey(_ key: String) {
        apiKey = key.trimmingCharacters(in: .whitespacesAndNewlines)
        Keychain.save(apiKey)
    }

    func saveConfig() {
        store.save(config, to: SharedStore.configFile)
    }

    // MARK: - Antes / Después

    func refresh() async {
        guard !apiKey.isEmpty else {
            errorMessage = "Primero agrega tu API key en Ajustes."
            return
        }
        isLoading = true
        errorMessage = nil
        defer { isLoading = false }
        do {
            async let p = client.player(tag: playerTag)
            async let log = client.battleLog(tag: playerTag)
            let (player, battles) = try await (p, log)
            self.player = player
            let deck = player.currentDeck ?? []
            deckAnalysis = DeckAnalyzer.analyze(deck)
            report = BattleLogAnalyzer.analyze(battles, myTag: playerTag)
            store.save(deck.map(\.name), to: SharedStore.myDeckFile)
            if catalog.isEmpty {
                catalog = (try? await client.cards()) ?? []
                if !catalog.isEmpty { store.save(catalog, to: SharedStore.cardCatalogFile) }
            }
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    // MARK: - Durante (estado escrito por la extensión de grabación)

    func startPollingLiveState() {
        pollTimer?.invalidate()
        pollTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                if let state = self.store.load(LiveMatchState.self, from: SharedStore.liveStateFile) {
                    self.liveState = state
                }
            }
        }
    }

    func stopPollingLiveState() {
        pollTimer?.invalidate()
        pollTimer = nil
    }

    // MARK: - Rastreador manual

    func manualStartMatch() {
        manualTracker = OpponentTracker()
        manualStart = Date()
    }

    func manualRecord(_ card: Card) {
        guard let start = manualStart else { return }
        manualTracker.record(card.name, cost: card.cost, at: Date().timeIntervalSince(start))
    }

    func manualTick() {
        guard let start = manualStart else { return }
        manualTracker.advance(to: Date().timeIntervalSince(start))
    }

    var myDeckNames: [String] { player?.currentDeck?.map(\.name) ?? [] }

    // MARK: - Live Activity

    func startLiveActivity() {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else {
            errorMessage = "Activa las Live Activities para Royale Coach en Ajustes del iPhone."
            return
        }
        for activity in Activity<MatchActivityAttributes>.activities {
            Task { await activity.end(nil, dismissalPolicy: .immediate) }
        }
        let state = MatchActivityAttributes.ContentState(
            elixir: 5, hand: [], unknownSlots: 4, next: nil,
            tip: "Esperando la partida…", clock: "3:00", phase: "Elixir normal")
        do {
            _ = try Activity.request(
                attributes: MatchActivityAttributes(playerName: player?.name ?? "Yo"),
                content: .init(state: state, staleDate: nil))
        } catch {
            errorMessage = "No se pudo iniciar la Live Activity: \(error.localizedDescription)"
        }
    }

    func endLiveActivity() {
        for activity in Activity<MatchActivityAttributes>.activities {
            Task { await activity.end(nil, dismissalPolicy: .immediate) }
        }
    }

    // MARK: - Preparar reconocimiento de cartas

    /// Descarga los íconos de las cartas y calcula su "huella" visual (Vision feature print),
    /// que la extensión usa para reconocer qué carta jugó el rival.
    func prepareRecognition() async {
        if catalog.isEmpty {
            guard let cards = try? await client.cards() else {
                recognitionStatus = "No se pudo descargar la lista de cartas (revisa la API key)."
                return
            }
            catalog = cards
            store.save(cards, to: SharedStore.cardCatalogFile)
        }
        let dir = store.directory(SharedStore.iconsDirectory)
        var prints: [String: Data] = [:]
        var done = 0
        for card in catalog {
            recognitionStatus = "Procesando íconos \(done)/\(catalog.count)…"
            guard let url = card.iconUrls?.medium,
                  let data = try? await URLSession.shared.data(from: url).0,
                  let image = UIImage(data: data), let cg = image.cgImage else { continue }
            try? data.write(to: dir.appendingPathComponent("\(card.id).png"))
            if let fp = Self.featurePrint(cg),
               let archived = try? NSKeyedArchiver.archivedData(withRootObject: fp, requiringSecureCoding: true) {
                prints[card.name] = archived
            }
            done += 1
        }
        if let data = try? PropertyListEncoder().encode(prints) {
            try? data.write(to: store.url("card-prints.plist"))
        }
        recognitionStatus = "Listo: \(prints.count) cartas preparadas."
    }

    nonisolated static func featurePrint(_ image: CGImage) -> VNFeaturePrintObservation? {
        let request = VNGenerateImageFeaturePrintRequest()
        let handler = VNImageRequestHandler(cgImage: image, options: [:])
        try? handler.perform([request])
        return request.results?.first as? VNFeaturePrintObservation
    }

    /// Lista de capturas guardadas por la extensión para calibrar.
    func calibrationFrames() -> [URL] {
        let dir = store.directory(SharedStore.calibrationDirectory)
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        return files.filter { $0.pathExtension == "jpg" }.sorted { $0.lastPathComponent < $1.lastPathComponent }
    }

    func clearCalibrationFrames() {
        for url in calibrationFrames() { try? FileManager.default.removeItem(at: url) }
    }
}
