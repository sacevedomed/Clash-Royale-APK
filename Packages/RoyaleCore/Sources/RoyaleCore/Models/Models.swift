import Foundation

// Modelos de la API oficial de Clash Royale (https://developer.clashroyale.com).
// Todos los campos que la API puede omitir son opcionales.

public struct IconUrls: Codable, Hashable, Sendable {
    public let medium: URL?
    public let evolutionMedium: URL?

    public init(medium: URL? = nil, evolutionMedium: URL? = nil) {
        self.medium = medium
        self.evolutionMedium = evolutionMedium
    }
}

/// Carta tal como la devuelve la API (en el mazo del jugador, en una batalla o en /cards).
public struct Card: Codable, Hashable, Sendable, Identifiable {
    public let name: String
    public let id: Int
    /// Nivel relativo a la rareza (la API no lo normaliza). Ver `normalizedLevel(topMaxLevel:)`.
    public let level: Int?
    public let maxLevel: Int?
    public let elixirCost: Int?
    public let rarity: String?
    public let evolutionLevel: Int?
    public let iconUrls: IconUrls?

    public init(name: String, id: Int, level: Int? = nil, maxLevel: Int? = nil,
                elixirCost: Int? = nil, rarity: String? = nil,
                evolutionLevel: Int? = nil, iconUrls: IconUrls? = nil) {
        self.name = name
        self.id = id
        self.level = level
        self.maxLevel = maxLevel
        self.elixirCost = elixirCost
        self.rarity = rarity
        self.evolutionLevel = evolutionLevel
        self.iconUrls = iconUrls
    }

    /// Coste de elixir: el de la API o, si falta, el de la tabla interna.
    public var cost: Int? { elixirCost ?? CardKnowledge.cost(name) }

    public var roles: Set<CardRole> { CardKnowledge.roles(name) }

    /// Convierte el nivel relativo a la escala de nivel de rey (la de las comunes).
    public func normalizedLevel(topMaxLevel: Int) -> Int? {
        guard let level, let maxLevel else { return nil }
        return level + (topMaxLevel - maxLevel)
    }
}

public struct Arena: Codable, Hashable, Sendable {
    public let id: Int?
    public let name: String?
}

public struct ClanRef: Codable, Hashable, Sendable {
    public let tag: String?
    public let name: String?
}

public struct Player: Codable, Sendable {
    public let tag: String
    public let name: String
    public let expLevel: Int?
    public let trophies: Int?
    public let bestTrophies: Int?
    public let wins: Int?
    public let losses: Int?
    public let battleCount: Int?
    public let arena: Arena?
    public let clan: ClanRef?
    public let currentDeck: [Card]?
    public let cards: [Card]?
}

public struct GameMode: Codable, Hashable, Sendable {
    public let id: Int?
    public let name: String?
}

public struct Participant: Codable, Hashable, Sendable {
    public let tag: String?
    public let name: String?
    public let crowns: Int?
    public let startingTrophies: Int?
    public let trophyChange: Int?
    public let cards: [Card]?
}

public enum BattleResult: String, Codable, Sendable {
    case win, loss, draw
}

public struct Battle: Codable, Hashable, Sendable, Identifiable {
    public let type: String?
    public let battleTime: String
    public let gameMode: GameMode?
    public let team: [Participant]
    public let opponent: [Participant]

    public var id: String { battleTime + (opponent.first?.tag ?? "") }

    /// Solo batallas 1 contra 1 sirven para analizar mazos.
    public var isOneVsOne: Bool { team.count == 1 && opponent.count == 1 }

    public var result: BattleResult {
        let mine = team.first?.crowns ?? 0
        let theirs = opponent.first?.crowns ?? 0
        if mine > theirs { return .win }
        if mine < theirs { return .loss }
        return .draw
    }

    /// battleTime viene como "20261206T183012.000Z".
    public var date: Date? {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: "UTC")
        f.dateFormat = "yyyyMMdd'T'HHmmss.SSS'Z'"
        return f.date(from: battleTime)
    }
}

struct CardList: Codable, Sendable {
    let items: [Card]
}
