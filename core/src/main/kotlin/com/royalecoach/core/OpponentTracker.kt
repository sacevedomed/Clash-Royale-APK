package com.royalecoach.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Velocidad de regeneración de elixir según el momento de la partida (segundos desde el inicio).
 * Por defecto: 0:00-2:00 normal, 2:00-4:00 doble (incluye el primer minuto de tiempo extra),
 * después triple. Si Supercell cambia los tiempos, solo hay que ajustar esta tabla.
 */
data class ElixirSchedule(
    val secondsPerElixir: Double = 2.8,
    val segments: List<Segment> = listOf(Segment(0.0, 1.0), Segment(120.0, 2.0), Segment(240.0, 3.0)),
) {
    data class Segment(val start: Double, val multiplier: Double)

    fun multiplier(t: Double): Double = segments.lastOrNull { it.start <= t }?.multiplier ?: 1.0

    /** Elixir generado entre dos momentos, respetando los cambios de velocidad. */
    fun regenerated(from: Double, to: Double): Double {
        if (to <= from) return 0.0
        var total = 0.0
        segments.forEachIndexed { i, seg ->
            val end = segments.getOrNull(i + 1)?.start ?: Double.POSITIVE_INFINITY
            val lo = max(from, seg.start)
            val hi = min(to, end)
            if (hi > lo) total += (hi - lo) * seg.multiplier / secondsPerElixir
        }
        return total
    }

    companion object {
        val STANDARD = ElixirSchedule()
    }
}

data class CardPlay(val card: String, val cost: Int, val time: Double)

/**
 * Sigue las cartas que juega el rival.
 *
 * Cómo funciona el ciclo en Clash Royale: el mazo tiene 8 cartas, 4 en la mano, 1 "siguiente"
 * y 3 en cola. La carta jugada va al final de la cola, así que **las últimas 4 cartas jugadas
 * nunca están en la mano**, y cualquier carta vista que no esté entre esas 4 sí está en la mano.
 */
class OpponentTracker(val schedule: ElixirSchedule = ElixirSchedule.STANDARD) {
    private val _plays = mutableListOf<CardPlay>()
    private val _knownDeck = mutableListOf<String>()

    val plays: List<CardPlay> get() = _plays
    /** Cartas del rival vistas, en orden de aparición (máximo 8). */
    val knownDeck: List<String> get() = _knownDeck

    var elixir: Double = 5.0
        private set
    var clock: Double = 0.0
        private set

    val deckComplete: Boolean get() = _knownDeck.size >= 8

    /** Avanza el reloj y regenera elixir. */
    fun advance(t: Double) {
        if (t <= clock) return
        elixir = min(10.0, elixir + schedule.regenerated(clock, t))
        clock = t
    }

    /** Registra una carta jugada por el rival en el segundo [t] de la partida. */
    fun record(card: String, cost: Int? = null, t: Double = clock) {
        advance(t)
        val time = max(t, clock)
        // Evita duplicados por detectar dos veces la misma jugada (< 1.5 s).
        val last = _plays.lastOrNull()
        if (last != null && last.card == card && time - last.time < 1.5) return
        val c = cost ?: CardKnowledge.cost(card) ?: 0
        _plays += CardPlay(card, c, time)
        if (card !in _knownDeck && _knownDeck.size < 8) _knownDeck += card
        elixir = max(0.0, elixir - c)
    }

    /** Quita la última carta marcada (por si te equivocaste) y recalcula todo. */
    fun undoLast() {
        if (_plays.isEmpty()) return
        val now = clock
        val remaining = _plays.dropLast(1)
        _plays.clear()
        _knownDeck.clear()
        elixir = 5.0
        clock = 0.0
        remaining.forEach { record(it.card, it.cost, it.time) }
        advance(now)
    }

    /** Últimas cartas jugadas distintas (hasta 4), de la más reciente a la más vieja. */
    val inCycle: List<String>
        get() {
            val seen = mutableListOf<String>()
            for (play in _plays.asReversed()) {
                if (play.card !in seen) seen += play.card
                if (seen.size == 4) break
            }
            return seen
        }

    /** Cartas que sabemos que el rival tiene en la mano ahora mismo. */
    val knownHand: List<String>
        get() {
            val cycle = inCycle.toSet()
            return _knownDeck.filter { it !in cycle }
        }

    /** Huecos de la mano que todavía no conocemos. */
    val unknownHandSlots: Int get() = max(0, 4 - knownHand.size)

    /** Carta que entra a su mano con la próxima jugada (solo si ya hubo 4 jugadas). */
    val nextCard: String? get() = inCycle.takeIf { it.size == 4 }?.last()

    /** Cuántas jugadas faltan para que [card] vuelva a su mano (0 = ya la tiene). */
    fun playsUntilAvailable(card: String): Int? {
        if (card !in _knownDeck) return null
        val idx = inCycle.indexOf(card)
        return if (idx < 0) 0 else 4 - idx
    }

    val phaseLabel: String
        get() {
            val m = schedule.multiplier(clock)
            return when {
                m >= 3 -> "Triple elixir"
                m >= 2 -> "Doble elixir"
                else -> "Elixir normal"
            }
        }

    /** Consejos para el momento actual, según el mazo del jugador. */
    fun advice(myDeck: List<String>): List<String> {
        val tips = mutableListOf<String>()
        val mine = myDeck.map { it to CardKnowledge.roles(it) }
        val e = elixir.roundToInt()

        if (_plays.isNotEmpty()) {
            if (elixir <= 3) tips += "Rival con ~$e de elixir: buen momento para atacar."
            else if (elixir >= 9) tips += "Rival con ~$e de elixir: va a jugar algo fuerte, prepara defensa."
        }

        // Su hechizo pequeño en ciclo → ventana para tus enjambres
        val swarms = mine.filter { CardRole.SWARM in it.second }.map { it.first }
        for (spell in _knownDeck.filter { CardRole.SMALL_SPELL in CardKnowledge.roles(it) }) {
            val n = playsUntilAvailable(spell) ?: continue
            if (n > 0 && swarms.isNotEmpty()) {
                tips += "Su $spell vuelve en $n jugada(s): ventana para ${swarms.take(2).joinToString(" / ")}."
            }
        }
        for (spell in _knownDeck.filter { CardRole.BIG_SPELL in CardKnowledge.roles(it) }) {
            val n = playsUntilAvailable(spell) ?: continue
            if (n > 0) tips += "Su $spell vuelve en $n jugada(s): tus tropas de apoyo están más seguras."
        }

        // Su condición de victoria
        for (win in _knownDeck.filter { CardRole.WIN_CONDITION in CardKnowledge.roles(it) }) {
            val n = playsUntilAvailable(win) ?: continue
            if (n > 0) {
                tips += "Su $win vuelve en $n jugada(s)."
            } else {
                defenseFor(win, mine)?.let { tips += "Tiene $win en mano: guarda $it." }
            }
        }

        if (schedule.multiplier(clock) == 1.0 && clock >= 110 && clock < 120) {
            tips += "Doble elixir en ${(120 - clock).toInt()} s."
        }
        return tips
    }

    /** Elixir medio de las cartas del rival vistas hasta ahora (null si aún no hay). */
    val knownAverageElixir: Double?
        get() {
            val costs = _knownDeck.mapNotNull { name -> _plays.lastOrNull { it.card == name }?.cost?.takeIf { it > 0 } }
            return if (costs.isEmpty()) null else costs.average()
        }

    /**
     * Consejo corto para responder a la carta que el rival acaba de jugar
     * (se muestra en el río, en medio del campo).
     */
    fun responseTo(card: String, myDeck: List<String>): String {
        val mine = myDeck.map { it to CardKnowledge.roles(it) }
        val defense = defenseFor(card, mine)
        val cost = _plays.lastOrNull { it.card == card }?.cost ?: CardKnowledge.cost(card)
        val parts = mutableListOf<String>()
        if (defense != null) {
            val myCost = CardKnowledge.cost(defense)
            parts += if (myCost != null && cost != null && myCost < cost)
                "Defiende con $defense ($myCost) y ganas ${cost - myCost} de elixir."
            else "Defiende con $defense."
        }
        parts += BattleLogAnalyzer.counterAdvice(card)
        return parts.joinToString(" ")
    }

    private fun defenseFor(threat: String, mine: List<Pair<String, Set<CardRole>>>): String? {
        val roles = CardKnowledge.roles(threat)
        val wanted = when {
            CardRole.FLYING in roles -> listOf(CardRole.ANTI_AIR)
            CardRole.SWARM in roles -> listOf(CardRole.SMALL_SPELL, CardRole.SPLASH)
            CardRole.TANK in roles -> listOf(CardRole.TANK_KILLER, CardRole.BUILDING)
            else -> listOf(CardRole.BUILDING, CardRole.TANK_KILLER, CardRole.SWARM)
        }
        for (role in wanted) {
            mine.firstOrNull { role in it.second && CardRole.WIN_CONDITION !in it.second }?.let { return it.first }
        }
        return null
    }
}

/** Lectura del reloj de Clash Royale ("m:ss") → segundos. */
object MatchClock {
    private val pattern = Regex("""(\d):([0-5]\d)""")

    /** Busca un reloj "m:ss" dentro de un texto y devuelve los segundos restantes. */
    fun remainingSeconds(text: String): Int? {
        val m = pattern.find(text.replace(" ", "")) ?: return null
        val minutes = m.groupValues[1].toInt()
        val seconds = m.groupValues[2].toInt()
        if (minutes > 5) return null
        return minutes * 60 + seconds
    }

    /**
     * Segundos transcurridos. En tiempo regular el reloj baja desde 3:00;
     * en tiempo extra vuelve a empezar, por eso hay que indicar si ya estamos en él.
     */
    fun elapsed(remaining: Int, overtime: Boolean, regular: Int = 180, overtimeLength: Int = 120): Double =
        if (overtime) (regular + (overtimeLength - remaining)).toDouble()
        else (regular - remaining).toDouble()
}
