package com.royalecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.royalecoach.MainViewModel
import com.royalecoach.UiState
import com.royalecoach.core.RoyaleApiClient

@Composable
fun SettingsScreen(vm: MainViewModel, ui: UiState) {
    var tag by remember { mutableStateOf(vm.prefs.playerTag) }
    var key by remember { mutableStateOf("") }
    val hasKey = vm.prefs.apiKey.isNotBlank()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { Text("Ajustes", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth()) }

        section("Tu jugador") {
            OutlinedTextField(
                value = tag, onValueChange = { tag = it },
                label = { Text("Tag (ej. #Q0L0PVLR2)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                isError = tag.isNotBlank() && RoyaleApiClient.normalizeTag(tag) == null,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        section("API key de Clash Royale") {
            OutlinedTextField(
                value = key, onValueChange = { key = it },
                label = { Text(if (hasKey) "Guardada · pega una nueva para cambiarla" else "Pega aquí tu API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Créala en developer.clashroyale.com → My Account → Create New Key, con la IP " +
                    "${RoyaleApiClient.PROXY_IP} (proxy de RoyaleAPI). Se guarda solo en esta tablet.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        item {
            Button(
                onClick = { vm.saveSettings(tag, key.ifBlank { null }); key = "" },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Guardar y cargar mi perfil") }
        }
        item {
            when {
                ui.loading -> Text("Cargando…")
                ui.error != null -> ErrorBox(ui.error)
                ui.player != null -> Text("✅ Conectado como ${ui.player.name}", color = Win)
            }
        }

        section("Aviso") {
            Text(
                "Royale Coach no modifica el juego ni toca la pantalla por ti: lee datos públicos de la API oficial " +
                    "y, si lo activas, analiza la imagen de tu pantalla. Aun así, usar herramientas de terceros durante " +
                    "la partida puede ir contra las reglas de Supercell; úsalo bajo tu responsabilidad.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Este contenido no está afiliado, respaldado, patrocinado ni aprobado específicamente por Supercell, " +
                    "y Supercell no se hace responsable de él.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
