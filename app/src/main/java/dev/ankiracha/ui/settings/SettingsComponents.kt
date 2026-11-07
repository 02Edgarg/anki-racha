package dev.ankiracha.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import dev.ankiracha.ui.theme.ErrorSuave
import kotlin.math.roundToInt
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ankiracha.ui.components.AppIcons
import dev.ankiracha.ui.theme.Borde
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario

private val GroupShape = RoundedCornerShape(18.dp)

/** Encabezado en versalitas ("DÍA DE ANKI") y una tarjeta con renglones separados. */
@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title.uppercase(),
            color = TextoSecundario,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            Modifier.fillMaxWidth().clip(GroupShape).background(Fondo),
            content = content,
        )
    }
}

@Composable
fun RowDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Borde))
}

/** Renglón base: título y subtítulo a la izquierda, [trailing] a la derecha. */
@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    titleColor: Color = TextoPrincipal,
    leading: ImageVector? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, contentDescription = null, tint = titleColor, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) titleColor else TextoSecundario,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Text(subtitle, color = TextoSecundario, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

/** Valor en color a la derecha ("4:00", "Todos ›"). */
@Composable
fun ValueRow(
    title: String,
    subtitle: String?,
    value: String,
    onClick: () -> Unit,
    valueColor: Color = Flama,
    chevron: Boolean = false,
) {
    SettingRow(title, subtitle, onClick = onClick) {
        Text(
            value,
            color = valueColor,
            fontSize = 17.sp,
            fontWeight = if (chevron) FontWeight.Normal else FontWeight.SemiBold,
        )
        if (chevron) {
            Spacer(Modifier.width(6.dp))
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextoSecundario, modifier = Modifier.size(18.dp))
        }
    }
}

/** "−  5  +" del diseño. */
@Composable
fun StepperRow(
    title: String,
    subtitle: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
    enabled: Boolean = true,
    /** Toque en el número: abre [NumberDialog] para elegir el valor de una vez. */
    onValueClick: (() -> Unit)? = null,
) {
    SettingRow(title, subtitle, enabled = enabled) {
        StepButton("−", onMinus, enabled && minusEnabled)
        Text(
            value,
            color = Hielo,
            fontSize = if (value.length > 3) 14.sp else 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(if (onValueClick != null && enabled) Modifier.clickable(onClick = onValueClick) else Modifier)
                .widthIn(min = 44.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
        )
        StepButton("+", onPlus, enabled && plusEnabled)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit, enabled: Boolean) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) Borde else Borde.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) TextoPrincipal else TextoSecundario, fontSize = 18.sp)
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    onSubtitleClick: (() -> Unit)? = null,
) {
    SettingRow(title, subtitle, onClick = onSubtitleClick ?: { onChange(!checked) }, enabled = enabled) {
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Flama,
                checkedBorderColor = Flama,
                uncheckedThumbColor = TextoSecundario,
                uncheckedTrackColor = Ceniza.copy(alpha = 0.6f),
                uncheckedBorderColor = Ceniza,
            ),
        )
    }
}

/** Punto de color del estado de conexión. */
@Composable
fun StatusDot(color: Color) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
}

/** Encabezado de pantalla con flecha de regreso (mismo estilo que el importador). */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.clip(CircleShape).clickable(onClick = onBack).padding(8.dp),
        ) {
            Icon(AppIcons.Back, contentDescription = "Volver", tint = TextoPrincipal, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(title, color = TextoPrincipal, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    }
}

/** Fondo común de las pantallas de ajustes. */
val SettingsBackground = FondoPantalla

/**
 * Elegir un número de una vez: barra y campo con teclado numérico, sincronizados. Con
 * [unlimitedLabel] aparece además la opción "sin tope" (devuelve `null`).
 */
@Composable
fun NumberDialog(
    title: String,
    initial: Int?,
    min: Int,
    max: Int,
    unlimitedLabel: String? = null,
    unit: (Int) -> String = { "" },
    onConfirm: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var unlimited by remember { mutableStateOf(initial == null && unlimitedLabel != null) }
    var value by remember { mutableIntStateOf((initial ?: max).coerceIn(min, max)) }
    // Empieza con el número seleccionado: al escribir se reemplaza.
    var field by remember { mutableStateOf(value.toString().let { TextFieldValue(it, TextRange(0, it.length)) }) }
    val parsed = SettingsTexts.parseNumber(field.text, min, max)
    val focus = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Fondo,
        title = { Text(title, color = TextoPrincipal) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = if (unlimited) TextFieldValue("") else field,
                        onValueChange = { new ->
                            val digits = new.text.filter(Char::isDigit).take(3)
                            field = TextFieldValue(digits, TextRange(digits.length))
                            SettingsTexts.parseNumber(digits, min, max)?.let { value = it }
                        },
                        enabled = !unlimited,
                        singleLine = true,
                        isError = !unlimited && parsed == null,
                        placeholder = {
                            if (unlimited) Text("∞", color = TextoSecundario, fontSize = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (unlimited) onConfirm(null) else parsed?.let(onConfirm)
                        }),
                        textStyle = TextStyle(color = Hielo, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Flama,
                            unfocusedBorderColor = Ceniza,
                            cursorColor = Flama,
                        ),
                        modifier = Modifier.width(110.dp).focusRequester(focus),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (unlimited) unlimitedLabel.orEmpty() else unit(value),
                        color = TextoSecundario,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    if (!unlimited && parsed == null) "Escribe un número de $min a $max." else "De $min a $max.",
                    color = if (!unlimited && parsed == null) ErrorSuave else TextoSecundario,
                    fontSize = 13.sp,
                )
                Slider(
                    // Sin tope: la barra se ve al máximo.
                    value = if (unlimited) max.toFloat() else value.toFloat(),
                    onValueChange = {
                        value = it.roundToInt().coerceIn(min, max)
                        field = TextFieldValue(value.toString(), TextRange(value.toString().length))
                    },
                    valueRange = min.toFloat()..max.toFloat(),
                    enabled = !unlimited,
                    colors = SliderDefaults.colors(
                        thumbColor = TextoPrincipal,
                        activeTrackColor = Flama,
                        inactiveTrackColor = Ceniza,
                        activeTickColor = Flama.copy(alpha = 0f),
                        inactiveTickColor = Ceniza.copy(alpha = 0f),
                    ),
                )
                if (unlimitedLabel != null) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { unlimited = !unlimited },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(unlimitedLabel, color = TextoPrincipal, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = unlimited,
                            onCheckedChange = { unlimited = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Flama,
                                checkedBorderColor = Flama,
                                uncheckedThumbColor = TextoSecundario,
                                uncheckedTrackColor = Ceniza.copy(alpha = 0.6f),
                                uncheckedBorderColor = Ceniza,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (unlimited) onConfirm(null) else parsed?.let(onConfirm) },
                enabled = unlimited || parsed != null,
            ) { Text("Aplicar", color = if (unlimited || parsed != null) Flama else TextoSecundario) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = TextoPrincipal) }
        },
    )
    // Abre con el teclado listo.
    LaunchedEffect(Unit) { if (!unlimited) runCatching { focus.requestFocus() } }
}
