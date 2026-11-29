package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.config.DefaultProfiles
import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TrackerKind
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class ProviderRegistryTest :
    StringSpec({
        "selects the stub provider that matches the active profile tracker" {
            val settings = InMemorySettingsHolder(DefaultProfiles.settings())
            val registry =
                ProviderRegistry(
                    settings = settings,
                    providers =
                        mapOf(
                            TrackerKind.JIRA to JiraStubProvider(),
                            TrackerKind.CLICKUP to ClickUpStubProvider(),
                        ),
                )
            registry.current().shouldBeInstanceOf<ClickUpStubProvider>()
            settings.update(settings.settings().withActive("jira-devops"))
            registry.current().shouldBeInstanceOf<JiraStubProvider>()
            registry.current().kind shouldBe TrackerKind.JIRA
        }
    })
