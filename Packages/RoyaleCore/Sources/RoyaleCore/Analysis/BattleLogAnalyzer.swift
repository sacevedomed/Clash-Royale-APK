import Foundation

/// Carta del rival que aparece mucho en tus derrotas.
public struct ThreatCard: Hashable, Sendable, Identifiable {
    public let name: String
    public let seenInLosses: Int
    public let seenTotal: Int
    public var lossRate: Double { seenTotal == 0 ? 0 : Double(seenInLosses) / Double(seenTotal) }
    public let advice: String
    public var id: String { name }
}

public struct ArchetypeRecord: Hashable, Sendable, Identifiable {
    public let archetype: Archetype
    public let wins: Int
    public let losses: Int
    public var id: String { archetype.rawValue }
    public var games: Int { wins + losses }
}

public struct BattleLogReport: Sendable {
    public let battles: [Battle]
    public let wins: Int
    public let losses: Int
    public let draws: Int
    public var winRate: Double {
        let total = wins + losses + draws
        return total == 0 ? 0 : Double(wins) / Double(total)
    }
    public let trophyDelta: Int
    public let threats: [ThreatCard]
    public let archetypes: [ArchetypeRecord]
    public let insights: [Insight]
}

public enum BattleLogAnalyzer {

    /// Consejo según el tipo de carta que te está ganando.
    public static func counterAdvice(for card: String) -> String {
        let roles = CardKnowledge.roles(card)
        switch card {
        case "Balloon", "Lava Hound":
            return "Necesitas 2-3 defensas aéreas fuertes (Mosquetera, Torre infernal, Murciélagos) y no gastarlas antes de que aparezca."
        case "Hog Rider", "Ram Rider", "Battle Ram", "Royal Hogs":
            return "Una estructura en el centro (Cañón, Tesla) o tropas que lo distraigan (Guardias, Esqueletos) frenan esta carta barato."
        case "Goblin Barrel", "Skeleton Barrel":
            return "Guarda tu Tronco/Zap/Flechas para el barril; no lo gastes en otras cosas si el rival lo tiene."
        case "Graveyard":
            return "Veneno o una tropa con daño en área (Valquiria, Bombardero) junto a la torre lo anulan."
        case "Mega Knight":
            return "Defiéndelo con tropas de alto daño a un objetivo (Mini P.E.K.K.A, Inferno) y no le pongas tropas juntas."
        case "X-Bow", "Mortar":
            return "Presiona el carril contrario cuando lo coloque, o rómpelo con un tanque."
        case "Miner":
            return "Ten tropas baratas cerca de la torre (Esqueletos, Espíritu de hielo) para defender rápido."
        case "Golem", "Electro Giant", "Giant", "Goblin Giant", "Royal Giant":
            return "Usa mata-tanques (Mini P.E.K.K.A, Torre infernal, Cazador) y presiona el otro carril cuando juegue su tanque atrás."
        default:
            break
        }
        if roles.contains(.swarm) { return "Ten un hechizo pequeño o una carta con daño en área lista para esta carta." }
        if roles.contains(.flying) { return "Refuerza tu defensa aérea." }
        if roles.contains(.tank) { return "Necesitas un mata-tanques o una estructura para distraerla." }
        if roles.contains(.bigSpell) { return "No juntes tus tropas de apoyo: el rival las castiga con este hechizo." }
        if roles.contains(.building) { return "Presiona el carril contrario o usa un tanque para romper la estructura." }
        return "Observa cómo la usa el rival y guarda tu contra para ella."
    }

    public static func analyze(_ battles: [Battle], myTag: String? = nil) -> BattleLogReport {
        let duels = battles.filter(\.isOneVsOne)
        var wins = 0, losses = 0, draws = 0, trophies = 0
        var inLosses: [String: Int] = [:]
        var total: [String: Int] = [:]
        var archetypeWL: [Archetype: (Int, Int)] = [:]

        for battle in duels {
            let result = battle.result
            switch result {
            case .win: wins += 1
            case .loss: losses += 1
            case .draw: draws += 1
            }
            trophies += battle.team.first?.trophyChange ?? 0

            let oppCards = battle.opponent.first?.cards ?? []
            for name in Set(oppCards.map(\.name)) {
                total[name, default: 0] += 1
                if result == .loss { inLosses[name, default: 0] += 1 }
            }
            let costs = oppCards.compactMap(\.cost)
            let avg = costs.isEmpty ? 0 : Double(costs.reduce(0, +)) / Double(costs.count)
            let arche = DeckAnalyzer.archetype(of: Set(oppCards.map(\.name)), averageElixir: avg)
            var wl = archetypeWL[arche] ?? (0, 0)
            if result == .win { wl.0 += 1 } else if result == .loss { wl.1 += 1 }
            archetypeWL[arche] = wl
        }

        let threats = total
            .compactMap { name, seen -> ThreatCard? in
                let lost = inLosses[name] ?? 0
                guard lost >= 2, Double(lost) / Double(seen) >= 0.7 else { return nil }
                return ThreatCard(name: name, seenInLosses: lost, seenTotal: seen, advice: counterAdvice(for: name))
            }
            .sorted { ($0.seenInLosses, $0.lossRate) > ($1.seenInLosses, $1.lossRate) }

        let records = archetypeWL
            .map { ArchetypeRecord(archetype: $0.key, wins: $0.value.0, losses: $0.value.1) }
            .sorted { $0.games > $1.games }

        var insights: [Insight] = []
        if let worst = records.filter({ $0.games >= 3 }).max(by: {
            Double($0.losses) / Double($0.games) < Double($1.losses) / Double($1.games)
        }), worst.losses > worst.wins {
            insights.append(Insight(.warning, "Te cuesta contra \(worst.archetype.label)",
                "Ganaste \(worst.wins) de \(worst.games) partidas contra este tipo de mazo."))
        }
        if let top = threats.first {
            insights.append(Insight(.warning, "Carta problema: \(top.name)",
                "Apareció en \(top.seenInLosses) de tus derrotas. \(top.advice)"))
        }
        // Racha reciente (el battlelog viene del más nuevo al más viejo)
        let recent = duels.prefix(5).map(\.result)
        if recent.count == 5 && recent.filter({ $0 == .loss }).count >= 4 {
            insights.append(Insight(.info, "Mala racha",
                "Perdiste 4 de las últimas 5. Tomar una pausa suele ayudar más que seguir jugando con tilt."))
        }

        return BattleLogReport(
            battles: duels,
            wins: wins, losses: losses, draws: draws,
            trophyDelta: trophies,
            threats: Array(threats.prefix(6)),
            archetypes: records,
            insights: insights
        )
    }
}
