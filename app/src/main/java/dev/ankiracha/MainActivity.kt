package dev.ankiracha

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.data.Settings
import dev.ankiracha.ui.debug.DebugScreen
import dev.ankiracha.ui.home.HomeScreen
import dev.ankiracha.ui.importer.ImportScreen
import dev.ankiracha.ui.onboarding.OnboardingScreen
import dev.ankiracha.ui.theme.AnkiRachaTheme
import dev.ankiracha.ui.theme.FondoPantalla

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AnkiRachaTheme {
                val settings by container.settings.settings
                    .collectAsStateWithLifecycle<Settings?>(initialValue = null)
                var showDebug by rememberSaveable { mutableStateOf(false) }
                var showImport by rememberSaveable { mutableStateOf(false) }
                val s = settings
                when {
                    s == null -> Box(Modifier.fillMaxSize().background(FondoPantalla))
                    showImport -> ImportScreen(onBack = { showImport = false })
                    !s.onboarded -> OnboardingScreen(onDone = {}, onOpenImport = { showImport = true })
                    showDebug && isDebugBuild -> DebugScreen(onBack = { showDebug = false })
                    else -> HomeScreen(onOpenDebug = { showDebug = true }, onOpenImport = { showImport = true })
                }
            }
        }
    }
}
