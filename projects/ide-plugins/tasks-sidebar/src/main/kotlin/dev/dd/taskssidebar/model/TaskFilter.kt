package dev.dd.taskssidebar.model

/**
 * Фильтр списка и канбана. Нулевые поля и [DueFilter.Any] означают «все».
 */
data class TaskFilter(
    val onlyMine: Boolean = false,
    val textQuery: String? = null,
    val status: Status? = null,
    val priority: Priority? = null,
    val tag: String? = null,
    val due: DueFilter = DueFilter.Any,
    val listId: String? = null,
) {
    fun activeCount(): Int {
        var count = 0
        if (onlyMine) count += 1
        if (!textQuery.isNullOrBlank()) count += 1
        if (status != null) count += 1
        if (priority != null) count += 1
        if (!tag.isNullOrBlank()) count += 1
        if (due != DueFilter.Any) count += 1
        if (!listId.isNullOrBlank()) count += 1
        return count
    }

    fun cleared(): TaskFilter = TaskFilter()
}
