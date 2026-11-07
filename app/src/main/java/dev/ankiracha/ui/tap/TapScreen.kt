package dev.ankiracha.ui.tap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import dev.ankiracha.R
import dev.ankiracha.ui.components.PrimaryButton
import dev.ankiracha.ui.theme.Borde
import dev.ankiracha.ui.theme.Brasa
import dev.ankiracha.ui.theme.Ceniza
import dev.ankiracha.ui.theme.Flama
import dev.ankiracha.ui.theme.Fondo
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.Oro
import dev.ankiracha.ui.theme.TextoPrincipal
import dev.ankiracha.ui.theme.TextoSecundario
import dev.ankiracha.widget.FreezerSlot
import kotlinx.coroutines.delay

/**
 * Pantalla de toque del diseño ("+1 día de racha", "Congelador ganado"). Reproduce las
 * escenas de [TapModel] una tras otra y llama a [onDone] al terminar o al tocar en
 * cualquier parte. En error no avanza sola: muestra el botón de la solución.
 */
@Composable
fun TapScreen(
    model: TapModel,
    onDone: () -> Unit,
    onFix: () -> Unit,
    onClose: () -> Unit,
) {
    val isError = model.exit is TapExit.Fix
    var index by remember { mutableIntStateOf(0) }
    var elapsed by remember { mutableIntStateOf(0) }

    if (!isError) {
        LaunchedEffect(model) {
            // Avanza escena por escena; el progreso se actualiza ~30 veces por segundo.
            for ((i, scene) in model.scenes.withIndex()) {
                index = i
                val start = elapsed
                val duration = scene.durationMs ?: 0
                var t = 0
                while (t < duration) {
                    delay(TICK_MS)
                    t = (t + TICK_MS.toInt()).coerceAtMost(duration)
                    elapsed = start + t
                }
            }
            onDone()
        }
    }

    val scene = model.scenes.getOrNull(index) ?: return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoPantalla)
            .then(
                if (isError) Modifier
                else Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDone,
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        AnimatedContent(
            targetState = scene,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "escena",
            modifier = Modifier.fillMaxSize(),
        ) { s ->
            SceneContent(s, model.stats)
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isError) {
                val exit = model.exit as TapExit.Fix
                PrimaryButton(exit.action, onClick = onFix, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text(
                    "Cerrar",
                    color = TextoSecundario,
                    fontSize = 16.sp,
                    modifier = Modifier.clickable(onClick = onClose).padding(12.dp),
                )
            } else {
                val total = model.totalMs.coerceAtLeast(1)
                ProgressBar(elapsed / total.toFloat(), accentColor(scene.accent))
                Spacer(Modifier.height(16.dp))
                Text("Abriendo AnkiDroid…", color = TextoSecundario, fontSize = 16.sp)
                Spacer(Modifier.height(18.dp))
                Text("Toca para saltar", color = TextoPrincipal, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private const val TICK_MS = 33L

@Composable
private fun SceneContent(scene: TapScene, stats: TapStats?) {
    Column(
        modifier = Modifier.fillMaxSize().padding(bottom = 140.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            scene.chip?.let { ChipView(it) }
        }
        Spacer(Modifier.height(16.dp))
        TapLottie(scene.anim, Modifier.size(240.dp))
        Spacer(Modifier.height(12.dp))
        scene.number?.let { n ->
            Text(
                n.toString(),
                color = numberColor(scene.accent),
                fontSize = 88.sp,
                lineHeight = 88.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif,
            )
            Text(
                "DÍAS DE RACHA",
                color = TextoSecundario,
                fontSize = 15.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(18.dp))
        }
        Text(
            scene.headline,
            color = TextoPrincipal,
            fontSize = if (scene.number == null) 32.sp else 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = if (scene.number == null) 38.sp else 30.sp,
        )
        scene.body?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = TextoSecundario, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 23.sp)
        }
        if (scene.showStats && stats != null) {
            Spacer(Modifier.height(22.dp))
            StatsRow(stats)
        }
        scene.footer?.let {
            Spacer(Modifier.height(18.dp))
            Text(it, color = Oro, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun TapLottie(anim: TapAnim, modifier: Modifier = Modifier) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(rawRes(anim)))
    val progress by animateLottieCompositionAsState(
        composition,
        iterations = if (anim.loops) LottieConstants.IterateForever else 1,
    )
    LottieAnimation(composition, { progress }, modifier = modifier)
}

/** Recurso de cada animación; los JSON salen de `tools/gen_lottie.py`. */
fun rawRes(anim: TapAnim): Int = when (anim) {
    TapAnim.FLAME_OUT -> R.raw.tap_flame_out
    TapAnim.FLAME_LIT -> R.raw.tap_flame_lit
    TapAnim.FLAME_COMPLETE -> R.raw.tap_flame_complete
    TapAnim.FLAME_FROZEN -> R.raw.tap_flame_frozen
    TapAnim.FLAME_NONE -> R.raw.tap_flame_none
    TapAnim.IGNITE -> R.raw.tap_ignite
    TapAnim.FREEZER_EARNED -> R.raw.tap_freezer_earned
    TapAnim.FREEZER_LOST -> R.raw.tap_freezer_lost
    TapAnim.FREEZER_SPENT -> R.raw.tap_freezer_spent
    TapAnim.STREAK_BROKEN -> R.raw.tap_streak_broken
    TapAnim.STREAK_RESTORED -> R.raw.tap_streak_restored
    TapAnim.ERROR -> R.raw.tap_error
}

@Composable
private fun ChipView(chip: Chip) {
    val color = accentColor(chip.accent)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(chipGlyph(chip.icon), color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Text(chip.text, color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun chipGlyph(icon: ChipIcon) = when (icon) {
    ChipIcon.ARRIBA -> "↑"
    ChipIcon.COPO -> "✳"
    ChipIcon.ESCUDO -> "❄"
    ChipIcon.ALERTA -> "!"
    ChipIcon.REPARAR -> "↺"
}

@Composable
private fun StatsRow(stats: TapStats) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        StatCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                stats.slots.forEach { Cube(it) }
                stats.overflow?.let { Text(it, color = Hielo, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Text(stats.freezerText, color = TextoSecundario, fontSize = 15.sp)
        }
        stats.cardsValue?.let { value ->
            StatCard {
                Text(value, color = TextoPrincipal, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(stats.cardsLabel, color = TextoSecundario, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun StatCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Fondo)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** Cubito de congelador: lleno, ganado hoy (borde dorado) o hueco. */
@Composable
fun Cube(slot: FreezerSlot, size: Int = 22) {
    val shape = RoundedCornerShape((size * 0.27f).dp)
    val base = Modifier.size(size.dp).clip(shape)
    when (slot) {
        FreezerSlot.VACIO -> Box(base.border(1.5.dp, Borde, shape))
        FreezerSlot.LLENO, FreezerSlot.NUEVO -> Box(
            base
                .background(Hielo)
                .then(if (slot == FreezerSlot.NUEVO) Modifier.border(2.dp, Oro, shape) else Modifier),
        ) {
            // Brillo del diseño: rayita clara arriba a la izquierda.
            Box(
                Modifier
                    .padding(start = (size * 0.2f).dp, top = (size * 0.2f).dp)
                    .size(width = (size * 0.3f).dp, height = (size * 0.1f).dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape)
            .background(Fondo),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(5.dp)
                .clip(CircleShape)
                .background(color),
        )
    }
}

fun accentColor(accent: Accent): Color = when (accent) {
    Accent.FLAMA -> Flama
    Accent.ORO -> Oro
    Accent.HIELO -> Hielo
    Accent.CENIZA -> Ceniza
    Accent.BRASA -> Brasa
}

/** El número gris del diseño es más claro que la ceniza para que se lea. */
private fun numberColor(accent: Accent): Color = when (accent) {
    Accent.CENIZA -> Color(0xFFD5D7DE)
    else -> accentColor(accent)
}
