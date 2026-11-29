package dev.dd.hcl.lang

import com.intellij.lang.cacheBuilder.DefaultWordsScanner
import com.intellij.lang.cacheBuilder.WordsScanner
import com.intellij.lang.findUsages.FindUsagesProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.tree.TokenSet
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclNamedElement
import dev.dd.hcl.psi.HclObjectElement

/** Поиск использований объявлений; слова внутри строк индексируются как код, чтобы находить интерполяции. */
public class HclFindUsagesProvider : FindUsagesProvider {
    override fun getWordsScanner(): WordsScanner =
        DefaultWordsScanner(
            HclLexer(),
            TokenSet.create(HclTokenTypes.IDENTIFIER, HclTokenTypes.STRING, HclTokenTypes.HEREDOC),
            HclTokenTypes.COMMENTS,
            TokenSet.EMPTY,
        )

    override fun canFindUsagesFor(psiElement: PsiElement): Boolean = psiElement is HclNamedElement

    override fun getHelpId(psiElement: PsiElement): String? = null

    override fun getType(element: PsiElement): String =
        when (element) {
            is HclBlock -> element.typeName
            is HclAttribute -> "attribute"
            is HclObjectElement -> "key"
            else -> ""
        }

    override fun getDescriptiveName(element: PsiElement): String = (element as? HclNamedElement)?.name.orEmpty()

    override fun getNodeText(
        element: PsiElement,
        useFullName: Boolean,
    ): String = getDescriptiveName(element)
}
