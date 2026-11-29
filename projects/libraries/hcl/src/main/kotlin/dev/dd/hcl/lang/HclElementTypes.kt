package dev.dd.hcl.lang

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilderFactory
import com.intellij.psi.PsiElement
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.ILazyParseableElementType
import dev.dd.hcl.psi.HclStringLiteral

/** Тип составного узла дерева HCL. */
public class HclElementType(
    debugName: String,
) : IElementType(debugName, HclLanguage)

/** Составные узлы, которые строит [HclGrammar]. */
public object HclElementTypes {
    public val FILE: IFileElementType = IFileElementType(HclLanguage)
    public val BLOCK: HclElementType = HclElementType("BLOCK")
    public val ATTRIBUTE: HclElementType = HclElementType("ATTRIBUTE")
    public val OBJECT: HclElementType = HclElementType("OBJECT")
    public val OBJECT_ELEMENT: HclElementType = HclElementType("OBJECT_ELEMENT")
    public val OBJECT_KEY: HclElementType = HclElementType("OBJECT_KEY")
    public val TUPLE: HclElementType = HclElementType("TUPLE")
    public val FUNCTION_CALL: HclElementType = HclElementType("FUNCTION_CALL")
    public val TRAVERSAL: HclElementType = HclElementType("TRAVERSAL")
    public val ACCESS_EXPRESSION: HclElementType = HclElementType("ACCESS_EXPRESSION")
    public val LITERAL: HclElementType = HclElementType("LITERAL")
    public val PARENTHESIZED: HclElementType = HclElementType("PARENTHESIZED")
    public val UNARY: HclElementType = HclElementType("UNARY")
    public val BINARY: HclElementType = HclElementType("BINARY")
    public val CONDITIONAL: HclElementType = HclElementType("CONDITIONAL")
    public val FOR_EXPRESSION: HclElementType = HclElementType("FOR_EXPRESSION")
    public val INTERPOLATION: HclElementType = HclElementType("INTERPOLATION")
    public val DIRECTIVE: HclElementType = HclElementType("DIRECTIVE")
}

/**
 * Строка или heredoc: в основном дереве это одна лексема,
 * а её содержимое (текст и интерполяции) разбирается лениво при первом обращении.
 */
public class HclTemplateElementType(
    debugName: String,
) : ILazyParseableElementType(debugName, HclLanguage) {
    override fun doParseContents(
        chameleon: ASTNode,
        psi: PsiElement,
    ): ASTNode? {
        val builder =
            PsiBuilderFactory
                .getInstance()
                .createBuilder(psi.project, chameleon, HclTemplateLexer(), HclLanguage, chameleon.chars)
        HclGrammar(builder).parseTemplate(this)
        return builder.treeBuilt.firstChildNode
    }

    override fun createNode(text: CharSequence?): ASTNode = HclStringLiteral(this, text)
}
