package dev.dd.taskssidebar.model

import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Чистая логика фильтров. Её используют заглушки и тесты, UI только передаёт [TaskFilter].
 */
object TaskFilters {
    fun matches(
        task: Task,
        filter: TaskFilter,
        currentUser: User,
        clock: Clock,
        zone: ZoneId,
    ): Boolean {
        if (filter.onlyMine && task.assignee?.id != currentUser.id) {
            return false
        }
        val query = filter.textQuery?.trim().orEmpty()
        if (query.isNotEmpty()) {
            val haystack = listOf(task.id, task.title, task.description).joinToString(" ")
            if (!haystack.contains(query, ignoreCase = true)) {
                return false
            }
        }
        if (filter.status != null && task.status != filter.status) {
            return false
        }
        if (filter.priority != null && task.priority != filter.priority) {
            return false
        }
        val tag = filter.tag?.trim().orEmpty()
        if (tag.isNotEmpty() && task.tags.none { it.equals(tag, ignoreCase = true) }) {
            return false
        }
        if (filter.listId != null && task.listId != filter.listId) {
            return false
        }
        return matchesDue(task.dueDate, filter.due, LocalDate.now(clock.withZone(zone)))
    }

    fun matchesDue(
        dueDate: LocalDate?,
        due: DueFilter,
        today: LocalDate,
    ): Boolean =
        when (due) {
            DueFilter.Any -> {
                true
            }

            DueFilter.NoDate -> {
                dueDate == null
            }

            DueFilter.Overdue -> {
                dueDate != null && dueDate.isBefore(today)
            }

            DueFilter.Today -> {
                dueDate == today
            }

            DueFilter.ThisWeek -> {
                if (dueDate == null) {
                    false
                } else {
                    val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val end = start.plusDays(6)
                    !dueDate.isBefore(start) && !dueDate.isAfter(end)
                }
            }
        }
}
