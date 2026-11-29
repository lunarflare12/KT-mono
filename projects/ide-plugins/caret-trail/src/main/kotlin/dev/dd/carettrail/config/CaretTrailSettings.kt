package dev.dd.carettrail.config

import java.awt.Color

/**
 * Настройки следа курсора. Значения по умолчанию совпадают с исходным плагином 2.3.0
 * и с комментариями в ~/.config/dd-caret-trail/config.yaml.
 */
data class CaretTrailSettings(
    val enabled: Boolean = true,
    val animationLength: Double = 0.15,
    val shortAnimationLength: Double = 0.04,
    val trailSize: Double = 1.0,
    val trailAlpha: Double = 0.55,
    val glowAlpha: Double = 0.35,
    val glowRadius: Double = 22.0,
    val cursorWidth: Double = 1.0,
    val shortMoveScale: Double = 1.0,
    val particles: Boolean = false,
    val glow: Boolean = false,
    val blur: Boolean = false,
    val head: Boolean = false,
    val particleCount: Int = 14,
    val particleMinLines: Int = 6,
    val particleLife: Double = 0.38,
    val color: Color? = null,
)
