package dev.dd.taskssidebar.provider.clickup

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

class ClickUpClientTest :
    StringSpec({
        "parses user, teams, spaces, lists and tasks from mocked HTTP" {
            val transport =
                ScriptedTransport(
                    mapOf(
                        "GET /user" to """{"user":{"id":"1","username":"Dana","email":"dana@example.test"}}""",
                        "GET /team" to
                            """{"teams":[{"id":"team-1","name":"Dana Workspace","members":[{"user":{"id":"1","username":"Dana"}}]}]}""",
                        "GET /team/team-1/space" to """{"spaces":[{"id":"space-1","name":"Product"}]}""",
                        "GET /space/space-1/folder" to """{"folders":[{"id":"folder-1","name":"Backend"}]}""",
                        "GET /folder/folder-1/list" to
                            """{"lists":[{"id":"list-1","name":"Sprint","statuses":[{"status":"Open","type":"open"},{"status":"Complete","type":"closed"}]}]}""",
                        "GET /space/space-1/list" to
                            """{"lists":[{"id":"list-2","name":"Inbox","statuses":[{"status":"Open","type":"open"}]}]}""",
                        "GET /list/list-1/task" to
                            """{"last_page":true,"tasks":[{"id":"t1","name":"Closed job","status":{"status":"Complete","type":"closed"},"priority":{"id":"4"},"assignees":[],"tags":[{"name":"ops"}],"list":{"id":"list-1"}}]}""",
                        "GET /list/list-2/task" to
                            """{"last_page":true,"tasks":[{"id":"t2","custom_id":"CAP-2","name":"Open job","status":{"status":"Open","type":"open"},"priority":"2","assignees":[{"id":"1","username":"Dana"}],"tags":[],"list":{"id":"list-2"}}]}""",
                    ),
                )
            val client = ClickUpClient(transport)
            client.getUser().username shouldBe "Dana"
            val teams = client.listTeams()
            teams.single().name shouldBe "Dana Workspace"
            client.listSpaces("team-1").single().name shouldBe "Product"
            client.listFolders("space-1").single().name shouldBe "Backend"
            val sprint = client.listFolderLists("folder-1").single()
            sprint.name shouldBe "Sprint"
            val inbox = client.listFolderlessLists("space-1").single()
            inbox.name shouldBe "Inbox"
            val closed = client.listTasks("list-1").single()
            closed.name shouldBe "Closed job"
            ClickUpMapping.status(closed.statusName, closed.statusType) shouldBe dev.dd.taskssidebar.model.Status.Done
            val open = client.listTasks("list-2").single()
            open.customId shouldBe "CAP-2"
            open.priorityId shouldBe "2"
            transport.paths.joinToString() shouldNotContain "pk_"
        }

        "posts a comment and updates a status without putting a token in the body" {
            val transport =
                ScriptedTransport(
                    mapOf(
                        "POST /task/t2/comment" to """{"id":"c1","comment_text":"Looks good","user":{"id":"1","username":"Dana"}}""",
                        "PUT /task/t2" to
                            """{"id":"t2","name":"Open job","status":{"status":"Complete","type":"closed"},"list":{"id":"list-2"}}""",
                    ),
                )
            val client = ClickUpClient(transport)
            val comment = client.addComment("t2", "Looks good")
            comment.first shouldBe "c1"
            comment.second.second shouldBe "Looks good"
            val updated = client.updateTaskStatus("t2", "Complete")
            updated.statusType shouldBe "closed"
            transport.bodies.single { it.startsWith("POST") }.split(" ", limit = 3)[2] shouldBe
                """{"comment_text":"Looks good"}"""
        }
    })
