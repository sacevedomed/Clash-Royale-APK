package com.royalecoach.core

/** Rol de una carta dentro de un mazo. Se usa para evaluar mazos y dar consejos. */
enum class CardRole(val label: String) {
    WIN_CONDITION("Condición de victoria"),
    TANK("Tanque"),
    BUILDING("Estructura"),
    SMALL_SPELL("Hechizo pequeño"),
    BIG_SPELL("Hechizo grande"),
    ANTI_AIR("Defensa aérea"),
    FLYING("Aérea"),
    SPLASH("Daño en área"),
    SWARM("Enjambre"),
    TANK_KILLER("Mata-tanques"),
    CHAMPION("Campeón"),
}

data class CardInfo(val cost: Int?, val roles: Set<CardRole>)

/**
 * Tabla interna de cartas (nombres en inglés, como los devuelve la API).
 * El coste es solo un respaldo: siempre se prefiere el `elixirCost` de la API.
 * Las cartas que no estén aquí se analizan sin rol y se reportan como "desconocidas".
 */
object CardKnowledge {
    fun info(name: String): CardInfo? = table[name]
    fun roles(name: String): Set<CardRole> = table[name]?.roles ?: emptySet()
    fun cost(name: String): Int? = table[name]?.cost
    val knownNames: List<String> get() = table.keys.sorted()

    private val W = CardRole.WIN_CONDITION
    private val T = CardRole.TANK
    private val B = CardRole.BUILDING
    private val s = CardRole.SMALL_SPELL
    private val S = CardRole.BIG_SPELL
    private val A = CardRole.ANTI_AIR
    private val F = CardRole.FLYING
    private val X = CardRole.SPLASH
    private val M = CardRole.SWARM
    private val K = CardRole.TANK_KILLER
    private val C = CardRole.CHAMPION

    private fun c(cost: Int?, vararg roles: CardRole) = CardInfo(cost, roles.toSet())

    private val table: Map<String, CardInfo> = mapOf(
        // Tropas
        "Knight" to c(3),
        "Archers" to c(3, A),
        "Goblins" to c(2, M),
        "Giant" to c(5, W, T),
        "P.E.K.K.A" to c(7, T, K),
        "Minions" to c(3, A, F, M),
        "Balloon" to c(5, W, F),
        "Witch" to c(5, A, X, M),
        "Barbarians" to c(5, M, K),
        "Golem" to c(8, W, T),
        "Skeletons" to c(1, M),
        "Valkyrie" to c(4, X),
        "Skeleton Army" to c(3, M, K),
        "Bomber" to c(2, X),
        "Musketeer" to c(4, A),
        "Baby Dragon" to c(4, A, F, X),
        "Prince" to c(5, K),
        "Wizard" to c(5, A, X),
        "Mini P.E.K.K.A" to c(4, K),
        "Spear Goblins" to c(2, A, M),
        "Giant Skeleton" to c(6, T, X),
        "Hog Rider" to c(4, W),
        "Minion Horde" to c(5, A, F, M, K),
        "Ice Wizard" to c(3, A, X),
        "Royal Giant" to c(6, W, T),
        "Guards" to c(3, M),
        "Princess" to c(3, A, X),
        "Dark Prince" to c(4, X),
        "Three Musketeers" to c(9, W, A),
        "Lava Hound" to c(7, W, T, F, A),
        "Ice Spirit" to c(1, A),
        "Fire Spirit" to c(1, A, X),
        "Miner" to c(3, W),
        "Sparky" to c(6, X, K),
        "Bowler" to c(5, X),
        "Lumberjack" to c(4, K),
        "Battle Ram" to c(4, W),
        "Inferno Dragon" to c(4, A, F, K),
        "Ice Golem" to c(2, T),
        "Mega Minion" to c(3, A, F),
        "Dart Goblin" to c(3, A),
        "Goblin Gang" to c(3, A, M),
        "Electro Wizard" to c(4, A, X),
        "Elite Barbarians" to c(6, K),
        "Hunter" to c(4, A, K),
        "Executioner" to c(5, A, X),
        "Bandit" to c(3),
        "Royal Recruits" to c(7, M),
        "Night Witch" to c(4, A, M),
        "Bats" to c(2, A, F, M),
        "Royal Ghost" to c(3, X),
        "Ram Rider" to c(5, W),
        "Zappies" to c(4, A),
        "Rascals" to c(5, A, M),
        "Cannon Cart" to c(5, K),
        "Mega Knight" to c(7, T, X),
        "Skeleton Barrel" to c(3, W, F, M),
        "Flying Machine" to c(4, A, F),
        "Wall Breakers" to c(2, W, M),
        "Royal Hogs" to c(5, W, M),
        "Goblin Giant" to c(6, W, T, A),
        "Fisherman" to c(3),
        "Magic Archer" to c(4, A, X),
        "Electro Dragon" to c(5, A, F, X),
        "Firecracker" to c(3, A, X),
        "Elixir Golem" to c(3, W, T),
        "Battle Healer" to c(4),
        "Skeleton Dragons" to c(4, A, F, X),
        "Mother Witch" to c(4, A),
        "Electro Spirit" to c(1, A),
        "Electro Giant" to c(7, W, T),
        "Phoenix" to c(4, A, F, X),
        "Goblin Demolisher" to c(4, X),
        "Goblin Machine" to c(5, T),
        "Suspicious Bush" to c(2, W),
        "Rune Giant" to c(4, T),
        "Berserker" to c(2),
        // Campeones
        "Skeleton King" to c(4, C, X),
        "Archer Queen" to c(5, C, A, K),
        "Golden Knight" to c(4, C),
        "Mighty Miner" to c(4, C, K),
        "Monk" to c(5, C),
        "Little Prince" to c(3, C, A),
        "Goblinstein" to c(5, C, W, T),
        "Boss Bandit" to c(6, C, W),
        // Estructuras
        "Cannon" to c(3, B),
        "Goblin Hut" to c(5, B, M),
        "Mortar" to c(4, B, W, X),
        "Inferno Tower" to c(5, B, A, K),
        "Bomb Tower" to c(4, B, X),
        "Barbarian Hut" to c(6, B, M),
        "Tesla" to c(4, B, A),
        "Elixir Collector" to c(6, B),
        "X-Bow" to c(6, B, W, A),
        "Tombstone" to c(3, B, M),
        "Furnace" to c(4, B, X),
        "Goblin Cage" to c(4, B, K),
        "Goblin Drill" to c(4, B, W, M),
        // Hechizos
        "Fireball" to c(4, S, X),
        "Arrows" to c(3, s, X),
        "Rage" to c(2),
        "Rocket" to c(6, S, W),
        "Goblin Barrel" to c(3, W, M),
        "Freeze" to c(4),
        "Mirror" to c(null),
        "Lightning" to c(6, S),
        "Zap" to c(2, s, X),
        "Poison" to c(4, S, X),
        "Graveyard" to c(5, W, M),
        "The Log" to c(2, s, X),
        "Tornado" to c(3, s, X),
        "Clone" to c(3),
        "Earthquake" to c(3, S),
        "Barbarian Barrel" to c(2, s),
        "Heal Spirit" to c(1),
        "Giant Snowball" to c(2, s, X),
        "Royal Delivery" to c(3, s, X),
        "Void" to c(3, S),
        "Goblin Curse" to c(2, s),
    )
}
