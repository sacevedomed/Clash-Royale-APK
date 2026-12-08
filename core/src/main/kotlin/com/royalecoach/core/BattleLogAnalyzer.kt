package com.royalecoach.core

/** Carta del rival que aparece mucho en tus derrotas. */
data class ThreatCard(
    val name: String,
    val seenInLosses: Int,
    val seenTotal: Int,
    val advice: String,
) {
    val lossRate: Double get() = if (seenTotal == 0) 0.0 else seenInLosses.toDouble() / seenTotal
}

data class ArchetypeRecord(val archetype: Archetype, val wins: Int, val losses: Int) {
    val games: Int get() = wins + losses
}

data class BattleLogReport(
    val battles: List<Battle>,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val trophyDelta: Int,
    val threats: List<ThreatCard>,
    val archetypes: List<ArchetypeRecord>,
    val insights: List<Insight>,
) {
    val winRate: Double
        get() {
            val total = wins + losses + draws
            return if (total == 0) 0.0 else wins.toDouble() / total
        }
}

object BattleLogAnalyzer {

    /** Consejo según el tipo de carta que te está ganando. */
    fun counterAdvice(card: String): String {
        when (card) {
            "Balloon", "Lava Hound" ->
                return "Necesitas 2-3 defensas aéreas fuertes (Mosquetera, Torre infernal, Murciélagos) y no gastarlas antes de que aparezca."
            "Hog Rider", "Ram Rider", "Battle Ram", "Royal Hogs" ->
                return "Una estructura en el centro (Cañón, Tesla) o tropas que lo distraigan (Guardias, Esqueletos) lo frenan barato."
            "Goblin Barrel", "Skeleton Barrel" ->
                return "Guarda tu Tronco/Zap/Flechas para el barril; no lo gastes en otras cosas si el rival lo tiene."
            "Graveyard" ->
                return "Veneno o una tropa con daño en área (Valquiria, Bombardero) junto a la torre lo anulan."
            "Mega Knight" ->
                return "Defiéndelo con tropas de mucho daño a un objetivo (Mini P.E.K.K.A, Infernal) y no le pongas tropas juntas."
            "X-Bow", "Mortar" ->
                return "Presiona el carril contrario cuando lo coloque, o rómpelo con un tanque."
            "Miner" ->
                return "Ten tropas baratas cerca de la torre (Esqueletos, Espíritu de hielo) para defender rápido."
            "Golem", "Electro Giant", "Giant", "Goblin Giant", "Royal Giant" ->
                return "Usa mata-tanques (Mini P.E.K.K.A, Torre infernal, Cazador) y presiona el otro carril cuando juegue su tanque atrás."
        }
        val roles = CardKnowledge.roles(card)
        return when {
            CardRole.SWARM in roles -> "Ten un hechizo pequeño o una carta con daño en área lista para esta carta."
            CardRole.FLYING in roles -> "Refuerza tu defensa aérea."
            CardRole.TANK in roles -> "Necesitas un mata-tanques o una estructura para distraerla."
            CardRole.BIG_SPELL in roles -> "No juntes tus tropas de apoyo: el rival las castiga con este hechizo."
            CardRole.BUILDING in roles -> "Presiona el carril contrario o usa un tanque para romper la estructura."
            else -> "Observa cómo la usa el rival y guarda tu contra para ella."
        }
    }

    fun analyze(battles: List<Battle>): BattleLogReport {
        val duels = battles.filter { it.isOneVsOne }
        var wins = 0
        var losses = 0
        var draws = 0
        var trophies = 0
        val inLosses = mutableMapOf<String, Int>()
        val total = mutableMapOf<String, Int>()
        val archetypeWL = mutableMapOf<Archetype, Pair<Int, Int>>()

        for (battle in duels) {
            val result = battle.result
            when (result) {
                BattleResult.WIN -> wins++
                BattleResult.LOSS -> losses++
                BattleResult.DRAW -> draws++
            }
            trophies += battle.team.firstOrNull()?.trophyChange ?: 0

            val oppCards = battle.opponent.firstOrNull()?.cards.orEmpty()
            for (name in oppCards.map { it.name }.toSet()) {
                total[name] = (total[name] ?: 0) + 1
                if (result == BattleResult.LOSS) inLosses[name] = (inLosses[name] ?: 0) + 1
            }
            val arche = DeckAnalyzer.archetype(oppCards.map { it.name }.toSet(), DeckAnalyzer.averageElixir(oppCards))
            val (w, l) = archetypeWL[arche] ?: (0 to 0)
            archetypeWL[arche] = when (result) {
                BattleResult.WIN -> (w + 1) to l
                BattleResult.LOSS -> w to (l + 1)
                BattleResult.DRAW -> w to l
            }
        }

        val threats = total.mapNotNull { (name, seen) ->
            val lost = inLosses[name] ?: 0
            if (lost >= 2 && lost.toDouble() / seen >= 0.7) ThreatCard(name, lost, seen, counterAdvice(name)) else null
        }.sortedWith(compareByDescending<ThreatCard> { it.seenInLosses }.thenByDescending { it.lossRate })

        val records = archetypeWL.map { ArchetypeRecord(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.games }

        val insights = mutableListOf<Insight>()
        records.filter { it.games >= 3 }
            .maxByOrNull { it.losses.toDouble() / it.games }
            ?.takeIf { it.losses > it.wins }
            ?.let {
                insights += Insight(Severity.WARNING, "Te cuesta contra ${it.archetype.label}",
                    "Ganaste ${it.wins} de ${it.games} partidas contra este tipo de mazo.")
            }
        threats.firstOrNull()?.let {
            insights += Insight(Severity.WARNING, "Carta problema: ${it.name}",
                "Apareció en ${it.seenInLosses} de tus derrotas. ${it.advice}")
        }
        // El battlelog viene del más nuevo al más viejo.
        val recent = duels.take(5).map { it.result }
        if (recent.size == 5 && recent.count { it == BattleResult.LOSS } >= 4) {
            insights += Insight(Severity.INFO, "Mala racha",
                "Perdiste 4 de las últimas 5. Tomar una pausa suele ayudar más que seguir jugando con tilt.")
        }

        return BattleLogReport(
            battles = duels,
            wins = wins, losses = losses, draws = draws,
            trophyDelta = trophies,
            threats = threats.take(6),
            archetypes = records,
            insights = insights,
        )
    }
}
