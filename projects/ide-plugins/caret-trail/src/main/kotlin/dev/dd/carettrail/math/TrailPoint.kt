package dev.dd.carettrail.math

import kotlin.math.hypot

/**
 * Точка или вектор на плоскости редактора.
 * Углы курсорного прямоугольника: 0=верх-лево, 1=верх-право, 2=низ-право, 3=низ-лево.
 */
data class TrailPoint(
    val x: Double,
    val y: Double,
) {
    /** Длина вектора. */
    fun length(): Double = hypot(x, y)

    /** Расстояние до другой точки. */
    fun distanceTo(other: TrailPoint): Double = hypot(x - other.x, y - other.y)

    operator fun plus(other: TrailPoint): TrailPoint = TrailPoint(x + other.x, y + other.y)

    operator fun minus(other: TrailPoint): TrailPoint = TrailPoint(x - other.x, y - other.y)

    operator fun times(factor: Double): TrailPoint = TrailPoint(x * factor, y * factor)

    operator fun div(factor: Double): TrailPoint = TrailPoint(x / factor, y / factor)

    /** Скалярное произведение. */
    infix fun dot(other: TrailPoint): Double = x * other.x + y * other.y

    companion object {
        val ZERO: TrailPoint = TrailPoint(0.0, 0.0)

        /**
         * Четыре угла прямоугольника курсора в порядке TL, TR, BR, BL.
         */
        fun cursorBox(
            originX: Double,
            originY: Double,
            width: Double,
            height: Double,
        ): List<TrailPoint> =
            listOf(
                TrailPoint(originX, originY),
                TrailPoint(originX + width, originY),
                TrailPoint(originX + width, originY + height),
                TrailPoint(originX, originY + height),
            )
    }
}

/** Средняя точка списка. */
fun List<TrailPoint>.centroid(): TrailPoint {
    val count = size.toDouble()
    return TrailPoint(sumOf { it.x } / count, sumOf { it.y } / count)
}

/** Копирует координаты списка [source] в массив той же длины. */
fun Array<TrailPoint>.copyFrom(source: List<TrailPoint>) {
    source.forEachIndexed { index, point -> this[index] = point }
}

/** Копирует координаты массива [source] в этот массив. */
fun Array<TrailPoint>.copyFrom(source: Array<TrailPoint>) {
    source.forEachIndexed { index, point -> this[index] = point }
}
