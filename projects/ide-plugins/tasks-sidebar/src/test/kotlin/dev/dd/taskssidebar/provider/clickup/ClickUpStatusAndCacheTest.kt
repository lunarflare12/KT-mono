package dev.dd.taskssidebar.provider.clickup

import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.provider.TrackerException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ClickUpStatusAndCacheTest :
  StringSpec({
    val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))
    val zone = ZoneOffset.ofHours(3)

    fun settings(workspace: String = "Dana Workspace") =
      InMemorySettingsHolder(
        TasksSidebarSettings(
          profiles =
            listOf(
              TaskProfile(
                id = "cu",
                name = "My ClickUp",
                tracker = TrackerKind.CLICKUP,
                workspace = workspace,
              ),
            ),
          activeProfileId = "cu",
        ),
      )

    fun discoveryEmptyStatuses(extra: Map<String, String> = emptyMap()): MutableMap<String, String> =
      mutableMapOf(
        "GET /user" to """{"user":{"id":"1","username":"Dana"}}""",
        "GET /team" to
          """{"teams":[{"id":"team-1","name":"Dana Workspace","members":[{"user":{"id":"1","username":"Dana"}}]},{"id":"team-2","name":"Other","members":[]}]}""",
        "GET /team/team-1/space" to """{"spaces":[{"id":"space-1","name":"Caprix"}]}""",
        "GET /space/space-1/folder" to """{"folders":[]}""",
        "GET /space/space-1/list" to
          """{"lists":[{"id":"list-2","name":"Inbox","override_statuses":false,"statuses":[],"space":{"id":"space-1"}}]}""",
        "GET /list/list-2" to
          """{"id":"list-2","name":"Inbox","override_statuses":false,"statuses":[],"space":{"id":"space-1"}}""",
        "GET /space/space-1" to
          """{"id":"space-1","name":"Caprix","statuses":[{"status":"to do","type":"open","id":"st-open"},{"status":"in progress","type":"custom","id":"st-prog"},{"status":"complete","type":"closed","id":"st-done"}]}""",
        "GET /list/list-2/task" to
          """{"last_page":true,"tasks":[{"id":"t2","name":"Open job","status":{"status":"to do","type":"open"},"assignees":[{"id":"1","username":"Dana"}],"tags":[{"name":"api"}],"list":{"id":"list-2"}}]}""",
        "GET /task/t2" to
          """{"id":"t2","name":"Open job","status":{"status":"to do","type":"open","id":"st-open"},"list":{"id":"list-2"}}""",
        "PUT /task/t2" to
          """{"id":"t2","name":"Open job","status":{"status":"in progress","type":"custom"},"list":{"id":"list-2"}}""",
      ).also { it.putAll(extra) }

    "resolves inherited list statuses from the space and moves In Progress without throwing" {
      val transport = ScriptedTransport(discoveryEmptyStatuses())
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      provider.listTasks("cu", TaskFilter()) shouldHaveSize 1
      val moved = provider.moveStatus("cu", "t2", Status.InProgress)
      moved.status shouldBe Status.InProgress
      moved.statusName shouldBe "in progress"
      transport.paths.any { it.startsWith("GET /space/space-1") && !it.contains("list") && !it.contains("folder") } shouldBe true
      transport.bodies.single { it.startsWith("PUT") }.shouldNotContain("pk_")
      val after = transport.paths.count { it == "GET /team" }
      provider.moveStatus("cu", "t2", Status.Done)
      transport.paths.count { it == "GET /team" } shouldBe after
    }

    "hides Review and refuses to move to a missing status" {
      val transport = ScriptedTransport(discoveryEmptyStatuses())
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      val columns = provider.availableColumns("cu", "list-2")
      columns.map { it.mapped } shouldBe listOf(Status.ToDo, Status.InProgress, Status.Done)
      shouldThrow<TrackerException> { provider.moveStatus("cu", "t2", Status.Review) }
        .message shouldBe "This list has no status for Review"
    }

    "fetches the task's own list when it is missing from discovery" {
      val extra =
        mapOf(
          "GET /task/orphan" to
            """{"id":"orphan","name":"Elsewhere","status":{"status":"to do","type":"open"},"list":{"id":"list-9"}}""",
          "GET /list/list-9" to
            """{"id":"list-9","name":"Other list","space":{"id":"space-1"},"statuses":[{"status":"to do","type":"open"},{"status":"in progress","type":"custom"},{"status":"complete","type":"closed"}]}""",
          "PUT /task/orphan" to
            """{"id":"orphan","name":"Elsewhere","status":{"status":"in progress","type":"custom"},"list":{"id":"list-9"}}""",
        )
      val transport = ScriptedTransport(discoveryEmptyStatuses(extra))
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      provider.availableLists("cu")
      val moved = provider.moveStatus("cu", "orphan", Status.InProgress)
      moved.listId shouldBe "list-9"
      transport.paths.contains("GET /list/list-9") shouldBe true
    }

    "does not load lists from another team in the same token" {
      val transport = ScriptedTransport(discoveryEmptyStatuses())
      val provider =
        ClickUpTaskProvider(
          settings = settings("Dana Workspace"),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      provider.availableLists("cu").map { it.id } shouldBe listOf("list-2")
      transport.paths.contains("GET /team/team-2/space") shouldBe false
    }

    "caches current user and skips listTeams when discovery is warm" {
      var userCalls = 0
      val base = discoveryEmptyStatuses()
      val transport =
        object : ClickUpTransport {
          val inner = ScriptedTransport(base)
          val paths get() = inner.paths

          override fun exchange(
            method: String,
            path: String,
            query: Map<String, String>,
            body: String?,
          ): String {
            if (method == "GET" && path == "/user") {
              userCalls += 1
            }
            return inner.exchange(method, path, query, body)
          }
        }
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      provider.currentUser().displayName shouldBe "Dana"
      provider.currentUser().displayName shouldBe "Dana"
      userCalls shouldBe 1
      val teamsBefore = transport.paths.count { it == "GET /team" }
      provider.availableLists("cu")
      provider.availableLists("cu")
      transport.paths.count { it == "GET /team" } shouldBe teamsBefore + 1
    }

    "keeps the last known user when a later fetch fails" {
      var userCalls = 0
      val transport =
        object : ClickUpTransport {
          val inner = ScriptedTransport(discoveryEmptyStatuses())

          override fun exchange(
            method: String,
            path: String,
            query: Map<String, String>,
            body: String?,
          ): String {
            if (method == "GET" && path == "/user") {
              userCalls += 1
              if (userCalls > 1) {
                throw ClickUpApiException(500)
              }
            }
            return inner.exchange(method, path, query, body)
          }
        }
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      provider.currentUser().displayName shouldBe "Dana"
      provider.invalidateTasks()
      provider.currentUser().displayName shouldBe "Dana"
      userCalls shouldBe 1
    }

    "pages a list, serves the second page from the cache locally, and filters without a new request" {
      val responses = discoveryEmptyStatuses()
      responses["GET /list/list-2/task?page=0"] =
        """{"last_page":false,"tasks":[{"id":"t2","name":"Open job","status":{"status":"to do","type":"open"},"tags":[{"name":"api"}],"list":{"id":"list-2"}}]}"""
      responses["GET /list/list-2/task?page=1"] =
        """{"last_page":true,"tasks":[{"id":"t3","name":"Second job","status":{"status":"in progress","type":"custom"},"tags":[{"name":"ops"}],"list":{"id":"list-2"}}]}"""
      responses.remove("GET /list/list-2/task")
      val transport = ScriptedTransport(responses)
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      val first = provider.listTaskPage("cu", TaskFilter(listId = "list-2"), 0)
      first.tasks.map { it.id } shouldBe listOf("t2")
      first.hasMore shouldBe true
      val second = provider.listTaskPage("cu", TaskFilter(listId = "list-2"), 1)
      second.tasks.map { it.id } shouldBe listOf("t2", "t3")
      second.hasMore shouldBe false
      val cached = provider.listTaskPage("cu", TaskFilter(listId = "list-2"), 0)
      cached.tasks.map { it.id } shouldBe listOf("t2", "t3")
      transport.paths.count { it.startsWith("GET /list/list-2/task") } shouldBe 2
      provider.isListCached("cu", "list-2") shouldBe true
    }

    "moves a task to another list through the v3 home_list endpoint and remaps the status" {
      val extra =
        mapOf(
          "GET /list/list-3" to
            """{"id":"list-3","name":"Backlogs","space":{"id":"space-1"},"statuses":[{"status":"to do","type":"open","id":"b-open"},{"status":"doing","type":"custom","id":"b-do"},{"status":"complete","type":"closed","id":"b-done"}]}""",
          "PUT /v3/workspaces/team-1/tasks/t2/home_list/list-3" to """{"data":{"task_id":"t2","new_list_id":"list-3"}}""",
          "GET /task/t2" to
            """{"id":"t2","name":"Open job","status":{"status":"to do","type":"open","id":"st-open"},"list":{"id":"list-2"}}""",
        )
      val responses = discoveryEmptyStatuses(extra)
      var gets = 0
      val transport =
        object : ClickUpTransport {
          val inner = ScriptedTransport(responses)
          val paths get() = inner.paths
          val bodies get() = inner.bodies

          override fun exchange(
            method: String,
            path: String,
            query: Map<String, String>,
            body: String?,
          ): String {
            if (method == "GET" && path == "/task/t2") {
              gets += 1
              if (gets >= 2) {
                return """{"id":"t2","name":"Open job","status":{"status":"to do","type":"open"},"list":{"id":"list-3"}}"""
              }
            }
            return inner.exchange(method, path, query, body)
          }
        }
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(transport) },
        )
      provider.availableLists("cu")
      val moved = provider.moveToList("cu", "t2", "list-3")
      moved.listId shouldBe "list-3"
      transport.paths.any { it.contains("/v3/workspaces/team-1/tasks/t2/home_list/list-3") } shouldBe true
    }

    "addTask without a list asks the caller to select one" {
      val provider =
        ClickUpTaskProvider(
          settings = settings(),
          clock = clock,
          zone = zone,
          tokenReader = { "pk_test" },
          clientFactory = { ClickUpClient(ScriptedTransport(discoveryEmptyStatuses())) },
        )
      shouldThrow<TrackerException> { provider.addTask("cu", null, Status.ToDo, "New") }
        .message shouldBe "Select a list to add a task"
    }
  })
