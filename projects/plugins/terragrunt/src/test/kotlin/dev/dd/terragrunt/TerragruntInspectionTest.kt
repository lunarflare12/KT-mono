package dev.dd.terragrunt

import dev.dd.terragrunt.inspection.TerragruntUnresolvedReferenceInspection

/** Инспекция неразрешённых ссылок и отсутствие ложных срабатываний. */
class TerragruntInspectionTest : TerragruntTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(TerragruntUnresolvedReferenceInspection::class.java)
    }

    fun testUnresolvedReferences() {
        myFixture.configureByText(
            "terragrunt.hcl",
            """
            locals {
              region = "eu"
              tags   = { team = "core" }
              dynamic = jsondecode(file("x.json"))
            }
            inputs = {
              a = local.region
              b = local.<warning descr="Cannot resolve 'missing' in 'local'">missing</warning>
              c = "${'$'}{local.<warning descr="Cannot resolve 'zone' in 'local'">zone</warning>}"
              d = local.tags.<warning descr="Cannot resolve 'owner' in 'local.tags'">owner</warning>
              e = dependency.<warning descr="Cannot resolve 'vpc' in 'dependency'">vpc</warning>.outputs.id
              f = include.<warning descr="Cannot resolve 'root' in 'include'">root</warning>.locals.x
              g = local.dynamic.anything.goes
              h = local.region.<warning descr="Cannot resolve 'length' in 'local.region'">length</warning>
              i = some_iterator.value
            }
            """.trimIndent(),
        )
        myFixture.checkHighlighting(true, false, false)
    }

    fun testUnknownDependencyOutputsAreNotReported() {
        addFile("live/net/terragrunt.hcl", "terraform {\n  source = \"git::https://example.com/net.git\"\n}")
        myFixture.addFileToProject(
            "live/app/terragrunt.hcl",
            """
            dependency "net" {
              config_path = "../net"
            }
            inputs = {
              id = dependency.net.outputs.anything
            }
            """.trimIndent(),
        )
        myFixture.configureFromTempProjectFile("live/app/terragrunt.hcl")
        myFixture.checkHighlighting(true, false, false)
    }

    fun testUnresolvedTerraformVariable() {
        myFixture.addFileToProject("variables.tf", "variable \"region\" {}")
        myFixture.configureByText(
            "main.tf",
            "locals {\n  a = var.region\n  b = var.<warning descr=\"Cannot resolve 'zone' in 'var'\">zone</warning>\n}",
        )
        myFixture.checkHighlighting(true, false, false)
    }
}
