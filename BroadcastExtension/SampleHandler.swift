import ActivityKit
import CoreImage
import ReplayKit
import RoyaleCore
import UIKit

/// Extensión de grabación de pantalla (ReplayKit). Recibe la imagen de la pantalla
/// mientras juegas, la analiza y actualiza el estado compartido y la Live Activity.
///
/// Importante: iOS limita estas extensiones a unos 50 MB de memoria, por eso se
/// analizan pocos cuadros por segundo y en tamaño reducido.
final class SampleHandler: RPBroadcastSampleHandler {
    private let store = SharedStore.appGroup()
    private let queue = DispatchQueue(label: "royalecoach.frames", qos: .userInitiated)
    private var analyzer: FrameAnalyzer?
    private var config = RecognitionConfig()
    private var state = LiveMatchState()
    private var lastFrameTime: CFTimeInterval = 0
    private var lastCalibrationSave: CFTimeInterval = 0
    private var lastActivityUpdate: CFTimeInterval = 0
    private var busy = false
    private var inOvertime = false
    private var lastRemaining: Int?

    override func broadcastStarted(withSetupInfo setupInfo: [String: NSObject]?) {
        config = store.load(RecognitionConfig.self, from: SharedStore.configFile) ?? RecognitionConfig()
        state = LiveMatchState()
        state.isActive = true
        state.startedAt = Date()
        state.myDeck = store.load([String].self, from: SharedStore.myDeckFile) ?? []
        analyzer = FrameAnalyzer(config: config, store: store)
        persist()
    }

    override func broadcastFinished() {
        state.isActive = false
        persist()
        updateActivity(force: true)
    }

    override func processSampleBuffer(_ sampleBuffer: CMSampleBuffer, with sampleBufferType: RPSampleBufferType) {
        guard sampleBufferType == .video else { return }
        let now = CACurrentMediaTime()
        guard now - lastFrameTime >= 1.0 / max(1, config.framesPerSecond), !busy,
              let pixelBuffer = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        lastFrameTime = now
        busy = true

        // Se reduce la imagen aquí para no retener el buffer original.
        let image = CIImage(cvPixelBuffer: pixelBuffer)
        let scale = 720.0 / max(image.extent.width, image.extent.height)
        let small = image.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        guard let cg = FrameAnalyzer.ciContext.createCGImage(small, from: small.extent) else {
            busy = false
            return
        }

        queue.async { [weak self] in
            guard let self else { return }
            defer { self.busy = false }
            self.handle(frame: cg, at: now)
        }
    }

    private func handle(frame: CGImage, at now: CFTimeInterval) {
        guard let analyzer else { return }
        state.framesAnalyzed += 1
        let result = analyzer.analyze(frame)

        // Reloj de la partida
        if let text = result.timerText, let remaining = MatchClock.remainingSeconds(from: text) {
            // Si el reloj "sube" de golpe estando cerca de 0, empezó el tiempo extra.
            if let last = lastRemaining, last <= 5, remaining > 60 { inOvertime = true }
            // Un reloj en 3:00 o 2:59 con poco jugado indica partida nueva.
            if remaining >= 178 && !inOvertime && state.tracker.clock > 30 {
                state.tracker = OpponentTracker()
            }
            lastRemaining = remaining
            state.timerText = text
            state.tracker.advance(to: MatchClock.elapsed(remaining: remaining, overtime: inOvertime))
        }

        // Carta del rival detectada
        if let card = result.opponentCard {
            state.tracker.record(card, at: state.tracker.clock)
        }

        state.tips = state.tracker.advice(myDeck: state.myDeck)
        state.updatedAt = Date()

        if config.saveCalibrationFrames && now - lastCalibrationSave >= 3 && state.calibrationFramesSaved < 80 {
            lastCalibrationSave = now
            if analyzer.saveCalibrationFrame(frame) { state.calibrationFramesSaved += 1 }
        }

        persist()
        updateActivity(force: false)
    }

    private func persist() {
        store.save(state, to: SharedStore.liveStateFile)
    }

    private func updateActivity(force: Bool) {
        let now = CACurrentMediaTime()
        guard force || now - lastActivityUpdate >= 1 else { return }
        lastActivityUpdate = now
        let t = state.tracker
        let content = MatchActivityAttributes.ContentState(
            elixir: t.elixir,
            hand: t.knownHand,
            unknownSlots: t.unknownHandSlots,
            next: t.nextCard,
            tip: state.tips.first ?? (state.isActive ? "Leyendo partida…" : "Grabación detenida"),
            clock: state.timerText ?? "--:--",
            phase: t.phaseLabel)
        // La Live Activity la inicia la app; aquí solo se actualiza.
        for activity in Activity<MatchActivityAttributes>.activities {
            Task { await activity.update(.init(state: content, staleDate: nil)) }
        }
    }
}
