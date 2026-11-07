package dev.ankiracha.data.anki

/**
 * Constantes de la API pública de AnkiDroid, copiadas de `api/.../FlashCardsContract.kt`
 * (ankidroid/Anki-Android, commit dfde92ab190035f61d0634f7608010d38fdc4dcf, 6 nov 2026).
 *
 * No se agrega la dependencia `com.ichi2.anki:api` (Fase 0, "Dependencia de la API"):
 * solo hacen falta estas cadenas y así el proyecto compila sin JitPack.
 */
object AnkiContract {
    const val PACKAGE = "com.ichi2.anki"
    const val AUTHORITY = "com.ichi2.anki.flashcards"
    const val PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

    const val DECKS_PATH = "decks"
    const val CARDS_PATH = "cards"

    object Deck {
        const val ID = "deck_id"
        const val NAME = "deck_name"
        /** JSON `[learn, review, new]`, ya con los límites diarios aplicados. */
        const val COUNTS = "deck_count"
        /** 1 si es un mazo filtrado. */
        const val DYN = "deck_dyn"
    }

    object Card {
        /** Con proyección solo `_id`, el proveedor usa un camino rápido. */
        const val ID = "_id"
    }

    /** Separador de submazos en el nombre completo ("Japonés::Kanji"). */
    const val DECK_SEPARATOR = "::"
}
