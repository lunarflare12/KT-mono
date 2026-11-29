package dev.dd.taskssidebar.ui

import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TrackerKind
import java.awt.BorderLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.SwingConstants

/**
 * Пустой экран, когда нет профилей или трекер ещё не подключён.
 * Текст на английском, как остальной UI плагина.
 */
class EmptyStatePanel(
    private val onOpenSettings: () -> Unit,
) : JPanel(BorderLayout()) {
    private val title = JBLabel("", SwingConstants.CENTER)
    private val subtitle = JBLabel("", SwingConstants.CENTER)
    private val openSettings = JButton("Open Settings")

    init {
        isOpaque = true
        background = TasksSidebarColors.panel
        title.foreground = TasksSidebarColors.text
        applyFont(title, Font.BOLD, 2)
        subtitle.foreground = TasksSidebarColors.muted
        subtitle.border = JBUI.Borders.empty(8, 24, 16, 24)
        openSettings.addActionListener { onOpenSettings() }

        val stack = JPanel(GridBagLayout())
        stack.isOpaque = false
        val constraints = GridBagConstraints()
        constraints.gridx = 0
        constraints.fill = GridBagConstraints.HORIZONTAL
        constraints.gridy = 0
        stack.add(title, constraints)
        constraints.gridy = 1
        stack.add(subtitle, constraints)
        constraints.gridy = 2
        constraints.fill = GridBagConstraints.NONE
        stack.add(openSettings, constraints)
        add(stack, BorderLayout.CENTER)
    }

    fun showNoProfiles() {
        title.text = "No trackers connected"
        subtitle.text = "Add a Jira or ClickUp profile in Settings | Tools | Tasks Sidebar [dd]"
        openSettings.isVisible = true
    }

    fun showNotConnected(
        profileName: String,
        tracker: TrackerKind = TrackerKind.CLICKUP,
    ) {
        title.text = "Not connected"
        subtitle.text =
            if (tracker == TrackerKind.JIRA) {
                "$profileName is not connected. Jira is not connected yet."
            } else {
                "$profileName is not connected. Add a ClickUp personal API token in the local token file."
            }
        openSettings.isVisible = true
    }
}

object EmptyStateMessages {
    const val NO_PROFILES_TITLE = "No trackers connected"
    const val NO_PROFILES_BODY = "Add a Jira or ClickUp profile in Settings | Tools | Tasks Sidebar [dd]"
    const val NOT_CONNECTED_TITLE = "Not connected"
}
