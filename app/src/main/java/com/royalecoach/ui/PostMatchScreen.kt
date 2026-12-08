package com.royalecoach.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.royalecoach.UiState
import com.royalecoach.core.Battle
import com.royalecoach.core.BattleLogAnalyzer
import com.royalecoach.core.BattleResult
import com.royalecoach.core.CardRole
import com.royalecoach.core.DeckAnalyzer
import com.royalecoach.core.fmt

/** "Después": historial, cartas que más te ganan y contra qué mazos pierdes. */
@Composable
fun PostMatchScreen(ui: UiState, onRefresh: () -> Unit) {
    var selected by remember { mutableStateOf<Battle?>(null) }
    selected?.let { battle ->
        BackHandler { selected = null }
        BattleDetail(battle, onBack = { selected = null })
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Después de jugar", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onRefresh) { Text("Actualizar") }
            }
        }
        item { ErrorBox(ui.error) }

        val r = ui.report
        if (r == null) {
            section { Text("Carga tu perfil en la pestaña Antes.") }
            return@LazyColumn
        }

        section("Últimas ${r.battles.size} partidas 1 contra 1") {
            Row(Modifier.fillMaxWidth()) {
                Stat("Victorias", "${r.wins}", Win, Modifier.weight(1f))
                Stat("Derrotas", "${r.losses}", Loss, Modifier.weight(1f))
                Stat("% victoria", "${(r.winRate * 100).toInt()}%", modifier = Modifier.weight(1f))
                Stat("Trofeos", (if (r.trophyDelta >= 0) "+" else "") + r.trophyDelta,
                    if (r.trophyDelta >= 0) Win else Loss, Modifier.weight(1f))
            }
        }

        if (r.insights.isNotEmpty()) section("Conclusiones") { r.insights.forEach { InsightRow(it) } }

        if (r.threats.isNotEmpty()) section("Cartas que más te ganan") {
            r.threats.forEach { t ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Row {
                        Text(t.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${t.seenInLosses} de ${t.seenTotal} perdidas", color = Loss)
                    }
                    Text(t.advice, style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
            }
        }

        if (r.archetypes.isNotEmpty()) section("Contra qué tipo de mazo") {
            r.archetypes.forEach { rec ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(rec.archetype.label, modifier = Modifier.weight(1f))
                    Text("${rec.wins}V - ${rec.losses}D", color = if (rec.losses > rec.wins) Loss else Win)
                }
            }
        }

        section("Partidas (toca una para ver cómo jugarle)") {
            r.battles.forEachIndexed { i, b ->
                if (i > 0) HorizontalDivider()
                BattleRow(b, Modifier.clickable { selected = b })
            }
        }
    }
}

@Composable
private fun BattleRow(b: Battle, modifier: Modifier = Modifier) {
    val color = when (b.result) {
        BattleResult.WIN -> Win
        BattleResult.LOSS -> Loss
        BattleResult.DRAW -> Color.Gray
    }
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("vs ${b.opponent.firstOrNull()?.name ?: "?"}", fontWeight = FontWeight.Bold)
            Text(b.gameMode?.name ?: b.type.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Text("${b.team.firstOrNull()?.crowns ?: 0} - ${b.opponent.firstOrNull()?.crowns ?: 0}",
            fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BattleDetail(b: Battle, onBack: () -> Unit) {
    val oppCards = b.opponent.firstOrNull()?.cards.orEmpty()
    val myCards = b.team.firstOrNull()?.cards.orEmpty()
    val opp = DeckAnalyzer.analyze(oppCards)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("← Volver") }
                Text("vs ${b.opponent.firstOrNull()?.name.orEmpty()}", style = MaterialTheme.typography.titleLarge)
            }
        }
        section("Mazo del rival · ${opp.archetype.label}") {
            DeckGrid(oppCards)
            Text("Elixir medio ${fmt(opp.averageElixir)}", modifier = Modifier.padding(top = 8.dp))
        }
        section("Tu mazo") { DeckGrid(myCards) }
        section("Cómo jugarle la próxima vez") {
            oppCards.filter { CardRole.WIN_CONDITION in it.roles }.forEach { c ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(c.name, fontWeight = FontWeight.Bold)
                    Text(BattleLogAnalyzer.counterAdvice(c.name), style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
            }
            opp.archetype.counterTips.forEach { Text("• $it", modifier = Modifier.padding(vertical = 2.dp)) }
        }
    }
}
