import RoyaleCore
import SwiftUI

/// "Antes": tu perfil, tu mazo actual, su análisis y el plan de juego.
struct PreMatchView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        NavigationStack {
            List {
                ErrorBanner().listRowBackground(Color.clear)

                if let p = model.player {
                    Section {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(p.name).font(.title2.bold())
                            Text("\(p.tag) · \(p.arena?.name ?? "")").font(.caption).foregroundStyle(.secondary)
                            HStack {
                                Label("\(p.trophies ?? 0)", systemImage: "trophy.fill").foregroundStyle(.yellow)
                                Text("Récord \(p.bestTrophies ?? 0)").font(.caption).foregroundStyle(.secondary)
                                if let clan = p.clan?.name { Text("· \(clan)").font(.caption) }
                            }
                        }
                    }
                }

                if let a = model.deckAnalysis {
                    Section("Tu mazo actual") {
                        DeckGrid(cards: a.cards)
                        HStack {
                            stat("Elixir medio", String(format: "%.1f", a.averageElixir))
                            stat("Ciclo de 4", "\(a.cycleCost)")
                            stat("Puntuación", "\(a.score)/100")
                        }
                        Text(a.archetype.label).font(.headline).foregroundStyle(.orange)
                    }

                    if !a.insights.isEmpty {
                        Section("Qué mejorar") {
                            ForEach(a.insights) { InsightRow(insight: $0) }
                        }
                    }

                    if !a.strengths.isEmpty {
                        Section("Fortalezas") {
                            ForEach(a.strengths, id: \.self) { Label($0, systemImage: "checkmark.seal.fill") }
                        }
                    }

                    Section("Cómo jugar este mazo") {
                        ForEach(Array(a.archetype.gamePlan.enumerated()), id: \.offset) { i, tip in
                            HStack(alignment: .top) {
                                Text("\(i + 1).").bold().foregroundStyle(.orange)
                                Text(tip)
                            }
                        }
                    }

                    if !a.upgradePriorities.isEmpty {
                        Section("Prioridad de mejoras") {
                            ForEach(a.upgradePriorities, id: \.self) { Text($0) }
                        }
                    }

                    if !a.unknownCards.isEmpty {
                        Section {
                            Text("Cartas sin datos de rol (son nuevas para la app): \(a.unknownCards.joined(separator: ", "))")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                } else if !model.isLoading {
                    Section {
                        Text("Toca actualizar para cargar tu perfil. Si es la primera vez, ve a Ajustes y agrega tu API key.")
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .navigationTitle("Antes de jugar")
            .refreshable { await model.refresh() }
            .toolbar {
                Button { Task { await model.refresh() } } label: {
                    if model.isLoading { ProgressView() } else { Image(systemName: "arrow.clockwise") }
                }
            }
        }
    }

    private func stat(_ title: String, _ value: String) -> some View {
        VStack {
            Text(value).font(.headline)
            Text(title).font(.caption2).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
    }
}
