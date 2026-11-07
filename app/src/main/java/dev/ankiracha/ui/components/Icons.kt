package dev.ankiracha.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Íconos de línea propios (24 × 24, trazo de 2). Se dibujan aquí para no depender de
 * material-icons, que Material 3 ya no trae por defecto. El color lo pone `Icon(tint = …)`.
 */
object AppIcons {

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx - r, y1 = cy)
        arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = cx + r, y1 = cy)
        close()
    }

    val Back: ImageVector = icon("atras") {
        moveTo(19f, 12f); lineTo(5f, 12f)
        moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
    }

    val ChevronRight: ImageVector = icon("chevron") {
        moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
    }

    val Download: ImageVector = icon("importar") {
        moveTo(12f, 4f); lineTo(12f, 15f)
        moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
        moveTo(5f, 20f); lineTo(19f, 20f)
    }

    val History: ImageVector = icon("historial") {
        circle(12f, 12f, 8.5f)
        moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15f, 14f)
    }

    val Trash: ImageVector = icon("borrar") {
        moveTo(4f, 7f); lineTo(20f, 7f)
        moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
        moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
        moveTo(10f, 11f); lineTo(10f, 16f)
        moveTo(14f, 11f); lineTo(14f, 16f)
    }

    val Bug: ImageVector = icon("depuracion") {
        moveTo(8f, 9f); lineTo(16f, 9f); lineTo(16f, 15f)
        arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 8f, y1 = 15f)
        close()
        moveTo(12f, 9f); lineTo(12f, 19f)
        moveTo(4f, 12f); lineTo(8f, 12f); moveTo(16f, 12f); lineTo(20f, 12f)
        moveTo(9f, 6f); lineTo(10.5f, 7.5f); moveTo(15f, 6f); lineTo(13.5f, 7.5f)
    }

    /** Engrane: aro con 8 dientes y círculo al centro. */
    val Gear: ImageVector = icon("ajustes") {
        circle(12f, 12f, 3f)
        circle(12f, 12f, 6.5f)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            moveTo(12f + 6.5f * cos(a).toFloat(), 12f + 6.5f * sin(a).toFloat())
            lineTo(12f + 9.5f * cos(a).toFloat(), 12f + 9.5f * sin(a).toFloat())
        }
    }
}
