package dev.ankiracha.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.ui.components.Card
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.components.SecondaryButton
import dev.ankiracha.ui.theme.ErrorSuave
import dev.ankiracha.ui.theme.Exito
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import kotlinx.coroutines.launch

/** Pantalla interna (solo debug) para la checklist del teléfono de la Fase 0. */
@Composable
fun DebugScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    var checks by remember { mutableStateOf<List<DebugProbe.Check>>(emptyList()) }
    var appLine by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun runProbe() {
        busy = true
        scope.launch {
            try {
                checks = DebugProbe(c.ankiSource).run()
            } finally {
                busy = false
            }
        }
    }

    fun forceClose() {
        busy = true
        scope.launch {
            try {
                val r = c.sync.sync(AnkiSync.Trigger.DEPURACION, forceRecheck = true)
                appLine = describe(r)
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(FondoPantalla)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row {
            TextButton(onClick = onBack) { Text("‹ Volver", color = Hielo) }
        }
        Text("Depuración", color = TextoPrincipal, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "Checklist de la Fase 0. Para probar \"API apagada\": desactívala en AnkiDroid, vuelve y corre las pruebas.",
            color = TextoSecundario,
            fontSize = 14.sp,
        )

        PrimaryButton(if (busy) "Corriendo…" else "Correr pruebas", ::runProbe, enabled = !busy)
        SecondaryButton("Sincronizar y revisar −1 y −2", ::forceClose, enabled = !busy)

        appLine?.let {
            Card { Text(it, color = TextoPrincipal, fontFamily = FontFamily.Monospace, fontSize = 13.sp) }
        }

        if (checks.isNotEmpty()) {
            Card {
                checks.forEach { check ->
                    Row {
                        val (mark, color) = when (check.ok) {
                            true -> "✓" to Exito
                            false -> "✗" to ErrorSuave
                            null -> "·" to TextoSecundario
                        }
                        Text(mark, color = color, fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.fillMaxWidth()) {
                            Text(check.label, color = TextoSecundario, fontSize = 13.sp)
                            Text(
                                check.value + (check.ms?.let { " · $it ms" } ?: ""),
                                color = TextoPrincipal,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
            SecondaryButton("Copiar resultado", { copy(context, DebugProbe.asText(checks) + (appLine?.let { "\n$it" } ?: "")) })
        }
    }
}

private fun describe(r: AnkiSync.SyncResult): String {
    if (!r.ok) return "Estado: ${r.status}"
    val rec = r.recompute ?: return "Sin recálculo"
    val s = rec.result.state
    return buildString {
        appendLine("Método: ${r.method}  ·  pendientes: ${r.pending}")
        appendLine("Hoy (día de Anki): ${s.today}  ·  flama: ${s.flame}")
        appendLine("Racha: ${s.streak}  ·  más larga: ${s.longestStreak}  ·  congeladores: ${s.freezers}")
        appendLine("Tarjetas hoy: ${s.cardsToday}")
        append("Revisados: ${r.recheckedDays.joinToString().ifEmpty { "ninguno" }}")
        if (rec.newEvents.isNotEmpty()) {
            append("\nEventos nuevos: " + rec.newEvents.joinToString { "${it.date} ${it.type}" })
        }
    }
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Anki Racha · depuración", text))
    Toast.makeText(context, "Copiado", Toast.LENGTH_SHORT).show()
}
