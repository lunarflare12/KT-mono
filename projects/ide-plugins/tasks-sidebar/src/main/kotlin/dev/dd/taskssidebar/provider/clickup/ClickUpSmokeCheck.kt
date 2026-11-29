package dev.dd.taskssidebar.provider.clickup

/**
 * Живая проверка ClickUp: печатает только имена и счётчики, никогда токен.
 * Запуск: ./gradlew :projects:ide-plugins:tasks-sidebar:clickupSmoke
 */
object ClickUpSmokeCheck {
    @JvmStatic
    fun main(args: Array<String>) {
        val path = ClickUpTokenFiles.defaultPath()
        val token = ClickUpTokenFiles.read()
        if (token == null) {
            System.err.println("ClickUp token file is missing: $path")
            kotlin.system.exitProcess(1)
        }
        val client = ClickUpClient(ClickUpHttpTransport(token))
        val user = client.getUser()
        println("ClickUp connection: ok")
        println("User: ${user.username}")
        val teams = client.listTeams()
        println("Workspaces: ${teams.size}")
        var totalOpen = 0
        var totalClosed = 0
        var totalTasks = 0
        teams.forEach { team ->
            val spaces = client.listSpaces(team.id)
            println("- ${team.name} (spaces: ${spaces.size})")
            spaces.forEach { space ->
                val folders = client.listFolders(space.id)
                val folderLists =
                    folders.associateWith { folder -> client.listFolderLists(folder.id) }
                val loose = client.listFolderlessLists(space.id)
                val listCount = folderLists.values.sumOf { it.size } + loose.size
                println("  - ${space.name} (folders: ${folders.size}, lists: $listCount)")
                folderLists.forEach { (folder, lists) ->
                    lists.forEach { list ->
                        val counts = printList(client, folder.name, list)
                        totalOpen += counts.first
                        totalClosed += counts.second
                        totalTasks += counts.third
                    }
                }
                loose.forEach { list ->
                    val counts = printList(client, null, list)
                    totalOpen += counts.first
                    totalClosed += counts.second
                    totalTasks += counts.third
                }
            }
        }
        println("Tasks visible to the token: $totalTasks (open: $totalOpen, closed: $totalClosed)")
    }

    private fun printList(
        client: ClickUpClient,
        folder: String?,
        list: ClickUpList,
    ): Triple<Int, Int, Int> {
        val tasks = client.listTasks(list.id)
        val closed = tasks.count { ClickUpMapping.status(it.statusName, it.statusType) == dev.dd.taskssidebar.model.Status.Done }
        val open = tasks.size - closed
        val label = if (folder == null) list.name else "$folder / ${list.name}"
        println("    - $label: $open open, $closed closed")
        tasks.take(5).forEach { task ->
            println("      * ${task.name}")
        }
        if (tasks.size > 5) {
            println("      * … ${tasks.size - 5} more")
        }
        return Triple(open, closed, tasks.size)
    }
}
