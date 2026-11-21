package dev.ankiracha.ui.settings

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.RulesChange
import dev.ankiracha.data.RulesImpact
import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiContract
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.isDebugBuild
import dev.ankiracha.text.Plurals
import dev.ankiracha.ui.AnkiIntents
import dev.ankiracha.ui.StatusText
import dev.ankiracha.ui.UnusedAppWarning
import dev.ankiracha.ui.components.AppIcons
import dev.ankiracha.ui.theme.Borde
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.ErrorSuave
import dev.ankiracha.ui.theme.Exito
import dev.ankiracha.ui.theme.ExitoFondo
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.InfoFondo
import dev.ankiracha.ui.theme.Oro
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import dev.ankiracha.work.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Ajustes (sección 10, diseño pantalla 8). Cada cambio se guarda al momento con
 * [dev.ankiracha.data.SettingsActions]; las acciones corren en el scope de la app para que
 * salir de la pantalla no las corte a la mitad.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDecks: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenEvents: () -> Unit,
    onOpenDebug: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = context.container
    val actions = c.actions
    val settings by c.settings.settings.collectAsStateWithLifecycle<Settings?>(initialValue = null)
    val latest by c.sync.latest.collectAsStateWithLifecycle()
    val s = settings ?: return

    var testing by remember { mutableStateOf(false) }
    var rulesBusy by remember { mutableStateOf(false) }
    // Solo se pone en gris si el recálculo tarda: los normales duran milisegundos y
    // atenuar la sección cada vez se ve como un parpadeo. Mientras, los toques se ignoran.
    var rulesSlow by remember { mutableStateOf(false) }
    LaunchedEffect(rulesBusy) {
        if (rulesBusy) {
            delay(400)
            rulesSlow = true
        } else {
            rulesSlow = false
        }
    }
    var pendingRules by remember { mutableStateOf<Pair<RulesImpact, (Settings) -> Settings>?>(null) }
    var showRollover by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var editCap by remember { mutableStateOf(false) }
    var editMilestone by remember { mutableStateOf(false) }
    var notifDenied by remember { mutableStateOf(false) }

    /** En el scope de la app: salir de la pantalla no corta un recálculo a la mitad. */
    fun inApp(block: suspend () -> Unit) {
        c.appScope.launch(Dispatchers.Main.immediate) { block() }
    }

    fun test() {
        if (testing) return
        testing = true
        inApp {
            try {
                c.sync.sync(AnkiSync.Trigger.APP)
            } finally {
                testing = false
            }
        }
    }

    fun changeRules(transform: (Settings) -> Settings) {
        if (rulesBusy) return
        rulesBusy = true
        inApp {
            try {
                val r = actions.changeRules(confirmed = false, transform = transform)
                if (r is RulesChange.NeedsConfirm) pendingRules = r.impact to transform
            } finally {
                rulesBusy = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        test()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifDenied = !granted
        if (granted) inApp { actions.setReminder(true, s.reminderHour, s.reminderMinute) }
    }

    fun setReminderEnabled(on: Boolean) {
        if (on && !Reminders.canNotify(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        notifDenied = false
        inApp { actions.setReminder(on, s.reminderHour, s.reminderMinute) }
    }

    fun pickReminderTime() {
        TimePickerDialog(
            context,
            { _, h, m -> inApp { actions.setReminder(s.reminderEnabled, h, m) } },
            s.reminderHour,
            s.reminderMinute,
            true,
        ).show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(SettingsBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        ScreenHeader("Ajustes", onBack)

        // ---------- Conexión ----------
        val status = latest?.status ?: s.lastStatus
        val conn = SettingsTexts.connection(status, s.lastSyncAtMs, Instant.now(), ZoneId.systemDefault())
        ConnectionCard(conn, testing, onTest = ::test)
        if (status != null && status != AnkiStatus.OK) {
            StatusText.problem(status)?.let { problem ->
                TextButton(onClick = {
                    when (status) {
                        AnkiStatus.NOT_INSTALLED -> AnkiIntents.openPlayStore(context)
                        AnkiStatus.API_DISABLED -> AnkiIntents.openAnkiDroidSettings(context)
                        AnkiStatus.NO_PERMISSION -> permissionLauncher.launch(AnkiContract.PERMISSION)
                        else -> AnkiIntents.openAnkiDroid(context)
                    }
                }) { Text(problem.action + " ›", color = Hielo) }
            }
        }
        UnusedAppWarning()

        // ---------- Día de Anki ----------
        SettingsGroup("Día de Anki") {
            ValueRow(
                "Hora de corte",
                "Debe coincidir con la de Anki",
                SettingsTexts.hour(s.rolloverHour),
                onClick = { showRollover = true },
            )
            val ankiHour = s.ankiRolloverHint
            val hint = SettingsTexts.rolloverHint(s)
            if (hint != null && ankiHour != null) {
                HintRow(hint, action = "Usar ${SettingsTexts.hour(ankiHour)}") {
                    inApp { actions.setRollover(ankiHour) }
                }
            }
            RowDivider()
            ValueRow(
                "Mazos incluidos",
                "Los mazos nuevos entran solos",
                decksValue(s),
                onClick = onOpenDecks,
                valueColor = TextoSecundario,
                chevron = true,
            )
        }

        // ---------- Congeladores ----------
        SettingsGroup("Congeladores") {
            StepperRow(
                "Tope acumulado",
                "De 1 a 20, o sin tope",
                SettingsTexts.capValue(s.freezerCap),
                onMinus = { changeRules { it.copy(freezerCap = SettingsTexts.capDown(it.freezerCap)) } },
                onPlus = { changeRules { it.copy(freezerCap = SettingsTexts.capUp(it.freezerCap)) } },
                minusEnabled = s.freezerCap != 1,
                plusEnabled = s.freezerCap != null,
                enabled = !rulesSlow,
                onValueClick = { editCap = true },
            )
            RowDivider()
            StepperRow(
                "Días por hito",
                SettingsTexts.milestoneSubtitle(s.milestoneDays),
                s.milestoneDays.toString(),
                onMinus = { changeRules { it.copy(milestoneDays = (it.milestoneDays - 1).coerceAtLeast(1)) } },
                onPlus = {
                    changeRules { it.copy(milestoneDays = (it.milestoneDays + 1).coerceAtMost(SettingsTexts.MILESTONE_MAX)) }
                },
                minusEnabled = s.milestoneDays > 1,
                plusEnabled = s.milestoneDays < SettingsTexts.MILESTONE_MAX,
                enabled = !rulesSlow,
                onValueClick = { editMilestone = true },
            )
            RowDivider()
            SwitchRow(
                "Congelador por terminar todo",
                "Nuevas, aprendizaje y repaso en 0",
                s.completeBonus,
                onChange = { on -> changeRules { it.copy(completeBonus = on) } },
                enabled = !rulesSlow,
            )
        }

        // ---------- Pantalla de toque ----------
        SettingsGroup("Pantalla de toque") {
            TapDurationRow(s.tapDurationMs) { ms -> inApp { actions.setTapDuration(ms) } }
        }

        // ---------- Señales y avisos ----------
        SettingsGroup("Señales y avisos") {
            SwitchRow(
                "Marcar hoy a mano",
                "Mantén presionado el widget para marcar hoy",
                s.manualSignal,
                onChange = { on -> inApp { actions.setManualSignal(on) } },
            )
            RowDivider()
            SwitchRow(
                "Aviso si la flama sigue apagada",
                "A las ${SettingsTexts.time(s.reminderHour, s.reminderMinute)}" +
                    if (s.reminderEnabled) " · toca para cambiar" else "",
                s.reminderEnabled,
                onChange = ::setReminderEnabled,
                onSubtitleClick = if (s.reminderEnabled) ::pickReminderTime else null,
            )
            if (notifDenied) {
                HintRow("Android no dio permiso para notificar.", action = "Abrir ajustes de la app") {
                    AnkiIntents.openOwnAppSettings(context)
                }
            }
        }

        // ---------- Datos ----------
        SettingsGroup("Datos") {
            SettingRow(
                "Importar historial",
                SettingsTexts.lastImport(s.lastImportAtMs, ZoneId.systemDefault(), LocalDate.now()),
                onClick = onOpenImport,
                leading = AppIcons.Download,
            ) { Chevron() }
            RowDivider()
            SettingRow("Historial de eventos", onClick = onOpenEvents, leading = AppIcons.History) { Chevron() }
            RowDivider()
            SettingRow(
                "Restablecer datos",
                onClick = { showReset = true },
                leading = AppIcons.Trash,
                titleColor = ErrorSuave,
            )
            if (context.isDebugBuild) {
                RowDivider()
                SettingRow("Depuración", "Solo en compilaciones debug", onClick = onOpenDebug, leading = AppIcons.Bug) {
                    Chevron()
                }
            }
        }

        Text(
            "Anki Racha · funciona sin internet",
            color = TextoSecundario,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    }

    // ---------- Diálogos ----------

    if (editCap) {
        NumberDialog(
            title = "Tope de congeladores",
            initial = s.freezerCap,
            min = 1,
            max = SettingsTexts.CAP_MAX,
            unlimitedLabel = "Sin tope",
            unit = { Plurals.of(it, "congelador", "congeladores") },
            onConfirm = { cap ->
                editCap = false
                changeRules { it.copy(freezerCap = cap) }
            },
            onDismiss = { editCap = false },
        )
    }

    if (editMilestone) {
        NumberDialog(
            title = "Días por hito",
            initial = s.milestoneDays,
            min = 1,
            max = SettingsTexts.MILESTONE_MAX,
            unit = { Plurals.of(it, "día de racha", "días de racha") },
            onConfirm = { days ->
                editMilestone = false
                if (days != null) changeRules { it.copy(milestoneDays = days) }
            },
            onDismiss = { editMilestone = false },
        )
    }

    if (showRollover) {
        RolloverDialog(
            current = s.rolloverHour,
            ankiHour = s.ankiRolloverHint,
            onPick = { h ->
                showRollover = false
                inApp { actions.setRollover(h) }
            },
            onDismiss = { showRollover = false },
        )
    }

    pendingRules?.let { (impact, transform) ->
        AlertDialog(
            onDismissRequest = { pendingRules = null },
            containerColor = Fondo,
            title = { Text("Tu racha bajaría", color = TextoPrincipal) },
            text = { Text(SettingsTexts.impactText(impact), color = TextoSecundario) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRules = null
                    inApp { actions.changeRules(confirmed = true, transform = transform) }
                }) { Text("Aplicar", color = Flama) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRules = null }) { Text("Cancelar", color = TextoPrincipal) }
            },
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            containerColor = Fondo,
            title = { Text(SettingsTexts.RESET_TITLE, color = TextoPrincipal) },
            text = { Text(SettingsTexts.RESET_TEXT, color = TextoSecundario) },
            confirmButton = {
                TextButton(onClick = {
                    showReset = false
                    // La app vuelve sola al onboarding cuando `onboarded` pasa a false.
                    inApp { actions.reset() }
                }) { Text("Restablecer", color = ErrorSuave) }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) { Text("Cancelar", color = TextoPrincipal) }
            },
        )
    }
}

@Composable
private fun Chevron() {
    androidx.compose.material3.Icon(
        AppIcons.ChevronRight,
        contentDescription = null,
        tint = TextoSecundario,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun ConnectionCard(conn: SettingsTexts.Connection, testing: Boolean, onTest: () -> Unit) {
    val accent = if (conn.ok) Exito else Oro
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (conn.ok) ExitoFondo else InfoFondo)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(conn.title, color = TextoPrincipal, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(conn.subtitle, color = TextoSecundario, fontSize = 13.sp, lineHeight = 17.sp)
        }
        if (testing) {
            CircularProgressIndicator(Modifier.padding(start = 8.dp).size(20.dp), color = accent, strokeWidth = 2.dp)
        } else {
            Text(
                "Probar",
                color = accent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onTest).padding(8.dp),
            )
        }
    }
}

/** Aviso pequeño dentro de un grupo, con una acción opcional. */
@Composable
private fun HintRow(text: String, action: String?, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 12.dp)) {
        Text(text, color = Oro, fontSize = 13.sp, lineHeight = 17.sp)
        if (action != null) {
            Text(
                action,
                color = Hielo,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAction).padding(vertical = 6.dp),
            )
        }
    }
}

/** Duración de 0 a 3 s en pasos de 0,1 s; se guarda al soltar. */
@Composable
private fun TapDurationRow(currentMs: Int, onSave: (Int) -> Unit) {
    var value by remember { mutableFloatStateOf(currentMs / 1000f) }
    LaunchedEffect(currentMs) { value = currentMs / 1000f }
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Duración antes de abrir AnkiDroid",
                color = TextoPrincipal,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(SettingsTexts.seconds((value * 1000).toInt()), color = Flama, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onSave((value * 1000).toInt()) },
            valueRange = 0f..3f,
            steps = 29,
            colors = SliderDefaults.colors(
                thumbColor = TextoPrincipal,
                activeTrackColor = Flama,
                inactiveTrackColor = Ceniza,
                activeTickColor = Flama.copy(alpha = 0f),
                inactiveTickColor = Ceniza.copy(alpha = 0f),
            ),
        )
        Row {
            Text("0 s", color = TextoSecundario, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("3 s", color = TextoSecundario, fontSize = 12.sp)
        }
        if (value == 0f) {
            Text("Con 0 s se abre AnkiDroid directo, sin animación.", color = TextoSecundario, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RolloverDialog(current: Int, ankiHour: Int?, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Fondo,
        title = { Text("Hora de corte", color = TextoPrincipal) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Debe ser la misma que en Anki (Preferencias → Revisión → El día siguiente comienza a las). " +
                        "Los días ya cerrados no cambian.",
                    color = TextoSecundario,
                    fontSize = 14.sp,
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items((0..23).toList()) { h ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (h == current) Borde else FondoPantalla.copy(alpha = 0f))
                                .clickable { onPick(h) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                SettingsTexts.hour(h),
                                color = if (h == current) Flama else TextoPrincipal,
                                fontSize = 16.sp,
                                fontWeight = if (h == current) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            if (h == ankiHour) Text("la de tu Anki", color = Hielo, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar", color = TextoPrincipal) }
        },
    )
}

/** Etiqueta corta de la selección de mazos para la fila de Ajustes. */
internal fun decksValue(s: Settings): String {
    val included = s.includedDecks ?: return "Todos"
    return s.includedDecksLabel ?: Plurals.count(included.size, "mazo", "mazos")
}
