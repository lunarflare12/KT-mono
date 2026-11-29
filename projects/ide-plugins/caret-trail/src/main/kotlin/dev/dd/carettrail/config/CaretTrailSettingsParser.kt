package dev.dd.carettrail.config

import java.awt.Color
import java.util.Locale

/**
 * Разбор плоского YAML/JSON-подобного текста так же, как в исходном плагине:
 * комментарии обрезаются, скобки и хвостовые запятые игнорируются,
 * ключи сравниваются без регистра. Неизвестные ключи пропускаются.
 */
object CaretTrailSettingsParser {
    /**
     * Собирает настройки из текста файла. При ошибке отдельного ключа
     * значение остаётся исходным (по умолчанию или уже разобранным).
     */
    fun parse(
        text: String,
        base: CaretTrailSettings = CaretTrailSettings(),
    ): ParseResult {
        var settings = base
        val errors = mutableListOf<String>()
        for (raw in text.lineSequence()) {
            var line =
                raw
                    .replace(Regex("#.*$"), "")
                    .replace("{", "")
                    .replace("}", "")
                    .trim()
            if (line.endsWith(",")) {
                line = line.substring(0, line.length - 1)
            }
            var separator = line.indexOf(':')
            if (separator < 0) {
                separator = line.indexOf('=')
            }
            if (separator <= 0) {
                continue
            }
            val key =
                line
                    .substring(0, separator)
                    .trim()
                    .replace("\"", "")
                    .replace("'", "")
                    .lowercase(Locale.ROOT)
            val value =
                line
                    .substring(separator + 1)
                    .trim()
                    .replace("\"", "")
                    .replace("'", "")
            try {
                settings = applyKey(settings, key, value)
            } catch (_: Exception) {
                errors += "$key=$value"
            }
        }
        return ParseResult(settings, errors)
    }

    private fun applyKey(
        settings: CaretTrailSettings,
        key: String,
        value: String,
    ): CaretTrailSettings =
        when (key) {
            "enabled" -> {
                settings.copy(enabled = value.toBoolean())
            }

            "animation_length", "cursor_animation_length" -> {
                settings.copy(animationLength = value.toDouble().coerceIn(0.02, 2.0))
            }

            "trail_size", "cursor_trail_size" -> {
                settings.copy(trailSize = value.toDouble().coerceIn(0.0, 1.0))
            }

            "trail_alpha" -> {
                settings.copy(trailAlpha = value.toDouble().coerceIn(0.0, 1.0))
            }

            "glow_alpha" -> {
                settings.copy(glowAlpha = value.toDouble().coerceIn(0.0, 1.0))
            }

            "glow_radius" -> {
                settings.copy(glowRadius = value.toDouble().coerceIn(0.0, 200.0))
            }

            "cursor_width" -> {
                settings.copy(cursorWidth = value.toDouble().coerceIn(0.1, 3.0))
            }

            "short_move_scale" -> {
                settings.copy(shortMoveScale = value.toDouble().coerceIn(0.0, 1.0))
            }

            "particles", "sparks" -> {
                settings.copy(particles = value.toBoolean())
            }

            "glow" -> {
                settings.copy(glow = value.toBoolean())
            }

            "blur" -> {
                settings.copy(blur = value.toBoolean())
            }

            "head" -> {
                settings.copy(head = value.toBoolean())
            }

            "short_animation_length", "cursor_short_animation_length" -> {
                settings.copy(shortAnimationLength = value.toDouble().coerceIn(0.01, 2.0))
            }

            "particle_count" -> {
                settings.copy(particleCount = value.toDouble().coerceIn(0.0, 80.0).toInt())
            }

            "particle_min_lines" -> {
                settings.copy(particleMinLines = value.toDouble().coerceIn(1.0, 1000.0).toInt())
            }

            "particle_life" -> {
                settings.copy(particleLife = value.toDouble().coerceIn(0.05, 3.0))
            }

            "color", "colour" -> {
                settings.copy(
                    color =
                        if (value.isEmpty() || value.equals("auto", ignoreCase = true) || value.equals("null", ignoreCase = true)) {
                            null
                        } else {
                            Color.decode(if (value.startsWith("#")) value else "#$value")
                        },
                )
            }

            else -> {
                settings
            }
        }
}

/** Результат разбора: настройки и ключи, которые не удалось прочитать. */
data class ParseResult(
    val settings: CaretTrailSettings,
    val errors: List<String>,
)
