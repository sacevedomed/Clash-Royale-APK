import RoyaleCore
import SwiftUI

/// "Después": historial de batallas, cartas que más te ganan y contra qué mazos pierdes.
struct PostMatchView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        NavigationStack {
            List {
                ErrorBanner().listRowBackground(Color.clear)

                if let r = model.report {
                    Section("Últimas \(r.battles.count) partidas 1v1") {
                        HStack {
                            stat("Victorias", "\(r.wins)", .green)
                            stat("Derrotas", "\(r.losses)", .red)
                            stat("% victoria", "\(Int(r.winRate * 100))%", .primary)
                            stat("Trofeos", (r.trophyDelta >= 0 ? "+" : "") + "\(r.trophyDelta)", r.trophyDelta >= 0 ? .green : .red)
                        }
                    }

                    if !r.insights.isEmpty {
                        Section("Conclusiones") {
                            ForEach(r.insights) { InsightRow(insight: $0) }
                        }
                    }

                    if !r.threats.isEmpty {
                        Section("Cartas que más te ganan") {
                            ForEach(r.threats) { t in
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack {
                                        Text(t.name).bold()
                                        Spacer()
                                        Text("\(t.seenInLosses) de \(t.seenTotal) perdidas").font(.caption).foregroundStyle(.red)
                                    }
                                    Text(t.advice).font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                    }

                    if !r.archetypes.isEmpty {
                        Section("Contra qué tipo de mazo") {
                            ForEach(r.archetypes) { rec in
                                HStack {
                                    Text(rec.archetype.label)
                                    Spacer()
                                    Text("\(rec.wins)V - \(rec.losses)D")
                                        .foregroundStyle(rec.losses > rec.wins ? .red : .green)
                                }
                            }
                        }
                    }

                    Section("Partidas") {
                        ForEach(r.battles) { battle in
                            NavigationLink {
                                BattleDetailView(battle: battle)
                            } label: {
                                BattleRow(battle: battle)
                            }
                        }
                    }
                } else {
                    Text("Carga tu perfil en la pestaña Antes.").foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Después de jugar")
            .refreshable { await model.refresh() }
        }
    }

    private func stat(_ title: String, _ value: String, _ color: Color) -> some View {
        VStack {
            Text(value).font(.headline).foregroundStyle(color)
            Text(title).font(.caption2).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
    }
}

struct BattleRow: View {
    let battle: Battle

    var body: some View {
        HStack {
            Circle()
                .fill(battle.result == .win ? Color.green : battle.result == .loss ? Color.red : Color.gray)
                .frame(width: 10, height: 10)
            VStack(alignment: .leading) {
                Text("vs \(battle.opponent.first?.name ?? "?")").bold()
                Text(battle.gameMode?.name ?? battle.type ?? "").font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            Text("\(battle.team.first?.crowns ?? 0) - \(battle.opponent.first?.crowns ?? 0)")
                .font(.headline.monospacedDigit())
        }
    }
}

struct BattleDetailView: View {
    let battle: Battle

    var body: some View {
        let oppCards = battle.opponent.first?.cards ?? []
        let myCards = battle.team.first?.cards ?? []
        let oppAnalysis = DeckAnalyzer.analyze(oppCards)
        List {
            Section("Mazo del rival · \(oppAnalysis.archetype.label)") {
                DeckGrid(cards: oppCards)
                Text("Elixir medio \(String(format: "%.1f", oppAnalysis.averageElixir))").font(.caption)
            }
            Section("Tu mazo") {
                DeckGrid(cards: myCards)
            }
            Section("Cómo jugarle la próxima vez") {
                ForEach(oppCards.filter { $0.roles.contains(.winCondition) }) { card in
                    VStack(alignment: .leading) {
                        Text(card.name).bold()
                        Text(BattleLogAnalyzer.counterAdvice(for: card.name)).font(.caption).foregroundStyle(.secondary)
                    }
                }
                ForEach(oppAnalysis.archetype.counterTips, id: \.self) { Text($0) }
            }
        }
        .navigationTitle("vs \(battle.opponent.first?.name ?? "")")
    }
}
