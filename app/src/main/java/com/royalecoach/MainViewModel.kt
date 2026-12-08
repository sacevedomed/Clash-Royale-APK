package com.royalecoach

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.royalecoach.core.BattleLogAnalyzer
import com.royalecoach.core.BattleLogReport
import com.royalecoach.core.Card
import com.royalecoach.core.DeckAnalysis
import com.royalecoach.core.DeckAnalyzer
import com.royalecoach.core.Player
import com.royalecoach.core.RoyaleApiClient
import com.royalecoach.live.LiveEngine
import kotlinx.coroutines.Dispatchers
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
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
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
                    )
                }
            } catch (e: Exception) {
                _ui.update { it.copy(loading = false, error = e.message ?: "Error desconocido") }
            }
        }
    }
}
