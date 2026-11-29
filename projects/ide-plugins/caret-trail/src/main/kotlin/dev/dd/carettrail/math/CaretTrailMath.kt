package dev.dd.carettrail.math

import java.awt.Rectangle
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Чистая геометрия и физика следа курсора: пружина, ранжирование углов,
 * короткий ход и прямоугольник перерисовки.
 */
object CaretTrailMath {
    /**
     * Один шаг критически демпфированной пружины.
     * omega = 4 / length, как в исходном плагине: «примерно укладывается за length секунд».
     */
    fun springStep(
        position: Double,
        velocity: Double,
        target: Double,
        length: Double,
        dt: Double,
    ): SpringState {
        val omega = 4.0 / length
        val decay = kotlin.math.exp(-omega * dt)
        val offset = position - target
        val nextOffset = (offset + (velocity + omega * offset) * dt) * decay
        val nextVelocity = (velocity - omega * (velocity + omega * offset) * dt) * decay
        return SpringState(
            position = target + nextOffset,
            velocity = nextVelocity,
            offset = nextOffset,
        )
    }

    /**
     * Индексы углов (0=TL, 1=TR, 2=BR, 3=BL), отсортированные по проекции
     * на направление движения: [0] — задний, [3] — передний.
     */
    fun rankCornersByTravel(
        corners: List<TrailPoint>,
        travel: TrailPoint,
    ): List<Int> {
        val center = corners.centroid()
        val distance = travel.length()
        if (distance < 1e-9) {
            return listOf(0, 1, 2, 3)
        }
        val direction = travel / distance
        return corners.indices.sortedBy { index -> (corners[index] - center) dot direction }
    }

    /**
     * Длительности пружины для углов: ведущие короче, хвостовые длиннее.
     * length[idx[r]] = animation * (1 - trailSize * (r / 3)).
     */
    fun cornerDurations(
        rankedIndices: List<Int>,
        animationLength: Double,
        trailSize: Double,
    ): List<Double> {
        val lengths = MutableList(4) { 0.0 }
        rankedIndices.forEachIndexed { rank, index ->
            lengths[index] = animationLength * (1 - trailSize * (rank / 3.0))
        }
        return lengths.map { it.coerceAtLeast(0.01) }
    }

    /**
     * Короткий ход — не больше двух ширин символа по горизонтали и почти без сдвига по вертикали.
     */
    fun isShortMove(
        delta: TrailPoint,
        charWidth: Double,
    ): Boolean = kotlin.math.abs(delta.y) < 1 && kotlin.math.abs(delta.x) <= charWidth * 2.2

    /**
     * Область перерисовки следа: объединение текущего и предыдущего кадра с запасом под glow/blur.
     */
    fun dirtyRectangle(
        positions: List<TrailPoint>,
        targets: List<TrailPoint>,
        previous: Rectangle?,
        visible: Rectangle,
        glowRadius: Double,
        glowEnabled: Boolean,
        blurEnabled: Boolean,
    ): Rectangle? {
        val points = positions + targets
        val minX = points.minOf { it.x }
        val minY = points.minOf { it.y }
        val maxX = points.maxOf { it.x }
        val maxY = points.maxOf { it.y }
        val pad = 6 + (if (glowEnabled) ceil(glowRadius).toInt() else 0) + (if (blurEnabled) 8 else 0)
        val current =
            Rectangle(
                floor(minX).toInt() - pad,
                floor(minY).toInt() - pad,
                ceil(maxX - minX).toInt() + 2 * pad + 1,
                ceil(maxY - minY).toInt() + 2 * pad + 1,
            )
        val union = previous?.let { current.union(it) } ?: current
        val clipped = if (visible.isEmpty) union else union.intersection(visible)
        return clipped.takeUnless { it.isEmpty }
    }
}
