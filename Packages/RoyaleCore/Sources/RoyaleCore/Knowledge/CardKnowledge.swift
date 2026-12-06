import Foundation

/// Rol de una carta dentro de un mazo. Se usa para evaluar mazos y dar consejos.
public enum CardRole: String, Codable, CaseIterable, Sendable {
    case winCondition   // ataca torres: Montapuercos, Globo, Gólem...
    case tank           // mucha vida
    case building       // estructura
    case smallSpell     // Tronco, Zap, Flechas...
    case bigSpell       // Bola de fuego, Veneno, Rayo...
    case antiAir        // puede atacar unidades aéreas
    case flying         // es una unidad aérea
    case splash         // daño en área
    case swarm          // muchas unidades pequeñas
    case tankKiller     // mucho daño a un solo objetivo
    case champion

    public var label: String {
        switch self {
        case .winCondition: return "Condición de victoria"
        case .tank: return "Tanque"
        case .building: return "Estructura"
        case .smallSpell: return "Hechizo pequeño"
        case .bigSpell: return "Hechizo grande"
        case .antiAir: return "Defensa aérea"
        case .flying: return "Aérea"
        case .splash: return "Daño en área"
        case .swarm: return "Enjambre"
        case .tankKiller: return "Mata-tanques"
        case .champion: return "Campeón"
        }
    }
}

public struct CardInfo: Sendable {
    public let cost: Int?
    public let roles: Set<CardRole>
}

/// Tabla interna de cartas (nombres en inglés, tal como los devuelve la API).
/// El coste es solo un respaldo: siempre se prefiere el `elixirCost` que manda la API.
/// Las cartas que no estén aquí se analizan sin rol (se reportan como "desconocidas").
public enum CardKnowledge {
    public static func info(_ name: String) -> CardInfo? { table[name] }
    public static func roles(_ name: String) -> Set<CardRole> { table[name]?.roles ?? [] }
    public static func cost(_ name: String) -> Int? { table[name]?.cost }
    public static var knownNames: [String] { table.keys.sorted() }

    private static let table: [String: CardInfo] = {
        let W = CardRole.winCondition, T = CardRole.tank, B = CardRole.building
        let s = CardRole.smallSpell, S = CardRole.bigSpell, A = CardRole.antiAir
        let F = CardRole.flying, X = CardRole.splash, M = CardRole.swarm
        let K = CardRole.tankKiller, C = CardRole.champion

        func c(_ cost: Int?, _ roles: CardRole...) -> CardInfo {
            CardInfo(cost: cost, roles: Set(roles))
        }

        return [
            // Tropas
            "Knight": c(3),
            "Archers": c(3, A),
            "Goblins": c(2, M),
            "Giant": c(5, W, T),
            "P.E.K.K.A": c(7, T, K),
            "Minions": c(3, A, F, M),
            "Balloon": c(5, W, F),
            "Witch": c(5, A, X, M),
            "Barbarians": c(5, M, K),
            "Golem": c(8, W, T),
            "Skeletons": c(1, M),
            "Valkyrie": c(4, X),
            "Skeleton Army": c(3, M, K),
            "Bomber": c(2, X),
            "Musketeer": c(4, A),
            "Baby Dragon": c(4, A, F, X),
            "Prince": c(5, K),
            "Wizard": c(5, A, X),
            "Mini P.E.K.K.A": c(4, K),
            "Spear Goblins": c(2, A, M),
            "Giant Skeleton": c(6, T, X),
            "Hog Rider": c(4, W),
            "Minion Horde": c(5, A, F, M, K),
            "Ice Wizard": c(3, A, X),
            "Royal Giant": c(6, W, T),
            "Guards": c(3, M),
            "Princess": c(3, A, X),
            "Dark Prince": c(4, X),
            "Three Musketeers": c(9, W, A),
            "Lava Hound": c(7, W, T, F, A),
            "Ice Spirit": c(1, A),
            "Fire Spirit": c(1, A, X),
            "Miner": c(3, W),
            "Sparky": c(6, X, K),
            "Bowler": c(5, X),
            "Lumberjack": c(4, K),
            "Battle Ram": c(4, W),
            "Inferno Dragon": c(4, A, F, K),
            "Ice Golem": c(2, T),
            "Mega Minion": c(3, A, F),
            "Dart Goblin": c(3, A),
            "Goblin Gang": c(3, A, M),
            "Electro Wizard": c(4, A, X),
            "Elite Barbarians": c(6, K),
            "Hunter": c(4, A, K),
            "Executioner": c(5, A, X),
            "Bandit": c(3),
            "Royal Recruits": c(7, M),
            "Night Witch": c(4, A, M),
            "Bats": c(2, A, F, M),
            "Royal Ghost": c(3, X),
            "Ram Rider": c(5, W),
            "Zappies": c(4, A),
            "Rascals": c(5, A, M),
            "Cannon Cart": c(5, K),
            "Mega Knight": c(7, T, X),
            "Skeleton Barrel": c(3, W, F, M),
            "Flying Machine": c(4, A, F),
            "Wall Breakers": c(2, W, M),
            "Royal Hogs": c(5, W, M),
            "Goblin Giant": c(6, W, T, A),
            "Fisherman": c(3),
            "Magic Archer": c(4, A, X),
            "Electro Dragon": c(5, A, F, X),
            "Firecracker": c(3, A, X),
            "Elixir Golem": c(3, W, T),
            "Battle Healer": c(4),
            "Skeleton Dragons": c(4, A, F, X),
            "Mother Witch": c(4, A),
            "Electro Spirit": c(1, A),
            "Electro Giant": c(7, W, T),
            "Phoenix": c(4, A, F, X),
            "Goblin Demolisher": c(4, X),
            "Goblin Machine": c(5, T),
            "Suspicious Bush": c(2, W),
            "Rune Giant": c(4, T),
            "Berserker": c(2),
            // Campeones
            "Skeleton King": c(4, C, X),
            "Archer Queen": c(5, C, A, K),
            "Golden Knight": c(4, C),
            "Mighty Miner": c(4, C, K),
            "Monk": c(5, C),
            "Little Prince": c(3, C, A),
            "Goblinstein": c(5, C, W, T),
            "Boss Bandit": c(6, C, W),
            // Estructuras
            "Cannon": c(3, B),
            "Goblin Hut": c(5, B, M),
            "Mortar": c(4, B, W, X),
            "Inferno Tower": c(5, B, A, K),
            "Bomb Tower": c(4, B, X),
            "Barbarian Hut": c(6, B, M),
            "Tesla": c(4, B, A),
            "Elixir Collector": c(6, B),
            "X-Bow": c(6, B, W, A),
            "Tombstone": c(3, B, M),
            "Furnace": c(4, B, X),
            "Goblin Cage": c(4, B, K),
            "Goblin Drill": c(4, B, W, M),
            // Hechizos
            "Fireball": c(4, S, X),
            "Arrows": c(3, s, X),
            "Rage": c(2),
            "Rocket": c(6, S, W),
            "Goblin Barrel": c(3, W, M),
            "Freeze": c(4),
            "Mirror": c(nil),
            "Lightning": c(6, S),
            "Zap": c(2, s, X),
            "Poison": c(4, S, X),
            "Graveyard": c(5, W, M),
            "The Log": c(2, s, X),
            "Tornado": c(3, s, X),
            "Clone": c(3),
            "Earthquake": c(3, S),
            "Barbarian Barrel": c(2, s),
            "Heal Spirit": c(1),
            "Giant Snowball": c(2, s, X),
            "Royal Delivery": c(3, s, X),
            "Void": c(3, S),
            "Goblin Curse": c(2, s),
        ]
    }()
}
