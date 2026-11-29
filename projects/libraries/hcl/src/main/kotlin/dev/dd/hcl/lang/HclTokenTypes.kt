package dev.dd.hcl.lang

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet

/** Тип лексемы HCL. */
public class HclTokenType(
    debugName: String,
) : IElementType(debugName, HclLanguage)

/** Все лексемы основного лексера и лексера шаблонов строк. */
public object HclTokenTypes {
    public val IDENTIFIER: HclTokenType = HclTokenType("IDENTIFIER")
    public val NUMBER: HclTokenType = HclTokenType("NUMBER")
    public val LINE_COMMENT: HclTokenType = HclTokenType("LINE_COMMENT")
    public val BLOCK_COMMENT: HclTokenType = HclTokenType("BLOCK_COMMENT")
    public val LBRACE: HclTokenType = HclTokenType("{")
    public val RBRACE: HclTokenType = HclTokenType("}")
    public val LBRACKET: HclTokenType = HclTokenType("[")
    public val RBRACKET: HclTokenType = HclTokenType("]")
    public val LPAREN: HclTokenType = HclTokenType("(")
    public val RPAREN: HclTokenType = HclTokenType(")")
    public val EQ: HclTokenType = HclTokenType("=")
    public val COMMA: HclTokenType = HclTokenType(",")
    public val DOT: HclTokenType = HclTokenType(".")
    public val COLON: HclTokenType = HclTokenType(":")
    public val QUESTION: HclTokenType = HclTokenType("?")
    public val ARROW: HclTokenType = HclTokenType("=>")
    public val ELLIPSIS: HclTokenType = HclTokenType("...")
    public val OPERATOR: HclTokenType = HclTokenType("OPERATOR")

    // Строки и heredoc лексируются целиком и разбираются лениво как шаблоны
    public val STRING: HclTemplateElementType = HclTemplateElementType("STRING")
    public val HEREDOC: HclTemplateElementType = HclTemplateElementType("HEREDOC")

    // Лексемы внутри шаблонов строк
    public val QUOTE: HclTokenType = HclTokenType("QUOTE")
    public val TEMPLATE_TEXT: HclTokenType = HclTokenType("TEMPLATE_TEXT")
    public val INTERPOLATION_START: HclTokenType = HclTokenType("\${")
    public val DIRECTIVE_START: HclTokenType = HclTokenType("%{")
    public val TEMPLATE_END: HclTokenType = HclTokenType("TEMPLATE_END")
    public val HEREDOC_HEADER: HclTokenType = HclTokenType("HEREDOC_HEADER")
    public val HEREDOC_END: HclTokenType = HclTokenType("HEREDOC_END")

    public val COMMENTS: TokenSet = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT)
    public val STRINGS: TokenSet = TokenSet.create(STRING, HEREDOC)
}
