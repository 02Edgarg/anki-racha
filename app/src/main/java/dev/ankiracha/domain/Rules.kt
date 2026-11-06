package dev.ankiracha.domain

import java.time.LocalDate

/**
 * Reglas configurables de la racha (sección 10 de la especificación).
 *
 * Se aplican a todo el historial en cada recálculo: cambiar el tope o los días por hito
 * recalcula los congeladores desde el principio de forma determinista.
 */
data class Rules(
    /** Hora de corte del día de Anki (0–23). */
    val rolloverHour: Int = 4,
    /** Máximo de congeladores acumulados (1–20). `null` = sin tope. */
    val freezerCap: Int? = 5,
    /** Cada cuántos días de racha se gana un congelador (1–30). */
    val milestoneDays: Int = 5,
    /** +1 congelador por cada día "completo" (estudiado y 0 pendientes). */
    val completeBonus: Boolean = true,
    /**
     * Primer día de Anki en que se otorgan congeladores. Los días anteriores cuentan para la
     * racha pero no dan congeladores. Se fija con la fecha de la primera importación para que
     * el historial importado arranque con 0 (decisión abierta de la sección 15).
     * `null` = se otorgan en todo el historial (retroactivo).
     */
    val freezerAwardsStart: LocalDate? = null,
    /**
     * Días cerrados que todavía se pueden corregir con datos nuevos (Fase 0, decisión 3).
     * Un día congelado más antiguo que esta ventana queda fijo.
     */
    val correctionWindowDays: Int = 2,
) {
    init {
        require(rolloverHour in 0..23) { "rolloverHour fuera de rango: $rolloverHour" }
        require(freezerCap == null || freezerCap in 1..20) { "freezerCap fuera de rango: $freezerCap" }
        require(milestoneDays in 1..30) { "milestoneDays fuera de rango: $milestoneDays" }
        require(correctionWindowDays >= 0) { "correctionWindowDays negativo" }
    }
}
