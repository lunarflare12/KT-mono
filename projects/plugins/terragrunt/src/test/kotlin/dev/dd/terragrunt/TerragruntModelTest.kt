package dev.dd.terragrunt

import dev.dd.common.ModuleSources
import dev.dd.hcl.psi.HclFile
import dev.dd.terragruntmodel.HclScopes
import dev.dd.terragruntmodel.TerragruntConfig
import dev.dd.terragruntmodel.VfsPaths

/** Модель конфигурации: цепочки include, вычисление путей, модуль, inputs. */
class TerragruntModelTest : TerragruntTestCase() {
    private fun config(
        path: String,
        text: String,
    ): TerragruntConfig = TerragruntConfig.of(addFile(path, text) as HclFile)

    fun testIncludeChainAndExposedLocals() {
        addLiveLayout()
        val config = config(VPC, vpcConfig())
        assertEquals(
            "root.hcl",
            config.includes
                .single()
                .target
                ?.name,
        )
        assertEquals(
            listOf("account", "region"),
            config
                .resolve(listOf("include", "root", "locals"))!!
                .members.symbols
                .map { it.name },
        )
        assertEquals(
            listOf("team"),
            config
                .resolve(listOf("local", "common", "locals"))!!
                .members.symbols
                .map { it.name },
        )
    }

    fun testEffectiveInputsMergeIncludedInputs() {
        addLiveLayout()
        val config = config(VPC, vpcConfig())
        assertEquals(listOf("cidr", "name", "zone", "environment"), config.effectiveInputs.map { it.name })
    }

    fun testModuleDirectoryFromOwnSource() {
        addLiveLayout()
        val config = config(VPC, vpcConfig())
        assertEquals("vpc", config.moduleDirectory?.name)
        assertEquals(listOf("cidr", "name", "enable_nat"), config.module!!.variables.map { it.name })
    }

    fun testModuleDirectoryInheritedFromIncludeUsesChildContext() {
        addFile("modules/app/main.tf", "variable \"image\" {}")
        addFile(
            "root.hcl",
            """
            terraform {
              source = "${'$'}{get_parent_terragrunt_dir()}/modules/${'$'}{basename(path_relative_to_include())}"
            }
            """,
        )
        val config =
            config(
                "live/app/terragrunt.hcl",
                """
            include "root" {
              path = find_in_parent_folders("root.hcl")
            }
            """,
            )
        assertEquals("app", config.moduleDirectory?.name)
        assertEquals(
            "image",
            config.module!!
                .variables
                .single()
                .name,
        )
    }

    fun testEvaluatorFunctions() {
        myFixture.tempDirFixture.findOrCreateDir(".git")
        addFile("live/env.hcl", "locals {}")
        val config =
            config(
                "live/prod/app/terragrunt.hcl",
                """
            locals {
              dir      = get_terragrunt_dir()
              env      = find_in_parent_folders("env.hcl")
              fallback = find_in_parent_folders("missing.hcl", "none")
              from     = get_path_from_repo_root()
              to       = get_path_to_repo_root()
              joined   = "${'$'}{local.dir}/../shared"
              env_var  = get_env("TG_PLUGIN_SURELY_UNSET", "default")
            }
            """,
            )

        fun value(name: String) = config.evaluate(config.localValue(name))
        val dir = config.directory!!.path
        assertEquals(dir, value("dir"))
        assertTrue(value("env")!!.endsWith("/live/env.hcl"))
        assertEquals("none", value("fallback"))
        assertEquals("live/prod/app", value("from"))
        assertEquals("../../..", value("to"))
        assertEquals("$dir/../shared", value("joined"))
        assertEquals("default", value("env_var"))
    }

    fun testFindInParentFoldersDefaultName() {
        addFile("live/terragrunt.hcl", "locals {}")
        val config = config("live/app/terragrunt.hcl", "locals {\n  parent = find_in_parent_folders()\n}")
        assertTrue(config.evaluate(config.localValue("parent"))!!.endsWith("/live/terragrunt.hcl"))
    }

    fun testDependencyOutputsMergeModuleAndMocks() {
        addLiveLayout()
        val config = config(VPC, vpcConfig())
        val outputs = config.resolve(listOf("dependency", "network", "outputs"))!!.members
        assertEquals(listOf("zone", "subnet_ids"), outputs.symbols.map { it.name })
        assertTrue(outputs.complete)
        assertEquals(
            listOf("zone_count"),
            config
                .resolve(listOf("dependency", "network", "inputs"))!!
                .members.symbols
                .map { it.name },
        )
    }

    fun testIncludeCycleDoesNotHang() {
        addFile("a/terragrunt.hcl", "include \"b\" {\n  path = \"../b/terragrunt.hcl\"\n}\ninputs = { a = 1 }")
        val config = config("b/terragrunt.hcl", "include \"a\" {\n  path = \"../a/terragrunt.hcl\"\n}\ninputs = { b = 1 }")
        assertEquals(listOf("b", "a"), config.effectiveInputs.map { it.name })
    }

    fun testTerraformScopeVariablesAndLocals() {
        addFile("modules/x/variables.tf", "variable \"region\" {\n  type = string\n}")
        val file = addFile("modules/x/main.tf", "locals {\n  tags = { env = var.region }\n}") as HclFile
        val scope = HclScopes.of(file)
        assertEquals(
            listOf("region"),
            scope
                .resolve(listOf("var"))!!
                .members.symbols
                .map { it.name },
        )
        assertEquals(
            listOf("env"),
            scope
                .resolve(listOf("local", "tags"))!!
                .members.symbols
                .map { it.name },
        )
    }

    fun testModuleSourcesAndRelativePaths() {
        assertEquals("../../modules/vpc", ModuleSources.localPath("../../modules//vpc"))
        assertEquals("/abs/modules/vpc", ModuleSources.localPath("/abs/modules//vpc?ref=v1"))
        assertNull(ModuleSources.localPath("git::https://example.com/modules.git//vpc?ref=v1"))
        assertNull(ModuleSources.localPath("tfr:///terraform-aws-modules/vpc/aws?version=5.0.0"))
        assertNull(ModuleSources.localPath("terraform-aws-modules/vpc/aws"))
        val a = myFixture.tempDirFixture.findOrCreateDir("x/a")
        val b = myFixture.tempDirFixture.findOrCreateDir("x/b/c")
        assertEquals("../b/c", VfsPaths.relative(a, b))
        assertEquals(b, VfsPaths.resolve(a, "../b/./c"))
        assertEquals(b, VfsPaths.resolve(a, b.path))
    }
}
