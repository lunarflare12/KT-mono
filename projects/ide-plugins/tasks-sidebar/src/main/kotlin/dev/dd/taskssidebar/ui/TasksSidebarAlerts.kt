package dev.dd.taskssidebar.ui

import com.intellij.notification.Notification
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import dev.dd.taskssidebar.provider.TrackerException

/**
 * Уведомления об ошибках операций. Никогда не бросает исключение в IDE.
 */
object TasksSidebarAlerts {
    const val GROUP_ID = "Tasks Sidebar"

    fun error(message: String) {
        val text = message.trim().ifEmpty { "Something went wrong" }
        val show = {
            runCatching {
                Notification(GROUP_ID, "Tasks Sidebar", text, NotificationType.ERROR).notify(null)
            }
            Unit
        }
        val app = ApplicationManager.getApplication()
        if (app != null && !app.isDispatchThread) {
            app.invokeLater(show)
        } else {
            show()
        }
    }

    fun from(error: Throwable) {
        val message =
            generateSequence(error) { it.cause }
                .mapNotNull { it.message?.trim()?.ifEmpty { null } }
                .firstOrNull()
                ?: error.javaClass.simpleName
        error(message)
    }

    fun isExpected(error: Throwable): Boolean =
        error is TrackerException || generateSequence(error) { it.cause }.any { it is TrackerException }
}
