package dev.ankiracha.text

/**
 * Singular y plural de los textos de la app, en un solo lugar.
 *
 * Kotlin puro (sin Android) para que los modelos de texto se sigan probando en la JVM.
 * En español el singular es solo para 1: "0 días", "1 día", "2 días".
 */
object Plurals {

    /** La palabra sola: `of(1, "día", "días")` → "día". */
    fun of(n: Int, one: String, other: String): String = if (n == 1) one else other

    /** Número y palabra: `count(3, "día", "días")` → "3 días". */
    fun count(n: Int, one: String, other: String): String = "$n ${of(n, one, other)}"

    fun days(n: Int): String = count(n, "día", "días")

    fun freezers(n: Int): String = count(n, "congelador", "congeladores")

    fun cards(n: Int): String = count(n, "tarjeta", "tarjetas")
}
