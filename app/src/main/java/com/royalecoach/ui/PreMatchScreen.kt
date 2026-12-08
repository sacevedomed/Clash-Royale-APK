package com.royalecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.royalecoach.UiState
import com.royalecoach.core.fmt

/** "Antes": tu perfil, tu mazo actual, su análisis y el plan de juego. */
@Composable
fun PreMatchScreen(ui: UiState, onRefresh: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Antes de jugar", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (ui.loading) CircularProgressIndicator(Modifier.padding(8.dp))
                else Button(onClick = onRefresh) { Text("Actualizar") }
            }
        }
        item { ErrorBox(ui.error) }

        ui.player?.let { p ->
            section {
                Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${p.tag} · ${p.arena?.name.orEmpty()}", color = Color.Gray)
                Text(
                    "🏆 ${p.trophies ?: 0}   (récord ${p.bestTrophies ?: 0})" +
                        (p.clan?.name?.let { "   · Clan $it" } ?: ""),
                    color = Orange,
                )
            }
        }

        val a = ui.deck
        if (a == null) {
            if (!ui.loading) section {
                Text("Toca Actualizar para cargar tu perfil. Si es la primera vez, ve a Ajustes y agrega tu API key.")
            }
            return@LazyColumn
        }

        section("Tu mazo actual") {
            DeckGrid(a.cards)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Stat("Elixir medio", fmt(a.averageElixir), modifier = Modifier.weight(1f))
                Stat("Ciclo de 4", "${a.cycleCost}", modifier = Modifier.weight(1f))
                Stat("Puntuación", "${a.score}/100",
                    color = if (a.score >= 70) Win else if (a.score >= 45) Orange else Loss,
                    modifier = Modifier.weight(1f))
            }
            Text(a.archetype.label, color = Orange, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        }

        if (a.insights.isNotEmpty()) section("Qué mejorar") {
            a.insights.forEach { InsightRow(it) }
        }
        if (a.strengths.isNotEmpty()) section("Fortalezas") {
            a.strengths.forEach { Text("✓ $it", modifier = Modifier.padding(vertical = 2.dp)) }
        }
        section("Cómo jugar este mazo") {
            a.archetype.gamePlan.forEachIndexed { i, tip ->
                Text("${i + 1}. $tip", modifier = Modifier.padding(vertical = 3.dp))
            }
        }
        if (a.upgradePriorities.isNotEmpty()) section("Prioridad de mejoras") {
            a.upgradePriorities.forEach { Text("• $it") }
        }
        if (a.unknownCards.isNotEmpty()) section {
            Text(
                "Cartas sin datos de rol (son nuevas para la app): ${a.unknownCards.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
            )
        }
    }
}
