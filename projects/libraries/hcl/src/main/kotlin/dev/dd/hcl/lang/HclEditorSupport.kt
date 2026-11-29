package dev.dd.hcl.lang

import com.intellij.lang.BracePair
import com.intellij.lang.Commenter
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/** Парные скобки для подсветки и автозакрытия. */
public class HclBraceMatcher : PairedBraceMatcher {
    private val pairs =
        arrayOf(
            BracePair(HclTokenTypes.LBRACE, HclTokenTypes.RBRACE, true),
            BracePair(HclTokenTypes.LBRACKET, HclTokenTypes.RBRACKET, false),
            BracePair(HclTokenTypes.LPAREN, HclTokenTypes.RPAREN, false),
        )

    override fun getPairs(): Array<BracePair> = pairs

    override fun isPairedBracesAllowedBeforeType(
        lbraceType: IElementType,
        contextType: IElementType?,
    ): Boolean = true

    override fun getCodeConstructStart(
        file: PsiFile?,
        openingBraceOffset: Int,
    ): Int = openingBraceOffset
}

/** Комментирование строк (#) и блоков. */
public class HclCommenter : Commenter {
    override fun getLineCommentPrefix(): String = "# "

    override fun getBlockCommentPrefix(): String = "/*"

    override fun getBlockCommentSuffix(): String = "*/"

    override fun getCommentedBlockCommentPrefix(): String? = null

    override fun getCommentedBlockCommentSuffix(): String? = null
}
