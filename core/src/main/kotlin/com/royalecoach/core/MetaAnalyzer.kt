package com.royalecoach.core

import kotlin.math.abs

/** Estadísticas de un mazo visto en partidas reales. */
data class DeckStat(
    val cards: List<String>,
    val uses: Int,
    val wins: Int,
) {
    val winRate: Double get() = if (uses == 0) 0.0 else wins.toDouble() / uses
    /** % de victoria "suavizado": un mazo con 2/2 no le gana a uno con 18/25. */
    val score: Double get() = (wins + 2.0) / (uses + 4.0)
    val averageElixir: Double get() = cards.mapNotNull { CardKnowledge.cost(it) }.let { if (it.isEmpty()) 0.0 else it.average() }
    val archetype: Archetype get() = DeckAnalyzer.archetype(cards.toSet(), averageElixir)
}

data class CardStat(val name: String, val uses: Int, val wins: Int) {
    val winRate: Double get() = if (uses == 0) 0.0 else wins.toDouble() / uses
}

data class MetaReport(
    val battlesAnalyzed: Int,
    val minTrophies: Int?,
    val maxTrophies: Int?,
    val decks: List<DeckStat>,
    val popularCards: List<CardStat>,
)

/** Un mazo recomendado para el jugador, con lo que le falta y el nivel de sus cartas. */
data class DeckRecommendation(
    val name: String,
    val cards: List<String>,
    val stat: DeckStat?,
    val missing: List<String>,
    /** Nivel medio de tus cartas de este mazo (escala de nivel de rey). */
    val yourAverageLevel: Double?,
) {
    val buildable: Boolean get() = missing.isEmpty()
}

/**
 * Calcula el "meta" de tu rango de trofeos a partir de partidas reales:
 * las tuyas y las de los rivales que enfrentaste (todas de la API oficial).
 */
object MetaAnalyzer {

    /**
     * @param battles partidas de varios jugadores (pueden repetirse: se eliminan duplicados).
     * @param aroundTrophies si se da, solo cuenta partidas a ±[trophyWindow] trofeos.
     */
    fun analyze(
        battles: List<Battle>,
        aroundTrophies: Int? = null,
        trophyWindow: Int = 700,
        minUses: Int = 2,
    ): MetaReport {
        val seen = HashSet<String>()
        val decks = HashMap<List<String>, IntArray>() // [usos, victorias]
        val cards = HashMap<String, IntArray>()
        var count = 0
        var minT: Int? = null
        var maxT: Int? = null

        for (b in battles) {
            if (!b.isOneVsOne) continue
            val a = b.team.first()
            val o = b.opponent.first()
            // La misma partida aparece en el historial de ambos jugadores.
            val key = b.battleTime + "|" + listOf(a.tag.orEmpty(), o.tag.orEmpty()).sorted().joinToString("|")
            if (!seen.add(key)) continue
            if (a.cards.size != 8 || o.cards.size != 8) continue

            val trophies = listOfNotNull(a.startingTrophies, o.startingTrophies)
            if (aroundTrophies != null && trophies.isNotEmpty() &&
                trophies.none { abs(it - aroundTrophies) <= trophyWindow }) continue
            trophies.forEach { t ->
                minT = minOf(minT ?: t, t)
                maxT = maxOf(maxT ?: t, t)
            }

            count++
            val result = b.result
            if (result == BattleResult.DRAW) continue
            for ((side, won) in listOf(a to (result == BattleResult.WIN), o to (result == BattleResult.LOSS))) {
                val names = side.cards.map { it.name }.sorted()
                decks.getOrPut(names) { IntArray(2) }.also { it[0]++; if (won) it[1]++ }
                for (n in names) cards.getOrPut(n) { IntArray(2) }.also { it[0]++; if (won) it[1]++ }
            }
        }

        val deckStats = decks.map { (k, v) -> DeckStat(k, v[0], v[1]) }
            .filter { it.uses >= minUses }
            .sortedWith(compareByDescending<DeckStat> { it.score }.thenByDescending { it.uses })
        val cardStats = cards.map { (k, v) -> CardStat(k, v[0], v[1]) }
            .sortedByDescending { it.uses }

        return MetaReport(count, minT, maxT, deckStats, cardStats)
    }

    /**
     * Ordena mazos según lo que te conviene: primero los que puedes armar,
     * luego los que mejor ganan y con tus cartas de más nivel.
     */
    fun recommend(
        candidates: List<Pair<String, List<String>>>,
        stats: Map<List<String>, DeckStat>,
        ownedCards: List<Card>,
    ): List<DeckRecommendation> {
        val owned = ownedCards.associateBy { it.name }
        val topMax = ownedCards.mapNotNull { it.maxLevel }.maxOrNull() ?: 16
        return candidates.map { (name, cards) ->
            val missing = cards.filter { it !in owned }
            val levels = cards.mapNotNull { owned[it]?.normalizedLevel(topMax) }
            DeckRecommendation(
                name = name,
                cards = cards,
                stat = stats[cards.sorted()],
                missing = missing,
                yourAverageLevel = if (levels.isEmpty()) null else levels.average(),
            )
        }.sortedWith(
            compareBy<DeckRecommendation> { it.missing.size }
                .thenByDescending { it.stat?.score ?: 0.0 }
                .thenByDescending { it.yourAverageLevel ?: 0.0 }
        )
    }

    /** Link para copiar el mazo directo en Clash Royale (necesita los IDs de las cartas). */
    fun copyDeckLink(cards: List<String>, catalog: List<Card>): String? {
        val ids = cards.map { name -> catalog.firstOrNull { it.name == name }?.id ?: return null }
        return "https://link.clashroyale.com/en/?clashroyale://copyDeck?deck=" + ids.joinToString(";")
    }
}

/**
 * Mazos clásicos conocidos por la comunidad, como referencia cuando todavía hay pocos datos.
 * Las variantes exactas cambian con cada actualización de balance; el análisis con datos
 * reales de tu rango (MetaAnalyzer) es más confiable.
 */
object ClassicDecks {
    val all: List<Pair<String, List<String>>> = listOf(
        "Montapuercos ciclo 2.6" to listOf("Hog Rider", "Musketeer", "Ice Golem", "Ice Spirit", "Skeletons", "Cannon", "Fireball", "The Log"),
        "Log Bait (Barril de duendes)" to listOf("Goblin Barrel", "Princess", "Goblin Gang", "Knight", "Inferno Tower", "Rocket", "Ice Spirit", "The Log"),
        "X-Bow 3.0" to listOf("X-Bow", "Tesla", "Archers", "Knight", "Skeletons", "Ice Spirit", "Fireball", "The Log"),
        "Gólem + Bruja nocturna" to listOf("Golem", "Night Witch", "Baby Dragon", "Lumberjack", "Mega Minion", "Tornado", "Lightning", "Barbarian Barrel"),
        "Sabueso + Globo" to listOf("Lava Hound", "Balloon", "Mega Minion", "Minions", "Guards", "Inferno Dragon", "Fireball", "Zap"),
        "P.E.K.K.A presión en puente" to listOf("P.E.K.K.A", "Battle Ram", "Bandit", "Royal Ghost", "Electro Wizard", "Magic Archer", "Poison", "Zap"),
        "Minero + Veneno control" to listOf("Miner", "Poison", "Bats", "Knight", "Inferno Tower", "Electro Wizard", "Ice Spirit", "The Log"),
        "Gigante noble + Pescador" to listOf("Royal Giant", "Fisherman", "Hunter", "Electro Spirit", "Mother Witch", "Skeletons", "Fireball", "The Log"),
        "Megacaballero + Minero" to listOf("Mega Knight", "Miner", "Bats", "Inferno Dragon", "Electro Wizard", "Goblin Gang", "Zap", "Fireball"),
        "Gigante + Príncipes" to listOf("Giant", "Prince", "Dark Prince", "Musketeer", "Mega Minion", "Minions", "Arrows", "Zap"),
    )
}
