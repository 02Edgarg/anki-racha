package dev.ankiracha.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.ankiracha.MainActivity
import dev.ankiracha.container
import dev.ankiracha.ui.components.Card
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.components.SecondaryButton
import dev.ankiracha.ui.theme.AnkiRachaTheme
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Marcar hoy como estudiado" (sección 4, señal manual). Es la actividad de configuración del
 * widget: en Android 12+ el widget la ofrece al mantenerlo presionado ("Configuración") sin
 * abrirla al ponerlo (`configuration_optional`). En Android 8–11 se abre una vez al ponerlo;
 * siempre responde OK para que el widget se agregue.
 */
class MarkTodayActivity : ComponentActivity() {

    private sealed interface Ui {
        data object Loading : Ui
        data object NotOnboarded : Ui
        data object Disabled : Ui
        data object AlreadyStudied : Ui
        data object Ask : Ui
        data object Saving : Ui
        data class Done(val text: String) : Ui
    }

    private var ui by mutableStateOf<Ui>(Ui.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        setContent { AnkiRachaTheme { Screen() } }

        lifecycleScope.launch {
            val c = container
            val s = c.settings.current()
            ui = when {
                !s.onboarded -> Ui.NotOnboarded
                !s.manualSignal -> Ui.Disabled
                c.streakRepository.day(c.streakRepository.currentDay())?.studied == true -> Ui.AlreadyStudied
                else -> Ui.Ask
            }
        }
    }

    @Composable
    private fun Screen() {
        Box(
            Modifier.fillMaxSize().background(FondoPantalla).padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = ui) {
                Ui.Loading -> Unit
                Ui.NotOnboarded -> Message(
                    "Configura Anki Racha",
                    "Conecta AnkiDroid en la app antes de marcar días.",
                    primary = "Abrir Anki Racha" to { openSettings(false) },
                )
                Ui.Disabled -> Message(
                    "Marcar hoy a mano está apagado",
                    "Actívalo en Ajustes → Señales y avisos si quieres contar un día que AnkiDroid no ve " +
                        "(por ejemplo, si estudiaste en papel).",
                    primary = "Abrir Ajustes" to { openSettings(true) },
                )
                Ui.AlreadyStudied -> Message(
                    "Hoy ya cuenta",
                    "Hoy ya está registrado como estudiado. No hace falta marcarlo.",
                )
                Ui.Ask -> Message(
                    "¿Marcar hoy como estudiado?",
                    "Hoy contará para la racha aunque AnkiDroid no tenga repasos. " +
                        "No se puede deshacer, salvo con \"Restablecer datos\".",
                    primary = "Marcar hoy" to ::mark,
                    secondaryLabel = "Cancelar",
                )
                Ui.Saving -> Message("Marcando…", "")
                is Ui.Done -> Message("Listo", state.text)
            }
        }
    }

    @Composable
    private fun Message(
        title: String,
        text: String,
        primary: Pair<String, () -> Unit>? = null,
        secondaryLabel: String = "Cerrar",
    ) {
        Card(Modifier.fillMaxWidth()) {
            Text(title, color = TextoPrincipal, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (text.isNotEmpty()) {
                Text(text, color = TextoSecundario, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            if (primary != null) PrimaryButton(primary.first, primary.second)
            if (ui != Ui.Saving) SecondaryButton(secondaryLabel, ::finish)
        }
    }

    private fun mark() {
        ui = Ui.Saving
        val c = container
        // En el scope de la app: si se cierra la pantalla, la marca igual se guarda.
        c.appScope.launch(Dispatchers.Main) {
            val result = runCatching { c.actions.markToday() }.getOrNull()
            val state = result?.recompute?.result?.state
            ui = Ui.Done(
                when {
                    state != null -> "Hoy cuenta como estudiado. Racha: ${state.streak} " +
                        (if (state.streak == 1) "día." else "días.")
                    else -> "La marca quedó guardada; contará cuando Anki Racha vuelva a leer AnkiDroid."
                },
            )
            delay(1_500)
            finish()
        }
    }

    private fun openSettings(settings: Boolean) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { if (settings) putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SETTINGS) },
        )
        finish()
    }
}
