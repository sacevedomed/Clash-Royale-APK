package com.royalecoach.live

import com.royalecoach.core.CardKnowledge
import com.royalecoach.core.MatchClock
import com.royalecoach.core.OpponentTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** Foto del estado de la partida en curso, para la burbuja y la pantalla "Durante". */
data class LiveSnapshot(
    val running: Boolean = false,
    val capturing: Boolean = false,
    val elixir: Double = 5.0,
    val clock: Double = 0.0,
    val phase: String = "Elixir normal",
    val knownHand: List<String> = emptyList(),
    val unknownSlots: Int = 4,
    val next: String? = null,
    val knownDeck: List<String> = emptyList(),
    val plays: Int = 0,
    val tips: List<String> = emptyList(),
    val timerText: String? = null,
    val framesAnalyzed: Int = 0,
    val calibrationSaved: Int = 0,
    /** Elixir medio de las cartas del rival vistas. */
    val opponentAverage: Double? = null,
    /** Última carta del rival y cómo responderle (se muestra en el río). */
    val lastPlayed: String? = null,
    val lastPlayedCost: Int? = null,
    val lastPlayedTip: String? = null,
    /** Cambia cada vez que se registra una carta, para mostrar el aviso del río. */
    val playSeq: Int = 0,
)

/**
 * Motor de la partida en vivo. Junta:
 *  - el reloj leído de la pantalla (si la lectura de pantalla está activa),
 *  - o el reloj propio desde que tocaste "Nueva partida" (modo manual),
 *  - y las cartas del rival (marcadas a mano en la burbuja o detectadas).
 */
object LiveEngine {
    private val _state = MutableStateFlow(LiveSnapshot())
    val state: StateFlow<LiveSnapshot> = _state.asStateFlow()

    @Volatile var myDeck: List<String> = emptyList()
    @Volatile var costs: Map<String, Int> = emptyMap()

    private var tracker = OpponentTracker()
    private var running = false
    private var capturing = false
    private var startedAtMs = System.currentTimeMillis()
    private var lastOcrElapsed: Double? = null
    private var lastOcrAtMs = 0L
    private var overtime = false
    private var lastRemaining: Int? = null
    private var timerText: String? = null
    private var frames = 0
    private var calibrationSaved = 0
    private var lastPlayed: String? = null
    private var lastPlayedTip: String? = null
    private var playSeq = 0

    @Synchronized
    fun start(withCapture: Boolean) {
        if (!running) resetMatch()
        running = true
        capturing = withCapture
        publish()
    }

    @Synchronized
    fun setCapturing(value: Boolean) {
        capturing = value
        publish()
    }

    @Synchronized
    fun stop() {
        running = false
        capturing = false
        publish()
    }

    @Synchronized
    fun newMatch() {
        resetMatch()
        publish()
    }

    @Synchronized
    fun tick() {
        if (!running) return
        tracker.advance(elapsedNow())
        publish()
    }

    @Synchronized
    fun recordCard(name: String) {
        val before = tracker.plays.size
        tracker.record(name, costs[name] ?: CardKnowledge.cost(name), elapsedNow())
        if (tracker.plays.size > before) {
            lastPlayed = name
            lastPlayedTip = tracker.responseTo(name, myDeck)
            playSeq++
        }
        publish()
    }

    @Synchronized
    fun undo() {
        tracker.undoLast()
        lastPlayed = null
        lastPlayedTip = null
        publish()
    }

    /** Llamado por el analizador de pantalla con el texto del reloj (o null si no lo vio). */
    @Synchronized
    fun onFrame(clockText: String?) {
        frames++
        val remaining = clockText?.let { MatchClock.remainingSeconds(it) }
        if (remaining != null) {
            // Si el reloj "sube" de golpe estando cerca de 0, empezó el tiempo extra.
            lastRemaining?.let { if (it <= 5 && remaining > 60) overtime = true }
            // Reloj en 3:00 o 2:59 cuando ya se había jugado → partida nueva.
            if (remaining >= 178 && !overtime && tracker.clock > 30) resetMatch()
            lastRemaining = remaining
            timerText = String.format(Locale.US, "%d:%02d", remaining / 60, remaining % 60)
            val elapsed = MatchClock.elapsed(remaining, overtime)
            lastOcrElapsed = elapsed
            lastOcrAtMs = System.currentTimeMillis()
            tracker.advance(elapsed)
        }
        publish()
    }

    @Synchronized
    fun onCalibrationFrameSaved() {
        calibrationSaved++
        publish()
    }

    private fun resetMatch() {
        tracker = OpponentTracker()
        startedAtMs = System.currentTimeMillis()
        lastOcrElapsed = null
        overtime = false
        lastRemaining = null
        timerText = null
        lastPlayed = null
        lastPlayedTip = null
    }

    /** Segundos de partida: según el último reloj leído, o desde "Nueva partida". */
    private fun elapsedNow(): Double {
        val now = System.currentTimeMillis()
        lastOcrElapsed?.let { return it + (now - lastOcrAtMs) / 1000.0 }
        return (now - startedAtMs) / 1000.0
    }

    private fun publish() {
        val t = tracker
        _state.value = LiveSnapshot(
            running = running,
            capturing = capturing,
            elixir = t.elixir,
            clock = t.clock,
            phase = t.phaseLabel,
            knownHand = t.knownHand,
            unknownSlots = t.unknownHandSlots,
            next = t.nextCard,
            knownDeck = t.knownDeck.toList(),
            plays = t.plays.size,
            tips = t.advice(myDeck),
            timerText = timerText,
            framesAnalyzed = frames,
            calibrationSaved = calibrationSaved,
            opponentAverage = t.knownAverageElixir,
            lastPlayed = lastPlayed,
            lastPlayedCost = lastPlayed?.let { n -> t.plays.lastOrNull { it.card == n }?.cost },
            lastPlayedTip = lastPlayedTip,
            playSeq = playSeq,
        )
    }
}
