package dev.dd.hcl.lang

import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/** Результат сканирования одной лексемы: её тип и позиция конца. */
public data class ScannedToken(
    val type: IElementType,
    val end: Int,
)

/**
 * Сканер лексем HCL без состояния.
 * Общий для основного лексера и лексера шаблонов, поэтому строки и heredoc
 * (вместе со вложенными интерполяциями) возвращаются одной лексемой.
 */
public object HclTokenScanner {
    private val twoCharOperators = setOf("==", "!=", "<=", ">=", "&&", "||")
    private const val SINGLE_CHAR_OPERATORS = "+-*/%<>!~&|"

    public fun scan(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): ScannedToken {
        val current = buffer[start]
        val next = charAt(buffer, start + 1, end)
        return when {
            current.isWhitespace() -> {
                ScannedToken(TokenType.WHITE_SPACE, skipWhile(buffer, start, end) { it.isWhitespace() })
            }

            current == '#' || (current == '/' && next == '/') -> {
                ScannedToken(HclTokenTypes.LINE_COMMENT, skipWhile(buffer, start, end) { it != '\n' })
            }

            current == '/' && next == '*' -> {
                ScannedToken(HclTokenTypes.BLOCK_COMMENT, blockCommentEnd(buffer, start, end))
            }

            current == '"' -> {
                ScannedToken(HclTokenTypes.STRING, quotedStringEnd(buffer, start, end))
            }

            current == '<' && next == '<' -> {
                heredocOrOperator(buffer, start, end)
            }

            isIdentifierStart(current) -> {
                ScannedToken(HclTokenTypes.IDENTIFIER, skipWhile(buffer, start, end, ::isIdentifierPart))
            }

            current.isDigit() -> {
                ScannedToken(HclTokenTypes.NUMBER, numberEnd(buffer, start, end))
            }

            else -> {
                punctuation(buffer, start, end)
            }
        }
    }

    public fun isIdentifierStart(c: Char): Boolean = c.isLetter() || c == '_'

    public fun isIdentifierPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '-'

    /** Начало интерполяции `${` или директивы `%{`. */
    public fun isTemplateStart(
        buffer: CharSequence,
        index: Int,
        end: Int,
    ): Boolean {
        val c = buffer[index]
        return (c == '$' || c == '%') && charAt(buffer, index + 1, end) == '{'
    }

    /** Экранированное начало шаблона `$${` или `%%{`, которое остаётся обычным текстом. */
    public fun isEscapedTemplateStart(
        buffer: CharSequence,
        index: Int,
        end: Int,
    ): Boolean {
        val c = buffer[index]
        return (c == '$' || c == '%') && charAt(buffer, index + 1, end) == c && charAt(buffer, index + 2, end) == '{'
    }

    /**
     * Пропускает содержимое шаблона после `${` до парной `}`.
     * Перевод строки на нулевой глубине обрывает шаблон, чтобы незакрытая строка не съела весь файл.
     */
    public fun templateEnd(
        buffer: CharSequence,
        from: Int,
        end: Int,
    ): Int {
        var depth = 0
        var index = from
        while (index < end) {
            val token = scan(buffer, index, end)
            when (token.type) {
                HclTokenTypes.LBRACE -> depth++
                HclTokenTypes.RBRACE -> if (depth == 0) return token.end else depth--
                TokenType.WHITE_SPACE -> if (depth == 0 && containsNewline(buffer, index, token.end)) return index
            }
            index = token.end
        }
        return end
    }

    private fun quotedStringEnd(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): Int {
        var index = start + 1
        while (index < end) {
            val c = buffer[index]
            index =
                when {
                    c == '\\' -> index + 2
                    c == '"' -> return index + 1
                    c == '\n' -> return index
                    isEscapedTemplateStart(buffer, index, end) -> index + 3
                    isTemplateStart(buffer, index, end) -> templateEnd(buffer, index + 2, end)
                    else -> index + 1
                }
        }
        return end
    }

    private fun heredocOrOperator(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): ScannedToken {
        var index = start + 2
        if (charAt(buffer, index, end) == '-') index++
        val markerStart = index
        if (markerStart >= end || !isIdentifierStart(buffer[markerStart])) return ScannedToken(HclTokenTypes.OPERATOR, start + 1)
        index = skipWhile(buffer, markerStart, end, ::isIdentifierPart)
        val marker = buffer.subSequence(markerStart, index).toString()
        if (charAt(buffer, index, end) == '\r') index++
        if (charAt(buffer, index, end) != '\n') return ScannedToken(HclTokenTypes.OPERATOR, start + 1)
        var lineStart = index + 1
        while (lineStart < end) {
            val newline = indexOf(buffer, '\n', lineStart, end)
            val lineEnd = if (newline < 0) end else newline
            if (buffer.subSequence(lineStart, lineEnd).trim().toString() == marker) return ScannedToken(HclTokenTypes.HEREDOC, lineEnd)
            if (newline < 0) break
            lineStart = newline + 1
        }
        return ScannedToken(HclTokenTypes.HEREDOC, end)
    }

    private fun numberEnd(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): Int {
        var index = skipWhile(buffer, start, end) { it.isDigit() }
        if (charAt(buffer, index, end) == '.' && charAt(buffer, index + 1, end).isDigit()) {
            index = skipWhile(buffer, index + 1, end) { it.isDigit() }
        }
        val exponent = charAt(buffer, index, end)
        if (exponent == 'e' || exponent == 'E') {
            var digits = index + 1
            val sign = charAt(buffer, digits, end)
            if (sign == '+' || sign == '-') digits++
            if (charAt(buffer, digits, end).isDigit()) index = skipWhile(buffer, digits, end) { it.isDigit() }
        }
        return index
    }

    private fun punctuation(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): ScannedToken {
        val single =
            when (buffer[start]) {
                '{' -> HclTokenTypes.LBRACE
                '}' -> HclTokenTypes.RBRACE
                '[' -> HclTokenTypes.LBRACKET
                ']' -> HclTokenTypes.RBRACKET
                '(' -> HclTokenTypes.LPAREN
                ')' -> HclTokenTypes.RPAREN
                ',' -> HclTokenTypes.COMMA
                ':' -> HclTokenTypes.COLON
                '?' -> HclTokenTypes.QUESTION
                else -> null
            }
        if (single != null) return ScannedToken(single, start + 1)
        val pair = if (start + 1 < end) buffer.subSequence(start, start + 2).toString() else ""
        return when {
            startsWith(buffer, start, end, "...") -> ScannedToken(HclTokenTypes.ELLIPSIS, start + 3)
            buffer[start] == '.' -> ScannedToken(HclTokenTypes.DOT, start + 1)
            pair == "=>" -> ScannedToken(HclTokenTypes.ARROW, start + 2)
            pair in twoCharOperators -> ScannedToken(HclTokenTypes.OPERATOR, start + 2)
            buffer[start] == '=' -> ScannedToken(HclTokenTypes.EQ, start + 1)
            buffer[start] in SINGLE_CHAR_OPERATORS -> ScannedToken(HclTokenTypes.OPERATOR, start + 1)
            else -> ScannedToken(TokenType.BAD_CHARACTER, start + 1)
        }
    }

    private fun blockCommentEnd(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): Int {
        var index = start + 2
        while (index + 1 < end) {
            if (buffer[index] == '*' && buffer[index + 1] == '/') return index + 2
            index++
        }
        return end
    }

    private fun containsNewline(
        buffer: CharSequence,
        start: Int,
        end: Int,
    ): Boolean = indexOf(buffer, '\n', start, end) >= 0

    private fun startsWith(
        buffer: CharSequence,
        start: Int,
        end: Int,
        prefix: String,
    ): Boolean = start + prefix.length <= end && buffer.subSequence(start, start + prefix.length).toString() == prefix

    private fun indexOf(
        buffer: CharSequence,
        char: Char,
        start: Int,
        end: Int,
    ): Int {
        for (index in start until end) {
            if (buffer[index] == char) return index
        }
        return -1
    }

    private fun charAt(
        buffer: CharSequence,
        index: Int,
        end: Int,
    ): Char = if (index < end) buffer[index] else Char.MIN_VALUE

    private inline fun skipWhile(
        buffer: CharSequence,
        start: Int,
        end: Int,
        predicate: (Char) -> Boolean,
    ): Int {
        var index = start
        while (index < end && predicate(buffer[index])) index++
        return index
    }
}
