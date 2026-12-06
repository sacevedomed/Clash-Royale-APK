import RoyaleCore
import SwiftUI

struct SettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var keyDraft = ""
    @State private var tagDraft = ""
    @State private var saved = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Tu jugador") {
                    TextField("#TAG", text: $tagDraft)
                        .textInputAutocapitalization(.characters)
                        .autocorrectionDisabled()
                    if !tagDraft.isEmpty && RoyaleAPIClient.normalize(tag: tagDraft) == nil {
                        Text("Ese tag no es válido.").font(.caption).foregroundStyle(.red)
                    }
                }

                Section {
                    SecureField(model.apiKey.isEmpty ? "Pega aquí tu API key" : "•••••• (guardada)", text: $keyDraft)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                } header: {
                    Text("API key de Clash Royale")
                } footer: {
                    Text("Créala en developer.clashroyale.com → My Account → Create New Key, con la IP **45.79.218.79** (proxy de RoyaleAPI). Se guarda cifrada en el Llavero del iPhone.")
                }

                Section {
                    Button("Guardar y cargar mi perfil") {
                        if let t = RoyaleAPIClient.normalize(tag: tagDraft) { model.playerTag = "#" + t }
                        if !keyDraft.isEmpty { model.saveAPIKey(keyDraft); keyDraft = "" }
                        saved = true
                        Task { await model.refresh() }
                    }
                    if saved, model.errorMessage == nil, model.player != nil {
                        Label("Conectado como \(model.player?.name ?? "")", systemImage: "checkmark.circle.fill")
                            .foregroundStyle(.green)
                    }
                    ErrorBanner()
                }

                Section("Aviso") {
                    Text("Royale Coach no modifica el juego ni toca la pantalla por ti: solo lee datos públicos de la API oficial y, si activas la grabación, analiza la imagen de tu pantalla. Aun así, el uso de herramientas de terceros durante la partida puede ir contra las reglas de Supercell; úsalo bajo tu responsabilidad.")
                        .font(.caption)
                    Text("Este contenido no está afiliado, respaldado, patrocinado ni aprobado específicamente por Supercell, y Supercell no se hace responsable de él.")
                        .font(.caption2).foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Ajustes")
            .onAppear { tagDraft = model.playerTag }
        }
    }
}
