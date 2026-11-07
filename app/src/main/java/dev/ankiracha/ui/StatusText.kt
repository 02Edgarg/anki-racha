package dev.ankiracha.ui

import dev.ankiracha.data.anki.AnkiStatus

/**
 * Textos del estado "Error" (diseño: "Activa la API de AnkiDroid · Toca para arreglarlo").
 * Los comparten la pantalla de inicio, el widget (Fase 3) y la pantalla de toque (Fase 4).
 */
object StatusText {
    data class Problem(val title: String, val detail: String, val action: String)

    fun problem(status: AnkiStatus): Problem? = when (status) {
        AnkiStatus.OK -> null
        AnkiStatus.NOT_INSTALLED -> Problem(
            "Instala AnkiDroid",
            "Anki Racha lee tus mazos desde AnkiDroid en este teléfono.",
            "Abrir Play Store",
        )
        AnkiStatus.API_DISABLED -> Problem(
            "Activa la API de AnkiDroid",
            "AnkiDroid → Ajustes → Avanzado → Habilitar API de AnkiDroid.",
            "Abrir AnkiDroid",
        )
        AnkiStatus.NO_PERMISSION -> Problem(
            "Permite leer tus mazos",
            "Anki Racha necesita el permiso de AnkiDroid para leer, nunca modifica tus tarjetas.",
            "Conceder permiso",
        )
        AnkiStatus.UNAVAILABLE -> Problem(
            "AnkiDroid no respondió",
            "Abre AnkiDroid una vez y vuelve a intentarlo.",
            "Abrir AnkiDroid",
        )
    }
}
