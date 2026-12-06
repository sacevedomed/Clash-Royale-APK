import ReplayKit
import RoyaleCore
import SwiftUI

/// "Durante": activar la grabación de pantalla (lectura automática), ver lo que detecta
/// y un modo manual para marcar las cartas del rival a mano.
struct LiveView: View {
    @EnvironmentObject var model: AppModel
    @State private var showManual = false

    var body: some View {
        NavigationStack {
            List {
                ErrorBanner().listRowBackground(Color.clear)

                Section("Lectura automática de pantalla") {
                    Text("1. Toca el botón rojo y elige **Royale Coach**.\n2. Toca **Iniciar transmisión**.\n3. Abre Clash Royale y juega. Verás los consejos en la Dynamic Island.")
                        .font(.callout)
                    HStack {
                        BroadcastPicker()
                            .frame(width: 60, height: 60)
                        VStack(alignment: .leading) {
                            Text(model.liveState.isActive ? "Leyendo pantalla" : "Detenido")
                                .bold()
                                .foregroundStyle(model.liveState.isActive ? .green : .secondary)
                            Text("Cuadros analizados: \(model.liveState.framesAnalyzed)").font(.caption)
                            if let timer = model.liveState.timerText {
                                Text("Reloj detectado: \(timer)").font(.caption)
                            }
                        }
                    }
                    HStack {
                        Button("Mostrar en Dynamic Island") { model.startLiveActivity() }
                        Spacer()
                        Button("Quitar", role: .destructive) { model.endLiveActivity() }
                    }
                    .buttonStyle(.bordered)
                }

                if model.liveState.isActive || !model.liveState.tracker.plays.isEmpty {
                    TrackerSection(tracker: model.liveState.tracker, tips: model.liveState.tips)
                }

                Section {
                    NavigationLink("Modo manual (marcar cartas del rival)") { ManualTrackerView() }
                    NavigationLink("Calibración del reconocimiento") { CalibrationView() }
                }
            }
            .navigationTitle("Durante la partida")
            .onAppear { model.startPollingLiveState() }
            .onDisappear { model.stopPollingLiveState() }
        }
    }
}

struct TrackerSection: View {
    let tracker: OpponentTracker
    let tips: [String]

    var body: some View {
        Section("Rival") {
            HStack {
                Text("Elixir estimado").font(.caption)
                Spacer()
                Text(String(format: "%.1f", tracker.elixir)).bold()
            }
            ElixirBar(value: tracker.elixir)
            Text(tracker.phaseLabel).font(.caption).foregroundStyle(.secondary)

            if !tracker.knownHand.isEmpty || tracker.unknownHandSlots < 4 {
                Text("En su mano: " + (tracker.knownHand + Array(repeating: "?", count: tracker.unknownHandSlots)).joined(separator: ", "))
            }
            if let next = tracker.nextCard {
                Text("Siguiente en entrar: \(next)").font(.caption)
            }
            Text("Cartas vistas (\(tracker.knownDeck.count)/8): \(tracker.knownDeck.joined(separator: ", "))")
                .font(.caption).foregroundStyle(.secondary)
        }
        if !tips.isEmpty {
            Section("Consejos ahora") {
                ForEach(tips, id: \.self) { Label($0, systemImage: "lightbulb.fill") }
            }
        }
    }
}

/// Botón del sistema para elegir la extensión de grabación de Royale Coach.
struct BroadcastPicker: UIViewRepresentable {
    func makeUIView(context: Context) -> RPSystemBroadcastPickerView {
        let view = RPSystemBroadcastPickerView(frame: CGRect(x: 0, y: 0, width: 60, height: 60))
        view.preferredExtension = AppConstants.broadcastExtensionBundleID
        view.showsMicrophoneButton = false
        return view
    }

    func updateUIView(_ uiView: RPSystemBroadcastPickerView, context: Context) {}
}

/// Modo manual: inicia el reloj al empezar la partida y toca cada carta que juega el rival.
/// Sirve para practicar, para probar la lógica, y como respaldo si la lectura automática falla.
struct ManualTrackerView: View {
    @EnvironmentObject var model: AppModel
    @State private var search = ""
    private let ticker = Timer.publish(every: 0.5, on: .main, in: .common).autoconnect()

    var filtered: [Card] {
        let all = model.catalog.isEmpty
            ? CardKnowledge.knownNames.enumerated().map { Card(name: $1, id: $0) }
            : model.catalog
        // Primero las cartas ya vistas, luego el resto.
        let seen = Set(model.manualTracker.knownDeck)
        let list = search.isEmpty ? all : all.filter { $0.name.localizedCaseInsensitiveContains(search) }
        return list.sorted { (seen.contains($0.name) ? 0 : 1, $0.name) < (seen.contains($1.name) ? 0 : 1, $1.name) }
    }

    var body: some View {
        List {
            Section {
                Button(model.manualStart == nil ? "Empezar partida (inicia el reloj)" : "Reiniciar partida") {
                    model.manualStartMatch()
                }
                .buttonStyle(.borderedProminent)
            }
            if model.manualStart != nil {
                TrackerSection(tracker: model.manualTracker, tips: model.manualTracker.advice(myDeck: model.myDeckNames))
                Section("Toca la carta que jugó el rival") {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 4)) {
                        ForEach(filtered) { card in
                            Button { model.manualRecord(card) } label: {
                                CardTile(card: card, showLevel: false)
                                    .opacity(model.manualTracker.knownDeck.contains(card.name) ? 1 : 0.7)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
        .searchable(text: $search, prompt: "Buscar carta")
        .navigationTitle("Modo manual")
        .onReceive(ticker) { _ in model.manualTick() }
    }
}

/// Muestra las capturas que guarda la extensión para poder ajustar las zonas de lectura.
struct CalibrationView: View {
    @EnvironmentObject var model: AppModel
    @State private var frames: [URL] = []

    var body: some View {
        List {
            Section("Reconocimiento de cartas") {
                Button("Preparar íconos de cartas") { Task { await model.prepareRecognition() } }
                if let status = model.recognitionStatus { Text(status).font(.caption) }
                Toggle("Detección automática de cartas del rival", isOn: $model.config.cardDetectionEnabled)
                Toggle("Guardar capturas para calibrar", isOn: $model.config.saveCalibrationFrames)
                Stepper("Cuadros por segundo: \(Int(model.config.framesPerSecond))",
                        value: $model.config.framesPerSecond, in: 1...6)
                Button("Guardar configuración") { model.saveConfig() }
            }
            Section("Capturas guardadas (\(frames.count))") {
                if frames.isEmpty {
                    Text("Juega una partida con la grabación activa para generar capturas.").font(.caption)
                } else {
                    ShareLink(items: frames) { Label("Compartir capturas", systemImage: "square.and.arrow.up") }
                    Button("Borrar capturas", role: .destructive) {
                        model.clearCalibrationFrames()
                        frames = model.calibrationFrames()
                    }
                    ForEach(frames.prefix(12), id: \.self) { url in
                        if let image = UIImage(contentsOfFile: url.path) {
                            Image(uiImage: image).resizable().scaledToFit()
                        }
                    }
                }
            }
        }
        .navigationTitle("Calibración")
        .onAppear { frames = model.calibrationFrames() }
    }
}
