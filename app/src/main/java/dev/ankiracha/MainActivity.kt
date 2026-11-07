package dev.ankiracha

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.data.Settings
import dev.ankiracha.ui.debug.DebugScreen
import dev.ankiracha.ui.home.HomeScreen
import dev.ankiracha.ui.importer.ImportScreen
import dev.ankiracha.ui.onboarding.OnboardingScreen
import dev.ankiracha.ui.settings.DecksScreen
import dev.ankiracha.ui.settings.EventsScreen
import dev.ankiracha.ui.settings.SettingsScreen
import dev.ankiracha.ui.theme.AnkiRachaTheme
import dev.ankiracha.ui.theme.FondoPantalla

/** Pantallas de la app. La pila vive en un `rememberSaveable` (sobrevive a rotar). */
private enum class Route { INICIO, AJUSTES, MAZOS, EVENTOS, IMPORTAR, DEPURACION }

private val StackSaver = Saver<List<Route>, String>(
    save = { stack -> stack.joinToString(",") { it.name } },
    restore = { raw -> raw.split(',').mapNotNull { n -> Route.entries.firstOrNull { it.name == n } }.ifEmpty { listOf(Route.INICIO) } },
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openSettings = intent?.getStringExtra(EXTRA_OPEN) == OPEN_SETTINGS
        setContent {
            AnkiRachaTheme {
                val settings by container.settings.settings
                    .collectAsStateWithLifecycle<Settings?>(initialValue = null)
                var stack by rememberSaveable(stateSaver = StackSaver) {
                    mutableStateOf(if (openSettings) listOf(Route.INICIO, Route.AJUSTES) else listOf(Route.INICIO))
                }
                fun push(r: Route) { stack = stack + r }
                fun pop() { stack = if (stack.size > 1) stack.dropLast(1) else stack }

                val s = settings
                val top = stack.last()
                when {
                    s == null -> Box(Modifier.fillMaxSize().background(FondoPantalla))
                    top == Route.IMPORTAR -> ImportScreen(onBack = ::pop)
                    !s.onboarded -> {
                        // Tras "Restablecer datos" la pila vieja ya no aplica.
                        LaunchedEffect(Unit) { if (stack.size > 1) stack = listOf(Route.INICIO) }
                        OnboardingScreen(onDone = {}, onOpenImport = { push(Route.IMPORTAR) })
                    }
                    top == Route.AJUSTES -> SettingsScreen(
                        onBack = ::pop,
                        onOpenDecks = { push(Route.MAZOS) },
                        onOpenImport = { push(Route.IMPORTAR) },
                        onOpenEvents = { push(Route.EVENTOS) },
                        onOpenDebug = { push(Route.DEPURACION) },
                    )
                    top == Route.MAZOS -> DecksScreen(onBack = ::pop)
                    top == Route.EVENTOS -> EventsScreen(onBack = ::pop)
                    top == Route.DEPURACION && isDebugBuild -> DebugScreen(onBack = ::pop)
                    else -> HomeScreen(onOpenSettings = { push(Route.AJUSTES) })
                }
            }
        }
    }

    companion object {
        /** Extra para abrir directo una pantalla (lo usa "Marcar hoy" cuando está apagado). */
        const val EXTRA_OPEN = "abrir"
        const val OPEN_SETTINGS = "ajustes"
    }
}
