package dev.dd.common

/** Экранирование строк HCL в кавычках и шаблонов `${` / `%{`. Не зависит от платформы IntelliJ. */
public object HclEscapes {
    public fun escape(value: String): String =
        buildString {
            for (c in value) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    else -> append(c)
                }
            }
        }

    /** Раскрывает escape-последовательности строк в кавычках и экранирование шаблонов `$${` и `%%{`. */
    public fun unescape(
        text: String,
        quoted: Boolean,
    ): String {
        val result = StringBuilder()
        var index = 0
        while (index < text.length) {
            val c = text[index]
            val next = text.getOrNull(index + 1)
            when {
                quoted && c == '\\' && next != null -> {
                    index += appendEscape(result, text, index)
                    continue
                }

                (c == '$' || c == '%') && next == c && text.getOrNull(index + 2) == '{' -> {
                    result.append(c).append('{')
                    index += 3
                    continue
                }

                else -> {
                    result.append(c)
                }
            }
            index++
        }
        return result.toString()
    }

    private fun appendEscape(
        result: StringBuilder,
        text: String,
        index: Int,
    ): Int {
        when (val code = text[index + 1]) {
            'n' -> {
                result.append('\n')
            }

            't' -> {
                result.append('\t')
            }

            'r' -> {
                result.append('\r')
            }

            'u' -> {
                val hex = text.substring(index + 2, minOf(text.length, index + 6))
                val value = hex.toIntOrNull(16)
                if (hex.length == 4 && value != null) {
                    result.append(value.toChar())
                    return 6
                }
                result.append(code)
            }

            else -> {
                result.append(code)
            }
        }
        return 2
    }
}
