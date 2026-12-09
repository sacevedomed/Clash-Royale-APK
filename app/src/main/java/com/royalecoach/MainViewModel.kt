package com.royalecoach

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.royalecoach.core.BattleLogAnalyzer
import com.royalecoach.core.BattleLogReport
import com.royalecoach.core.Card
import com.royalecoach.core.DeckAnalysis
import com.royalecoach.core.ClassicDecks
import com.royalecoach.core.DeckAnalyzer
import com.royalecoach.core.DeckRecommendation
import com.royalecoach.core.MetaAnalyzer
import com.royalecoach.core.MetaReport
import com.royalecoach.core.Player
import com.royalecoach.core.RoyaleApiClient
import com.royalecoach.live.LiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val player: Player? = null,
    val deck: DeckAnalysis? = null,
    val report: BattleLogReport? = null,
    val catalog: List<Card> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    // Pestaña "Mazos"
    val meta: MetaReport? = null,
    val metaDecks: List<DeckRecommendation> = emptyList(),
    val classicDecks: List<DeckRecommendation> = emptyList(),
    val metaLoading: Boolean = false,
    val metaProgress: String? = null,
    val metaError: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private var lastBattles: List<com.royalecoach.core.Battle> = emptyList()
    private val _ui = MutableStateFlow(UiState(catalog = prefs.catalog()))
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        LiveEngine.myDeck = prefs.myDeck
        if (prefs.apiKey.isNotBlank()) refresh()
    }

    fun saveSettings(tag: String, apiKey: String?) {
        RoyaleApiClient.normalizeTag(tag)?.let { prefs.playerTag = "#$it" }
        if (!apiKey.isNullOrBlank()) prefs.apiKey = apiKey.trim()
        refresh()
    }

    fun refresh() {
        if (prefs.apiKey.isBlank()) {
            _ui.update { it.copy(error = "Primero agrega tu API key en Ajustes.") }
            return
        }
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val client = RoyaleApiClient(prefs.apiKey)
                val tag = prefs.playerTag
                val (player, battles) = withContext(Dispatchers.IO) {
                    client.player(tag) to client.battleLog(tag)
                }
                lastBattles = battles
                val names = player.currentDeck.map { it.name }
                prefs.myDeck = names
                LiveEngine.myDeck = names

                var catalog = _ui.value.catalog
                if (catalog.isEmpty()) {
                    catalog = withContext(Dispatchers.IO) { runCatching { client.cards() }.getOrDefault(emptyList()) }
                    if (catalog.isNotEmpty()) prefs.saveCatalog(catalog)
                }
                LiveEngine.costs = catalog.mapNotNull { c -> c.cost?.let { c.name to it } }.toMap()

                _ui.update {
                    it.copy(
                        player = player,
                        deck = DeckAnalyzer.analyze(player.currentDeck),
                        report = BattleLogAnalyzer.analyze(battles),
                        catalog = catalog,
                        loading = false,
                        classicDecks = MetaAnalyzer.recommend(
                            ClassicDecks.all,
                            it.meta?.decks.orEmpty().associateBy { d -> d.cards },
                            player.cards,
                        ),
                    )
                }
            } catch (e: Exception) {
                _ui.update { it.copy(loading = false, error = e.message ?: "Error desconocido") }
            }
        }
    }

    /**
     * Mejores mazos de tu rango de trofeos: junta tus partidas y las de los rivales
     * que enfrentaste (unas 25 consultas a la API) y calcula qué mazos ganan más.
     */
    fun analyzeMeta() {
        val player = _ui.value.player
        if (player == null) {
            _ui.update { it.copy(metaError = "Primero carga tu perfil en la pestaña Antes.") }
            return
        }
        _ui.update { it.copy(metaLoading = true, metaError = null, metaProgress = "Buscando partidas…") }
        viewModelScope.launch {
            try {
                val client = RoyaleApiClient(prefs.apiKey)
                val rivals = lastBattles.filter { it.isOneVsOne }
                    .mapNotNull { it.opponent.first().tag }
                    .distinct()
                    .take(25)
                var done = 0
                val limit = Semaphore(4) // pocas consultas a la vez para no saturar la API
                val logs = withContext(Dispatchers.IO) {
                    rivals.map { tag ->
                        async {
                            limit.withPermit {
                                val log = runCatching { client.battleLog(tag) }.getOrDefault(emptyList())
                                synchronized(this@MainViewModel) { done++ }
                                _ui.update { it.copy(metaProgress = "Analizando rivales $done/${rivals.size}…") }
                                log
                            }
                        }
                    }.awaitAll().flatten()
                }
                val report = MetaAnalyzer.analyze(lastBattles + logs, aroundTrophies = player.trophies)
                val stats = report.decks.associateBy { it.cards }
                val metaCandidates = report.decks.take(30).mapIndexed { i, d ->
                    "#${i + 1} · ${d.archetype.label}" to d.cards
                }
                _ui.update {
                    it.copy(
                        meta = report,
                        metaDecks = MetaAnalyzer.recommend(metaCandidates, stats, player.cards)
                            .sortedWith(compareBy<DeckRecommendation> { r -> r.missing.size > 1 }
                                .thenByDescending { r -> r.stat?.score ?: 0.0 })
                            .take(15),
                        classicDecks = MetaAnalyzer.recommend(ClassicDecks.all, stats, player.cards),
                        metaLoading = false,
                        metaProgress = null,
                        metaError = if (report.decks.isEmpty()) "Hay pocas partidas para sacar conclusiones. Juega un poco más e inténtalo de nuevo." else null,
                    )
                }
            } catch (e: Exception) {
                _ui.update { it.copy(metaLoading = false, metaProgress = null, metaError = e.message ?: "Error") }
            }
        }
    }
}
