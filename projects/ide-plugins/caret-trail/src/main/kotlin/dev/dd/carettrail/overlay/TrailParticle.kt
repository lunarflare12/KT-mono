package dev.dd.carettrail.overlay

/**
 * Искра, вылетающая при длинном прыжке курсора.
 */
internal data class TrailParticle(
    var x: Double,
    var y: Double,
    var vx: Double,
    var vy: Double,
    val born: Long,
)
