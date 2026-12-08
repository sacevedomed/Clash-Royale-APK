package com.royalecoach.core

import java.util.Locale

enum class Severity { INFO, WARNING, CRITICAL }

data class Insight(val severity: Severity, val title: String, val detail: String)

enum class Archetype(val label: String) {
    BEATDOWN("Beatdown (tanque pesado)"),
    BAIT("Bait (cebo de hechizos)"),
    SIEGE("Asedio (X-Bow / Mortero)"),
    CONTROL("Control"),
    CYCLE("Ciclo rápido"),
    BRIDGE_SPAM("Presión en el puente"),
    MIDRANGE("Mixto (midrange)");

    /** Plan general para jugar CON este tipo de mazo. */
    val gamePlan: List<String>
        get() = when (this) {
            BEATDOWN -> listOf(
                "No defiendas con todo al inicio: deja que te bajen algo de torre y ahorra elixir.",
                "Juega tu tanque detrás del rey cuando tengas 9-10 de elixir, así llega acompañado.",
                "En doble elixir es tu momento: tanque + apoyo en cada push.",
                "Si el rival tiene Torre infernal o Dragón infernal, guarda tu hechizo pequeño para reiniciarla.",
            )
            BAIT -> listOf(
                "Usa una amenaza para que gaste su hechizo y castiga con la otra (ej. Barril de duendes después de su Tronco).",
                "Lleva la cuenta de su hechizo pequeño: si ya lo usó, tienes 4 cartas de ventana.",
                "Defiende barato y contraataca con lo que sobrevive.",
            )
            SIEGE -> listOf(
                "Coloca tu X-Bow/Mortero cuando el rival esté bajo de elixir o justo después de que juegue su tanque al otro lado.",
                "Protege la estructura con tropas baratas y tu hechizo.",
                "Contra beatdown, presiona el lado opuesto para que no pueda armar un push grande.",
            )
            CONTROL -> listOf(
                "Defiende de forma eficiente y gana ventaja de elixir.",
                "Usa tu condición de victoria para daño constante; el hechizo también cuenta como daño a torre.",
                "Guarda tu hechizo grande para la carta clave del rival.",
            )
            CYCLE -> listOf(
                "Cicla rápido para volver a tener tu condición de victoria antes que su contra.",
                "Acepta intercambios pequeños de daño: tu ventaja es la velocidad.",
                "Juega tu condición de victoria justo después de que el rival gaste su contra.",
            )
            BRIDGE_SPAM -> listOf(
                "Castiga en el puente cuando el rival juegue algo caro atrás.",
                "Ataca por ambos lados para dividir su defensa.",
                "No juegues tus cartas de puente si el rival tiene su contra en mano.",
            )
            MIDRANGE -> listOf(
                "Defiende con ventaja de elixir y contraataca con las tropas que sobreviven.",
                "Identifica temprano el tipo de mazo del rival y adapta tu ritmo.",
                "En doble elixir, presiona en ambos carriles.",
            )
        }

    /** Cómo jugar CONTRA este tipo de mazo. */
    val counterTips: List<String>
        get() = when (this) {
            BEATDOWN -> listOf(
                "Cuando juegue su tanque atrás, ataca el otro carril: lo obligas a gastar elixir en dos lados.",
                "Guarda tu mata-tanques para el tanque y tu hechizo para el apoyo que viene detrás.",
            )
            BAIT -> listOf(
                "No gastes tu hechizo pequeño en cosas que puedes defender con tropas.",
                "Si tiene Barril, guarda el Tronco/Zap para él.",
            )
            SIEGE -> listOf(
                "Rompe su X-Bow/Mortero con un tanque o presiona el otro carril cuando lo ponga.",
                "No dejes que lo fije en tu torre: defiende antes de que llegue a disparar.",
            )
            CONTROL -> listOf(
                "Juega pushes grandes en doble elixir; el control sufre contra mucho elixir junto.",
                "No dejes tropas valiosas juntas: suelen tener Veneno o Rayo.",
            )
            CYCLE -> listOf(
                "Sé paciente: castiga cuando juegue su condición de victoria y contraataca.",
                "Una estructura bien puesta le quita mucho daño.",
            )
            BRIDGE_SPAM -> listOf(
                "No juegues cartas caras atrás si tiene elixir para castigar el puente.",
                "Ten cartas baratas de defensa para pararlo sin perder elixir.",
            )
            MIDRANGE -> listOf(
                "Defiende con ventaja de elixir y contraataca.",
                "Identifica su carta clave y guarda tu contra para ella.",
            )
        }
}

data class DeckAnalysis(
    val cards: List<Card>,
    val averageElixir: Double,
    /** Coste de las 4 cartas más baratas: cuánto cuesta volver a tu carta clave. */
    val cycleCost: Int,
    val archetype: Archetype,
    val score: Int,
    val strengths: List<String>,
    val insights: List<Insight>,
    val upgradePriorities: List<String>,
    val unknownCards: List<String>,
)

/** Número con un decimal ("3.6"). */
fun fmt(v: Double): String = String.format(Locale.US, "%.1f", v)

object DeckAnalyzer {
    private val beatdownTanks = setOf(
        "Golem", "Lava Hound", "Electro Giant", "Giant", "Goblin Giant",
        "Elixir Golem", "Goblinstein", "Royal Giant", "Rune Giant",
    )
    private val bridgeCards = setOf(
        "Battle Ram", "Ram Rider", "Bandit", "Royal Ghost", "Dark Prince",
        "P.E.K.K.A", "Prince", "Elite Barbarians", "Royal Hogs", "Magic Archer",
    )
    private val baitPartners = setOf(
        "Princess", "Goblin Gang", "Dart Goblin", "Rascals", "Skeleton Barrel",
        "Goblin Hut", "Minion Horde", "Skeleton Army", "Bats",
    )
    private val cheapWinConditions = setOf(
        "Hog Rider", "Miner", "Wall Breakers", "Royal Hogs", "Goblin Drill", "Battle Ram", "Suspicious Bush",
    )

    fun archetype(names: Set<String>, averageElixir: Double): Archetype = when {
        "X-Bow" in names || "Mortar" in names -> Archetype.SIEGE
        names.any { it in beatdownTanks } && averageElixir >= 3.6 -> Archetype.BEATDOWN
        ("Goblin Barrel" in names || "Goblin Drill" in names) && names.count { it in baitPartners } >= 2 -> Archetype.BAIT
        "Graveyard" in names || ("Miner" in names && "Poison" in names) -> Archetype.CONTROL
        averageElixir <= 3.1 && names.any { it in cheapWinConditions } -> Archetype.CYCLE
        names.count { it in bridgeCards } >= 2 -> Archetype.BRIDGE_SPAM
        names.any { it in beatdownTanks } -> Archetype.BEATDOWN
        else -> Archetype.MIDRANGE
    }

    fun averageElixir(deck: List<Card>): Double {
        val costs = deck.mapNotNull { it.cost }
        return if (costs.isEmpty()) 0.0 else costs.sum().toDouble() / costs.size
    }

    fun analyze(deck: List<Card>): DeckAnalysis {
        val names = deck.map { it.name }.toSet()
        val avg = averageElixir(deck)
        val cycle = deck.mapNotNull { it.cost }.sorted().take(4).sum()
        val arche = archetype(names, avg)

        fun with(role: CardRole) = deck.filter { role in it.roles }.map { it.name }

        val insights = mutableListOf<Insight>()
        val strengths = mutableListOf<String>()

        // Condición de victoria
        val winCons = with(CardRole.WIN_CONDITION)
        if (winCons.isEmpty()) {
            insights += Insight(Severity.CRITICAL, "Sin condición de victoria",
                "Tu mazo no tiene una carta que ataque torres de forma confiable (Montapuercos, Globo, Gigante, Minero...).")
        } else {
            strengths += "Condición de victoria: ${winCons.joinToString(", ")}"
        }

        // Defensa aérea (los hechizos no cuentan)
        val air = with(CardRole.ANTI_AIR).size
        if (air < 2) {
            insights += Insight(if (air == 0) Severity.CRITICAL else Severity.WARNING, "Poca defensa aérea",
                "Solo $air carta(s) atacan aire. Vas a sufrir contra Globo, Sabueso de lava y Dragón infernal. Lo ideal es tener 2 o 3.")
        } else {
            strengths += "Defensa aérea: $air cartas"
        }

        // Hechizos
        val small = with(CardRole.SMALL_SPELL)
        val big = with(CardRole.BIG_SPELL)
        if (small.isEmpty()) {
            insights += Insight(Severity.WARNING, "Sin hechizo pequeño",
                "Sin Tronco, Zap, Flechas o similar, los enjambres (Ejército de esqueletos, Barril de duendes) te costarán mucho.")
        }
        if (big.isEmpty()) {
            insights += Insight(Severity.WARNING, "Sin hechizo grande",
                "Una Bola de fuego, Veneno o Rayo te ayuda contra Mosquetera o Mago y a rematar torres.")
        }
        if (small.isNotEmpty() || big.isNotEmpty()) {
            strengths += "Hechizos: ${(small + big).joinToString(", ")}"
        }

        // Daño en área
        if (with(CardRole.SPLASH).isEmpty()) {
            insights += Insight(Severity.WARNING, "Sin daño en área",
                "Te faltan cartas como Valquiria, Mago o Bebé dragón para limpiar enjambres.")
        }

        // Defensa contra tanques
        if (with(CardRole.TANK_KILLER).isEmpty() && with(CardRole.BUILDING).isEmpty()) {
            insights += Insight(Severity.WARNING, "Débil contra tanques",
                "No tienes mata-tanques (P.E.K.K.A, Mini P.E.K.K.A, Torre infernal) ni estructura. Gólem y Gigante eléctrico serán difíciles.")
        }

        // Elixir
        if (avg > 4.3) {
            insights += Insight(Severity.WARNING, "Mazo muy pesado (${fmt(avg)})",
                "Con más de 4.3 de media es fácil que te castiguen en el puente. Cambia una carta cara por una de 1-2 de elixir.")
        } else if (avg > 0 && avg < 2.7) {
            insights += Insight(Severity.INFO, "Mazo muy ligero (${fmt(avg)})",
                "Ciclas muy rápido, pero podrías no tener fuerza para defender pushes grandes.")
        }

        // Niveles
        val topMax = deck.mapNotNull { it.maxLevel }.maxOrNull() ?: 16
        val levels = deck.mapNotNull { card -> card.normalizedLevel(topMax)?.let { card.name to it } }
        var upgrades = emptyList<String>()
        if (levels.isNotEmpty()) {
            val avgLevel = levels.map { it.second }.average()
            val behind = levels
                .filter { it.second < avgLevel - 0.5 }
                // Primero la condición de victoria, luego el nivel más bajo.
                .sortedWith(compareBy<Pair<String, Int>>({ it.first !in winCons }, { it.second }))
            upgrades = behind.map { "${it.first} (nivel ${it.second}, media ${fmt(avgLevel)})" }
            if (behind.isNotEmpty()) {
                insights += Insight(Severity.INFO, "Cartas bajas de nivel",
                    "Prioriza mejorar: ${behind.take(3).joinToString(", ") { it.first }}.")
            }
        }

        val unknown = deck.filter { CardKnowledge.info(it.name) == null }.map { it.name }

        var score = 100
        insights.forEach {
            score -= when (it.severity) {
                Severity.CRITICAL -> 25
                Severity.WARNING -> 10
                Severity.INFO -> 2
            }
        }

        return DeckAnalysis(
            cards = deck,
            averageElixir = avg,
            cycleCost = cycle,
            archetype = arche,
            score = score.coerceIn(0, 100),
            strengths = strengths,
            insights = insights.sortedByDescending { it.severity.ordinal },
            upgradePriorities = upgrades,
            unknownCards = unknown,
        )
    }
}
