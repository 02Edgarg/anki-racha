package dev.ankiracha.ui.importer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.container
import dev.ankiracha.importer.ImportError
import dev.ankiracha.importer.ImportState
import dev.ankiracha.importer.ImportStep
import dev.ankiracha.importer.ImportSummary
import dev.ankiracha.ui.components.Card
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.components.SecondaryButton
import dev.ankiracha.ui.theme.Borde
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.ErrorSuave
import dev.ankiracha.ui.theme.Exito
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.Oro
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ES = Locale.forLanguageTag("es-MX")

/**
 * Importar historial (diseño, pantalla 7). Elige un respaldo con el selector del sistema,
 * muestra los cuatro pasos con su avance y, al terminar, el resumen.
 *
 * La importación corre en el scope de la app: salir de la pantalla no la detiene.
 */
@Composable
fun ImportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val controller = context.container.importer
    val state by controller.state.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.start(uri)
    }
    // .colpkg no tiene tipo MIME registrado: se aceptan todos y se valida el contenido.
    val pick = { picker.launch(arrayOf("*/*")) }

    val leave = {
        controller.clearFinished()
        onBack()
    }
    BackHandler(onBack = leave)

    Column(
        Modifier
            .fillMaxSize()
            .background(FondoPantalla)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "←",
                    color = TextoPrincipal,
                    fontSize = 26.sp,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = leave).padding(8.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Importar historial", color = TextoPrincipal, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "Arranca con tu racha real a partir de un respaldo de AnkiDroid. Solo se leen las fechas de tus repasos.",
                color = TextoSecundario,
                fontSize = 15.sp,
            )

            when (val s = state) {
                ImportState.Idle -> HowToExport()
                is ImportState.Running -> {
                    FileCard(s.fileName, onChange = null)
                    StepsCard(current = s.progress.step, fraction = s.progress.fraction)
                    StatsBox(null)
                }
                is ImportState.Done -> {
                    FileCard(s.summary.fileName, onChange = pick)
                    StepsCard(current = null, fraction = null)
                    StatsBox(s.summary)
                    SummaryNotes(s.summary)
                }
                is ImportState.Failed -> {
                    FileCard(s.fileName ?: "Respaldo", onChange = pick)
                    ErrorCard(s.error, s.technical)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "Los días ya registrados se combinan; los congelados se respetan.",
            color = TextoSecundario,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        when (val s = state) {
            ImportState.Idle -> PrimaryButton("Elegir respaldo", pick)
            is ImportState.Running -> SecondaryButton(
                if (s.progress.step == ImportStep.CALCULANDO) "Guardando…" else "Cancelar",
                controller::cancel,
                // Al guardar ya no se cancela: la fusión es segura de repetir, pero a medias confunde.
                enabled = s.progress.step != ImportStep.CALCULANDO,
            )
            is ImportState.Done -> PrimaryButton("Listo", leave)
            is ImportState.Failed -> PrimaryButton("Elegir otro archivo", pick)
        }
    }
}

@Composable
private fun HowToExport() {
    Card {
        Text("Cómo sacar el respaldo", color = TextoPrincipal, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        listOf(
            "En AnkiDroid, abre el menú ⋮ de la lista de mazos → Exportar.",
            "Elige «Colección» (.colpkg) y deja activado «Incluir programación».",
            "La multimedia no hace falta: sin ella el archivo es más chico y se importa más rápido.",
            "Guárdalo en el teléfono y elígelo aquí.",
        ).forEachIndexed { i, line ->
            Row {
                Text("${i + 1}.", color = Flama, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(22.dp))
                Text(line, color = TextoSecundario, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun FileCard(name: String, onChange: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fondo).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(FondoPantalla),
            contentAlignment = Alignment.Center,
        ) { ArchiveIcon() }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = TextoPrincipal,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Respaldo con progreso de programación", color = TextoSecundario, fontSize = 13.sp)
        }
        if (onChange != null) {
            TextButton(onClick = onChange) { Text("Cambiar", color = Flama, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** Caja de archivo dibujada a mano (sin depender de los íconos de Material). */
@Composable
private fun ArchiveIcon(color: Color = TextoSecundario) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        drawRoundRect(color, Offset(w * 0.08f, h * 0.12f), Size(w * 0.84f, h * 0.24f), CornerRadius(w * 0.06f), style = stroke)
        drawRoundRect(color, Offset(w * 0.16f, h * 0.36f), Size(w * 0.68f, h * 0.52f), CornerRadius(w * 0.06f), style = stroke)
        drawLine(color, Offset(w * 0.4f, h * 0.55f), Offset(w * 0.6f, h * 0.55f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

/** Lista de pasos. [current] `null` = todos terminados. */
@Composable
private fun StepsCard(current: ImportStep?, fraction: Float?) {
    Panel(verticalSpacing = 18) {
        ImportStep.entries.forEach { step ->
            val done = current == null || step.ordinal < current.ordinal
            val active = step == current
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                        when {
                            done -> Text("✓", color = Exito, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            active -> CircularProgressIndicator(Modifier.size(18.dp), color = Flama, strokeWidth = 2.5.dp)
                            else -> Box(Modifier.size(16.dp).border(1.5.dp, Ceniza, CircleShape))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        step.label,
                        color = if (done || active) TextoPrincipal else TextoSecundario,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (active && fraction != null) {
                        Text("${(fraction * 100).toInt()} %", color = Flama, fontSize = 14.sp)
                    }
                }
                if (active) {
                    Spacer(Modifier.height(10.dp))
                    val bar = Modifier.fillMaxWidth().padding(start = 36.dp).height(6.dp).clip(CircleShape)
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = bar,
                            color = Flama,
                            trackColor = Ceniza.copy(alpha = 0.5f),
                            drawStopIndicator = {},
                        )
                    } else {
                        LinearProgressIndicator(modifier = bar, color = Flama, trackColor = Ceniza.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(verticalSpacing: Int, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fondo).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing.dp),
    ) { content() }
}

/** "Al terminar verás" con guiones; con [summary], el resultado. */
@Composable
private fun StatsBox(summary: ImportSummary?) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Borde, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            if (summary == null) "AL TERMINAR VERÁS" else "RESULTADO",
            color = TextoSecundario,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
        )
        Row(Modifier.fillMaxWidth()) {
            Stat(summary?.daysImported, "días importados", TextoPrincipal, Modifier.weight(1f))
            Stat(summary?.currentStreak, "racha actual", Flama, Modifier.weight(1f))
            Stat(summary?.longestStreak, "racha más larga", Oro, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(value: Int?, label: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (value == null) {
            Box(Modifier.padding(vertical = 12.dp).width(14.dp).height(3.dp).clip(CircleShape).background(color))
        } else {
            Text(number(value.toLong()), color = color, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = TextoSecundario, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SummaryNotes(s: ImportSummary) {
    val lines = buildList {
        add(
            "${number(s.reviews)} repasos" +
                (s.firstDay?.let { " desde el ${date(it)}" } ?: "") +
                if (s.newDays > 0) " · ${number(s.newDays.toLong())} días nuevos" else " · sin días nuevos",
        )
        if (s.corrections > 0) add("Se corrigieron ${s.corrections} días cerrados con el historial.")
        if (s.freezers > 0) add("Congeladores: ${s.freezers} (se cuentan desde hoy, no de la historia importada).")
        if (!s.checkedWithAnkiDroid) {
            add("No se pudo leer AnkiDroid: los días después del ${s.lastDay?.let(::date) ?: "respaldo"} se revisarán en la siguiente lectura.")
        }
        if (s.futureDaysIgnored > 0) add("Se ignoraron ${s.futureDaysIgnored} días con fecha futura.")
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { Text(it, color = TextoSecundario, fontSize = 14.sp) }
        if (s.rolloverAdopted) {
            Text("Se usó la hora de corte de tu Anki: ${s.rolloverUsed}:00.", color = Hielo, fontSize = 14.sp)
        }
        if (s.rolloverMismatch) {
            Text(
                "Tu Anki cambia de día a las ${s.ankiRollover}:00 y Anki Racha a las ${s.rolloverUsed}:00. " +
                    "Iguálalas en Ajustes para que los días coincidan.",
                color = Oro,
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
private fun ErrorCard(error: ImportError, technical: String?) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Fondo).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(error.title, color = ErrorSuave, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(error.detail, color = TextoPrincipal.copy(alpha = 0.85f), fontSize = 15.sp)
        if (!technical.isNullOrBlank()) Text(technical, color = TextoSecundario, fontSize = 12.sp, maxLines = 3)
    }
}

private fun number(n: Long): String = String.format(ES, "%,d", n)

private fun date(d: LocalDate): String = DateTimeFormatter.ofPattern("d MMM yyyy", ES).format(d)
