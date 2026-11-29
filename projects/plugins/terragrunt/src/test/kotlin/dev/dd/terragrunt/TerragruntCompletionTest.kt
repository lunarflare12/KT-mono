package dev.dd.terragrunt

import com.intellij.codeInsight.lookup.LookupElementPresentation

/** Автодополнение переменных, ключей inputs, функций, блоков и get_env. */
class TerragruntCompletionTest : TerragruntTestCase() {
    private fun openVpcWithBody(body: String) {
        addLiveLayout()
        open(VPC, vpcConfig(body))
    }

    private fun presentation(name: String): LookupElementPresentation {
        val element = myFixture.lookupElements!!.first { it.lookupString == name }
        return LookupElementPresentation.renderElement(element)
    }

    private fun select(name: String) {
        myFixture.lookup.currentItem = myFixture.lookupElements!!.first { it.lookupString == name }
        myFixture.finishLookup('\n')
    }

    fun testLocals() {
        openVpcWithBody("locals {\n  x = local.<caret>\n}")
        assertSameElements(completionVariants(), "common", "name", "tags")
    }

    fun testIncludes() {
        addFile("env.hcl", "locals {\n  env = \"prod\"\n}")
        openVpcWithBody("include \"env\" {\n  path = find_in_parent_folders(\"env.hcl\")\n}\nlocals {\n  x = include.<caret>\n}")
        assertSameElements(completionVariants(), "root", "env")
    }

    fun testIncludedLocalsShowSourceFile() {
        openVpcWithBody("locals {\n  x = include.root.locals.<caret>\n}")
        assertSameElements(completionVariants(), "account", "region")
        val region = presentation("region")
        assertEquals("  ../../../root.hcl", region.tailText)
        assertEquals("local: \"eu-west-1\"", region.typeText)
    }

    fun testIncludeMembers() {
        openVpcWithBody("locals {\n  x = include.root.<caret>\n}")
        assertSameElements(completionVariants(), "locals", "inputs", "dependency")
    }

    fun testReadTerragruntConfigMembers() {
        openVpcWithBody("locals {\n  x = local.common.locals.<caret>\n}")
        assertSameElements(completionVariants(), "team")
        select("team")
        assertTrue(
            myFixture.editor.document.text
                .contains("x = local.common.locals.team\n"),
        )
    }

    fun testDependencies() {
        openVpcWithBody("locals {\n  x = dependency.network.<caret>\n}")
        assertSameElements(completionVariants(), "outputs", "inputs")
    }

    fun testDependencyOutputsFromModuleAndMocks() {
        openVpcWithBody("locals {\n  x = dependency.network.outputs.<caret>\n}")
        assertSameElements(completionVariants(), "zone", "subnet_ids")
        assertEquals("  ../../../modules/network/outputs.tf", presentation("zone").tailText)
        assertEquals("mock output: [\"a\"]", presentation("subnet_ids").typeText)
    }

    fun testCompletionInsideInterpolation() {
        openVpcWithBody("locals {\n  x = \"prefix-${'$'}{local.<caret>}\"\n}")
        assertSameElements(completionVariants(), "common", "name", "tags")
    }

    fun testInputKeysFromModuleVariables() {
        addLiveLayout()
        open(VPC, vpcConfig().replace("  cidr = \"10.0.0.0/16\"\n", "  <caret>\n"))
        val variants = completionVariants()
        assertSameElements(variants, "cidr", "enable_nat")
        assertEquals("variable: string, required", presentation("cidr").typeText)
        select("cidr")
        assertTrue(
            myFixture.editor.document.text
                .contains("  cidr = \n"),
        )
    }

    fun testFunctionsAndRootsAtExpressionStart() {
        openVpcWithBody("locals {\n  x = <caret>\n}")
        val variants = completionVariants()
        assertContainsElements(variants, "local", "include", "dependency", "find_in_parent_folders", "merge", "true")
    }

    fun testFunctionInsertsParentheses() {
        openVpcWithBody("locals {\n  x = get_terragrunt_d<caret>\n}")
        assertContainsElements(completionVariants(), "get_terragrunt_dir", "get_parent_terragrunt_dir")
        assertEquals("(include_name)", presentation("get_parent_terragrunt_dir").tailText)
        select("get_terragrunt_dir")
        assertTrue(
            myFixture.editor.document.text
                .contains("x = get_terragrunt_dir()\n"),
        )
    }

    fun testTopLevelBlocks() {
        open("live/app/terragrunt.hcl", "depend<caret>\n")
        assertSameElements(completionVariants(), "dependency", "dependencies")
    }

    fun testGetEnvNames() {
        open("live/app/terragrunt.hcl", "locals {\n  home = get_env(\"<caret>\")\n}")
        val expected = System.getenv().keys.first()
        assertContainsElements(completionVariants(), expected)
    }

    fun testTerraformVariables() {
        addFile("modules/x/variables.tf", "variable \"region\" {}\nvariable \"zone\" {}")
        open("modules/x/main.tf", "locals {\n  r = var.<caret>\n}")
        assertSameElements(completionVariants(), "region", "zone")
    }
}
