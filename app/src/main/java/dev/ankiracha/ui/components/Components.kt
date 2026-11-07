package dev.ankiracha.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ankiracha.ui.theme.Borde
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.Exito
import dev.ankiracha.ui.theme.ExitoFondo
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario

val CardShape = RoundedCornerShape(20.dp)

/** Tarjeta oscura del diseño; [highlighted] le pone el borde naranja del paso actual. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    background: Color = Fondo,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(background)
            .then(if (highlighted) Modifier.border(1.5.dp, Flama, CardShape) else Modifier)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

enum class StepState { DONE, CURRENT, PENDING }

/** Fila de un paso: círculo con número o palomita, título y subtítulo. */
@Composable
fun StepHeader(number: Int, title: String, subtitle: String, state: StepState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val (bg, fg) = when (state) {
            StepState.DONE -> ExitoFondo to Exito
            StepState.CURRENT -> Flama to FondoPantalla
            StepState.PENDING -> Ceniza.copy(alpha = 0.5f) to TextoSecundario
        }
        Box(Modifier.size(44.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Text(
                if (state == StepState.DONE) "✓" else number.toString(),
                color = fg,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = TextoPrincipal, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(subtitle, color = TextoSecundario, fontSize = 14.sp)
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Flama,
            contentColor = FondoPantalla,
            disabledContainerColor = Ceniza.copy(alpha = 0.35f),
            disabledContentColor = TextoSecundario,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Borde),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = TextoPrincipal,
            disabledContentColor = TextoSecundario,
        ),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

/** Barras de progreso del encabezado ("Paso 2 de 4"). */
@Composable
fun StepBars(total: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i ->
            Box(
                Modifier
                    .width(24.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (i < current) Flama else Ceniza.copy(alpha = 0.6f)),
            )
        }
    }
}
