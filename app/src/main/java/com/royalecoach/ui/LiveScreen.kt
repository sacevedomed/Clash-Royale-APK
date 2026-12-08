package com.royalecoach.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.royalecoach.MainViewModel
import com.royalecoach.core.fmt
import com.royalecoach.live.LiveEngine
import com.royalecoach.live.OverlayService
import com.royalecoach.live.ScreenAnalyzer

private const val CLASH_ROYALE_PACKAGE = "com.supercell.clashroyale"

/** "Durante": permisos, iniciar la burbuja (con o sin lectura de pantalla) y calibración. */
@Composable
fun LiveScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val live by LiveEngine.state.collectAsStateWithLifecycle()

    // Se vuelven a comprobar los permisos al regresar de Ajustes del sistema.
    var resumeCount by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeCount++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val canOverlay = remember(resumeCount) { Settings.canDrawOverlays(context) }
    val canNotify = remember(resumeCount) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumeCount++ }
    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            OverlayService.startCapture(context, result.resultCode, data)
            openClashRoyale(context)
        } else {
            Toast.makeText(context, "No se dio permiso de captura de pantalla", Toast.LENGTH_SHORT).show()
        }
    }

    var saveCalibration by remember { mutableStateOf(vm.prefs.saveCalibration) }
    var calibrationCount by remember(resumeCount, live.calibrationSaved) {
        mutableIntStateOf(ScreenAnalyzer.calibrationDir(context).listFiles()?.size ?: 0)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text("Durante la partida", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth())
        }

        section("1. Permisos (solo la primera vez)") {
            PermissionRow("Mostrar sobre otras apps (burbuja)", canOverlay) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                )
            }
            PermissionRow("Notificaciones (para seguir activa en segundo plano)", canNotify) {
                if (Build.VERSION.SDK_INT >= 33) notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        section("2. Iniciar") {
            if (!live.running) {
                Text(
                    "Lectura de pantalla: la app lee el reloj de la partida para calcular el elixir del rival. " +
                        "Cuando Android pregunte, elige compartir la pantalla completa o solo Clash Royale.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    enabled = canOverlay,
                    onClick = {
                        val mpm = context.getSystemService(MediaProjectionManager::class.java)
                        captureLauncher.launch(mpm.createScreenCaptureIntent())
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                ) { Text("Iniciar con lectura de pantalla y abrir Clash Royale") }
                OutlinedButton(
                    enabled = canOverlay,
                    onClick = {
                        OverlayService.startManual(context)
                        openClashRoyale(context)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Solo burbuja (modo manual) y abrir Clash Royale") }
                if (!canOverlay) {
                    Text("Primero activa el permiso de mostrar sobre otras apps.", color = Orange,
                        style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Text(
                    if (live.capturing) "Activo · leyendo pantalla (${live.framesAnalyzed} cuadros analizados)"
                    else "Activo · modo manual",
                    color = Win, fontWeight = FontWeight.Bold,
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { openClashRoyale(context) }, modifier = Modifier.weight(1f)) { Text("Abrir Clash Royale") }
                    OutlinedButton(onClick = { OverlayService.stop(context) }, modifier = Modifier.weight(1f)) { Text("Detener") }
                }
            }
        }

        section("Cómo usar la burbuja") {
            listOf(
                "Arrástrala desde el título; en la tablet ponla en un costado, fuera del campo de batalla.",
                "Al empezar cada partida toca «Nueva».",
                "Cuando el rival juegue una carta nueva, toca «+ Carta» y elígela. Si repite una que ya viste, tócala en la lista.",
                "¿Te equivocaste? «Deshacer» quita la última.",
                "Con «—» la burbuja se vuelve un círculo con su elixir; tócalo para abrirla de nuevo.",
            ).forEach { Text("• $it", modifier = Modifier.padding(vertical = 2.dp)) }
        }

        if (live.running || live.plays > 0) section("Rival ahora") {
            Row {
                Text("Elixir estimado", modifier = Modifier.weight(1f))
                Text(fmt(live.elixir), fontWeight = FontWeight.Bold, color = Purple)
            }
            LinearProgressIndicator(
                progress = { (live.elixir / 10).toFloat() },
                color = Purple,
                modifier = Modifier.fillMaxWidth().height(8.dp).padding(vertical = 2.dp),
            )
            Text("${live.phase} · reloj ${live.timerText ?: "—"}", color = Color.Gray,
                style = MaterialTheme.typography.bodySmall)
            Text("Mano: " + (live.knownHand + List(live.unknownSlots) { "?" }).joinToString(" · "))
            live.next?.let { Text("Siguiente: $it", color = Color.Gray) }
            Text("Vistas (${live.knownDeck.size}/8): ${live.knownDeck.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            live.tips.forEach { Text("💡 $it", modifier = Modifier.padding(top = 4.dp)) }
        }

        section("Calibración (para detectar cartas automáticamente)") {
            Text(
                "Mientras lees la pantalla, la app guarda una captura cada 3 segundos (máximo 80). " +
                    "Con esas capturas se ajusta la detección automática de las cartas del rival.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Guardar capturas", modifier = Modifier.weight(1f))
                Switch(checked = saveCalibration, onCheckedChange = {
                    saveCalibration = it
                    vm.prefs.saveCalibration = it
                })
            }
            Text("Capturas guardadas: $calibrationCount")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(enabled = calibrationCount > 0, onClick = { shareCalibration(context) }) { Text("Compartir") }
                OutlinedButton(enabled = calibrationCount > 0, onClick = {
                    ScreenAnalyzer.calibrationDir(context).listFiles()?.forEach { it.delete() }
                    calibrationCount = 0
                }) { Text("Borrar") }
            }
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text((if (granted) "✅ " else "⬜ ") + label, modifier = Modifier.weight(1f))
        if (!granted) Button(onClick = onGrant) { Text("Permitir") }
    }
}

private fun openClashRoyale(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(CLASH_ROYALE_PACKAGE)
    if (intent != null) context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    else Toast.makeText(context, "No encontré Clash Royale instalado", Toast.LENGTH_SHORT).show()
}

private fun shareCalibration(context: Context) {
    val files = ScreenAnalyzer.calibrationDir(context).listFiles()?.sortedBy { it.name }.orEmpty()
    if (files.isEmpty()) return
    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/jpeg"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Compartir capturas"))
}
