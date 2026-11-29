package dev.dd.hcl.lang

import com.intellij.lexer.LexerBase
import com.intellij.psi.tree.IElementType
import kotlin.math.min

/**
 * Лексер содержимого строки или heredoc. Всегда запускается на всей лексеме целиком,
 * поэтому разбивает её заранее в список: кавычки и текст, а внутри `${...}` и `%{...}` обычные лексемы HCL.
 */
public class HclTemplateLexer : LexerBase() {
    private var buffer: CharSequence = ""
    private var bufferEnd = 0
    private var tokens: List<TemplateToken> = emptyList()
    private var index = 0

    override fun start(
        buffer: CharSequence,
        startOffset: Int,
        endOffset: Int,
        initialState: Int,
    ) {
        this.buffer = buffer
        bufferEnd = endOffset
        tokens = TemplateTokenizer(buffer, startOffset, endOffset).tokenize()
        index = 0
    }

    override fun advance() {
        index++
    }

    override fun getState(): Int = 0

    override fun getTokenType(): IElementType? = tokens.getOrNull(index)?.type

    override fun getTokenStart(): Int = tokens.getOrNull(index)?.start ?: bufferEnd

    override fun getTokenEnd(): Int = tokens.getOrNull(index)?.end ?: bufferEnd

    override fun getBufferSequence(): CharSequence = buffer

    override fun getBufferEnd(): Int = bufferEnd
}

/** Лексема шаблона с абсолютными границами. */
private data class TemplateToken(
    val type: IElementType,
    val start: Int,
    val end: Int,
)

/** Разбивает строку или heredoc на лексемы шаблона. */
private class TemplateTokenizer(
    private val buffer: CharSequence,
    private val start: Int,
    private val end: Int,
) {
    private val tokens = mutableListOf<TemplateToken>()

    fun tokenize(): List<TemplateToken> {
        if (start >= end) return tokens
        if (buffer[start] == '"') {
            add(HclTokenTypes.QUOTE, start, start + 1)
            scanText(start + 1, end, quoted = true)
        } else {
            val headerEnd = heredocHeaderEnd()
            add(HclTokenTypes.HEREDOC_HEADER, start, headerEnd)
            val terminatorStart = heredocTerminatorStart(headerEnd)
            scanText(headerEnd, terminatorStart, quoted = false)
            add(HclTokenTypes.HEREDOC_END, terminatorStart, end)
        }
        return tokens
    }

    private fun scanText(
        from: Int,
        limit: Int,
        quoted: Boolean,
    ) {
        var textStart = from
        var index = from
        while (index < limit) {
            val c = buffer[index]
            when {
                quoted && c == '\\' -> {
                    index = min(index + 2, limit)
                }

                quoted && c == '"' -> {
                    add(HclTokenTypes.TEMPLATE_TEXT, textStart, index)
                    add(HclTokenTypes.QUOTE, index, index + 1)
                    index++
                    textStart = index
                }

                HclTokenScanner.isEscapedTemplateStart(buffer, index, limit) -> {
                    index = min(index + 3, limit)
                }

                HclTokenScanner.isTemplateStart(buffer, index, limit) -> {
                    add(HclTokenTypes.TEMPLATE_TEXT, textStart, index)
                    index = scanTemplate(index, limit)
                    textStart = index
                }

                else -> {
                    index++
                }
            }
        }
        add(HclTokenTypes.TEMPLATE_TEXT, textStart, min(index, limit))
    }

    private fun scanTemplate(
        from: Int,
        limit: Int,
    ): Int {
        val opener = if (buffer[from] == '$') HclTokenTypes.INTERPOLATION_START else HclTokenTypes.DIRECTIVE_START
        add(opener, from, from + 2)
        var depth = 0
        var index = from + 2
        while (index < limit) {
            val token = HclTokenScanner.scan(buffer, index, limit)
            if (token.type == HclTokenTypes.RBRACE && depth == 0) {
                add(HclTokenTypes.TEMPLATE_END, index, token.end)
                return token.end
            }
            if (token.type == HclTokenTypes.LBRACE) depth++
            if (token.type == HclTokenTypes.RBRACE) depth--
            add(token.type, index, token.end)
            index = token.end
        }
        return limit
    }

    private fun heredocHeaderEnd(): Int {
        for (index in start until end) {
            if (buffer[index] == '\n') return index + 1
        }
        return end
    }

    private fun heredocTerminatorStart(headerEnd: Int): Int {
        val marker =
            buffer
                .subSequence(start, headerEnd)
                .toString()
                .trim()
                .removePrefix("<<")
                .removePrefix("-")
        var lastLineStart = headerEnd
        for (index in headerEnd until end) {
            if (buffer[index] == '\n') lastLineStart = index + 1
        }
        val lastLine = buffer.subSequence(lastLineStart, end).toString().trim()
        return if (marker.isNotEmpty() && lastLine == marker) lastLineStart else end
    }

    private fun add(
        type: IElementType,
        from: Int,
        to: Int,
    ) {
        if (to > from) tokens += TemplateToken(type, from, to)
    }
}
