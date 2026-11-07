package dev.ankiracha.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ankiracha.container
import dev.ankiracha.data.anki.AnkiUnavailableException
import dev.ankiracha.data.anki.DeckInfo
import dev.ankiracha.data.anki.Decks
import dev.ankiracha.ui.StatusText
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.ErrorSuave
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Mazos incluidos. Lee el árbol de AnkiDroid; "Todos" deja que los mazos nuevos entren solos
 * sin guardar ninguna lista. Elegir un mazo incluye sus submazos.
 */
@Composable
fun DecksScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = context.container

    var decks by remember { mutableStateOf<List<DeckInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var all by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val current = c.settings.current().includedDecks
        try {
            val list = c.ankiSource.decks()
            decks = list
            all = current == null
            // Con "Todos", al apagarlo se parte de los mazos de primer nivel (lo mismo, explícito).
            selected = current?.intersect(list.map { it.id }.toSet())
                ?: list.filter { it.isTopLevel }.map { it.id }.toSet()
        } catch (e: AnkiUnavailableException) {
            error = StatusText.problem(e.status)?.title ?: "AnkiDroid no respondió"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(SettingsBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader("Mazos incluidos", onBack)
        Text(
            "La racha cuenta los repasos de estos mazos, y \"terminar todo\" mira sus pendientes. " +
                "Los días ya registrados no cambian.",
            color = TextoSecundario,
            fontSize = 14.sp,
        )

        val list = decks
        val err = error
        when {
            err != null -> Text(err, color = ErrorSuave, fontSize = 15.sp)
            list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Flama)
            }
            else -> {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fondo)) {
                    SwitchRow(
                        "Todos los mazos",
                        "Los mazos nuevos entran solos",
                        all,
                        onChange = { all = it },
                    )
                }
                if (!all) {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Fondo),
                    ) {
                        items(Decks.pickerRows(list, selected), key = { it.id }) { row ->
                            DeckRow(row) { selected = Decks.toggle(list, selected, row.id) }
                        }
                    }
                    if (selected.isEmpty()) {
                        Text("Elige al menos un mazo.", color = ErrorSuave, fontSize = 14.sp)
                    } else {
                        Text(
                            "Se cuentan: ${Decks.label(list, selected)}. Los mazos que crees después también entran.",
                            color = TextoSecundario,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                PrimaryButton(
                    if (saving) "Guardando…" else "Guardar",
                    onClick = {
                        saving = true
                        val choice = if (all) null else selected
                        c.appScope.launch(Dispatchers.Main.immediate) {
                            try {
                                c.actions.setDecks(choice, list)
                            } finally {
                                saving = false
                            }
                        }
                        onBack()
                    },
                    enabled = !saving && (all || selected.isNotEmpty()),
                )
            }
        }
    }
}

@Composable
private fun DeckRow(row: Decks.PickerRow, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !row.implied, onClick = onToggle)
            .padding(start = (8 + row.depth * 20).dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = row.checked,
            onCheckedChange = { onToggle() },
            enabled = !row.implied,
            colors = CheckboxDefaults.colors(
                checkedColor = Flama,
                uncheckedColor = Ceniza,
                checkmarkColor = TextoPrincipal,
                disabledCheckedColor = Flama.copy(alpha = 0.45f),
            ),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            row.shortName,
            color = if (row.implied) TextoSecundario else TextoPrincipal,
            fontSize = 16.sp,
            fontWeight = if (row.depth == 0) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text("${row.pending}", color = Hielo, fontSize = 14.sp)
    }
}
