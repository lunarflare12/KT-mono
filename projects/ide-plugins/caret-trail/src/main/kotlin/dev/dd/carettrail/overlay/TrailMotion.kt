package dev.dd.carettrail.overlay

import dev.dd.carettrail.config.CaretTrailSettings
import dev.dd.carettrail.math.CaretTrailMath
import dev.dd.carettrail.math.TrailPoint
import dev.dd.carettrail.math.centroid
import dev.dd.carettrail.math.copyFrom
import java.util.Random
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Состояние анимации четырёх углов курсора и искр.
 * Мутации здесь неизбежны: кадры обновляются на каждом тике таймера Swing.
 */
internal class TrailMotion {
    val positions = Array(4) { TrailPoint.ZERO }
    val velocities = Array(4) { TrailPoint.ZERO }
    val targets = Array(4) { TrailPoint.ZERO }
    val durations = MutableList(4) { 0.01 }
    val particles = mutableListOf<TrailParticle>()
    val random = Random()

    var initialized: Boolean = false
    var visScale: Double = 1.0
    var lastMove: Long = 0
    var lastTick: Long = 0
    var leadA: Int = 2
    var leadB: Int = 3

    /** Ставит углы в [box] без анимации — первое положение курсора. */
    fun placeAt(box: List<TrailPoint>) {
        positions.copyFrom(box)
        targets.copyFrom(box)
        initialized = true
    }

    /**
     * Готовит переход к новому прямоугольнику. Возвращает false, если движение слишком мало
     * или это первое положение (анимацию запускать не нужно).
     */
    fun prepareMove(
        box: List<TrailPoint>,
        charWidth: Double,
        lineHeight: Double,
        settings: CaretTrailSettings,
        now: Long,
    ): Boolean {
        if (!initialized) {
            placeAt(box)
            return false
        }
        val from = positions.toList().centroid()
        val to = box.centroid()
        val delta = to - from
        val distance = delta.length()
        targets.copyFrom(box)
        if (distance < 0.5) {
            return false
        }
        val ranked = CaretTrailMath.rankCornersByTravel(box, delta)
        val shortMove = CaretTrailMath.isShortMove(delta, charWidth)
        val length = if (shortMove) settings.shortAnimationLength else settings.animationLength
        durations.clear()
        durations.addAll(CaretTrailMath.cornerDurations(ranked, length, settings.trailSize))
        leadA = ranked[3]
        leadB = ranked[2]
        visScale = if (shortMove) settings.shortMoveScale else 1.0
        if (settings.particles && abs(delta.y) >= settings.particleMinLines * lineHeight) {
            spawnParticles(from, delta, distance, settings.particleCount, now)
            if (particles.size > 200) {
                particles.subList(0, particles.size - 200).clear()
            }
        }
        lastMove = now
        return true
    }

    /** Шагает пружину и искры. Возвращает, можно ли остановить таймер. */
    fun advance(
        dt: Double,
        settings: CaretTrailSettings,
        now: Long,
    ): MotionFrame {
        var settled = true
        positions.indices.forEach { index ->
            val current = positions[index]
            val velocity = velocities[index]
            val target = targets[index]
            val duration = durations[index]
            val stepX = CaretTrailMath.springStep(current.x, velocity.x, target.x, duration, dt)
            val stepY = CaretTrailMath.springStep(current.y, velocity.y, target.y, duration, dt)
            positions[index] = TrailPoint(stepX.position, stepY.position)
            velocities[index] = TrailPoint(stepX.velocity, stepY.velocity)
            if (abs(stepX.offset) > 0.4 || abs(stepX.velocity) > 4 || abs(stepY.offset) > 0.4 || abs(stepY.velocity) > 4) {
                settled = false
            }
        }
        particles.removeIf { now - it.born > settings.particleLife * 1000 }
        particles.forEach { particle ->
            particle.x += particle.vx * dt
            particle.y += particle.vy * dt
            particle.vx *= 0.92
            particle.vy *= 0.92
        }
        val glowAlive = settings.glow && now - lastMove < settings.animationLength * 1000 * 2.2
        if (settled) {
            positions.copyFrom(targets)
            velocities.indices.forEach { index -> velocities[index] = TrailPoint.ZERO }
        }
        return MotionFrame(settled = settled, glowAlive = glowAlive, canStop = settled && !glowAlive && particles.isEmpty())
    }

    fun clearParticles() {
        particles.clear()
    }

    /** Насколько хвостовые углы отстают от цели — для растяжения и затухания. */
    fun spread(): Double = positions.indices.maxOf { index -> positions[index].distanceTo(targets[index]) }

    private fun spawnParticles(
        from: TrailPoint,
        delta: TrailPoint,
        distance: Double,
        count: Int,
        now: Long,
    ) {
        val unit = delta / distance
        repeat(count) {
            val along = random.nextDouble()
            val origin = from + delta * along
            val speed = 25 + random.nextDouble() * 55
            val angle = atan2(-unit.y, -unit.x) + (random.nextDouble() - 0.5) * 2.2
            particles +=
                TrailParticle(
                    x = origin.x,
                    y = origin.y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    born = now - (random.nextDouble() * 60).toLong(),
                )
        }
    }
}

/** Итог одного тика анимации. */
internal data class MotionFrame(
    val settled: Boolean,
    val glowAlive: Boolean,
    val canStop: Boolean,
)
