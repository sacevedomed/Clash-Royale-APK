package com.royalecoach

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.royalecoach.ui.DecksScreen
import com.royalecoach.ui.LiveScreen
import com.royalecoach.ui.PostMatchScreen
import com.royalecoach.ui.PreMatchScreen
import com.royalecoach.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFFB020),
                    secondary = Color(0xFFB14CFF),
                    background = Color(0xFF101418),
                    surface = Color(0xFF161C24),
                )
            ) {
                RoyaleCoachApp(vm)
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    BEFORE("Antes", Icons.Filled.Home),
    DECKS("Mazos", Icons.Filled.ThumbUp),
    DURING("Durante", Icons.Filled.PlayArrow),
    AFTER("Después", Icons.Filled.Star),
    SETTINGS("Ajustes", Icons.Filled.Settings),
}

@Composable
private fun RoyaleCoachApp(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(if (vm.prefs.apiKey.isBlank()) Tab.SETTINGS.ordinal else 0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t.ordinal,
                        onClick = { tab = t.ordinal },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (Tab.entries[tab]) {
                Tab.BEFORE -> PreMatchScreen(ui, onRefresh = vm::refresh)
                Tab.DECKS -> DecksScreen(ui, onAnalyze = vm::analyzeMeta)
                Tab.DURING -> LiveScreen(vm)
                Tab.AFTER -> PostMatchScreen(ui, onRefresh = vm::refresh)
                Tab.SETTINGS -> SettingsScreen(vm, ui)
            }
        }
    }
}
