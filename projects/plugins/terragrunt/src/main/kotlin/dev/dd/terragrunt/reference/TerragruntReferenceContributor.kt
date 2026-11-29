package dev.dd.terragrunt.reference

import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceContributor
import com.intellij.psi.PsiReferenceProvider
import com.intellij.psi.PsiReferenceRegistrar
import com.intellij.util.ProcessingContext
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclObjectKey
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.hcl.psi.HclTraversal

/**
 * Подключает ссылки Terragrunt к PSI языка HCL: библиотека языка не знает о модели Terragrunt,
 * поэтому элементы получают ссылки через поставщиков, зарегистрированных здесь.
 */
class TerragruntReferenceContributor : PsiReferenceContributor() {
    override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
        register(registrar, HclTraversal::class.java, SymbolPathReference::forTraversal)
        register(registrar, HclStringLiteral::class.java, FilePathReference::forLiteral)
        register(registrar, HclFunctionCall::class.java, FunctionPathReference::forCall)
        register(registrar, HclObjectKey::class.java, ModuleVariableReference::forKey)
    }

    private fun <T : PsiElement> register(
        registrar: PsiReferenceRegistrar,
        type: Class<T>,
        references: (T) -> Array<PsiReference>,
    ) {
        registrar.registerReferenceProvider(PlatformPatterns.psiElement(type), TypedReferenceProvider(type, references))
    }

    /** Поставщик ссылок для элементов одного класса PSI. */
    private class TypedReferenceProvider<T : PsiElement>(
        private val type: Class<T>,
        private val references: (T) -> Array<PsiReference>,
    ) : PsiReferenceProvider() {
        override fun getReferencesByElement(
            element: PsiElement,
            context: ProcessingContext,
        ): Array<PsiReference> = if (type.isInstance(element)) references(type.cast(element)) else PsiReference.EMPTY_ARRAY
    }
}
