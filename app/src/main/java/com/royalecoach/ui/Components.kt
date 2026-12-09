package com.royalecoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.royalecoach.core.Insight
import com.royalecoach.core.Severity
import com.royalecoach.core.Card as GameCard

val Orange = Color(0xFFFFB020)
val Purple = Color(0xFFB14CFF)
val Win = Color(0xFF4CAF50)
val Loss = Color(0xFFE53935)

/** Ancho máximo del contenido: en la tablet queda centrado y legible. */
val ContentMaxWidth = 760.dp

@Composable
fun CardTile(card: GameCard, topMaxLevel: Int, showLevel: Boolean = true, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.83f).clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(card.name, fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(2.dp))
            AsyncImage(model = card.iconUrls?.medium, contentDescription = card.name, modifier = Modifier.fillMaxWidth())
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            card.cost?.let {
                Text(
                    "$it", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(Purple).padding(horizontal = 6.dp),
                )
            }
            if (showLevel) card.normalizedLevel(topMaxLevel)?.let {
                Text("Nv $it", fontSize = 11.sp, color = Color.Gray)
            }
        }
    }
}

@Composable
fun DeckGrid(cards: List<GameCard>, showLevel: Boolean = true) {
    val top = cards.mapNotNull { it.maxLevel }.maxOrNull() ?: 16
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { CardTile(it, top, showLevel, Modifier.weight(1f)) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun InsightRow(insight: Insight) {
    val (color, icon) = when (insight.severity) {
        Severity.CRITICAL -> Loss to Icons.Filled.Warning
        Severity.WARNING -> Orange to Icons.Filled.Warning
        Severity.INFO -> Color(0xFF42A5F5) to Icons.Filled.Info
    }
    Row(Modifier.padding(vertical = 6.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text(insight.title, fontWeight = FontWeight.Bold)
            Text(insight.detail, style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
        }
    }
}

@Composable
fun SectionCard(title: String? = null, content: @Composable () -> Unit) {
    Card(
        Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp)) {
            if (title != null) {
                Text(title, color = Orange, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            }
            content()
        }
    }
}

/** Agrega una tarjeta a una LazyColumn. */
fun LazyListScope.section(title: String? = null, content: @Composable () -> Unit) {
    item { SectionCard(title, content) }
}

@Composable
fun ErrorBox(message: String?) {
    if (message == null) return
    Text(
        message,
        modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
            .clip(RoundedCornerShape(8.dp)).background(Loss.copy(alpha = 0.25f)).padding(12.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
fun Stat(title: String, value: String, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = color)
        Text(title, fontSize = 11.sp, color = Color.Gray)
    }
}

/** Como [DeckGrid] pero con el nivel máximo de referencia del jugador (para mostrar sus niveles). */
@Composable
fun DeckGridWithTop(cards: List<GameCard>, topMaxLevel: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { CardTile(it, topMaxLevel, true, Modifier.weight(1f)) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
