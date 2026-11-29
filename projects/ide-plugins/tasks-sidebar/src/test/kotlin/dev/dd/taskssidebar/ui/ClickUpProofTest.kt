package dev.dd.taskssidebar.ui

import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.provider.clickup.ClickUpClient
import dev.dd.taskssidebar.provider.clickup.ClickUpHttpTransport
import dev.dd.taskssidebar.provider.clickup.ClickUpMapping
import dev.dd.taskssidebar.provider.clickup.ClickUpTaskProvider
import dev.dd.taskssidebar.provider.clickup.ClickUpTokenFiles
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock

class ClickUpProofTest :
    StringSpec({
        "renders live ClickUp list and kanban and matches the created test tasks".config(
            enabled = System.getProperty("clickup.proof") == "1",
        ) {
            val token = ClickUpTokenFiles.read()
            token shouldNotBe null
            val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
            val recorded =
                Files
                    .readAllLines(directory.resolve("test-tasks.txt"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .associate { line ->
                        val parts = line.split("\t", limit = 2)
                        parts[0] to parts[1]
                    }
            recorded.size shouldBe 10

            val clock = Clock.systemDefaultZone()
            val settings =
                InMemorySettingsHolder(
                    TasksSidebarSettings(
                        profiles =
                            listOf(
                                TaskProfile(
                                    id = "live-clickup",
                                    name = "Caprix ClickUp",
                                    tracker = TrackerKind.CLICKUP,
                                    workspace = "Dmitriy Dovguchev's Workspace",
                                ),
                            ),
                        activeProfileId = "live-clickup",
                    ),
                )
            val provider = ClickUpTaskProvider(settings, clock, java.time.ZoneId.of("Europe/Minsk"))
            provider.connected shouldBe true
            val modelTasks = provider.listTasks("live-clickup", TaskFilter())
            val modelById = modelTasks.associateBy { it.id }

            val client = ClickUpClient(ClickUpHttpTransport(token!!))
            val apiTasks =
                client.listFolderLists("1200200000011081").flatMap { list ->
                    client.listTasks(list.id)
                }
            val apiTest = apiTasks.filter { recorded.containsKey(it.id) }
            apiTest.size shouldBe recorded.size

            val mismatches = mutableListOf<String>()
            recorded.forEach { (id, name) ->
                val api = apiTest.firstOrNull { it.id == id }
                val model = modelById[id]
                if (api == null) {
                    mismatches += "$id missing from API"
                    return@forEach
                }
                if (model == null) {
                    mismatches += "$id ($name) missing from provider model"
                    return@forEach
                }
                if (model.title != name || api.name != name) {
                    mismatches += "$id name api=${api.name} model=${model.title} expected=$name"
                }
                val expectedStatus = ClickUpMapping.status(api.statusName, api.statusType)
                val expectedPriority = ClickUpMapping.priority(api.priorityId)
                if (model.status != expectedStatus) {
                    mismatches += "$id status model=${model.status} expected=$expectedStatus api=${api.statusName}/${api.statusType}"
                }
                if (model.priority != expectedPriority) {
                    mismatches += "$id priority model=${model.priority} expected=$expectedPriority api=${api.priorityId}"
                }
            }
            mismatches shouldBe emptyList()
            modelTasks.map { it.id } shouldContainAll recorded.keys
            modelTasks.filter { it.id in recorded }.count { it.status == Status.ToDo } shouldBe 5
            modelTasks.filter { it.id in recorded }.count { it.status == Status.InProgress } shouldBe 3
            modelTasks.filter { it.id in recorded }.count { it.status == Status.Done } shouldBe 2

            ProofRenderer.renderClickUp(directory)
            val list = directory.resolve("clickup-list.png")
            val kanban = directory.resolve("clickup-kanban.png")
            Files.exists(list) shouldBe true
            Files.exists(kanban) shouldBe true
            Files.size(list) shouldBeGreaterThan 10_000L
            Files.size(kanban) shouldBeGreaterThan 10_000L

            // Model limitation, recorded for the report: none→Medium, urgent and high both→High
            val noneIds = setOf("123jdbaukj3", "123jdbaukj8")
            noneIds.forEach { id ->
                modelById.getValue(id).priority shouldBe Priority.Medium
            }
            modelById.getValue("123jdbaukhz").priority shouldBe Priority.High
            modelById.getValue("123jdbaukj0").priority shouldBe Priority.High
        }
    })
