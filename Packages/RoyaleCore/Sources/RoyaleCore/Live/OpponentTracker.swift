import Foundation

/// Velocidad de regeneración de elixir según el momento de la partida.
/// Tiempos en segundos desde el inicio. Valores por defecto de una partida normal:
/// 0:00-2:00 elixir normal, 2:00-3:00 doble, tiempo extra doble y luego triple.
/// Si Supercell cambia los tiempos, solo hay que ajustar esta tabla.
public struct ElixirSchedule: Codable, Sendable, Hashable {
    public struct Segment: Codable, Sendable, Hashable {
        public let start: TimeInterval
        public let multiplier: Double
    }

    public var secondsPerElixir: Double
    public var segments: [Segment]

    public static let standard = ElixirSchedule(
        secondsPerElixir: 2.8,
        segments: [
            Segment(start: 0, multiplier: 1),
            Segment(start: 120, multiplier: 2),
            Segment(start: 240, multiplier: 3)
        ]
    )

    public func multiplier(at t: TimeInterval) -> Double {
        segments.last(where: { $0.start <= t })?.multiplier ?? 1
    }

    /// Elixir generado entre dos momentos, respetando los cambios de velocidad.
    public func regenerated(from a: TimeInterval, to b: TimeInterval) -> Double {
        guard b > a else { return 0 }
        var total = 0.0
        for (i, seg) in segments.enumerated() {
            let end = i + 1 < segments.count ? segments[i + 1].start : .infinity
            let lo = max(a, seg.start), hi = min(b, end)
            if hi > lo { total += (hi - lo) * seg.multiplier / secondsPerElixir }
        }
        return total
    }
}

public struct CardPlay: Codable, Sendable, Hashable {
    public let card: String
    public let time: TimeInterval
}

/// Sigue las cartas que juega el rival.
///
/// Cómo funciona el ciclo en Clash Royale: el mazo tiene 8 cartas, 4 en la mano,
/// 1 "siguiente" y 3 en cola. La carta jugada va al final de la cola, así que
/// **las últimas 4 cartas jugadas nunca están en la mano**, y cualquier carta vista
/// que no esté entre las últimas 4 jugadas sí está en la mano.
public struct OpponentTracker: Codable, Sendable, Hashable {
    public private(set) var plays: [CardPlay] = []
    /// Cartas del rival vistas, en orden de aparición (máximo 8).
    public private(set) var knownDeck: [String] = []
    public private(set) var elixir: Double = 5
    public private(set) var clock: TimeInterval = 0
    public var schedule: ElixirSchedule = .standard

    public init(schedule: ElixirSchedule = .standard) {
        self.schedule = schedule
    }

    public var deckComplete: Bool { knownDeck.count >= 8 }

    /// Avanza el reloj y regenera elixir.
    public mutating func advance(to t: TimeInterval) {
        guard t > clock else { return }
        elixir = min(10, elixir + schedule.regenerated(from: clock, to: t))
        clock = t
    }

    /// Registra una carta jugada por el rival en el segundo `t` de la partida.
    public mutating func record(_ card: String, cost: Int? = nil, at t: TimeInterval) {
        advance(to: t)
        // Evita duplicados por detección repetida de la misma jugada (< 1.5 s).
        if let last = plays.last, last.card == card, t - last.time < 1.5 { return }
        plays.append(CardPlay(card: card, time: t))
        if !knownDeck.contains(card) && knownDeck.count < 8 {
            knownDeck.append(card)
        }
        let c = cost ?? CardKnowledge.cost(card) ?? 0
        elixir = max(0, elixir - Double(c))
    }

    /// Últimas cartas jugadas distintas (hasta 4), de la más reciente a la más vieja.
    public var inCycle: [String] {
        var seen: [String] = []
        for play in plays.reversed() where !seen.contains(play.card) {
            seen.append(play.card)
            if seen.count == 4 { break }
        }
        return seen
    }

    /// Cartas que sabemos que el rival tiene en la mano ahora mismo.
    public var knownHand: [String] {
        let cycle = Set(inCycle)
        return knownDeck.filter { !cycle.contains($0) }
    }

    /// Huecos de la mano que todavía no conocemos.
    public var unknownHandSlots: Int { max(0, 4 - knownHand.count) }

    /// Carta que entrará a su mano con la próxima jugada (solo si ya hubo 4 jugadas).
    public var nextCard: String? {
        inCycle.count == 4 ? inCycle.last : nil
    }

    /// Cuántas jugadas faltan para que `card` vuelva a la mano del rival (0 = ya la tiene).
    public func playsUntilAvailable(_ card: String) -> Int? {
        guard knownDeck.contains(card) else { return nil }
        guard let idx = inCycle.firstIndex(of: card) else { return 0 }
        // índice 0 = recién jugada → faltan 4 jugadas; índice 3 → falta 1.
        return 4 - idx
    }

    public var phaseLabel: String {
        switch schedule.multiplier(at: clock) {
        case 3...: return "Triple elixir"
        case 2..<3: return "Doble elixir"
        default: return "Elixir normal"
        }
    }

    /// Consejos para el momento actual, según el mazo del jugador.
    public func advice(myDeck: [String]) -> [String] {
        var tips: [String] = []
        let mine = myDeck.map { ($0, CardKnowledge.roles($0)) }
        let e = Int(elixir.rounded())

        if !plays.isEmpty {
            if elixir <= 3 {
                tips.append("Rival con ~\(e) de elixir: buen momento para atacar.")
            } else if elixir >= 9 {
                tips.append("Rival con ~\(e) de elixir: va a jugar algo fuerte, prepara defensa.")
            }
        }

        // Hechizos del rival en ciclo
        let theirSmall = knownDeck.filter { CardKnowledge.roles($0).contains(.smallSpell) }
        for spell in theirSmall {
            if let n = playsUntilAvailable(spell), n > 0 {
                let swarms = mine.filter { $0.1.contains(.swarm) }.map(\.0)
                if !swarms.isEmpty {
                    tips.append("Su \(spell) vuelve en \(n) jugada(s): ventana para \(swarms.prefix(2).joined(separator: " / ")).")
                }
            }
        }
        let theirBig = knownDeck.filter { CardKnowledge.roles($0).contains(.bigSpell) }
        for spell in theirBig {
            if let n = playsUntilAvailable(spell), n > 0 {
                tips.append("Su \(spell) vuelve en \(n) jugada(s): tus tropas de apoyo están más seguras.")
            }
        }

        // Condición de victoria del rival en ciclo
        for win in knownDeck where CardKnowledge.roles(win).contains(.winCondition) {
            if let n = playsUntilAvailable(win), n > 0 {
                tips.append("Su \(win) vuelve en \(n) jugada(s).")
            } else if knownHand.contains(win) {
                // Buscar en mi mazo con qué defenderla
                let answer = defenseFor(win, mine: mine)
                if let answer {
                    tips.append("Tiene \(win) en mano: guarda \(answer).")
                }
            }
        }

        if schedule.multiplier(at: clock) == 1 && clock >= 110 && clock < 120 {
            tips.append("Doble elixir en \(Int(120 - clock)) s.")
        }
        return tips
    }

    private func defenseFor(_ threat: String, mine: [(String, Set<CardRole>)]) -> String? {
        let roles = CardKnowledge.roles(threat)
        let wanted: [CardRole]
        if roles.contains(.flying) {
            wanted = [.antiAir]
        } else if roles.contains(.swarm) {
            wanted = [.smallSpell, .splash]
        } else if roles.contains(.tank) {
            wanted = [.tankKiller, .building]
        } else {
            wanted = [.building, .tankKiller, .swarm]
        }
        for role in wanted {
            if let card = mine.first(where: { $0.1.contains(role) && !$0.1.contains(.winCondition) }) {
                return card.0
            }
        }
        return nil
    }
}
