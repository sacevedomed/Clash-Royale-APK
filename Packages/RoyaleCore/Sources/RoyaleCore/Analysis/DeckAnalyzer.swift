import Foundation

public enum Severity: Int, Codable, Sendable, Comparable {
    case info = 0, warning = 1, critical = 2
    public static func < (a: Severity, b: Severity) -> Bool { a.rawValue < b.rawValue }
}

public struct Insight: Hashable, Sendable, Identifiable {
    public let severity: Severity
    public let title: String
    public let detail: String
    public var id: String { title }

    public init(_ severity: Severity, _ title: String, _ detail: String) {
        self.severity = severity
        self.title = title
        self.detail = detail
    }
}

public enum Archetype: String, Codable, CaseIterable, Sendable {
    case beatdown, bait, siege, control, cycle, bridgeSpam, midrange

    public var label: String {
        switch self {
        case .beatdown: return "Beatdown (tanque pesado)"
        case .bait: return "Bait (cebo de hechizos)"
        case .siege: return "Asedio (X-Bow / Mortero)"
        case .control: return "Control"
        case .cycle: return "Ciclo rápido"
        case .bridgeSpam: return "Presión en el puente"
        case .midrange: return "Mixto (midrange)"
        }
    }

    /// Plan general de juego para cada arquetipo.
    public var gamePlan: [String] {
        switch self {
        case .beatdown:
            return [
                "No defiendas con todo al inicio: deja que te bajen algo de torre y ahorra elixir.",
                "Juega tu tanque detrás del rey cuando tengas 9-10 de elixir, así llega acompañado.",
                "En doble elixir es tu momento: tanque + apoyo en cada push.",
                "Si el rival tiene Torre Infernal o Inferno Dragon, guarda tu hechizo pequeño para reiniciarla."
            ]
        case .bait:
            return [
                "Usa una amenaza para que gaste su hechizo y castiga con la otra (ej. Barril de duendes después de su Tronco).",
                "Lleva la cuenta de su hechizo pequeño: si ya lo usó, tienes 4 cartas de ventana.",
                "Defiende barato y contraataca con lo que sobrevive."
            ]
        case .siege:
            return [
                "Coloca tu X-Bow/Mortero cuando el rival esté bajo de elixir o justo después de que juegue su tanque al otro lado.",
                "Protege la estructura con tropas baratas y tu hechizo.",
                "Contra beatdown, presiona el lado opuesto para que no pueda armar un push grande."
            ]
        case .control:
            return [
                "Defiende de forma eficiente y gana ventaja de elixir.",
                "Usa tu condición de victoria para chip damage constante; el hechizo también cuenta como daño a torre.",
                "Guarda tu hechizo grande para la carta clave del rival."
            ]
        case .cycle:
            return [
                "Cicla rápido para volver a tener tu condición de victoria antes que su contra.",
                "Acepta intercambios pequeños de daño; tu ventaja es la velocidad.",
                "Juega tu condición de victoria justo después de que el rival gaste su contra."
            ]
        case .bridgeSpam:
            return [
                "Castiga en el puente cuando el rival juegue algo caro atrás.",
                "Ataca por ambos lados para dividir su defensa.",
                "No juegues tus cartas de puente si el rival tiene su contra en mano."
            ]
        case .midrange:
            return [
                "Defiende con ventaja de elixir y contraataca con las tropas que sobreviven.",
                "Identifica temprano el arquetipo del rival y adapta tu ritmo.",
                "En doble elixir, presiona en ambos carriles."
            ]
        }
    }
}

public struct DeckAnalysis: Sendable {
    public let cards: [Card]
    public let averageElixir: Double
    /// Coste de las 4 cartas más baratas: cuánto cuesta volver a tu carta clave.
    public let cycleCost: Int
    public let archetype: Archetype
    public let score: Int
    public let strengths: [String]
    public let insights: [Insight]
    public let upgradePriorities: [String]
    public let unknownCards: [String]
}

public enum DeckAnalyzer {
    static let beatdownTanks: Set<String> = [
        "Golem", "Lava Hound", "Electro Giant", "Giant", "Goblin Giant",
        "Elixir Golem", "Goblinstein", "Royal Giant", "Rune Giant"
    ]
    static let bridgeCards: Set<String> = [
        "Battle Ram", "Ram Rider", "Bandit", "Royal Ghost", "Dark Prince",
        "P.E.K.K.A", "Prince", "Elite Barbarians", "Royal Hogs", "Magic Archer"
    ]
    static let baitPartners: Set<String> = [
        "Princess", "Goblin Gang", "Dart Goblin", "Rascals", "Skeleton Barrel",
        "Goblin Hut", "Minion Horde", "Skeleton Army", "Bats"
    ]
    static let cheapWinConditions: Set<String> = [
        "Hog Rider", "Miner", "Wall Breakers", "Royal Hogs", "Goblin Drill", "Battle Ram", "Suspicious Bush"
    ]

    public static func archetype(of names: Set<String>, averageElixir: Double) -> Archetype {
        if names.contains("X-Bow") || names.contains("Mortar") { return .siege }
        if !names.isDisjoint(with: beatdownTanks) && averageElixir >= 3.6 { return .beatdown }
        if (names.contains("Goblin Barrel") || names.contains("Goblin Drill"))
            && names.intersection(baitPartners).count >= 2 { return .bait }
        if names.contains("Graveyard") || (names.contains("Miner") && names.contains("Poison")) { return .control }
        if averageElixir <= 3.1 && !names.isDisjoint(with: cheapWinConditions) { return .cycle }
        if names.intersection(bridgeCards).count >= 2 { return .bridgeSpam }
        if !names.isDisjoint(with: beatdownTanks) { return .beatdown }
        return .midrange
    }

    public static func analyze(_ deck: [Card]) -> DeckAnalysis {
        let names = Set(deck.map(\.name))
        let costs = deck.compactMap(\.cost)
        let avg = costs.isEmpty ? 0 : Double(costs.reduce(0, +)) / Double(costs.count)
        let cycle = costs.sorted().prefix(4).reduce(0, +)
        let arche = archetype(of: names, averageElixir: avg)

        func count(_ role: CardRole) -> Int { deck.filter { $0.roles.contains(role) }.count }
        func cardsWith(_ role: CardRole) -> [String] { deck.filter { $0.roles.contains(role) }.map(\.name) }

        var insights: [Insight] = []
        var strengths: [String] = []

        // Condición de victoria
        let winCons = cardsWith(.winCondition)
        if winCons.isEmpty {
            insights.append(Insight(.critical, "Sin condición de victoria",
                "Tu mazo no tiene una carta que ataque torres de forma confiable (Montapuercos, Globo, Gigante, Minero...)."))
        } else {
            strengths.append("Condición de victoria: \(winCons.joined(separator: ", "))")
        }

        // Defensa aérea (los hechizos no cuentan)
        let air = deck.filter { $0.roles.contains(.antiAir) }.count
        if air < 2 {
            insights.append(Insight(air == 0 ? .critical : .warning, "Poca defensa aérea",
                "Solo \(air) carta(s) atacan aire. Vas a sufrir contra Globo, Sabueso de lava y Dragón infernal. Lo ideal es tener 2 o 3."))
        } else {
            strengths.append("Defensa aérea: \(air) cartas")
        }

        // Hechizos
        if count(.smallSpell) == 0 {
            insights.append(Insight(.warning, "Sin hechizo pequeño",
                "Sin Tronco, Zap, Flechas o similar, los enjambres (Ejército de esqueletos, Barril de duendes) te costarán mucho."))
        }
        if count(.bigSpell) == 0 {
            insights.append(Insight(.warning, "Sin hechizo grande",
                "Un Bola de fuego, Veneno o Rayo te ayuda contra Mosquetera, Mago o bruja y a rematar torres."))
        }
        if count(.smallSpell) + count(.bigSpell) >= 1 {
            strengths.append("Hechizos: \((cardsWith(.smallSpell) + cardsWith(.bigSpell)).joined(separator: ", "))")
        }

        // Daño en área
        if count(.splash) == 0 {
            insights.append(Insight(.warning, "Sin daño en área",
                "Te faltan cartas como Valquiria, Mago o Bebé dragón para limpiar enjambres."))
        }

        // Defensa contra tanques
        if count(.tankKiller) == 0 && count(.building) == 0 {
            insights.append(Insight(.warning, "Débil contra tanques",
                "No tienes mata-tanques (P.E.K.K.A, Mini P.E.K.K.A, Torre infernal) ni estructura. Gólem y Gigante eléctrico serán difíciles."))
        }

        // Elixir
        if avg > 4.3 {
            insights.append(Insight(.warning, "Mazo muy pesado (\(String(format: "%.1f", avg)))",
                "Con más de 4.3 de media es fácil que te castiguen en el puente. Cambia una carta cara por una de 1-2 de elixir."))
        } else if avg > 0 && avg < 2.7 {
            insights.append(Insight(.info, "Mazo muy ligero (\(String(format: "%.1f", avg)))",
                "Ciclas muy rápido, pero podrías no tener fuerza para defender pushes grandes."))
        }

        // Niveles
        let topMax = deck.compactMap(\.maxLevel).max() ?? 16
        let levels: [(String, Int)] = deck.compactMap { card in
            card.normalizedLevel(topMaxLevel: topMax).map { (card.name, $0) }
        }
        var upgrades: [String] = []
        if !levels.isEmpty {
            let avgLevel = Double(levels.map(\.1).reduce(0, +)) / Double(levels.count)
            let behind = levels
                .filter { Double($0.1) < avgLevel - 0.5 }
                .sorted { a, b in
                    // Primero la condición de victoria, luego el nivel más bajo.
                    let aw = winCons.contains(a.0), bw = winCons.contains(b.0)
                    if aw != bw { return aw }
                    return a.1 < b.1
                }
            upgrades = behind.map { "\($0.0) (nivel \($0.1), media \(String(format: "%.1f", avgLevel)))" }
            if !behind.isEmpty {
                insights.append(Insight(.info, "Cartas bajas de nivel",
                    "Prioriza mejorar: \(behind.prefix(3).map(\.0).joined(separator: ", "))."))
            }
        }

        let unknown = deck.filter { CardKnowledge.info($0.name) == nil }.map(\.name)

        var score = 100
        for insight in insights {
            switch insight.severity {
            case .critical: score -= 25
            case .warning: score -= 10
            case .info: score -= 2
            }
        }

        return DeckAnalysis(
            cards: deck,
            averageElixir: avg,
            cycleCost: cycle,
            archetype: arche,
            score: max(0, min(100, score)),
            strengths: strengths,
            insights: insights.sorted { $0.severity > $1.severity },
            upgradePriorities: upgrades,
            unknownCards: unknown
        )
    }
}

public extension Archetype {
    /// Cómo jugar CONTRA este tipo de mazo.
    var counterTips: [String] {
        switch self {
        case .beatdown:
            return ["Cuando juegue su tanque atrás, ataca el otro carril: lo obligas a gastar elixir en dos lados.",
                    "Guarda tu mata-tanques para el tanque y tu hechizo para el apoyo que viene detrás."]
        case .bait:
            return ["No gastes tu hechizo pequeño en cosas que puedes defender con tropas.",
                    "Cuenta sus amenazas: si tiene Barril, guarda el Tronco/Zap para él."]
        case .siege:
            return ["Rompe su X-Bow/Mortero con un tanque o presiona el otro carril cuando lo ponga.",
                    "No dejes que lo fije en tu torre: defiende antes de que llegue a disparar."]
        case .control:
            return ["Juega pushes grandes en doble elixir; el control sufre contra mucho elixir junto.",
                    "No dejes tropas valiosas juntas: suelen tener Veneno o Rayo."]
        case .cycle:
            return ["Sé paciente: castiga cuando juegue su condición de victoria y contraataca.",
                    "Una estructura bien puesta le quita mucho daño."]
        case .bridgeSpam:
            return ["No juegues cartas caras atrás si tiene elixir para castigar el puente.",
                    "Ten cartas baratas de defensa para pararlo sin perder elixir."]
        case .midrange:
            return ["Defiende con ventaja de elixir y contraataca.",
                    "Identifica su carta clave y guarda tu contra para ella."]
        }
    }
}
