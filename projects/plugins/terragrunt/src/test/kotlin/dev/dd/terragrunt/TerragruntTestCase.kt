package dev.dd.terragrunt

import com.intellij.psi.PsiElement
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.dd.hcl.psi.HclFile

/** Общая база тестов: файлы во временной ФС проекта и каретка, заданная маркером <caret>. */
abstract class TerragruntTestCase : BasePlatformTestCase() {
    protected fun addFile(
        path: String,
        text: String,
    ) = myFixture.addFileToProject(path, text.trimIndent())

    /** Создаёт файл, открывает его в редакторе и ставит каретку на место маркера. */
    protected fun open(
        path: String,
        text: String,
    ): HclFile {
        val source = text.trimIndent()
        val caret = source.indexOf(CARET)
        addFile(path, source.replace(CARET, ""))
        myFixture.configureFromTempProjectFile(path)
        if (caret >= 0) myFixture.editor.caretModel.moveToOffset(caret)
        return myFixture.file as HclFile
    }

    protected fun resolveAtCaret(): PsiElement? = myFixture.file.findReferenceAt(myFixture.caretOffset)?.resolve()

    protected fun completionVariants(): List<String> {
        myFixture.completeBasic()
        return myFixture.lookupElementStrings.orEmpty()
    }

    /** Общая структура живого окружения: root.hcl, общий конфиг, модули vpc и network. */
    protected fun addLiveLayout() {
        addFile(
            "root.hcl",
            """
            locals {
              account = "prod"
              region  = "eu-west-1"
            }
            inputs = {
              environment = local.account
            }
            """,
        )
        addFile(
            "live/common.hcl",
            """
            locals {
              team = "core"
            }
            """,
        )
        addFile(
            "modules/vpc/variables.tf",
            """
            variable "cidr" {
              type = string
            }
            variable "name" {
              type    = string
              default = "main"
            }
            variable "enable_nat" {
              type    = bool
              default = false
            }
            """,
        )
        addFile(
            "modules/vpc/outputs.tf",
            """
            output "vpc_id" {
              value = "id"
            }
            """,
        )
        addFile(
            "modules/network/outputs.tf",
            """
            output "zone" {
              description = "Availability zone"
              value       = "a"
            }
            """,
        )
        addFile(
            "live/prod/network/terragrunt.hcl",
            """
            terraform {
              source = "../../../modules//network"
            }
            inputs = {
              zone_count = 3
            }
            """,
        )
    }

    /** terragrunt.hcl модуля vpc, использующий все механизмы подстановки. */
    protected fun vpcConfig(body: String = ""): String =
        """
        include "root" {
          path   = find_in_parent_folders("root.hcl")
          expose = true
        }
        locals {
          common = read_terragrunt_config(find_in_parent_folders("common.hcl"))
          name   = "vpc-${'$'}{include.root.locals.region}"
          tags   = { team = "platform", owner = "dd" }
        }
        terraform {
          source = "../../../modules//vpc"
        }
        dependency "network" {
          config_path  = "../network"
          mock_outputs = { subnet_ids = ["a"], zone = "z" }
        }
        inputs = {
          cidr = "10.0.0.0/16"
          name = local.name
          zone = dependency.network.outputs.zone
        }
        $body
        """.trimIndent()

    companion object {
        const val CARET = "<caret>"
        const val VPC = "live/prod/vpc/terragrunt.hcl"
    }
}
