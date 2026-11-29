package dev.dd.carettrail.math

import java.awt.Color
import java.util.Locale
import kotlin.math.floor

/**
 * Округление как у Java Math.round(double): +0.5 и вниз, без банковского округления Kotlin.
 */
fun Double.roundHalfUpToInt(): Int = floor(this + 0.5).toInt()

/** Цвет с непрозрачностью 0..1. */
fun Color.withAlphaFraction(alpha: Double): Color = Color(red, green, blue, (alpha.coerceIn(0.0, 1.0) * 255.0).roundHalfUpToInt())

/** Шестнадцатеричный цвет #rrggbb в нижнем регистре. */
fun Color.toHexRgb(): String = String.format(Locale.ROOT, "#%02x%02x%02x", red, green, blue)

/**
 * Форматирование числа как в исходном UI: два знака, один хвостовой ноль снимается,
 * «.00» оставляется (например 1.00).
 */
fun Double.toConfigNumber(): String {
    val text = String.format(Locale.ROOT, "%.2f", this)
    return if (text.endsWith("0") && text.contains(".") && !text.endsWith(".00")) {
        text.substring(0, text.length - 1)
    } else {
        text
    }
}
