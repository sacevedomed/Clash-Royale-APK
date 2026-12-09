package com.royalecoach.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.royalecoach.UiState
import com.royalecoach.core.Card
import com.royalecoach.core.DeckRecommendation
import com.royalecoach.core.MetaAnalyzer
import com.royalecoach.core.fmt

/** "Mazos": los mazos que más ganan en tu rango de trofeos y si puedes armarlos. */
@Composable
fun DecksScreen(ui: UiState, onAnalyze: () -> Unit) {
    var showAllClassics by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text("Mejores mazos para ti", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth())
        }

        section {
            val p = ui.player
            Text(
                if (p != null) "Arena: ${p.arena?.name ?: "?"} · 🏆 ${p.trophies ?: 0}" else "Carga tu perfil en la pestaña Antes.",
                fontWeight = FontWeight.Bold,
            )
            Text(
                "La app mira tus últimas partidas y las de los rivales que enfrentaste (partidas reales a tu nivel de " +
                    "trofeos) y calcula qué mazos ganan más. Tarda unos 20 segundos.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            if (ui.metaLoading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text(ui.metaProgress ?: "Analizando…")
                }
            } else {
                Button(onClick = onAnalyze, enabled = p != null, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ui.meta == null) "Buscar los mejores mazos de mi arena" else "Actualizar análisis")
                }
            }
        }
        item { ErrorBox(ui.metaError) }

        ui.meta?.let { m ->
            item {
                Text(
                    "${m.battlesAnalyzed} partidas analizadas" +
                        (if (m.minTrophies != null) " · entre ${m.minTrophies} y ${m.maxTrophies} trofeos" else ""),
                    color = Color.Gray, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(),
                )
            }
            if (ui.metaDecks.isNotEmpty()) {
                item {
                    Text("Los que más ganan en tu rango", color = Orange, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth())
                }
                ui.metaDecks.forEach { rec -> item { DeckCard(rec, ui) } }
            }
            if (m.popularCards.isNotEmpty()) section("Cartas más usadas en tu rango") {
                m.popularCards.take(12).forEach { c ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text(c.name, modifier = Modifier.weight(1f))
                        Text("${c.uses} usos · ${(c.winRate * 100).toInt()}% victorias",
                            color = if (c.winRate >= 0.5) Win else Loss)
                    }
                }
            }
        }

        if (ui.classicDecks.isNotEmpty()) {
            item {
                Text("Mazos clásicos que puedes armar", color = Orange, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth())
            }
            val list = if (showAllClassics) ui.classicDecks else ui.classicDecks.filter { it.missing.size <= 1 }
            list.forEach { rec -> item { DeckCard(rec, ui) } }
            item {
                OutlinedButton(onClick = { showAllClassics = !showAllClassics }) {
                    Text(if (showAllClassics) "Ver solo los que puedo armar" else "Ver todos los clásicos")
                }
            }
        }
    }
}

@Composable
private fun DeckCard(rec: DeckRecommendation, ui: UiState) {
    val context = LocalContext.current
    val owned = ui.player?.cards.orEmpty().associateBy { it.name }
    val catalog = ui.catalog.associateBy { it.name }
    val cards = rec.cards.map { owned[it] ?: catalog[it] ?: Card(it) }
    val top = ui.player?.cards?.mapNotNull { it.maxLevel }?.maxOrNull() ?: 16

    SectionCard(rec.name) {
        Column {
            DeckGridWithTop(cards, top)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                rec.stat?.let {
                    Stat("% victoria", "${(it.winRate * 100).toInt()}%", if (it.winRate >= 0.5) Win else Loss, Modifier.weight(1f))
                    Stat("Partidas", "${it.uses}", modifier = Modifier.weight(1f))
                }
                Stat("Elixir", fmt(cards.mapNotNull { it.cost }.average().takeIf { !it.isNaN() } ?: 0.0), modifier = Modifier.weight(1f))
                rec.yourAverageLevel?.let { Stat("Tu nivel", fmt(it), modifier = Modifier.weight(1f)) }
            }
            if (rec.buildable) {
                Text("✅ Tienes todas las cartas", color = Win, modifier = Modifier.padding(top = 6.dp))
            } else {
                Text("Te faltan: ${rec.missing.joinToString(", ")}", color = Orange, modifier = Modifier.padding(top = 6.dp))
            }
            val archetype = rec.stat?.archetype
                ?: com.royalecoach.core.DeckAnalyzer.archetype(rec.cards.toSet(), cards.mapNotNull { it.cost }.average())
            Text("Cómo jugarlo: ${archetype.gamePlan.first()}", style = MaterialTheme.typography.bodySmall,
                color = Color.LightGray, modifier = Modifier.padding(top = 4.dp))

            val link = MetaAnalyzer.copyDeckLink(rec.cards, ui.catalog)
            if (link != null) {
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            .onFailure { Toast.makeText(context, "No se pudo abrir Clash Royale", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Copiar mazo en Clash Royale") }
            }
        }
    }
}
