package dev.ankiracha.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import dev.ankiracha.ui.components.AppIcons
import dev.ankiracha.widget.WidgetInputs
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiContract
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.FlameState
import dev.ankiracha.ui.AnkiIntents
import dev.ankiracha.ui.StatusText
import dev.ankiracha.ui.components.Card
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.components.SecondaryButton
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.Oro
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Pantalla de inicio: muestra el estado que dibuja el widget y el estado "Error" con su
 * solución. Sincroniza cada vez que se abre. Importar, mazos, reglas y depuración están en
 * Ajustes (engrane arriba a la derecha).
 */
@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val result by c.sync.latest.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle<Settings?>(initialValue = null)
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                c.sync.sync(AnkiSync.Trigger.APP)
            } finally {
                busy = false
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(FondoPantalla)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Anki Racha",
                color = TextoPrincipal,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.clip(CircleShape).clickable(onClick = onOpenSettings).padding(10.dp)) {
                Icon(AppIcons.Gear, contentDescription = "Ajustes", tint = TextoPrincipal, modifier = Modifier.size(26.dp))
            }
        }

        val r = result
        val state = r?.recompute?.result?.state
        when {
            r == null -> Text("Leyendo AnkiDroid…", color = TextoSecundario)

            !r.ok -> {
                val problem = StatusText.problem(r.status)!!
                Card {
                    Text("⚠", color = Oro, fontSize = 40.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Text(
                        problem.title,
                        color = TextoPrincipal,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(problem.detail, color = TextoSecundario, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    PrimaryButton(problem.action, {
                        when (r.status) {
                            AnkiStatus.NOT_INSTALLED -> AnkiIntents.openPlayStore(context)
                            AnkiStatus.API_DISABLED -> AnkiIntents.openAnkiDroidSettings(context)
                            AnkiStatus.NO_PERMISSION -> permissionLauncher.launch(AnkiContract.PERMISSION)
                            else -> AnkiIntents.openAnkiDroid(context)
                        }
                    })
                }
            }

            state != null -> {
                val color = when (state.flame) {
                    FlameState.ENCENDIDA -> Flama
                    FlameState.COMPLETA -> Oro
                    FlameState.CONGELADA -> Hielo
                    FlameState.APAGADA, FlameState.SIN_RACHA -> Ceniza
                }
                Card {
                    Text(
                        "${WidgetInputs.scopeLabel(settings?.includedDecks, settings?.includedDecksLabel)} · ${r.pending ?: "—"} pend.",
                        color = TextoSecundario,
                        fontSize = 14.sp,
                    )
                    Text(
                        state.streak.toString(),
                        color = color,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "DÍAS DE RACHA",
                        color = TextoSecundario,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        flameText(state.flame),
                        color = TextoPrincipal,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val cap = settings?.freezerCap
                    Text(
                        if (cap != null) "${state.freezers} de $cap congeladores" else "${state.freezers} congeladores",
                        color = Hielo,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.cardsToday > 0) {
                        Text(
                            "≈ ${state.cardsToday} tarjetas hechas hoy",
                            color = TextoSecundario,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Text(
                    "Racha más larga: ${state.longestStreak} · método: ${r.method?.name?.lowercase() ?: "—"}" +
                        (settings?.lastSyncAtMs?.let { " · leído a las ${hhmm(it)}" } ?: ""),
                    color = TextoSecundario,
                    fontSize = 13.sp,
                )
                if (r.switchedToCounts) {
                    Text(
                        "AnkiDroid ya no acepta la búsqueda prop:rated; se usa el método de conteos.",
                        color = Oro,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        SecondaryButton(if (busy) "Leyendo…" else "Actualizar", ::refresh, enabled = !busy)
        TextButton(onClick = { AnkiIntents.openAnkiDroid(context) }) { Text("Abrir AnkiDroid", color = Hielo) }
    }
}

private fun flameText(flame: FlameState) = when (flame) {
    FlameState.APAGADA -> "¡Te falta tu racha de hoy!"
    FlameState.ENCENDIDA -> "¡Racha encendida! Ya estudiaste hoy."
    FlameState.COMPLETA -> "¡Terminaste todo por hoy!"
    FlameState.CONGELADA -> "Racha salvada con un congelador"
    FlameState.SIN_RACHA -> "Repasa hoy para empezar"
}

private fun hhmm(ms: Long): String =
    DateTimeFormatter.ofPattern("H:mm").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
