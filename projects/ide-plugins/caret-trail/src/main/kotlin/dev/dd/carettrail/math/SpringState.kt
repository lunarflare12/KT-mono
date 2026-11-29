package dev.dd.carettrail.math

/** Состояние пружины после одного шага. */
data class SpringState(
    val position: Double,
    val velocity: Double,
    val offset: Double,
)
