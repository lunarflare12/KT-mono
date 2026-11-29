package dev.dd.hcl.psi

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.openapi.util.TextRange
import com.intellij.psi.ContributedReferenceHost
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNameIdentifierOwner
import com.intellij.psi.PsiReference
import com.intellij.psi.impl.source.resolve.reference.ReferenceProvidersRegistry
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.IncorrectOperationException
import dev.dd.hcl.lang.HclElementTypes
import dev.dd.hcl.lang.HclTokenTypes

/** Любой элемент PSI языка HCL. */
public interface HclElement : PsiElement

/** Выражение HCL. */
public interface HclExpression : HclElement

/** Владелец тела: файл или блок, содержащий атрибуты и вложенные блоки. */
public interface HclBodyOwner : PsiElement {
    public val blocks: List<HclBlock>
        get() = PsiTreeUtil.getChildrenOfTypeAsList(this, HclBlock::class.java)

    public val attributes: List<HclAttribute>
        get() = PsiTreeUtil.getChildrenOfTypeAsList(this, HclAttribute::class.java)

    public fun blocks(type: String): List<HclBlock> = blocks.filter { it.typeName == type }

    public fun block(type: String): HclBlock? = blocks(type).firstOrNull()

    public fun attribute(name: String): HclAttribute? = attributes.firstOrNull { it.name == name }
}

/** Базовый класс составных элементов. */
public abstract class HclElementBase(
    node: ASTNode,
) : ASTWrapperPsiElement(node),
    HclElement {
    protected fun firstIdentifier(): PsiElement? = node.findChildByType(HclTokenTypes.IDENTIFIER)?.psi
}

/** Именованное объявление: атрибут, блок или ключ объекта. Поддерживает переименование. */
public abstract class HclNamedElement(
    node: ASTNode,
) : HclElementBase(node),
    PsiNameIdentifierOwner {
    override fun getName(): String? = nameIdentifier?.let(HclNames::textOf)

    override fun setName(name: String): PsiElement {
        val identifier = nameIdentifier ?: throw IncorrectOperationException("Element has no name")
        identifier.replace(HclElementFactory.createNameLike(project, name, identifier))
        return this
    }

    override fun getTextOffset(): Int = nameIdentifier?.textOffset ?: super.getTextOffset()
}

/** Атрибут `name = value`. */
public class HclAttribute(
    node: ASTNode,
) : HclNamedElement(node) {
    override fun getNameIdentifier(): PsiElement? = firstIdentifier()

    public val value: HclExpression?
        get() = findChildByClass(HclExpression::class.java)
}

/** Блок `type "label" { ... }`. */
public class HclBlock(
    node: ASTNode,
) : HclNamedElement(node),
    HclBodyOwner {
    public val typeIdentifier: PsiElement?
        get() = firstIdentifier()

    public val typeName: String
        get() = typeIdentifier?.text.orEmpty()

    /** Метки блока: идентификаторы или строки между типом и `{`. */
    public val labelElements: List<PsiElement>
        get() {
            val result = mutableListOf<PsiElement>()
            var typeSeen = false
            for (child in node.getChildren(null)) {
                when (child.elementType) {
                    HclTokenTypes.LBRACE -> break
                    HclTokenTypes.IDENTIFIER -> if (typeSeen) result += child.psi else typeSeen = true
                    HclTokenTypes.STRING -> result += child.psi
                }
            }
            return result
        }

    public val labels: List<String>
        get() = labelElements.map(HclNames::textOf)

    /** Имя блока: вторая метка у `resource "type" "name"` и `data "type" "name"`, иначе первая метка или тип. */
    override fun getNameIdentifier(): PsiElement? {
        val labels = labelElements
        val nameIndex = if (typeName in typedBlocks && labels.size > 1) 1 else 0
        return labels.getOrNull(nameIndex) ?: typeIdentifier
    }

    private companion object {
        /** Блоки, у которых первая метка — тип, а имя — вторая метка. */
        val typedBlocks = setOf("resource", "data")
    }
}

/** Объект `{ key = value, ... }`. */
public class HclObject(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression {
    public val elements: List<HclObjectElement>
        get() = PsiTreeUtil.getChildrenOfTypeAsList(this, HclObjectElement::class.java)

    public fun element(name: String): HclObjectElement? = elements.firstOrNull { it.name == name }
}

/** Элемент объекта `key = value`. */
public class HclObjectElement(
    node: ASTNode,
) : HclNamedElement(node) {
    public val key: HclObjectKey?
        get() = findChildByClass(HclObjectKey::class.java)

    override fun getNameIdentifier(): PsiElement? = key?.identifier

    public val value: HclExpression?
        get() {
            val separator = node.findChildByType(HclTokenTypes.EQ) ?: node.findChildByType(HclTokenTypes.COLON) ?: return null
            return PsiTreeUtil.getNextSiblingOfType(separator.psi, HclExpression::class.java)
        }
}

/** Ключ объекта: голое имя или строка. Ссылки добавляют поставщики ссылок плагина. */
public class HclObjectKey(
    node: ASTNode,
) : HclElementBase(node),
    ContributedReferenceHost {
    public val identifier: PsiElement?
        get() = firstChild

    override fun getName(): String? = identifier?.let(HclNames::textOf)

    override fun getReferences(): Array<PsiReference> = ReferenceProvidersRegistry.getReferencesFromProviders(this)
}

/** Вызов функции `name(args...)`. Ссылки добавляют поставщики ссылок плагина. */
public class HclFunctionCall(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression,
    ContributedReferenceHost {
    public val nameElement: PsiElement?
        get() = firstIdentifier()

    public val functionName: String
        get() = nameElement?.text.orEmpty()

    /** Диапазон имени функции внутри вызова. */
    public val nameRange: TextRange
        get() = nameElement?.textRangeInParent ?: TextRange.EMPTY_RANGE

    public val arguments: List<HclExpression>
        get() = PsiTreeUtil.getChildrenOfTypeAsList(this, HclExpression::class.java)

    override fun getReferences(): Array<PsiReference> = ReferenceProvidersRegistry.getReferencesFromProviders(this)
}

/** Литерал: число, true, false, null. */
public class HclLiteral(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression

/** Кортеж `[a, b, c]`. */
public class HclTuple(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression {
    public val elements: List<HclExpression>
        get() = PsiTreeUtil.getChildrenOfTypeAsList(this, HclExpression::class.java)
}

/** Скобки `( expr )`. */
public class HclParenthesized(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression {
    public val expression: HclExpression?
        get() = findChildByClass(HclExpression::class.java)
}

/** Прочие выражения: операторы, условия, for, обращения к результату вызова. */
public class HclCompositeExpression(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression

/** Интерполяция `${...}` или директива `%{...}` внутри строки. */
public class HclTemplateSegment(
    node: ASTNode,
) : HclElementBase(node) {
    public val isInterpolation: Boolean
        get() = node.elementType == HclElementTypes.INTERPOLATION

    public val expression: HclExpression?
        get() = findChildByClass(HclExpression::class.java)
}
