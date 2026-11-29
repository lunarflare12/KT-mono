package dev.dd.taskssidebar.provider.clickup

data class ClickUpUser(
    val id: String,
    val username: String,
)

data class ClickUpTeam(
    val id: String,
    val name: String,
    val members: List<ClickUpUser>,
)

data class ClickUpSpace(
    val id: String,
    val name: String,
    val teamId: String,
    val statuses: List<ClickUpListStatus> = emptyList(),
)

data class ClickUpFolder(
    val id: String,
    val name: String,
)

data class ClickUpList(
    val id: String,
    val name: String,
    val statuses: List<ClickUpListStatus>,
    val spaceId: String = "",
    val overrideStatuses: Boolean? = null,
)

data class ClickUpListStatus(
    val name: String,
    val type: String,
    val id: String = "",
)

data class ClickUpRawTask(
    val id: String,
    val customId: String,
    val name: String,
    val description: String,
    val statusName: String,
    val statusType: String,
    val priorityId: String,
    val assignee: ClickUpUser?,
    val tags: List<String>,
    val dueMillis: Long?,
    val updatedMillis: Long?,
    val listId: String,
    val url: String,
    val statusId: String = "",
)

data class ClickUpTaskPage(
    val tasks: List<ClickUpRawTask>,
    val page: Int,
    val lastPage: Boolean,
)

data class ClickUpStatusMapping(
    val sourceStatusId: String,
    val destinationStatusId: String,
)
