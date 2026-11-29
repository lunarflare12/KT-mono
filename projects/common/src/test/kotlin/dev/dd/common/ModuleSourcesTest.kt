package dev.dd.common

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

/** Локальные пути модулей из поля `source`. */
class ModuleSourcesTest :
    StringSpec({
        "double slash subdirectory becomes plain path" {
            ModuleSources.localPath("../../modules//vpc") shouldBe "../../modules/vpc"
        }

        "absolute path keeps leading slash and drops query" {
            ModuleSources.localPath("/abs/modules//vpc?ref=v1") shouldBe "/abs/modules/vpc"
        }

        "current and parent directories are local" {
            ModuleSources.localPath(".") shouldBe "."
            ModuleSources.localPath("./child") shouldBe "./child"
        }

        "git source is remote" {
            ModuleSources.localPath("git::https://example.com/modules.git//vpc?ref=v1").shouldBeNull()
        }

        "registry protocol source is remote" {
            ModuleSources.localPath("tfr:///terraform-aws-modules/vpc/aws?version=5.0.0").shouldBeNull()
        }

        "bare registry address is remote" {
            ModuleSources.localPath("terraform-aws-modules/vpc/aws").shouldBeNull()
        }
    })
