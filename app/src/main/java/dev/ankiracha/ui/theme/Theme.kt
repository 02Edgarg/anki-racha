package dev.ankiracha.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/** Esquema oscuro fijo con la paleta del diseño (sin color dinámico). */
private val Esquema = darkColorScheme(
    primary = Flama,
    onPrimary = FondoPantalla,
    secondary = Hielo,
    onSecondary = FondoPantalla,
    tertiary = Oro,
    background = FondoPantalla,
    onBackground = TextoPrincipal,
    surface = Fondo,
    onSurface = TextoPrincipal,
    surfaceVariant = Fondo,
    onSurfaceVariant = TextoSecundario,
    outline = Borde,
    error = ErrorSuave,
)

@Composable
fun AnkiRachaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Esquema, typography = Typography, content = content)
}
