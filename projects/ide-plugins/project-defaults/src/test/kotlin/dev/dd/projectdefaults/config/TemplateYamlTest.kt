package dev.dd.projectdefaults.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.charset.StandardCharsets

class TemplateYamlTest :
    StringSpec({
        "parses the bundled dd-minimal template" {
            val text = bundled("dd-project-defaults/templates/dd-minimal.yaml")
            val template = TemplateMapper.template(SimpleYaml.parse(text), "dd-minimal")
            template.name shouldBe "dd-minimal"
            template.moreToolWindowsSide shouldBe "right"
            template.formatOnSave shouldBe true
            val structure = template.toolWindows.first { it.id == "Structure" }
            structure.anchor shouldBe "right"
            structure.showStripeButton shouldBe true
            structure.split shouldBe false
            val notifications = template.toolWindows.first { it.id == "Notifications" }
            notifications.anchor shouldBe "right"
            notifications.showStripeButton shouldBe false
            template.toolbarRemovals.map { it.actionId } shouldBe
                listOf("AtomFileIcons.OldToolbar", "AtomFileIcons.Actions")
            template.toolbarRemovals.all { it.groupId == "MainToolbarRight" } shouldBe true
            template.editorconfig?.createIfMissing shouldBe true
            template.editorconfig?.content shouldNotBe null
        }

        "round-trips a template through YAML" {
            val text = bundled("dd-project-defaults/templates/dd-minimal.yaml")
            val original = TemplateMapper.template(SimpleYaml.parse(text), "dd-minimal")
            val emitted = SimpleYaml.emit(TemplateMapper.templateNode(original))
            val again = TemplateMapper.template(SimpleYaml.parse(emitted), "dd-minimal")
            again.name shouldBe original.name
            again.moreToolWindowsSide shouldBe original.moreToolWindowsSide
            again.toolWindows shouldBe original.toolWindows
            again.toolbarRemovals shouldBe original.toolbarRemovals
            again.formatOnSave shouldBe original.formatOnSave
            again.editorconfig?.createIfMissing shouldBe original.editorconfig?.createIfMissing
        }

        "matches exclusion paths from config, not from hardcoded names" {
            val veyrkor = "/Users/dd/Documents/veyrkor"
            TemplateMapper.isExcluded(veyrkor, emptyList()) shouldBe false
            TemplateMapper.isExcluded(veyrkor, listOf("/Users/dd/Documents/veyrkor")) shouldBe true
            TemplateMapper.isExcluded("$veyrkor/sub", listOf(veyrkor)) shouldBe true
            TemplateMapper.isExcluded("/Users/dd/Documents/other", listOf(veyrkor)) shouldBe false
        }

        "parses default settings with an empty exclusion list" {
            val text = bundled("dd-project-defaults/settings.yaml")
            val settings = TemplateMapper.pluginSettings(SimpleYaml.parse(text))
            settings.defaultTemplate shouldBe "dd-minimal"
            settings.exclusions shouldBe emptyList()
        }
    })

private fun bundled(resource: String): String {
    val stream =
        TemplateYamlTest::class.java.classLoader.getResourceAsStream(resource)
            ?: error("missing $resource")
    return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
}
