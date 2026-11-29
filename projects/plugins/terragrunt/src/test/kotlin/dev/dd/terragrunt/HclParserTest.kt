package dev.dd.terragrunt

import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclObject
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.hcl.psi.HclTraversal

/** Структура PSI и восстановление после ошибок. */
class HclParserTest : TerragruntTestCase() {
    private fun parse(text: String): HclFile = myFixture.configureByText("terragrunt.hcl", text.trimIndent()) as HclFile

    private fun errors(file: HclFile) = PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java).map { it.errorDescription }

    fun testRealWorldConfigHasNoErrors() {
        val file =
            parse(
                vpcConfig(
                    """
                generate "provider" {
                  path      = "provider.tf"
                  if_exists = "overwrite_terragrunt"
                  contents  = <<EOF
                provider "aws" {
                  region = "${'$'}{local.common.locals.team}"
                }
                EOF
                }
                remote_state {
                  backend = "s3"
                  config = {
                    key     = "${'$'}{path_relative_to_include()}/terraform.tfstate"
                    encrypt = true
                  }
                }
                locals {
                  subnets  = [for i, s in local.tags : upper(s) if i != "owner"]
                  by_name  = { for k, v in local.tags : k => v... }
                  ready    = length(local.tags) > 1 && !false ? "yes" : "no"
                  first    = dependency.network.outputs.subnet_ids[0]
                  all      = dependency.network.outputs[*].zone
                  merged   = merge(local.tags, { extra = -1.5e3 }, [1, 2]...)
                  template = "%{ if local.ready == "yes" }ok%{ else }no%{ endif }"
                }
                """,
                ),
            )
        assertEmpty(errors(file))
        assertEquals(
            listOf("include", "locals", "terraform", "dependency", "generate", "remote_state", "locals"),
            file.blocks.map { it.typeName },
        )
    }

    fun testBlocksLabelsAndAttributes() {
        val file =
            parse(
                """
            dependency "network" {
              config_path = "../network"
            }
            prevent_destroy = true
            """,
            )
        val block = file.blocks.single()
        assertEquals(listOf("network"), block.labels)
        assertEquals("network", block.name)
        assertEquals("config_path", block.attributes.single().name)
        assertEquals("../network", (block.attributes.single().value as HclStringLiteral).literalValue)
        assertEquals("prevent_destroy", file.attributes.single().name)
    }

    fun testObjectKeysAndValues() {
        val file = parse("""inputs = { a = 1, "b-c" : local.x, d = { e = [1] } }""")
        val inputs = file.attribute("inputs")!!.value as HclObject
        assertEquals(listOf("a", "b-c", "d"), inputs.elements.map { it.name })
        assertEquals(listOf("local", "x"), (inputs.element("b-c")!!.value as HclTraversal).names)
        assertEquals(listOf("e"), (inputs.element("d")!!.value as HclObject).elements.map { it.name })
    }

    fun testInterpolationContainsRealTraversal() {
        val file = parse("name = \"vpc-\${local.region}-\${upper(local.env)}\"")
        val traversals = PsiTreeUtil.findChildrenOfType(file, HclTraversal::class.java).map { it.names }
        assertEquals(listOf(listOf("local", "region"), listOf("local", "env")), traversals)
        assertNotNull(PsiTreeUtil.findChildOfType(file, HclFunctionCall::class.java))
        assertNull((file.attributes.single().value as HclStringLiteral).literalValue)
    }

    fun testStringEscapes() {
        val file = parse("""x = "a\"b\n\u0041 $${'$'}{literal}"""")
        assertEquals("a\"b\nA \${literal}", (file.attributes.single().value as HclStringLiteral).literalValue)
    }

    fun testErrorRecoveryKeepsFollowingItems() {
        val file =
            parse(
                """
            locals {
              broken =
            }
            inputs = { a = 1 }
            include "root" {
              path = find_in_parent_folders(
            }
            terraform {
              source = "../x"
            }
            """,
            )
        assertNotEmpty(errors(file))
        assertNotNull(file.attribute("inputs"))
        assertNotNull(file.block("terraform"))
    }

    fun testLabelsDoNotSpanLines() {
        val file = parse("terraform\nlocals {\n  a = 1\n}")
        assertEquals(listOf("terraform", "locals"), file.blocks.map { it.typeName })
        assertEquals(listOf("a"), file.block("locals")!!.attributes.map { it.name })
    }
}
