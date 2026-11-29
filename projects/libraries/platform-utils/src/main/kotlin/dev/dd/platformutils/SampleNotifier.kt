package dev.dd.platformutils

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project
import dev.dd.common.SampleInfo

/**
 * Показывает уведомления IDE, используя текст из общего модуля common.
 */
public object SampleNotifier {
    public const val GROUP_ID: String = "dev.dd.sample.notifications"

    /**
     * Текст приветствия из shared-библиотеки, без обращения к UI.
     */
    public fun greetingText(): String = SampleInfo.greeting()

    /**
     * Показывает информационное уведомление в IDE.
     */
    public fun showGreeting(project: Project?) {
        NotificationGroupManager
            .getInstance()
            .getNotificationGroup(GROUP_ID)
            .createNotification(greetingText(), NotificationType.INFORMATION)
            .notify(project)
    }
}
