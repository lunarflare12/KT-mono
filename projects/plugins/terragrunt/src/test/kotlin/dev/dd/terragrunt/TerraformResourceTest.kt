package dev.dd.terragrunt

import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.psi.PsiElement
import dev.dd.hcl.psi.HclBlock
import dev.dd.terragrunt.inspection.TerragruntUnresolvedReferenceInspection
import java.io.IOException

/**
 * Ресурсы, источники данных и вызовы модулей в *.tf без схем провайдеров:
 * самописный провайдер `my_resource_1` / `mycorp_*` нигде не объявлен.
 */
class TerraformResourceTest : TerragruntTestCase() {
    override fun setUp() {
        super.setUp()
        addFile(
            "modules/custom/main.tf",
            """
            resource "my_resource_1" "main" {
              name  = "primary"
              count = 2
              settings = {
                tier = "gold"
              }
              network_interface {
                subnet = "a"
              }
            }

            resource "my_resource_1" "backup" {
              for_each = toset(["a", "b"])
              name     = each.key
            }

            resource "mycorp_thing" "widget" {
              owner = my_resource_1.main[0].name
            }

            data "mycorp_lookup" "zone" {
              key = "z"
            }

            data "external_registry" "image" {
              tag = "latest"
            }

            module "child" {
              source = "./child"
            }

            module "remote" {
              source = "git::https://example.com/remote.git"
            }
            """,
        )
        addFile(
            "modules/custom/child/outputs.tf",
            """
            output "endpoint" {
              value = "https://example.invalid"
            }

            output "port" {
              value = 443
            }
            """,
        )
    }

    /** Открывает (перезаписывая) outputs.tf модуля с выражением [expression] в значении output. */
    private fun openOutput(expression: String) = openModuleFile("output \"example_outputs\" {\n  value = $expression\n}\n")

    /** Перезаписывает outputs.tf модуля текстом [text] и ставит каретку на место маркера. */
    private fun openModuleFile(text: String) {
        val source = text.trimIndent()
        val caret = source.indexOf(CARET)
        val content = source.replace(CARET, "")
        val existing = myFixture.findFileInTempDir(OUTPUTS)
        val file = existing ?: myFixture.tempDirFixture.createFile(OUTPUTS, content)
        if (existing != null) WriteAction.runAndWait<IOException> { VfsUtil.saveText(existing, content) }
        myFixture.configureFromExistingVirtualFile(file)
        if (caret >= 0) myFixture.editor.caretModel.moveToOffset(caret)
    }

    private fun fileText(path: String): String = psiManager.findFile(myFixture.findFileInTempDir(path))!!.text

    private fun assertResolvesTo(
        expression: String,
        fileName: String,
        firstLine: String,
    ) {
        openOutput(expression)
        val target = resolveAtCaret()
        assertNotNull("Reference at caret is not resolved: $expression", target)
        assertEquals(fileName, target!!.containingFile.name)
        assertEquals(
            firstLine,
            target.text
                .lineSequence()
                .first()
                .trim(),
        )
    }

    private fun assertResolvesToMainResource(expression: String) =
        assertResolvesTo(expression, "main.tf", "resource \"my_resource_1\" \"main\" {")

    private fun mainResource(): PsiElement {
        openOutput("my_resource_1.ma${CARET}in.id")
        return resolveAtCaret() as HclBlock
    }

    fun testResourceNameNavigatesToBlock() = assertResolvesToMainResource("my_resource_1.ma${CARET}in")

    fun testDeclaredArgumentNavigatesToArgument() = assertResolvesTo("my_resource_1.main.na${CARET}me", "main.tf", "name  = \"primary\"")

    fun testComputedAttributeFallsBackToResourceBlock() = assertResolvesToMainResource("my_resource_1.main.i${CARET}d")

    fun testMetaArgumentIsNotResourceField() = assertResolvesToMainResource("my_resource_1.main.cou${CARET}nt")

    fun testIndexedAccess() = assertResolvesTo("my_resource_1.main[0].na${CARET}me", "main.tf", "name  = \"primary\"")

    fun testSplatFallsBackToResourceBlock() = assertResolvesToMainResource("my_resource_1.main[*].i${CARET}d")

    fun testLegacySplat() = assertResolvesTo("my_resource_1.main.*.na${CARET}me", "main.tf", "name  = \"primary\"")

    fun testForEachKey() = assertResolvesTo("my_resource_1.backup[\"a\"].na${CARET}me", "main.tf", "name     = each.key")

    fun testNestedBlockArgument() = assertResolvesTo("my_resource_1.main.network_interface[0].sub${CARET}net", "main.tf", "subnet = \"a\"")

    fun testNestedBlock() = assertResolvesTo("my_resource_1.main.network_inter${CARET}face", "main.tf", "network_interface {")

    fun testObjectArgumentMember() = assertResolvesTo("my_resource_1.main.settings.ti${CARET}er", "main.tf", "tier = \"gold\"")

    fun testInsideStringInterpolation() =
        assertResolvesTo("\"id-\${mycorp_thing.wid${CARET}get.owner}\"", "main.tf", "resource \"mycorp_thing\" \"widget\" {")

    fun testInsideForExpression() =
        assertResolvesTo("[for r in my_resource_1.back${CARET}up : r.name]", "main.tf", "resource \"my_resource_1\" \"backup\" {")

    fun testDataSourceAndItsArgument() {
        assertResolvesTo("data.mycorp_lookup.zo${CARET}ne.result", "main.tf", "data \"mycorp_lookup\" \"zone\" {")
        assertResolvesTo("data.mycorp_lookup.zone.k${CARET}ey", "main.tf", "key = \"z\"")
    }

    fun testModuleCallAndModuleOutput() {
        assertResolvesTo("module.chi${CARET}ld.endpoint", "main.tf", "module \"child\" {")
        assertResolvesTo("module.child.endp${CARET}oint", "outputs.tf", "output \"endpoint\" {")
    }

    fun testReferenceInsideResourceArgument() {
        myFixture.configureFromTempProjectFile("modules/custom/main.tf")
        val text = myFixture.editor.document.text
        myFixture.editor.caretModel.moveToOffset(text.indexOf("my_resource_1.main[0].name") + "my_resource_1.ma".length)
        assertEquals("resource \"my_resource_1\" \"main\" {", resolveAtCaret()!!.text.lineSequence().first())
    }

    fun testFindUsagesOfResource() {
        val usages = myFixture.findUsages(mainResource())
        assertEquals(2, usages.size)
    }

    fun testRenameResourceKeepsTypeAndComputedAttributes() {
        myFixture.renameElement(mainResource(), "primary")
        assertEquals("output \"example_outputs\" {\n  value = my_resource_1.primary.id\n}", fileText(OUTPUTS))
        val main = fileText("modules/custom/main.tf")
        assertTrue(main.contains("resource \"my_resource_1\" \"primary\" {"))
        assertTrue(main.contains("owner = my_resource_1.primary[0].name"))
    }

    fun testCompletionOfRootsTypesNamesAndFields() {
        openOutput(CARET)
        assertContainsElements(completionVariants(), "my_resource_1", "mycorp_thing", "data", "module", "var", "local")
        openOutput("my_resource_1.$CARET")
        assertSameElements(completionVariants(), "main", "backup")
        openOutput("my_resource_1.main.$CARET")
        assertSameElements(completionVariants(), "name", "settings", "network_interface")
        openOutput("my_resource_1.main[0].$CARET")
        assertSameElements(completionVariants(), "name", "settings", "network_interface")
    }

    fun testCompletionOfDataSourcesAndModuleOutputs() {
        openOutput("data.$CARET")
        assertSameElements(completionVariants(), "mycorp_lookup", "external_registry")
        openOutput("module.$CARET")
        assertSameElements(completionVariants(), "child", "remote")
        openOutput("module.child.$CARET")
        assertSameElements(completionVariants(), "endpoint", "port")
    }

    fun testInspectionReportsOnlyMissingNames() {
        myFixture.enableInspections(TerragruntUnresolvedReferenceInspection::class.java)
        openModuleFile(
            """
            output "ok" {
              value = [
                my_resource_1.main.id,
                my_resource_1.main[0].any.computed.path,
                my_resource_1.backup["a"].arn,
                my_resource_1.main.settings.unknown,
                aws_vpc.undeclared.id,
                data.unknown_type.x.y,
                data.mycorp_lookup.zone.result,
                module.remote.anything,
                [for r in my_resource_1.main : r.name],
                "${'$'}{mycorp_thing.widget.status}",
              ]
            }

            output "broken" {
              value = [
                my_resource_1.<warning descr="Cannot resolve 'missing' in 'my_resource_1'">missing</warning>.id,
                data.mycorp_lookup.<warning descr="Cannot resolve 'nope' in 'data.mycorp_lookup'">nope</warning>.id,
                module.<warning descr="Cannot resolve 'nope' in 'module'">nope</warning>.x,
                module.child.<warning descr="Cannot resolve 'nope' in 'module.child'">nope</warning>,
              ]
            }
            """,
        )
        myFixture.checkHighlighting(true, false, false)
    }

    private companion object {
        const val OUTPUTS = "modules/custom/outputs.tf"
    }
}
