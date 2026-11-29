package dev.dd.taskssidebar.config

import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskList
import dev.dd.taskssidebar.provider.UnconnectedTaskProvider
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class ProfileStoreTest :
    StringSpec({
        "empty state yields zero profiles and zero tasks" {
            val settings = SettingsMapper.toSettings(TasksSidebarSettingsStore.State())
            settings.profiles.shouldBeEmpty()
            settings.activeProfile() shouldBe null
            val holder = InMemorySettingsHolder()
            holder.settings().profiles.shouldBeEmpty()
            UnconnectedTaskProvider.all().values.forEach { provider ->
                provider.connected shouldBe false
                provider.listTasks("any", TaskFilter()).shouldBeEmpty()
            }
        }

        "drops recognizable demo profiles on load and keeps others" {
            val state = TasksSidebarSettingsStore.State()
            state.activeProfileId = DemoProfileIds.WORK_CLICKUP
            state.profiles =
                mutableListOf(
                    profileState(DemoProfileIds.WORK_CLICKUP, "Work ClickUp", "CLICKUP"),
                    profileState(DemoProfileIds.JIRA_DEVOPS, "Jira DevOps", "JIRA"),
                    profileState("real-clickup", "My ClickUp", "CLICKUP"),
                )
            val settings = SettingsMapper.toSettings(state)
            settings.profiles shouldHaveSize 1
            settings.profiles.single().id shouldBe "real-clickup"
            settings.activeProfileId shouldBe "real-clickup"
        }

        "round-trips profiles through the persisted state" {
            val original =
                TasksSidebarSettings(
                    profiles =
                        listOf(
                            TaskProfile(
                                id = "a",
                                name = "Stub A",
                                tracker = TrackerKind.JIRA,
                                workspace = "Alpha",
                                lists = listOf(TaskList("one", "One")),
                            ),
                            TaskProfile(
                                id = "b",
                                name = "Stub B",
                                tracker = TrackerKind.CLICKUP,
                                workspace = "Beta",
                            ),
                        ),
                    activeProfileId = "b",
                )
            val again = SettingsMapper.toSettings(SettingsMapper.toState(original))
            again.activeProfileId shouldBe "b"
            again.profiles shouldBe original.profiles
        }

        "in-memory holder keeps an added profile and the new active id" {
            val holder = InMemorySettingsHolder()
            val extra =
                TaskProfile(
                    id = "extra",
                    name = "Extra ClickUp",
                    tracker = TrackerKind.CLICKUP,
                    workspace = "Extra",
                )
            holder.update(TasksSidebarSettings(profiles = listOf(extra), activeProfileId = extra.id))
            holder.settings().activeProfile()?.name shouldBe "Extra ClickUp"
            holder.settings().profiles shouldHaveSize 1
        }

        "activeProfile falls back to the first profile when the id is unknown" {
            val settings = DefaultProfiles.settings().copy(activeProfileId = "missing")
            settings.activeProfile()?.id shouldBe DefaultProfiles.WORK_CLICKUP_ID
            settings.activeProfile() shouldNotBe null
        }
    })

private fun profileState(
    id: String,
    name: String,
    tracker: String,
): TasksSidebarSettingsStore.ProfileState {
    val item = TasksSidebarSettingsStore.ProfileState()
    item.id = id
    item.name = name
    item.tracker = tracker
    return item
}
