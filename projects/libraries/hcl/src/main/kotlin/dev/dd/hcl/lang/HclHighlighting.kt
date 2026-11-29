package dev.dd.hcl.lang

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.colors.TextAttributesKey.createTextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/** Цвета элементов HCL. */
public object HclColors {
    public val KEYWORD: TextAttributesKey = createTextAttributesKey("TG_HCL_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    public val BLOCK_TYPE: TextAttributesKey = createTextAttributesKey("TG_HCL_BLOCK_TYPE", DefaultLanguageHighlighterColors.KEYWORD)
    public val ATTRIBUTE: TextAttributesKey = createTextAttributesKey("TG_HCL_ATTRIBUTE", DefaultLanguageHighlighterColors.INSTANCE_FIELD)
    public val FUNCTION_CALL: TextAttributesKey =
        createTextAttributesKey("TG_HCL_FUNCTION_CALL", DefaultLanguageHighlighterColors.FUNCTION_CALL)
    public val TEMPLATE_BRACES: TextAttributesKey =
        createTextAttributesKey("TG_HCL_TEMPLATE_BRACES", DefaultLanguageHighlighterColors.KEYWORD)
    public val STRING: TextAttributesKey = createTextAttributesKey("TG_HCL_STRING", DefaultLanguageHighlighterColors.STRING)
    public val NUMBER: TextAttributesKey = createTextAttributesKey("TG_HCL_NUMBER", DefaultLanguageHighlighterColors.NUMBER)
    public val LINE_COMMENT: TextAttributesKey =
        createTextAttributesKey("TG_HCL_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    public val BLOCK_COMMENT: TextAttributesKey =
        createTextAttributesKey("TG_HCL_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    public val BRACES: TextAttributesKey = createTextAttributesKey("TG_HCL_BRACES", DefaultLanguageHighlighterColors.BRACES)
    public val BRACKETS: TextAttributesKey = createTextAttributesKey("TG_HCL_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    public val PARENTHESES: TextAttributesKey = createTextAttributesKey("TG_HCL_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES)
    public val OPERATOR: TextAttributesKey = createTextAttributesKey("TG_HCL_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    public val COMMA: TextAttributesKey = createTextAttributesKey("TG_HCL_COMMA", DefaultLanguageHighlighterColors.COMMA)
    public val DOT: TextAttributesKey = createTextAttributesKey("TG_HCL_DOT", DefaultLanguageHighlighterColors.DOT)
}

/** Лексическая подсветка. */
public class HclSyntaxHighlighter : SyntaxHighlighterBase() {
    private val keys: Map<IElementType, TextAttributesKey> =
        mapOf(
            HclTokenTypes.STRING to HclColors.STRING,
            HclTokenTypes.HEREDOC to HclColors.STRING,
            HclTokenTypes.NUMBER to HclColors.NUMBER,
            HclTokenTypes.LINE_COMMENT to HclColors.LINE_COMMENT,
            HclTokenTypes.BLOCK_COMMENT to HclColors.BLOCK_COMMENT,
            HclTokenTypes.LBRACE to HclColors.BRACES,
            HclTokenTypes.RBRACE to HclColors.BRACES,
            HclTokenTypes.LBRACKET to HclColors.BRACKETS,
            HclTokenTypes.RBRACKET to HclColors.BRACKETS,
            HclTokenTypes.LPAREN to HclColors.PARENTHESES,
            HclTokenTypes.RPAREN to HclColors.PARENTHESES,
            HclTokenTypes.OPERATOR to HclColors.OPERATOR,
            HclTokenTypes.EQ to HclColors.OPERATOR,
            HclTokenTypes.ARROW to HclColors.OPERATOR,
            HclTokenTypes.QUESTION to HclColors.OPERATOR,
            HclTokenTypes.COLON to HclColors.OPERATOR,
            HclTokenTypes.COMMA to HclColors.COMMA,
            HclTokenTypes.DOT to HclColors.DOT,
            TokenType.BAD_CHARACTER to HighlighterColors.BAD_CHARACTER,
        )

    override fun getHighlightingLexer(): Lexer = HclLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> = pack(keys[tokenType])
}

/** Фабрика подсветки, регистрируемая в plugin.xml. */
public class HclSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(
        project: Project?,
        virtualFile: VirtualFile?,
    ): SyntaxHighlighter = HclSyntaxHighlighter()
}
