package dev.dd.hcl.lang

import com.intellij.lang.PsiBuilder
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet

/**
 * Рекурсивный парсер HCL поверх [PsiBuilder].
 * Один и тот же разбор выражений используется и для файла, и для интерполяций внутри строк.
 */
public class HclGrammar(
    private val builder: PsiBuilder,
) {
    private val literalKeywords = setOf("true", "false", "null")
    private val binaryPrecedence =
        mapOf(
            "||" to 1,
            "&&" to 2,
            "==" to 3,
            "!=" to 3,
            "<" to 4,
            ">" to 4,
            "<=" to 4,
            ">=" to 4,
            "+" to 5,
            "-" to 5,
            "*" to 6,
            "/" to 6,
            "%" to 6,
        )
    private val objectKeySeparators = TokenSet.create(HclTokenTypes.EQ, HclTokenTypes.COLON)
    private val traversalContinuation = TokenSet.create(HclTokenTypes.DOT, HclTokenTypes.LBRACKET, HclTokenTypes.LPAREN)

    /** Разбор файла: последовательность атрибутов и блоков. */
    public fun parseFile(root: IElementType) {
        val marker = builder.mark()
        while (!builder.eof()) parseBodyItem()
        marker.done(root)
    }

    /** Разбор содержимого строки или heredoc. */
    public fun parseTemplate(root: IElementType) {
        val marker = builder.mark()
        while (!builder.eof()) {
            when (builder.tokenType) {
                HclTokenTypes.INTERPOLATION_START -> parseTemplateSegment(HclElementTypes.INTERPOLATION) { parseExpression() }
                HclTokenTypes.DIRECTIVE_START -> parseTemplateSegment(HclElementTypes.DIRECTIVE) { parseDirectiveBody() }
                else -> builder.advanceLexer()
            }
        }
        marker.done(root)
    }

    private fun parseBodyItem() {
        if (builder.tokenType != HclTokenTypes.IDENTIFIER) {
            errorAdvance("Attribute or block expected")
            return
        }
        val marker = builder.mark()
        builder.advanceLexer()
        if (builder.tokenType == HclTokenTypes.EQ) {
            builder.advanceLexer()
            parseExpression()
            marker.done(HclElementTypes.ATTRIBUTE)
            return
        }
        while (!newlineBefore() && (builder.tokenType == HclTokenTypes.IDENTIFIER || builder.tokenType == HclTokenTypes.STRING)) {
            builder.advanceLexer()
        }
        if (builder.tokenType == HclTokenTypes.LBRACE && !newlineBefore()) {
            builder.advanceLexer()
            while (!builder.eof() && builder.tokenType != HclTokenTypes.RBRACE) parseBodyItem()
            expect(HclTokenTypes.RBRACE, "'}' expected")
        } else {
            builder.error("'=' or '{' expected")
        }
        marker.done(HclElementTypes.BLOCK)
    }

    /** Выражение с тернарным оператором на верхнем уровне. */
    public fun parseExpression() {
        val marker = builder.mark()
        parseBinary(0)
        if (builder.tokenType == HclTokenTypes.QUESTION) {
            builder.advanceLexer()
            parseExpression()
            expect(HclTokenTypes.COLON, "':' expected")
            parseExpression()
            marker.done(HclElementTypes.CONDITIONAL)
        } else {
            marker.drop()
        }
    }

    private fun parseBinary(minPrecedence: Int) {
        var left = builder.mark()
        parseUnary()
        while (true) {
            val precedence = currentBinaryPrecedence() ?: break
            if (precedence < minPrecedence) break
            builder.advanceLexer()
            parseBinary(precedence + 1)
            left.done(HclElementTypes.BINARY)
            left = left.precede()
        }
        left.drop()
    }

    private fun currentBinaryPrecedence(): Int? =
        if (builder.tokenType == HclTokenTypes.OPERATOR) binaryPrecedence[builder.tokenText] else null

    private fun parseUnary() {
        if (builder.tokenType == HclTokenTypes.OPERATOR && (builder.tokenText == "!" || builder.tokenText == "-")) {
            val marker = builder.mark()
            builder.advanceLexer()
            parseUnary()
            marker.done(HclElementTypes.UNARY)
        } else {
            parsePostfix()
        }
    }

    private fun parsePostfix() {
        if (builder.tokenType == HclTokenTypes.IDENTIFIER && builder.tokenText !in literalKeywords &&
            builder.lookAhead(1) != HclTokenTypes.LPAREN
        ) {
            val marker = builder.mark()
            builder.advanceLexer()
            parseAccessors()
            marker.done(HclElementTypes.TRAVERSAL)
            return
        }
        val marker = builder.mark()
        if (!parsePrimary()) {
            marker.drop()
            return
        }
        if (parseAccessors()) marker.done(HclElementTypes.ACCESS_EXPRESSION) else marker.drop()
    }

    /** Обращения `.name`, `[index]`, `.*` и `[*]`. Возвращает true, если было хотя бы одно. */
    private fun parseAccessors(): Boolean {
        var parsed = false
        while (true) {
            when (builder.tokenType) {
                HclTokenTypes.DOT -> {
                    builder.advanceLexer()
                    if (builder.tokenType == HclTokenTypes.IDENTIFIER || builder.tokenType == HclTokenTypes.NUMBER || isOperator("*")) {
                        builder.advanceLexer()
                    } else {
                        builder.error("Attribute name expected")
                    }
                }

                HclTokenTypes.LBRACKET -> {
                    builder.advanceLexer()
                    if (isOperator("*")) builder.advanceLexer() else parseExpression()
                    expect(HclTokenTypes.RBRACKET, "']' expected")
                }

                else -> {
                    return parsed
                }
            }
            parsed = true
        }
    }

    private fun parsePrimary(): Boolean {
        when (builder.tokenType) {
            HclTokenTypes.NUMBER -> {
                parseLiteral()
            }

            HclTokenTypes.IDENTIFIER -> {
                if (builder.tokenText in literalKeywords) parseLiteral() else parseFunctionCall()
            }

            HclTokenTypes.STRING, HclTokenTypes.HEREDOC -> {
                builder.advanceLexer()
            }

            HclTokenTypes.LBRACE -> {
                parseObject()
            }

            HclTokenTypes.LBRACKET -> {
                parseTuple()
            }

            HclTokenTypes.LPAREN -> {
                parseParenthesized()
            }

            else -> {
                builder.error("Expression expected")
                return false
            }
        }
        return true
    }

    private fun parseLiteral() {
        val marker = builder.mark()
        builder.advanceLexer()
        marker.done(HclElementTypes.LITERAL)
    }

    private fun parseFunctionCall() {
        val marker = builder.mark()
        builder.advanceLexer()
        expect(HclTokenTypes.LPAREN, "'(' expected")
        while (!builder.eof() && builder.tokenType != HclTokenTypes.RPAREN) {
            val start = builder.currentOffset
            parseExpression()
            if (builder.tokenType == HclTokenTypes.ELLIPSIS) builder.advanceLexer()
            if (builder.tokenType ==
                HclTokenTypes.COMMA
            ) {
                builder.advanceLexer()
            } else if (builder.currentOffset == start ||
                builder.tokenType != HclTokenTypes.RPAREN
            ) {
                break
            }
        }
        expect(HclTokenTypes.RPAREN, "')' expected")
        marker.done(HclElementTypes.FUNCTION_CALL)
    }

    private fun parseObject() {
        val marker = builder.mark()
        builder.advanceLexer()
        if (isKeyword("for")) {
            parseForExpression()
        } else {
            while (!builder.eof() && builder.tokenType != HclTokenTypes.RBRACE) {
                val start = builder.currentOffset
                parseObjectElement()
                if (builder.tokenType == HclTokenTypes.COMMA) builder.advanceLexer()
                if (builder.currentOffset == start) errorAdvance("Unexpected token")
            }
        }
        expect(HclTokenTypes.RBRACE, "'}' expected")
        marker.done(HclElementTypes.OBJECT)
    }

    private fun parseObjectElement() {
        val marker = builder.mark()
        parseObjectKey()
        if (builder.tokenType in objectKeySeparators) {
            builder.advanceLexer()
            parseExpression()
        } else {
            builder.error("'=' expected")
        }
        marker.done(HclElementTypes.OBJECT_ELEMENT)
    }

    private fun parseObjectKey() {
        val isBareName = builder.tokenType == HclTokenTypes.IDENTIFIER && builder.lookAhead(1) !in traversalContinuation
        val isQuotedName = builder.tokenType == HclTokenTypes.STRING && builder.lookAhead(1) in objectKeySeparators
        if (isBareName || isQuotedName) {
            val marker = builder.mark()
            builder.advanceLexer()
            marker.done(HclElementTypes.OBJECT_KEY)
        } else {
            parseExpression()
        }
    }

    private fun parseTuple() {
        val marker = builder.mark()
        builder.advanceLexer()
        if (isKeyword("for")) {
            parseForExpression()
        } else {
            while (!builder.eof() && builder.tokenType != HclTokenTypes.RBRACKET) {
                val start = builder.currentOffset
                parseExpression()
                if (builder.tokenType == HclTokenTypes.COMMA) {
                    builder.advanceLexer()
                } else {
                    if (builder.currentOffset == start && builder.tokenType != HclTokenTypes.RBRACKET) errorAdvance("Unexpected token")
                    break
                }
            }
        }
        expect(HclTokenTypes.RBRACKET, "']' expected")
        marker.done(HclElementTypes.TUPLE)
    }

    private fun parseParenthesized() {
        val marker = builder.mark()
        builder.advanceLexer()
        parseExpression()
        expect(HclTokenTypes.RPAREN, "')' expected")
        marker.done(HclElementTypes.PARENTHESIZED)
    }

    /** `for k, v in collection : result if condition` внутри `[...]` или `{...}`. */
    private fun parseForExpression() {
        val marker = builder.mark()
        parseForHeader()
        expect(HclTokenTypes.COLON, "':' expected")
        parseExpression()
        if (builder.tokenType == HclTokenTypes.ARROW) {
            builder.advanceLexer()
            parseExpression()
            if (builder.tokenType == HclTokenTypes.ELLIPSIS) builder.advanceLexer()
        }
        if (isKeyword("if")) {
            builder.advanceLexer()
            parseExpression()
        }
        marker.done(HclElementTypes.FOR_EXPRESSION)
    }

    private fun parseForHeader() {
        builder.advanceLexer()
        expect(HclTokenTypes.IDENTIFIER, "Iterator name expected")
        if (builder.tokenType == HclTokenTypes.COMMA) {
            builder.advanceLexer()
            expect(HclTokenTypes.IDENTIFIER, "Iterator name expected")
        }
        if (isKeyword("in")) builder.advanceLexer() else builder.error("'in' expected")
        parseExpression()
    }

    private fun parseTemplateSegment(
        type: IElementType,
        body: () -> Unit,
    ) {
        val marker = builder.mark()
        builder.advanceLexer()
        skipStripMarker()
        body()
        skipStripMarker()
        if (builder.tokenType != HclTokenTypes.TEMPLATE_END && !builder.eof()) {
            val error = builder.mark()
            while (!builder.eof() && builder.tokenType != HclTokenTypes.TEMPLATE_END) builder.advanceLexer()
            error.error("'}' expected")
        }
        if (builder.tokenType == HclTokenTypes.TEMPLATE_END) builder.advanceLexer()
        marker.done(type)
    }

    private fun parseDirectiveBody() {
        when {
            isKeyword("if") -> {
                builder.advanceLexer()
                parseExpression()
            }

            isKeyword("for") -> {
                parseForHeader()
            }

            builder.tokenType == HclTokenTypes.IDENTIFIER -> {
                builder.advanceLexer()
            }

            else -> {
                builder.error("Template directive expected")
            }
        }
    }

    private fun skipStripMarker() {
        if (isOperator("~")) builder.advanceLexer()
    }

    /** Есть ли перевод строки между предыдущей значимой лексемой и текущей. */
    private fun newlineBefore(): Boolean {
        var step = -1
        while (true) {
            val type = builder.rawLookup(step) ?: return false
            when {
                type == TokenType.WHITE_SPACE -> {
                    val text = builder.originalText.subSequence(builder.rawTokenTypeStart(step), builder.rawTokenTypeStart(step + 1))
                    if (text.contains('\n')) return true
                }

                type !in HclTokenTypes.COMMENTS -> {
                    return false
                }
            }
            step--
        }
    }

    private fun isKeyword(text: String): Boolean = builder.tokenType == HclTokenTypes.IDENTIFIER && builder.tokenText == text

    private fun isOperator(text: String): Boolean = builder.tokenType == HclTokenTypes.OPERATOR && builder.tokenText == text

    private fun expect(
        type: IElementType,
        message: String,
    ): Boolean {
        if (builder.tokenType == type) {
            builder.advanceLexer()
            return true
        }
        builder.error(message)
        return false
    }

    private fun errorAdvance(message: String) {
        val marker = builder.mark()
        builder.advanceLexer()
        marker.error(message)
    }
}
