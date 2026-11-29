package dev.dd.hcl.lang

import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclPsiFactory

/** Точка входа парсера для платформы. */
public class HclParser : PsiParser {
    override fun parse(
        root: IElementType,
        builder: PsiBuilder,
    ): ASTNode {
        HclGrammar(builder).parseFile(root)
        return builder.treeBuilt
    }
}

/** Связывает лексер, парсер и PSI языка HCL. */
public class HclParserDefinition : ParserDefinition {
    override fun createLexer(project: Project?): Lexer = HclLexer()

    override fun createParser(project: Project?): PsiParser = HclParser()

    override fun getFileNodeType(): IFileElementType = HclElementTypes.FILE

    override fun getCommentTokens(): TokenSet = HclTokenTypes.COMMENTS

    override fun getStringLiteralElements(): TokenSet = HclTokenTypes.STRINGS

    override fun createElement(node: ASTNode): PsiElement = HclPsiFactory.create(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile = HclFile(viewProvider)
}
