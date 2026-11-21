package dev.ankiracha.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.R
import dev.ankiracha.container
import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiContract
import dev.ankiracha.data.anki.AnkiUnavailableException
import dev.ankiracha.importer.ImportState
import dev.ankiracha.isDebugBuild
import dev.ankiracha.ui.AnkiIntents
import dev.ankiracha.ui.StatusText
import dev.ankiracha.ui.UnusedAppWarning
import dev.ankiracha.ui.components.Card
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.components.SecondaryButton
import dev.ankiracha.ui.components.StepBars
import dev.ankiracha.ui.components.StepHeader
import dev.ankiracha.ui.components.StepState
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.InfoFondo
import dev.ankiracha.ui.theme.ErrorSuave
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import dev.ankiracha.work.WorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TOTAL_STEPS = 4

/**
 * Onboarding de 4 pasos (Fase 0, decisión 2): AnkiDroid instalado → API habilitada →
 * permiso → importar historial. "Continuar" se habilita al completar los cuatro.
 *
 * El paso 4 abre el importador ([onOpenImport]). En compilaciones debug se puede omitir: la
 * racha reciente se arma con `prop:rated` hacia atrás. En release es obligatorio.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, onOpenImport: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val source = c.ankiSource

    var installed by remember { mutableStateOf(source.isInstalled()) }
    var apiEnabled by remember { mutableStateOf(source.isApiEnabled()) }
    var permission by remember { mutableStateOf(source.hasPermission()) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var importSkipped by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val settings by c.settings.settings.collectAsStateWithLifecycle<Settings?>(initialValue = null)
    val imported = settings?.historyImported == true
    val importing = c.importer.state.collectAsStateWithLifecycle().value is ImportState.Running

    fun refresh() {
        installed = source.isInstalled()
        apiEnabled = source.isApiEnabled()
        permission = source.hasPermission()
    }
    // Al volver de AnkiDroid o de los ajustes del sistema.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh()
        permissionDenied = !granted
    }

    val done = listOf(installed, apiEnabled, permission, imported || importSkipped)
    val current = done.indexOfFirst { !it }.let { if (it == -1) TOTAL_STEPS else it } // 0..4
    fun state(i: Int) = when {
        done[i] -> StepState.DONE
        i == current -> StepState.CURRENT
        else -> StepState.PENDING
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(FondoPantalla)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StepBars(TOTAL_STEPS, minOf(current + 1, TOTAL_STEPS))
            Spacer(Modifier.weight(1f))
            Text("Paso ${minOf(current + 1, TOTAL_STEPS)} de $TOTAL_STEPS", color = TextoSecundario, fontSize = 15.sp)
        }

        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Fondo),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
            )
        }

        Text("Conecta con AnkiDroid", color = TextoPrincipal, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            "Anki Racha lee tus mazos directo en este teléfono. No usa internet ni AnkiWeb, y nunca modifica tus tarjetas.",
            color = TextoSecundario,
            fontSize = 16.sp,
        )

        // 1. AnkiDroid instalado
        Card(highlighted = state(0) == StepState.CURRENT) {
            StepHeader(
                1,
                "AnkiDroid instalado",
                if (installed) "Encontrado en este teléfono" else "No se encontró ${AnkiContract.PACKAGE}",
                state(0),
            )
            if (!installed) PrimaryButton("Instalar AnkiDroid ↗", { AnkiIntents.openPlayStore(context) })
        }

        // 2. API habilitada
        Card(highlighted = state(1) == StepState.CURRENT) {
            StepHeader(2, "Habilita la API de AnkiDroid", "AnkiDroid → Ajustes → Avanzado", state(1))
            if (!apiEnabled) {
                PrimaryButton(
                    "Abrir ajustes de AnkiDroid ↗",
                    { AnkiIntents.openAnkiDroidSettings(context) },
                    enabled = installed,
                )
            }
        }

        // 3. Permiso
        Card(highlighted = state(2) == StepState.CURRENT) {
            StepHeader(3, "Permite leer tus mazos", "Android te pedirá confirmar el permiso", state(2))
            if (!permission) {
                val enabled = installed && apiEnabled
                if (state(2) == StepState.CURRENT) {
                    PrimaryButton("Conceder permiso", { permissionLauncher.launch(AnkiContract.PERMISSION) }, enabled)
                } else {
                    SecondaryButton("Conceder permiso", { permissionLauncher.launch(AnkiContract.PERMISSION) }, enabled)
                }
                if (permissionDenied) {
                    Text(
                        "Si Android ya no muestra el aviso, actívalo en los ajustes de la app: Permisos → Anki Racha.",
                        color = TextoSecundario,
                        fontSize = 14.sp,
                    )
                    TextButton(onClick = { AnkiIntents.openOwnAppSettings(context) }) {
                        Text("Abrir ajustes de Anki Racha", color = Hielo)
                    }
                }
            }
        }

        // 4. Importar historial
        Card(highlighted = state(3) == StepState.CURRENT) {
            StepHeader(
                4,
                "Importa tu historial",
                when {
                    imported -> "Historial importado"
                    importing -> "Importando…"
                    importSkipped -> "Omitido: la racha reciente se lee de AnkiDroid"
                    else -> "Desde un respaldo .colpkg de AnkiDroid"
                },
                state(3),
            )
            if (!imported && !importSkipped) {
                val label = if (importing) "Ver avance" else "Elegir respaldo"
                if (state(3) == StepState.CURRENT) {
                    PrimaryButton(label, onOpenImport)
                } else {
                    SecondaryButton(label, onOpenImport, enabled = permission)
                }
                if (context.isDebugBuild && !importing) {
                    TextButton(onClick = { importSkipped = true }) {
                        Text("Omitir por ahora (solo debug)", color = Hielo)
                    }
                }
            }
        }

        // Consejo
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(InfoFondo).padding(16.dp),
        ) {
            Text("ⓘ", color = Hielo, fontSize = 18.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                "Consejo: activa también la sincronización automática en AnkiDroid si a veces estudias en la computadora.",
                color = TextoPrincipal.copy(alpha = 0.85f),
                fontSize = 15.sp,
            )
        }

        UnusedAppWarning()

        error?.let { Text(it, color = ErrorSuave, fontSize = 14.sp) }

        Spacer(Modifier.height(4.dp))
        if (busy) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(12.dp))
                Text("Leyendo tu racha…", color = TextoSecundario, modifier = Modifier.align(Alignment.CenterVertically))
            }
        } else {
            PrimaryButton(
                "Continuar",
                onClick = {
                    busy = true
                    error = null
                    // En appScope: al terminar, la pantalla cambia sola y su propio scope se cancelaría.
                    c.appScope.launch(Dispatchers.Main) {
                        try {
                            val result = c.sync.finishOnboarding()
                            if (result.ok) {
                                WorkScheduler.ensureScheduled(context, c.settings.current())
                                onDone()
                            } else {
                                error = StatusText.problem(result.status)?.title
                            }
                        } catch (e: AnkiUnavailableException) {
                            error = StatusText.problem(e.status)?.title ?: "AnkiDroid no respondió"
                        } catch (e: Exception) {
                            error = "No se pudo leer AnkiDroid: ${e.message}"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = done.all { it },
            )
        }
    }
}
