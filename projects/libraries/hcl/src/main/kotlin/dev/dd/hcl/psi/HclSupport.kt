package dev.dd.hcl.psi

import com.intellij.lang.ASTNode
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFileFactory
import dev.dd.common.HclEscapes
import dev.dd.hcl.lang.HclElementTypes
import dev.dd.hcl.lang.HclFileType

/** Создание PSI по типу узла. */
public object HclPsiFactory {
    public fun create(node: ASTNode): PsiElement =
        when (node.elementType) {
            HclElementTypes.BLOCK -> HclBlock(node)
            HclElementTypes.ATTRIBUTE -> HclAttribute(node)
            HclElementTypes.OBJECT -> HclObject(node)
            HclElementTypes.OBJECT_ELEMENT -> HclObjectElement(node)
            HclElementTypes.OBJECT_KEY -> HclObjectKey(node)
            HclElementTypes.FUNCTION_CALL -> HclFunctionCall(node)
            HclElementTypes.TRAVERSAL -> HclTraversal(node)
            HclElementTypes.LITERAL -> HclLiteral(node)
            HclElementTypes.TUPLE -> HclTuple(node)
            HclElementTypes.PARENTHESIZED -> HclParenthesized(node)
            HclElementTypes.INTERPOLATION, HclElementTypes.DIRECTIVE -> HclTemplateSegment(node)
            else -> HclCompositeExpression(node)
        }
}

/** Создание фрагментов PSI из текста, нужно для переименования. */
public object HclElementFactory {
    public fun createFile(
        project: Project,
        text: String,
    ): HclFile = PsiFileFactory.getInstance(project).createFileFromText("fragment.hcl", HclFileType, text) as HclFile

    public fun createIdentifier(
        project: Project,
        name: String,
    ): PsiElement = checkNotNull(createFile(project, "$name = 0").attributes.firstOrNull()?.nameIdentifier) { "Invalid identifier: $name" }

    public fun createStringLiteral(
        project: Project,
        value: String,
    ): HclStringLiteral =
        checkNotNull(createFile(project, "x = \"${HclEscapes.escape(value)}\"").attributes.firstOrNull()?.value as? HclStringLiteral) {
            "Invalid string: $value"
        }

    /** Новое имя того же вида, что и старое: строка заменяется строкой, идентификатор идентификатором. */
    public fun createNameLike(
        project: Project,
        name: String,
        like: PsiElement,
    ): PsiElement = if (like is HclStringLiteral) createStringLiteral(project, name) else createIdentifier(project, name)
}

/** Работа с текстом имён и строк. */
public object HclNames {
    public fun textOf(element: PsiElement): String = (element as? HclStringLiteral)?.literalValue ?: element.text
}
