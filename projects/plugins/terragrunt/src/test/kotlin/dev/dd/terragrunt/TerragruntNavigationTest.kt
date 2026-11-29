package dev.dd.terragrunt

import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiFile
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclObjectElement

/** Переход к объявлению (Cmd+клик) по переменным и путям. */
class TerragruntNavigationTest : TerragruntTestCase() {
    private fun openVpc(
        marked: String,
        body: String = "",
    ) {
        addLiveLayout()
        val text = vpcConfig(body)
        if (marked.isEmpty()) {
            open(VPC, text)
            return
        }
        val index = text.indexOf(marked.replace(CARET, ""))
        assertTrue("Marker not found: $marked", index >= 0)
        open(VPC, text.substring(0, index) + marked + text.substring(index + marked.length - CARET.length))
    }

    private fun assertResolvesTo(
        fileName: String,
        text: String,
    ) {
        val target = resolveAtCaret()
        assertNotNull("Reference at caret is not resolved", target)
        assertEquals(fileName, target!!.containingFile.name)
        assertEquals(
            text,
            target.text
                .lineSequence()
                .first()
                .trim(),
        )
    }

    fun testLocalInsideInterpolationAndExpression() {
        openVpc("name = local.na<caret>me")
        val target = resolveAtCaret() as HclAttribute
        assertEquals("name", target.name)
        assertEquals("locals", (target.parent as HclBlock).typeName)
    }

    fun testIncludeBlockAndIncludedLocal() {
        openVpc("include.ro<caret>ot.locals.region")
        assertResolvesTo("terragrunt.hcl", "include \"root\" {")
    }

    fun testIncludedLocalInsideString() {
        openVpc("include.root.locals.reg<caret>ion")
        assertResolvesTo("root.hcl", "region  = \"eu-west-1\"")
    }

    fun testReadTerragruntConfigLocal() {
        openVpc("", "locals {\n  owner = local.common.locals.te<caret>am\n}")
        assertResolvesTo("common.hcl", "team = \"core\"")
    }

    fun testObjectMember() {
        openVpc("", "locals {\n  owner = local.tags.ow<caret>ner\n}")
        val target = resolveAtCaret() as HclObjectElement
        assertEquals("owner", target.name)
    }

    fun testDependencyBlockAndModuleOutput() {
        openVpc("dependency.network.outputs.zo<caret>ne")
        assertResolvesTo("outputs.tf", "output \"zone\" {")
    }

    fun testDependencyMockOnlyOutput() {
        openVpc("", "locals {\n  ids = dependency.network.outputs.subnet_i<caret>ds\n}")
        val target = resolveAtCaret() as HclObjectElement
        assertEquals("subnet_ids", target.name)
    }

    fun testDependencyName() {
        openVpc("dependency.netw<caret>ork.outputs.zone")
        assertResolvesTo("terragrunt.hcl", "dependency \"network\" {")
    }

    fun testInputKeyNavigatesToModuleVariable() {
        openVpc("  ci<caret>dr = ")
        assertResolvesTo("variables.tf", "variable \"cidr\" {")
    }

    fun testFindInParentFoldersPath() {
        openVpc("find_in_parent_folders(\"root<caret>.hcl\")")
        assertEquals("root.hcl", (resolveAtCaret() as PsiFile).name)
    }

    fun testReadTerragruntConfigPath() {
        openVpc("find_in_parent_folders(\"common<caret>.hcl\")")
        assertEquals("common.hcl", (resolveAtCaret() as PsiFile).name)
    }

    fun testDependencyConfigPath() {
        openVpc("config_path  = \"../net<caret>work\"")
        val target = resolveAtCaret() as PsiFile
        assertEquals("terragrunt.hcl", target.name)
        assertEquals("network", target.virtualFile.parent.name)
    }

    fun testTerraformSourceNavigatesToModuleDirectory() {
        openVpc("source = \"../../../modules//v<caret>pc\"")
        assertEquals("vpc", (resolveAtCaret() as PsiDirectory).name)
    }

    fun testTerraformVarInModule() {
        addFile("modules/x/variables.tf", "variable \"region\" {\n  type = string\n}")
        open("modules/x/main.tf", "locals {\n  r = var.reg<caret>ion\n}")
        assertResolvesTo("variables.tf", "variable \"region\" {")
    }

    fun testTerraformModuleSource() {
        addFile("modules/x/main.tf", "")
        open("stacks/main.tf", "module \"x\" {\n  source = \"../modules/<caret>x\"\n}")
        assertEquals("x", (resolveAtCaret() as PsiDirectory).name)
    }

    fun testFindUsagesOfLocal() {
        openVpc("  na<caret>me   = \"vpc-")
        val usages = myFixture.findUsages(myFixture.elementAtCaret)
        assertEquals(1, usages.size)
        assertEquals("local.name", usages.single().element!!.text)
    }

    fun testRenameLocalUpdatesInterpolationReferences() {
        addFile("x/terragrunt.hcl", "")
        open(
            "y/terragrunt.hcl",
            """
            locals {
              reg<caret>ion = "eu"
              name   = "vpc-${'$'}{local.region}"
            }
            inputs = { region = local.region }
            """,
        )
        myFixture.renameElementAtCaret("zone")
        assertEquals(
            """
            locals {
              zone = "eu"
              name   = "vpc-${'$'}{local.zone}"
            }
            inputs = { region = local.zone }
            """.trimIndent(),
            myFixture.editor.document.text,
        )
    }
}
