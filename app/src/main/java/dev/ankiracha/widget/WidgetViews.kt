package dev.ankiracha.widget

import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import dev.ankiracha.R
import dev.ankiracha.text.Plurals

/**
 * Traduce un [WidgetModel] a RemoteViews. No lee datos ni decide nada: todo lo que cambia
 * con el estado ya viene resuelto en el modelo.
 *
 * Cada layout tiene solo las vistas de su tamaño; aplicar una acción a una vista que no
 * existe hace que el lanzador muestre "No se pudo cargar el widget", así que cada tamaño
 * toca únicamente sus ids.
 */
object WidgetViews {

    /** Tamaños mínimos (dp) de cada layout para el mapa responsivo de Android 12+. */
    private val COMPACTO_MIN = SizeF(100f, 40f)
    private val NORMAL_MIN = SizeF(100f, WidgetSize.COMPACTO_MAX_HEIGHT_DP)
    private val AMPLIO_MIN = SizeF(WidgetSize.AMPLIO_MIN_WIDTH_DP, WidgetSize.COMPACTO_MAX_HEIGHT_DP)

    /**
     * Android 12+: un solo RemoteViews con los tres layouts; el lanzador elige el que cabe
     * sin despertar a la app al redimensionar. Antes de 12 se arma solo el de [fallback].
     */
    fun build(context: Context, model: WidgetModel, tap: PendingIntent, fallback: WidgetSize): RemoteViews =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RemoteViews(
                mapOf(
                    COMPACTO_MIN to single(context, model, tap, WidgetSize.COMPACTO),
                    NORMAL_MIN to single(context, model, tap, WidgetSize.NORMAL),
                    AMPLIO_MIN to single(context, model, tap, WidgetSize.AMPLIO),
                ),
            )
        } else {
            single(context, model, tap, fallback)
        }

    fun single(context: Context, model: WidgetModel, tap: PendingIntent, size: WidgetSize): RemoteViews {
        val layout = when (size) {
            WidgetSize.COMPACTO -> R.layout.widget_compact
            WidgetSize.NORMAL -> R.layout.widget_normal
            WidgetSize.AMPLIO -> R.layout.widget_wide
        }
        return RemoteViews(context.packageName, layout).apply {
            setInt(android.R.id.background, "setBackgroundResource", background(model.visual))
            setOnClickPendingIntent(android.R.id.background, tap)
            setContentDescription(android.R.id.background, describe(model))
            flame(this, model.visual)

            val error = model.visual == WidgetVisual.ERROR
            when (size) {
                WidgetSize.COMPACTO -> compact(context, model, error)
                WidgetSize.NORMAL -> normal(context, model, error)
                WidgetSize.AMPLIO -> wide(context, model, error)
            }
        }
    }

    private fun RemoteViews.compact(context: Context, model: WidgetModel, error: Boolean) {
        setViewVisibility(R.id.streak_box, if (error) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.error_title, if (error) View.VISIBLE else View.GONE)
        if (error) {
            setTextViewText(R.id.error_title, model.problem?.title)
            return
        }
        number(context, model)
        setTextViewText(R.id.streak_label_short, model.streakLabelShort)
        setTextViewText(R.id.freezer_count, model.freezers.toString())
        setImageViewResource(R.id.freezer_icon, if (model.freezers > 0) R.drawable.cube_full else R.drawable.cube_empty)
    }

    private fun RemoteViews.normal(context: Context, model: WidgetModel, error: Boolean) {
        header(context, model, short = true)
        setViewVisibility(R.id.streak_box, if (error) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.error_box, if (error) View.VISIBLE else View.GONE)
        if (error) {
            setTextViewText(R.id.error_title, model.problem?.title)
            setTextViewText(R.id.error_detail, model.problem?.detail)
            return
        }
        number(context, model)
        setTextViewText(R.id.streak_label, model.streakLabel)
        slots(model)
        setViewVisibility(R.id.invitation, if (model.invitation != null) View.VISIBLE else View.GONE)
        setTextViewText(R.id.invitation, model.invitation)
    }

    private fun RemoteViews.wide(context: Context, model: WidgetModel, error: Boolean) {
        header(context, model)
        setViewVisibility(R.id.streak_box, if (error) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.error_icon, if (error) View.VISIBLE else View.GONE)
        setTextViewText(R.id.headline, model.headline)
        setTextViewText(R.id.subline, model.subline)
        val showFreezers = !error && (model.slots.isNotEmpty() || model.freezersText.isNotEmpty())
        setViewVisibility(R.id.freezers_row, if (showFreezers) View.VISIBLE else View.GONE)
        if (error) return
        number(context, model)
        setTextViewText(R.id.streak_label, model.streakLabel)
        slots(model)
        // En "Sin racha" sin congeladores la fila de cubitos se oculta y queda solo el texto.
        setTextViewText(R.id.freezers_text, model.freezersText)
    }

    private fun RemoteViews.header(context: Context, model: WidgetModel, short: Boolean = false) {
        setTextViewText(R.id.header_left, if (short) model.headerLeftShort else model.headerLeft)
        setTextViewText(R.id.header_right, model.headerRight)
        setTextColor(
            R.id.header_right,
            ContextCompat.getColor(context, if (model.headerRightGold) R.color.oro else R.color.widget_text_dim),
        )
    }

    private fun RemoteViews.number(context: Context, model: WidgetModel) {
        setTextViewText(R.id.streak_number, model.streak.toString())
        setTextColor(R.id.streak_number, ContextCompat.getColor(context, numberColor(model.visual)))
    }

    private fun RemoteViews.slots(model: WidgetModel) {
        setViewVisibility(R.id.slots_row, if (model.slots.isEmpty()) View.GONE else View.VISIBLE)
        SLOT_IDS.forEachIndexed { i, id ->
            val slot = model.slots.getOrNull(i)
            setViewVisibility(id, if (slot == null) View.GONE else View.VISIBLE)
            if (slot != null) setImageViewResource(id, cube(slot))
        }
        setViewVisibility(R.id.slots_overflow, if (model.slotsOverflow != null) View.VISIBLE else View.GONE)
        setTextViewText(R.id.slots_overflow, model.slotsOverflow)
    }

    /** Pone los cuadros de la flama o el dibujo estático. */
    private fun flame(views: RemoteViews, visual: WidgetVisual) {
        val frames = frames(visual)
        if (frames.size == 1) {
            views.setViewVisibility(R.id.flame_flipper, View.GONE)
            views.setViewVisibility(R.id.flame_static, View.VISIBLE)
            views.setImageViewResource(R.id.flame_static, frames[0])
        } else {
            views.setViewVisibility(R.id.flame_static, View.GONE)
            views.setViewVisibility(R.id.flame_flipper, View.VISIBLE)
            FRAME_IDS.forEachIndexed { i, id -> views.setImageViewResource(id, frames[i]) }
            // El ViewFlipper puede haber quedado en otro cuadro: se reinicia en el primero
            // para que el lanzador que no anima muestre siempre el cuadro 1.
            views.setDisplayedChild(R.id.flame_flipper, 0)
        }
    }

    internal fun frames(visual: WidgetVisual): List<Int> = when (visual) {
        WidgetVisual.APAGADA -> listOf(R.drawable.flame_out_1, R.drawable.flame_out_2, R.drawable.flame_out_3, R.drawable.flame_out_4)
        WidgetVisual.ENCENDIDA -> listOf(R.drawable.flame_lit_1, R.drawable.flame_lit_2, R.drawable.flame_lit_3, R.drawable.flame_lit_4)
        WidgetVisual.COMPLETA -> listOf(
            R.drawable.flame_complete_1, R.drawable.flame_complete_2, R.drawable.flame_complete_3, R.drawable.flame_complete_4,
        )
        WidgetVisual.CONGELADA -> listOf(
            R.drawable.flame_frozen_1, R.drawable.flame_frozen_2, R.drawable.flame_frozen_3, R.drawable.flame_frozen_4,
        )
        WidgetVisual.SIN_RACHA -> listOf(R.drawable.flame_none)
        WidgetVisual.ERROR -> listOf(R.drawable.ic_widget_alert)
    }

    @DrawableRes
    private fun background(visual: WidgetVisual): Int = when (visual) {
        WidgetVisual.CONGELADA -> R.drawable.bg_widget_frozen
        WidgetVisual.COMPLETA -> R.drawable.bg_widget_complete
        else -> R.drawable.bg_widget
    }

    @ColorRes
    private fun numberColor(visual: WidgetVisual): Int = when (visual) {
        WidgetVisual.ENCENDIDA -> R.color.flama
        WidgetVisual.COMPLETA -> R.color.oro
        WidgetVisual.CONGELADA -> R.color.hielo
        WidgetVisual.APAGADA -> R.color.widget_number_out
        WidgetVisual.SIN_RACHA, WidgetVisual.ERROR -> R.color.widget_number_none
    }

    @DrawableRes
    private fun cube(slot: FreezerSlot): Int = when (slot) {
        FreezerSlot.LLENO -> R.drawable.cube_full
        FreezerSlot.NUEVO -> R.drawable.cube_new
        FreezerSlot.VACIO -> R.drawable.cube_empty
    }

    /** Lo que lee TalkBack al enfocar el widget. */
    internal fun describe(model: WidgetModel): String = when (model.visual) {
        WidgetVisual.ERROR -> "Anki Racha: ${model.problem?.title}. ${model.problem?.detail}"
        else -> "Racha de ${Plurals.days(model.streak)}. " +
            "${model.headline.replace('\n', ' ')}. ${model.freezersText}. ${model.headerRight}"
    }

    private val FRAME_IDS = intArrayOf(R.id.flame_frame_1, R.id.flame_frame_2, R.id.flame_frame_3, R.id.flame_frame_4)
    private val SLOT_IDS = intArrayOf(R.id.slot_1, R.id.slot_2, R.id.slot_3, R.id.slot_4, R.id.slot_5)
}
