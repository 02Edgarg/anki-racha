package dev.ankiracha.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ankiracha.container
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.ui.theme.Brasa
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.ErrorSuave
import dev.ankiracha.ui.theme.Exito
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import java.time.LocalDate

private const val LIMIT = 300

/** Historial de eventos de racha (sección 10), del más reciente al más viejo. */
@Composable
fun EventsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = LocalContext.current.container
    val flow = remember { c.streakRepository.recentEvents(LIMIT) }
    val events by flow.collectAsStateWithLifecycle<List<StreakEvent>?>(initialValue = null)
    val today = remember { LocalDate.now() }

    Column(
        Modifier
            .fillMaxSize()
            .background(SettingsBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader("Historial de eventos", onBack)
        val list = events
        when {
            list == null -> Unit
            list.isEmpty() -> Text(
                "Todavía no hay eventos. Aparecen al ganar, gastar o perder congeladores y cuando la racha se rompe.",
                color = TextoSecundario,
                fontSize = 15.sp,
            )
            else -> {
                Text(
                    if (list.size >= LIMIT) "Los últimos $LIMIT eventos." else "${list.size} eventos.",
                    color = TextoSecundario,
                    fontSize = 13.sp,
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list) { e -> EventItem(e, today) }
                }
            }
        }
    }
}

@Composable
private fun EventItem(e: StreakEvent, today: LocalDate) {
    val line = EventTexts.describe(e)
    val color = when (line.kind) {
        EventLine.Kind.GANADO -> Hielo
        EventLine.Kind.GASTADO -> Brasa
        EventLine.Kind.PERDIDO -> Ceniza
        EventLine.Kind.ROTA -> ErrorSuave
        EventLine.Kind.CORRECCION -> Exito
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .background(Fondo)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(line.title, color = TextoPrincipal, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(line.detail, color = TextoSecundario, fontSize = 13.sp)
        }
        Text(SettingsTexts.shortDate(e.date, today), color = TextoSecundario, fontSize = 13.sp)
    }
}
