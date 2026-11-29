package dev.dd.taskssidebar.model

/**
 * Фильтр по сроку. Значение [Any] означает «не фильтровать».
 */
enum class DueFilter {
    Any,
    Overdue,
    Today,
    ThisWeek,
    NoDate,
    ;

    fun label(): String =
        when (this) {
            Any -> "Any"
            Overdue -> "Overdue"
            Today -> "Today"
            ThisWeek -> "This week"
            NoDate -> "No date"
        }
}
